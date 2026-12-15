package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.webkit.WebResourceResponse
import com.example.dns.CustomDnsServer
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

enum class DnsProvider(
    val id: String,
    val label: String,
    val dohEndpoint: String?,
    val blocksAds: Boolean,
    val summary: String
) {
    CLOUDFLARE("cloudflare", "Cloudflare", "https://cloudflare-dns.com/dns-query", false, "DoH • Fast privacy DNS"),
    GOOGLE("google", "Google", "https://dns.google/resolve", false, "DoH • Encrypted Google DNS"),
    QUAD9("quad9", "Quad9", "https://dns.quad9.net/dns-query", true, "DoH • Malware blocking"),
    SYSTEM("system", "System DNS", null, false, "Uses Android OS / Private DNS")
}

data class DnsLookupResult(
    val host: String,
    val ips: List<String>,
    val isBlocked: Boolean,
    val provider: DnsProvider,
    val latencyMs: Long,
    val viaDoh: Boolean,
    val timestampMs: Long = System.currentTimeMillis(),
    val customDnsName: String? = null
)

data class DnsHealthCheckResult(
    val serverLabel: String,
    val protocol: String,
    val isWorking: Boolean,
    val resolvedIps: List<String>,
    val latencyMs: Long,
    val errorMessage: String? = null
)

object WebViewAdBlocker {
    private val AD_HOSTS = hashSetOf(
        // Google / AdSense
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "googletagservices.com", "adservice.google.com", "ads.google.com",
        "fundingchoicesmessages.google.com", "adtrafficquality.google",
        // Programmatic & Native Ad Networks (Sarkari Result / News / Blogs)
        "adnxs.com", "adsrvr.org", "criteo.com", "criteo.net", "pubmatic.com",
        "rubiconproject.com", "openx.net", "casalemedia.com", "indexww.com",
        "taboola.com", "outbrain.com", "mgid.com", "revcontent.com",
        "amazon-adsystem.com", "media.net", "moatads.com",
        "ads.yahoo.com", "ads-twitter.com", "ads.linkedin.com", "ads.tiktok.com",
        "sharethrough.com", "triplelift.com", "spotxchange.com", "smartadserver.com",
        "yieldmo.com", "kargo.com", "33across.com", "adform.net", "bidswitch.net",
        "mathtag.com", "mediamath.com", "advertising.com", "adroll.com", "zemanta.com",
        "teads.tv", "nativo.com",
        // Popunder / Redirect / Push / Streaming Ad Networks
        "popads.net", "popcash.net", "propellerads.com", "exoclick.com",
        "exdynsrv.com", "realsrv.com", "magsrv.com", "tsyndicate.com",
        "adsterra.com", "highperformanceformat.com", "topcreativeformat.com",
        "effectivegatecpm.com", "profitableratecpm.com", "wayfarerorthodox.com",
        "onclickmega.com", "onclickalgo.com", "acscdn.com", "a-ads.com",
        "juicyads.com", "trafficjunky.net", "bidgear.com", "adtng.com",
        "adskeeper.com", "yllix.com", "hilltopads.net", "monetag.com",
        "in-page-push.com", "pushame.com", "notifpush.com", "clickadu.com",
        "ad-maven.com", "admaven.com", "adcolony.com", "applovin.com",
        "unityads.unity3d.com", "vungle.com", "inmobi.com", "smaato.net",
        "chartboost.com", "tapjoy.com"
    )

    private val FIRST_PARTY_AD_PATHS = listOf(
        "/pagead/"
    )

    private val THIRD_PARTY_AD_PATHS = listOf(
        "/adserver/", "/adsid/", "/ads.js", "/ad.js", "/prebid", "/popunder"
    )

    const val COSMETIC_FILTER_JS = """
        (function() {
            var AD_SEL = 'ins.adsbygoogle,[id^="div-gpt-ad"],[id^="google_ads_iframe"],.adsbygoogle,.ad-banner,.advertisement,[data-ad-slot],iframe[src*="doubleclick.net"],iframe[src*="googlesyndication.com"],iframe[src*="taboola.com"],iframe[src*="outbrain.com"]';
            if (!document.getElementById('browson-adblock-css')) {
                var s = document.createElement('style');
                s.id = 'browson-adblock-css';
                s.textContent = AD_SEL +
                    ',:has(> ins.adsbygoogle:only-child),:has(> [id^="div-gpt-ad"]:only-child),:has(> [id^="google_ads_iframe"]:only-child),:has(> [data-ad-slot]:only-child)' +
                    '{display:none!important;height:0!important;min-height:0!important;margin:0!important;padding:0!important;border:0!important;}';
                (document.head || document.documentElement).appendChild(s);
            }
            function collapseEmptyAdWrappers() {
                try {
                    var ads = document.querySelectorAll(AD_SEL);
                    for (var i = 0; i < ads.length; i++) {
                        var parent = ads[i].parentElement;
                        for (var depth = 0; depth < 2 && parent; depth++) {
                            var tag = parent.tagName;
                            if (tag === 'BODY' || tag === 'HTML' || tag === 'MAIN' || tag === 'ARTICLE' || tag === 'HEADER' || tag === 'NAV' || tag === 'FOOTER') break;
                            var idCls = ((parent.id || '') + ' ' + (parent.className || '')).toLowerCase();
                            var looksLikeAdWrapper = /(^|[\s_-])(ad|ads|advert|advertisement|adbox|adunit|adslot|adwrap|adwrapper|adcontainer|gpt|dfp|sponsor|leaderboard)([\s_-]|$)/.test(idCls) ||
                                parent.hasAttribute('data-ad') || parent.hasAttribute('data-ad-slot') || parent.hasAttribute('data-google-query-id');
                            var rect = parent.getBoundingClientRect();
                            if (rect.height <= 16) {
                                parent = parent.parentElement;
                                continue;
                            }
                            var text = (parent.innerText || '').trim().toLowerCase();
                            var hasMedia = !!parent.querySelector('img:not([width="1"]):not([height="1"]), video, canvas, svg, input, textarea, select, button');
                            var onlyAdText = text.length === 0 || text === 'ad' || text === 'ads' || text === 'advertisement' || text === 'sponsored';
                            if (!hasMedia && onlyAdText && (looksLikeAdWrapper || parent.children.length <= 2)) {
                                parent.style.setProperty('display', 'none', 'important');
                                parent.style.setProperty('height', '0px', 'important');
                                parent.style.setProperty('min-height', '0px', 'important');
                                parent.style.setProperty('margin', '0px', 'important');
                                parent.style.setProperty('padding', '0px', 'important');
                                parent = parent.parentElement;
                            } else {
                                break;
                            }
                        }
                    }
                } catch (e) {}
            }
            collapseEmptyAdWrappers();
            if (!window.__browsonAdWrapperObserved && window.MutationObserver && document.documentElement) {
                window.__browsonAdWrapperObserved = true;
                var adTimer = null;
                var mo = new MutationObserver(function() {
                    if (adTimer) return;
                    adTimer = setTimeout(function() {
                        adTimer = null;
                        collapseEmptyAdWrappers();
                    }, 150);
                });
                mo.observe(document.documentElement, { childList: true, subtree: true });
            }
        })();
    """

    fun isBlockedRequest(url: String, host: String?, pageHost: String? = null): Boolean {
        val cleanHost = host?.lowercase()?.trim().orEmpty()
        if (cleanHost.isEmpty()) return false
        if (matchesHostSet(cleanHost)) return true
        val lowerUrl = url.lowercase()
        if (FIRST_PARTY_AD_PATHS.any { lowerUrl.contains(it) }) return true
        val cleanPageHost = pageHost?.lowercase()?.trim().orEmpty()
        val isThirdParty = cleanPageHost.isNotEmpty() &&
            cleanHost != cleanPageHost &&
            !cleanHost.endsWith(".$cleanPageHost")
        return isThirdParty && THIRD_PARTY_AD_PATHS.any { lowerUrl.contains(it) }
    }

    private fun matchesHostSet(host: String): Boolean {
        if (host in AD_HOSTS) return true
        var idx = host.indexOf('.')
        while (idx != -1 && idx + 1 < host.length) {
            val parent = host.substring(idx + 1)
            if (parent in AD_HOSTS) return true
            idx = host.indexOf('.', idx + 1)
        }
        return false
    }

    private val TRANSPARENT_GIF_BYTES = byteArrayOf(
        0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00,
        0x01, 0x00, 0x80.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00,
        0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x21, 0xF9.toByte(), 0x04, 0x01, 0x00,
        0x00, 0x00, 0x00, 0x2C, 0x00, 0x00, 0x00, 0x00,
        0x01, 0x00, 0x01, 0x00, 0x00, 0x02, 0x02, 0x44,
        0x01, 0x00, 0x3B
    )
    private val BLOCKED_HEADERS = mapOf(
        "Access-Control-Allow-Origin" to "*",
        "Cache-Control" to "no-store"
    )

    @JvmOverloads
    fun blockedResponse(
        url: String,
        resourceType: com.example.blocker.BlockerResourceType? = null
    ): WebResourceResponse {
        val cleanUrl = url.substringBefore('?').substringBefore('#').lowercase()
        val effectiveType = resourceType ?: when {
            cleanUrl.endsWith(".js") || cleanUrl.endsWith(".mjs") -> com.example.blocker.BlockerResourceType.SCRIPT
            cleanUrl.endsWith(".css") -> com.example.blocker.BlockerResourceType.STYLESHEET
            cleanUrl.endsWith(".png") || cleanUrl.endsWith(".jpg") || cleanUrl.endsWith(".jpeg") ||
                cleanUrl.endsWith(".gif") || cleanUrl.endsWith(".webp") || cleanUrl.endsWith(".svg") ||
                cleanUrl.endsWith(".ico") -> com.example.blocker.BlockerResourceType.IMAGE
            cleanUrl.endsWith(".json") || cleanUrl.contains("/collect") || cleanUrl.contains("/beacon") ->
                com.example.blocker.BlockerResourceType.XHR
            cleanUrl.endsWith(".html") || cleanUrl.endsWith(".htm") ->
                com.example.blocker.BlockerResourceType.SUBDOCUMENT
            else -> com.example.blocker.BlockerResourceType.OTHER
        }
        return when (effectiveType) {
            com.example.blocker.BlockerResourceType.SCRIPT -> WebResourceResponse(
                "application/javascript",
                "utf-8",
                200,
                "OK",
                BLOCKED_HEADERS,
                ByteArrayInputStream(ByteArray(0))
            )
            com.example.blocker.BlockerResourceType.STYLESHEET -> WebResourceResponse(
                "text/css",
                "utf-8",
                200,
                "OK",
                BLOCKED_HEADERS,
                ByteArrayInputStream(ByteArray(0))
            )
            com.example.blocker.BlockerResourceType.IMAGE -> WebResourceResponse(
                "image/gif",
                null,
                200,
                "OK",
                BLOCKED_HEADERS,
                ByteArrayInputStream(TRANSPARENT_GIF_BYTES)
            )
            com.example.blocker.BlockerResourceType.XHR -> WebResourceResponse(
                "application/json",
                "utf-8",
                200,
                "OK",
                BLOCKED_HEADERS,
                ByteArrayInputStream("{}".toByteArray())
            )
            com.example.blocker.BlockerResourceType.SUBDOCUMENT -> WebResourceResponse(
                "text/html",
                "utf-8",
                200,
                "OK",
                BLOCKED_HEADERS,
                ByteArrayInputStream("<html></html>".toByteArray())
            )
            com.example.blocker.BlockerResourceType.OTHER -> WebResourceResponse(
                "text/plain",
                "utf-8",
                200,
                "OK",
                BLOCKED_HEADERS,
                ByteArrayInputStream(ByteArray(0))
            )
        }
    }
}

object WebViewDnsResolver {
    private const val CACHE_TTL_MS = 5 * 60_000L
    private const val NEGATIVE_TTL_MS = 30_000L
    private const val DOH_BACKOFF_MS = 10_000L
    private const val DOH_CONNECT_TIMEOUT_MS = 2500
    private const val DOH_READ_TIMEOUT_MS = 3000
    private val DOH_HOSTS = setOf("cloudflare-dns.com", "dns.google", "dns.quad9.net")
    private val cache = ConcurrentHashMap<String, DnsLookupResult>()
    private val endpointBackoffUntil = ConcurrentHashMap<String, Long>()
    private val inFlightPrefetches = ConcurrentHashMap.newKeySet<String>()
    private val prefetchExecutor = Executors.newFixedThreadPool(4) { runnable ->
        Thread(runnable, "browson-dns-prefetch").apply { isDaemon = true }
    }

    fun clearCache() {
        cache.clear()
        endpointBackoffUntil.clear()
    }

    private fun buildCacheKey(cleanHost: String, provider: DnsProvider, customDns: CustomDnsServer?): String =
        if (customDns != null) "custom:${customDns.id}:$cleanHost" else "${provider.id}:$cleanHost"

    private fun shouldBypassResolver(cleanHost: String, customDns: CustomDnsServer?): Boolean {
        val customHost = customDns?.hostPort()?.first?.lowercase().orEmpty()
        return cleanHost.isEmpty() ||
            cleanHost == "localhost" ||
            isIpLiteral(cleanHost) ||
            cleanHost in DOH_HOSTS ||
            (customHost.isNotEmpty() && cleanHost == customHost)
    }

    fun getCachedResult(
        host: String,
        provider: DnsProvider,
        customDns: CustomDnsServer? = null
    ): DnsLookupResult? {
        val cleanHost = host.lowercase().trim()
        if (shouldBypassResolver(cleanHost, customDns)) {
            return DnsLookupResult(
                host = cleanHost,
                ips = if (cleanHost.isEmpty()) emptyList() else listOf(cleanHost),
                isBlocked = false,
                provider = provider,
                latencyMs = 0L,
                viaDoh = false,
                customDnsName = customDns?.name
            )
        }
        val cacheKey = buildCacheKey(cleanHost, provider, customDns)
        val entry = cache[cacheKey] ?: return null
        val ttl = if (entry.ips.isEmpty() && !entry.isBlocked) NEGATIVE_TTL_MS else CACHE_TTL_MS
        return if (System.currentTimeMillis() - entry.timestampMs < ttl) entry else null
    }

    fun prefetchHostAsync(
        host: String,
        provider: DnsProvider,
        customDns: CustomDnsServer? = null,
        onResolved: ((DnsLookupResult) -> Unit)? = null
    ) {
        val cleanHost = host.lowercase().trim()
        if (shouldBypassResolver(cleanHost, customDns)) return
        if (getCachedResult(cleanHost, provider, customDns) != null) return
        val cacheKey = buildCacheKey(cleanHost, provider, customDns)
        if (!inFlightPrefetches.add(cacheKey)) return
        prefetchExecutor.execute {
            try {
                val res = resolveHost(cleanHost, provider, customDns)
                onResolved?.invoke(res)
            } finally {
                inFlightPrefetches.remove(cacheKey)
            }
        }
    }

    fun prefetchUrlHostAsync(
        url: String,
        provider: DnsProvider,
        customDns: CustomDnsServer? = null,
        onResolved: ((DnsLookupResult) -> Unit)? = null
    ) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return
        }
        val host = runCatching { android.net.Uri.parse(trimmed).host }.getOrNull()
            ?.trim()
            ?.lowercase(java.util.Locale.US)
            .orEmpty()
        if (host.isNotEmpty()) {
            prefetchHostAsync(host, provider, customDns, onResolved)
        }
    }

    fun resolveHostWithBriefWait(
        host: String,
        provider: DnsProvider,
        customDns: CustomDnsServer? = null,
        timeoutMs: Long = 100L,
        onResolved: ((DnsLookupResult) -> Unit)? = null
    ): DnsLookupResult? {
        val cleanHost = host.lowercase().trim()
        getCachedResult(cleanHost, provider, customDns)?.let { return it }
        if (customDns == null && !provider.blocksAds) {
            prefetchHostAsync(cleanHost, provider, customDns, onResolved)
            return null
        }
        val future = java.util.concurrent.CompletableFuture<DnsLookupResult>()
        val cacheKey = buildCacheKey(cleanHost, provider, customDns)
        if (inFlightPrefetches.add(cacheKey)) {
            prefetchExecutor.execute {
                try {
                    val res = resolveHost(cleanHost, provider, customDns)
                    onResolved?.invoke(res)
                    future.complete(res)
                } finally {
                    inFlightPrefetches.remove(cacheKey)
                }
            }
            return runCatching {
                future.get(timeoutMs.coerceIn(20L, 300L), java.util.concurrent.TimeUnit.MILLISECONDS)
            }.getOrNull()
        }
        return null
    }

    @JvmOverloads
    fun resolveHost(
        host: String,
        provider: DnsProvider,
        customDns: CustomDnsServer? = null
    ): DnsLookupResult {
        val cleanHost = host.lowercase().trim()
        if (shouldBypassResolver(cleanHost, customDns)) {
            return DnsLookupResult(
                host = cleanHost,
                ips = if (cleanHost.isEmpty()) emptyList() else listOf(cleanHost),
                isBlocked = false,
                provider = provider,
                latencyMs = 0L,
                viaDoh = false,
                customDnsName = customDns?.name
            )
        }

        val cacheKey = buildCacheKey(cleanHost, provider, customDns)
        cache[cacheKey]?.let { entry ->
            val ttl = if (entry.ips.isEmpty() && !entry.isBlocked) NEGATIVE_TTL_MS else CACHE_TTL_MS
            if (System.currentTimeMillis() - entry.timestampMs < ttl) return entry
        }

        val start = System.currentTimeMillis()
        val result = if (customDns != null) {
            resolveWithCustomDns(cleanHost, provider, customDns, start)
        } else {
            when (provider) {
                DnsProvider.SYSTEM -> querySystemDns(cleanHost, provider, start)
                DnsProvider.QUAD9 -> queryDohWire(cleanHost, provider.dohEndpoint, provider, start)
                    ?: querySystemDns(cleanHost, provider, start)
                DnsProvider.CLOUDFLARE -> queryDohJson(cleanHost, provider.dohEndpoint, provider, start)
                    ?: queryDohWire(cleanHost, provider.dohEndpoint, provider, start)
                    ?: querySystemDns(cleanHost, provider, start)
                DnsProvider.GOOGLE -> queryDohJson(cleanHost, provider.dohEndpoint, provider, start)
                    ?: queryDohWire(cleanHost, "https://dns.google/dns-query", provider, start)
                    ?: querySystemDns(cleanHost, provider, start)
            }
        }
        cache[cacheKey] = result
        return result
    }

    /**
     * Performs an uncached live DNS check directly against the active provider or custom DNS server
     * (without falling back to OS DNS) to verify that DNS resolution is actively working.
     */
    @JvmOverloads
    fun checkDnsConnection(
        provider: DnsProvider,
        customDns: CustomDnsServer? = null,
        testHost: String = "example.com"
    ): DnsHealthCheckResult {
        val cleanHost = testHost.trim().lowercase()
        val start = System.currentTimeMillis()
        if (customDns != null) {
            val serverLabel = customDns.name
            val protocol = if (customDns.isDoh) "DoH (HTTPS)" else "Custom UDP DNS"
            val result = if (customDns.isDoh) {
                queryDohWire(
                    host = cleanHost,
                    endpoint = customDns.address,
                    provider = provider,
                    startMs = start,
                    treatNxDomainAsBlock = false,
                    customDnsName = customDns.name,
                    bypassBackoff = true
                ) ?: queryDohJson(
                    host = cleanHost,
                    endpoint = customDns.address,
                    provider = provider,
                    startMs = start,
                    treatNxDomainAsBlock = false,
                    customDnsName = customDns.name,
                    bypassBackoff = true
                )
            } else {
                queryUdpDns(cleanHost, customDns, provider, start)
            }
            return if (result != null && (result.ips.isNotEmpty() || result.isBlocked)) {
                DnsHealthCheckResult(
                    serverLabel = serverLabel,
                    protocol = protocol,
                    isWorking = true,
                    resolvedIps = result.ips,
                    latencyMs = result.latencyMs
                )
            } else {
                DnsHealthCheckResult(
                    serverLabel = serverLabel,
                    protocol = protocol,
                    isWorking = false,
                    resolvedIps = emptyList(),
                    latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                    errorMessage = "No DNS response from ${customDns.address}"
                )
            }
        }

        val protocol = if (provider == DnsProvider.SYSTEM) "OS DNS" else "DoH (HTTPS)"
        val result = when (provider) {
            DnsProvider.SYSTEM -> querySystemDns(cleanHost, provider, start)
            DnsProvider.QUAD9 -> queryDohWire(cleanHost, provider.dohEndpoint, provider, start, bypassBackoff = true)
            DnsProvider.CLOUDFLARE -> queryDohJson(cleanHost, provider.dohEndpoint, provider, start, bypassBackoff = true)
                ?: queryDohWire(cleanHost, provider.dohEndpoint, provider, start, bypassBackoff = true)
            DnsProvider.GOOGLE -> queryDohJson(cleanHost, provider.dohEndpoint, provider, start, bypassBackoff = true)
                ?: queryDohWire(cleanHost, "https://dns.google/dns-query", provider, start, bypassBackoff = true)
        }
        return if (result != null && result.ips.isNotEmpty()) {
            DnsHealthCheckResult(
                serverLabel = provider.label,
                protocol = protocol,
                isWorking = true,
                resolvedIps = result.ips,
                latencyMs = result.latencyMs
            )
        } else {
            DnsHealthCheckResult(
                serverLabel = provider.label,
                protocol = protocol,
                isWorking = false,
                resolvedIps = emptyList(),
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                errorMessage = "Unable to reach ${provider.label}"
            )
        }
    }

    private fun resolveWithCustomDns(
        host: String,
        fallbackProvider: DnsProvider,
        customDns: CustomDnsServer,
        startMs: Long
    ): DnsLookupResult {
        val resolved = if (customDns.isDoh) {
            queryDohWire(
                host = host,
                endpoint = customDns.address,
                provider = fallbackProvider,
                startMs = startMs,
                treatNxDomainAsBlock = false,
                customDnsName = customDns.name
            ) ?: queryDohJson(
                host = host,
                endpoint = customDns.address,
                provider = fallbackProvider,
                startMs = startMs,
                treatNxDomainAsBlock = false,
                customDnsName = customDns.name
            )
        } else {
            queryUdpDns(host, customDns, fallbackProvider, startMs)
        }
        return resolved ?: querySystemDns(host, fallbackProvider, startMs, customDnsName = customDns.name)
    }

    private fun queryUdpDns(
        host: String,
        customDns: CustomDnsServer,
        fallbackProvider: DnsProvider,
        startMs: Long
    ): DnsLookupResult? {
        val (serverHost, port) = customDns.hostPort()
        if (serverHost.isBlank()) return null
        return runCatching {
            val serverAddr = InetAddress.getByName(serverHost)
            val query = buildDnsAQuery(host)
            DatagramSocket().use { socket ->
                socket.soTimeout = 2000
                socket.send(DatagramPacket(query, query.size, serverAddr, port))
                val buffer = ByteArray(1024)
                val response = DatagramPacket(buffer, buffer.size)
                socket.receive(response)
                val respBytes = buffer.copyOf(response.length)
                parseDnsAResponse(
                    host = host,
                    data = respBytes,
                    provider = fallbackProvider,
                    startMs = startMs,
                    viaDoh = false,
                    treatNxDomainAsBlock = false,
                    customDnsName = customDns.name
                )
            }
        }.getOrNull()
    }

    private fun isEndpointBackedOff(endpoint: String): Boolean {
        val until = endpointBackoffUntil[endpoint] ?: return false
        return System.currentTimeMillis() < until
    }

    private fun markEndpointFailure(endpoint: String) {
        endpointBackoffUntil[endpoint] = System.currentTimeMillis() + DOH_BACKOFF_MS
    }

    private fun markEndpointSuccess(endpoint: String) {
        endpointBackoffUntil.remove(endpoint)
    }

    private fun queryDohJson(
        host: String,
        endpoint: String?,
        provider: DnsProvider,
        startMs: Long,
        treatNxDomainAsBlock: Boolean = provider == DnsProvider.QUAD9,
        customDnsName: String? = null,
        bypassBackoff: Boolean = false
    ): DnsLookupResult? {
        if (endpoint.isNullOrBlank() || (!bypassBackoff && isEndpointBackedOff(endpoint))) return null
        return runCatching {
            val sep = if (endpoint.contains('?')) '&' else '?'
            val url = URL("$endpoint${sep}name=${URLEncoder.encode(host, "UTF-8")}&type=A")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = DOH_CONNECT_TIMEOUT_MS
                readTimeout = DOH_READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/dns-json")
                setRequestProperty("User-Agent", "Browson-DoH/1.0")
            }
            try {
                if (conn.responseCode !in 200..299) {
                    if (!bypassBackoff) markEndpointFailure(endpoint)
                    return null
                }
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                markEndpointSuccess(endpoint)
                val status = json.optInt("Status", 0)
                val answers = json.optJSONArray("Answer")
                val ips = mutableListOf<String>()
                var sinkholed = false
                if (answers != null) {
                    for (i in 0 until answers.length()) {
                        val ans = answers.optJSONObject(i) ?: continue
                        val type = ans.optInt("type", 0)
                        val data = ans.optString("data", "").trim()
                        if (data == "0.0.0.0" || data == "::") {
                            sinkholed = true
                        } else if ((type == 1 || type == 28) && data.isNotEmpty()) {
                            ips.add(data)
                        }
                    }
                }
                val blocked = sinkholed || (treatNxDomainAsBlock && status == 3 && ips.isEmpty())
                DnsLookupResult(
                    host = host,
                    ips = ips,
                    isBlocked = blocked,
                    provider = provider,
                    latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                    viaDoh = true,
                    customDnsName = customDnsName
                )
            } finally {
                conn.disconnect()
            }
        }.onFailure {
            if (!bypassBackoff) markEndpointFailure(endpoint)
        }.getOrNull()
    }

    private fun queryDohWire(
        host: String,
        endpoint: String?,
        provider: DnsProvider,
        startMs: Long,
        treatNxDomainAsBlock: Boolean = provider.blocksAds,
        customDnsName: String? = null,
        bypassBackoff: Boolean = false
    ): DnsLookupResult? {
        if (endpoint.isNullOrBlank() || (!bypassBackoff && isEndpointBackedOff(endpoint))) return null
        return runCatching {
            val queryBytes = buildDnsAQuery(host)
            val encodedDns = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(queryBytes)
            val sep = if (endpoint.contains('?')) '&' else '?'
            val conn = (URL("$endpoint${sep}dns=$encodedDns").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = DOH_CONNECT_TIMEOUT_MS
                readTimeout = DOH_READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/dns-message")
                setRequestProperty("User-Agent", "Browson-DoH/1.0")
            }
            try {
                if (conn.responseCode !in 200..299) {
                    if (!bypassBackoff) markEndpointFailure(endpoint)
                    return null
                }
                val respBytes = conn.inputStream.use { it.readBytes() }
                markEndpointSuccess(endpoint)
                parseDnsAResponse(
                    host = host,
                    data = respBytes,
                    provider = provider,
                    startMs = startMs,
                    viaDoh = true,
                    treatNxDomainAsBlock = treatNxDomainAsBlock,
                    customDnsName = customDnsName
                )
            } finally {
                conn.disconnect()
            }
        }.onFailure {
            if (!bypassBackoff) markEndpointFailure(endpoint)
        }.getOrNull()
    }

    private fun buildDnsAQuery(host: String): ByteArray {
        val out = ByteArrayOutputStream()
        // Header: ID=0x1234, Flags=0x0100 (RD), QDCOUNT=1
        out.write(byteArrayOf(0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        host.split('.').filter { it.isNotEmpty() }.forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            out.write(bytes.size.coerceAtMost(63))
            out.write(bytes, 0, bytes.size.coerceAtMost(63))
        }
        out.write(0) // root label
        out.write(byteArrayOf(0x00, 0x01, 0x00, 0x01)) // QTYPE=A, QCLASS=IN
        return out.toByteArray()
    }

    private fun parseDnsAResponse(
        host: String,
        data: ByteArray,
        provider: DnsProvider,
        startMs: Long,
        viaDoh: Boolean = true,
        treatNxDomainAsBlock: Boolean = provider.blocksAds,
        customDnsName: String? = null
    ): DnsLookupResult? {
        if (data.size < 12) return null
        val rcode = data[3].toInt() and 0x0F
        val qdCount = ((data[4].toInt() and 0xFF) shl 8) or (data[5].toInt() and 0xFF)
        val anCount = ((data[6].toInt() and 0xFF) shl 8) or (data[7].toInt() and 0xFF)
        var pos = 12
        repeat(qdCount) {
            pos = skipDnsName(data, pos) + 4
            if (pos > data.size) return null
        }
        val ips = mutableListOf<String>()
        var sinkholed = false
        repeat(anCount) {
            if (pos >= data.size) return@repeat
            pos = skipDnsName(data, pos)
            if (pos + 10 > data.size) return@repeat
            val type = ((data[pos].toInt() and 0xFF) shl 8) or (data[pos + 1].toInt() and 0xFF)
            val rdLen = ((data[pos + 8].toInt() and 0xFF) shl 8) or (data[pos + 9].toInt() and 0xFF)
            pos += 10
            if (pos + rdLen > data.size) return@repeat
            if (type == 1 && rdLen == 4) {
                val ip = "${data[pos].toInt() and 0xFF}.${data[pos + 1].toInt() and 0xFF}.${data[pos + 2].toInt() and 0xFF}.${data[pos + 3].toInt() and 0xFF}"
                if (ip == "0.0.0.0") sinkholed = true else ips.add(ip)
            } else if (type == 28 && rdLen == 16) {
                val allZero = (0 until 16).all { idx -> data[pos + idx].toInt() == 0 }
                if (allZero) sinkholed = true
            }
            pos += rdLen
        }
        val blocked = sinkholed || (treatNxDomainAsBlock && rcode == 3 && ips.isEmpty())
        return DnsLookupResult(
            host = host,
            ips = ips,
            isBlocked = blocked,
            provider = provider,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
            viaDoh = viaDoh,
            customDnsName = customDnsName
        )
    }

    private fun skipDnsName(data: ByteArray, start: Int): Int {
        var p = start
        while (p < data.size) {
            val len = data[p].toInt() and 0xFF
            if (len == 0) return p + 1
            if ((len and 0xC0) == 0xC0) return p + 2
            p += len + 1
        }
        return data.size
    }

    private fun querySystemDns(
        host: String,
        provider: DnsProvider,
        startMs: Long,
        customDnsName: String? = null
    ): DnsLookupResult {
        val ips = runCatching {
            InetAddress.getAllByName(host).mapNotNull { it.hostAddress }.distinct()
        }.getOrDefault(emptyList())
        val sinkholed = ips.any { it == "0.0.0.0" || it == "::" }
        return DnsLookupResult(
            host = host,
            ips = ips,
            isBlocked = sinkholed,
            provider = provider,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
            viaDoh = false,
            customDnsName = customDnsName
        )
    }

    fun inspectSystemPrivateDns(context: Context): String {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val lp = cm?.getLinkProperties(cm.activeNetwork)
            when {
                lp == null -> "Offline / No active network"
                lp.isPrivateDnsActive -> {
                    val server = lp.privateDnsServerName
                    if (!server.isNullOrBlank()) "OS Private DNS: $server" else "OS Private DNS: Auto (DoT)"
                }
                else -> "Standard OS DNS"
            }
        }.getOrDefault("Standard OS DNS")
    }

    private fun isIpLiteral(host: String): Boolean =
        host.all { it.isDigit() || it == '.' } || host.contains(':')
}
