package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.webkit.WebResourceResponse
import com.example.dns.CustomDnsServer
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Proxy
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadLocalRandom
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class DnsProvider(
    val id: String,
    val label: String,
    val dohEndpoint: String?,
    val blocksAds: Boolean,
    val summary: String,
    val blocksWithNxDomain: Boolean = false
) {
    CLOUDFLARE("cloudflare", "Cloudflare", "https://cloudflare-dns.com/dns-query", false, "DoH • Fast privacy DNS"),
    GOOGLE("google", "Google", "https://dns.google/resolve", false, "DoH • Encrypted Google DNS"),
    QUAD9("quad9", "Quad9", "https://dns.quad9.net/dns-query", true, "DoH • Malware blocking", blocksWithNxDomain = true),
    ADGUARD("adguard", "AdGuard DNS", "https://dns.adguard-dns.com/dns-query", true, "DoH • Blocks ads & trackers"),
    OPENDNS("opendns", "OpenDNS", "https://doh.opendns.com/dns-query", true, "DoH • Phishing & threat blocking"),
    CONTROLD("controld", "Control D", "https://freedns.controld.com/p2", true, "DoH • Free ads & tracker blocking"),
    SYSTEM("system", "System DNS", null, false, "Uses Android OS / Private DNS")
}

data class ActiveDnsConfig(
    val enabled: Boolean = true,
    val provider: DnsProvider = DnsProvider.CLOUDFLARE,
    val customDns: CustomDnsServer? = null
) {
    val effectiveProvider: DnsProvider
        get() = if (provider == DnsProvider.SYSTEM) DnsProvider.CLOUDFLARE else provider

    val effectiveCustomDns: CustomDnsServer?
        get() = if (enabled) customDns else null

    val usesCustomOrDoh: Boolean
        get() = true
}

data class DnsCacheStats(
    val cachedEntries: Int = 0,
    val cacheHits: Long = 0L,
    val cacheMisses: Long = 0L,
    val dohFallbacks: Long = 0L,
    val lastTtlSeconds: Long = 0L,
    val lastUsedFallback: Boolean = false
)

data class DnsLookupResult(
    val host: String,
    val ips: List<String>,
    val isBlocked: Boolean,
    val provider: DnsProvider,
    val latencyMs: Long,
    val viaDoh: Boolean,
    val timestampMs: Long = System.currentTimeMillis(),
    val customDnsName: String? = null,
    val ttlSeconds: Long = 300L,
    val rcode: Int = 0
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
        "chartboost.com", "tapjoy.com",
        // Rotating CPM, push, native & verification networks
        "pemsrv.com", "highcpmgate.com", "highcpmrevenuenetwork.com", "highrevenuegate.com",
        "effectivecpmrate.com", "revenuecpmgate.com", "cpmrevenuegate.com",
        "profitabledisplaynetwork.com", "profitablegatecpm.com", "highperformancecpmgate.com",
        "profitableratecpmnetwork.com", "gizokraijaw.net", "dolohen.com", "al5sm.com",
        "nap5k.com", "groleegni.net", "propu.sh", "pushwhy.com", "onclkds.com",
        "onclickperformance.com", "adoperator.com", "equativ.com", "sascdn.com",
        "risecodes.com", "cafemedia.com", "izooto.com", "webpushs.com",
        "adplay.io", "blockthrough.com", "getadmiral.com", "doubleverify.com",
        "adsafeprotected.com", "iasds01.com", "geoedge.be", "jioads.akamaized.net",
        "mercury.akamaized.net"
    )

    private val FIRST_PARTY_AD_PATHS = listOf(
        "/pagead/",
        "/adsbygoogle",
        "/gpt/pubads_impl",
        "/pubads_impl",
        "/show_ads.js",
        "/adservice.",
        "/ads/prebid",
        "/adserver/",
        "/banner_ads/"
    )

    private val THIRD_PARTY_AD_PATHS = listOf(
        "/adserver/", "/adsid/", "/ads.js", "/ad.js", "/prebid", "/pbjs", "/popunder", "/pop_under", "/pop-under", "/aclib"
    )

    const val COSMETIC_FILTER_JS = """
        (function() {
            var AD_SEL = 'ins.adsbygoogle,[id^="div-gpt-ad"],[id^="google_ads_iframe"],iframe[id^="aswift_"],.adsbygoogle,.ad-banner,.advertisement,[data-ad-slot],[data-ad-client],[data-ad-unit],[data-google-query-id],[aria-label="Advertisement"],amp-ad,amp-sticky-ad,amp-auto-ads,amp-embed,.OUTBRAIN,.ob-widget,.trc_related_container,.taboola-widget,.mgid-widget,.revcontent-widget,.adskeeper-widget,iframe[src*="doubleclick.net"],iframe[src*="googlesyndication.com"],iframe[src*="safeframe"],iframe[src*="taboola.com"],iframe[src*="outbrain.com"],iframe[src*="adsterra"],iframe[src*="exoclick"],iframe[src*="magsrv"],iframe[src*="realsrv"],iframe[src*="pemsrv"],iframe[src*="effectivegatecpm"],iframe[src*="highperformanceformat"],iframe[src*="profitableratecpm"],iframe[src*="mgid"],iframe[src*="revcontent"]';
            if (!document.getElementById('browson-adblock-css')) {
                var s = document.createElement('style');
                s.id = 'browson-adblock-css';
                s.textContent = AD_SEL +
                    '{display:none!important;height:0!important;min-height:0!important;margin:0!important;padding:0!important;border:0!important;}';
                (document.head || document.documentElement).appendChild(s);
            }
            function collapseEmptyAdWrappers() {
                try {
                    if (document.hidden) return;
                    var ads = document.querySelectorAll(AD_SEL);
                    if (!ads || ads.length === 0) return;
                    var maxAds = Math.min(ads.length, 30);
                    var toCollapse = [];
                    var seen = typeof Set === 'function' ? new Set() : null;
                    for (var i = 0; i < maxAds; i++) {
                        var parent = ads[i].parentElement;
                        for (var depth = 0; depth < 2 && parent; depth++) {
                            if (parent.dataset && parent.dataset.browsonAdCollapsed === '1') break;
                            if (seen && seen.has(parent)) {
                                parent = parent.parentElement;
                                continue;
                            }
                            var tag = parent.tagName;
                            if (tag === 'BODY' || tag === 'HTML' || tag === 'MAIN' || tag === 'ARTICLE' || tag === 'HEADER' || tag === 'NAV' || tag === 'FOOTER') break;
                            var pid = String(parent.id || '').toLowerCase();
                            if (pid === 'root' || pid === 'app' || pid === '__pws_root__' || pid === '__next' || pid === '__nuxt' || pid === 'page' || pid === 'content' || pid === 'main') break;
                            var role = String(parent.getAttribute ? (parent.getAttribute('role') || '') : '').toLowerCase();
                            if (role === 'main' || role === 'banner' || role === 'navigation' || role === 'feed' || role === 'list' || role === 'application' || role === 'region') break;
                            var idCls = (pid + ' ' + String(parent.className || '')).toLowerCase();
                            var looksLikeAdWrapper = /(^|[\s_-])(ad|ads|advert|advertisement|adbox|adunit|adslot|adwrap|adwrapper|adcontainer|gpt|dfp|sponsor|leaderboard)([\s_-]|$)/.test(idCls) ||
                                parent.hasAttribute('data-ad') || parent.hasAttribute('data-ad-slot') || parent.hasAttribute('data-google-query-id');
                            var rect = parent.getBoundingClientRect();
                            if (rect.height <= 16) {
                                parent = parent.parentElement;
                                continue;
                            }
                            if (rect.height >= window.innerHeight * 0.55 && rect.width >= window.innerWidth * 0.85) break;
                            if (parent.querySelectorAll && parent.querySelectorAll('*').length > 25) break;
                            var text = (parent.innerText || '').trim().toLowerCase();
                            var hasMedia = !!parent.querySelector('img:not([width="1"]):not([height="1"]), video, canvas, svg, input, textarea, select, button');
                            var onlyAdText = text.length === 0 || text === 'ad' || text === 'ads' || text === 'advertisement' || text === 'sponsored';
                            if (!hasMedia && onlyAdText && (looksLikeAdWrapper || parent.children.length <= 2)) {
                                if (seen) seen.add(parent);
                                toCollapse.push(parent);
                                parent = parent.parentElement;
                            } else {
                                break;
                            }
                        }
                    }
                    for (var j = 0; j < toCollapse.length; j++) {
                        var target = toCollapse[j];
                        if (target.dataset) target.dataset.browsonAdCollapsed = '1';
                        target.style.setProperty('display', 'none', 'important');
                        target.style.setProperty('height', '0px', 'important');
                        target.style.setProperty('min-height', '0px', 'important');
                        target.style.setProperty('margin', '0px', 'important');
                        target.style.setProperty('padding', '0px', 'important');
                    }
                } catch (e) {}
            }
            collapseEmptyAdWrappers();
            if (!window.__browsonAdWrapperObserved && window.MutationObserver && document.documentElement) {
                window.__browsonAdWrapperObserved = true;
                var adTimer = null;
                var adScrolling = false;
                var adScrollTimer = null;
                var markAdScrolling = function() {
                    adScrolling = true;
                    if (adScrollTimer) clearTimeout(adScrollTimer);
                    adScrollTimer = setTimeout(function() { adScrolling = false; }, 500);
                };
                window.addEventListener('scroll', markAdScrolling, { passive: true });
                window.addEventListener('touchstart', markAdScrolling, { passive: true });
                window.addEventListener('touchmove', markAdScrolling, { passive: true });
                var scheduleCollapse = function() {
                    if (adTimer || document.hidden) return;
                    adTimer = setTimeout(function() {
                        adTimer = null;
                        if (document.hidden) return;
                        if (adScrolling) {
                            scheduleCollapse();
                            return;
                        }
                        collapseEmptyAdWrappers();
                    }, 650);
                };
                var mo = new MutationObserver(scheduleCollapse);
                mo.observe(document.documentElement, { childList: true, subtree: true });
            }
        })();
    """

    fun isBlockedRequest(url: String, host: String?, pageHost: String? = null): Boolean {
        if (host.isNullOrEmpty()) return false
        val cleanHost = normalizeHostFast(host)
        if (cleanHost.isEmpty()) return false
        if (matchesHostSet(cleanHost)) return true
        for (i in 0 until FIRST_PARTY_AD_PATHS.size) {
            if (url.contains(FIRST_PARTY_AD_PATHS[i], ignoreCase = true)) return true
        }
        if (pageHost.isNullOrEmpty()) return false
        val cleanPageHost = normalizeHostFast(pageHost)
        val isThirdParty = cleanPageHost.isNotEmpty() &&
            cleanHost != cleanPageHost &&
            !cleanHost.endsWith(".$cleanPageHost")
        if (!isThirdParty) return false
        for (i in 0 until THIRD_PARTY_AD_PATHS.size) {
            if (url.contains(THIRD_PARTY_AD_PATHS[i], ignoreCase = true)) return true
        }
        return false
    }

    private fun normalizeHostFast(raw: String): String {
        val len = raw.length
        if (len == 0) return ""
        var needsNormalize = raw[0] <= ' ' || raw[len - 1] <= ' '
        if (!needsNormalize) {
            for (i in 0 until len) {
                val c = raw[i]
                if (c in 'A'..'Z') {
                    needsNormalize = true
                    break
                }
            }
        }
        return if (needsNormalize) raw.trim().lowercase() else raw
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
    private val BLOCKED_ERROR_HEADERS = mapOf(
        "Cache-Control" to "no-store"
    )

    private class BlockedInputStream : java.io.InputStream() {
        override fun read(): Int {
            throw java.io.IOException("Blocked by Browson Shield")
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            throw java.io.IOException("Blocked by Browson Shield")
        }

        override fun available(): Int = 0
    }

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
                403,
                "Blocked",
                BLOCKED_ERROR_HEADERS,
                BlockedInputStream()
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
                403,
                "Blocked",
                BLOCKED_ERROR_HEADERS,
                BlockedInputStream()
            )
            com.example.blocker.BlockerResourceType.XHR -> WebResourceResponse(
                "application/json",
                "utf-8",
                403,
                "Blocked",
                BLOCKED_ERROR_HEADERS,
                BlockedInputStream()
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
                403,
                "Blocked",
                BLOCKED_ERROR_HEADERS,
                BlockedInputStream()
            )
        }
    }
}

object WebViewDnsResolver {
    private const val MIN_CACHE_TTL_MS = 30_000L
    private const val MAX_CACHE_TTL_MS = 600_000L
    private const val DEFAULT_CACHE_TTL_MS = 300_000L
    private const val NEGATIVE_TTL_MS = 15_000L
    private const val TRANSPORT_ERROR_TTL_MS = 2_000L
    private const val DOH_BACKOFF_MS = 3_000L
    private const val METHOD_UNSUPPORTED_BACKOFF_MS = 60_000L
    private const val DOH_CONNECT_TIMEOUT_MS = 3_000L
    private const val DOH_READ_TIMEOUT_MS = 3_500L
    private const val DOH_CALL_TIMEOUT_MS = 4_500L
    private const val UDP_DNS_TIMEOUT_MS = 1_800
    private const val TCP_DNS_TIMEOUT_MS = 2_500
    internal const val MAX_DNS_CACHE_ENTRIES = 512
    internal const val MAX_BOOTSTRAP_CACHE_ENTRIES = 128
    internal const val MAX_BACKOFF_ENTRIES = 64

    private val DNS_MESSAGE_MEDIA_TYPE = "application/dns-message".toMediaType()
    private val IPV4_LITERAL_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val DOH_HOSTS = setOf(
        "cloudflare-dns.com",
        "1dot1dot1dot1.cloudflare-dns.com",
        "dns.google",
        "dns.quad9.net",
        "dns.adguard-dns.com",
        "doh.opendns.com",
        "freedns.controld.com"
    )
    private val STATIC_BOOTSTRAP_IPS: Map<String, List<String>> = mapOf(
        "cloudflare-dns.com" to listOf("1.1.1.1", "1.0.0.1"),
        "1dot1dot1dot1.cloudflare-dns.com" to listOf("1.1.1.1", "1.0.0.1"),
        "dns.google" to listOf("8.8.8.8", "8.8.4.4"),
        "dns.quad9.net" to listOf("9.9.9.9", "149.112.112.112"),
        "dns.adguard-dns.com" to listOf("94.140.14.14", "94.140.15.15"),
        "doh.opendns.com" to listOf("146.112.41.2"),
        "freedns.controld.com" to listOf("76.76.2.11", "76.76.10.11")
    )
    private val SINKHOLE_IPS = setOf(
        "0.0.0.0",
        "::",
        "::0",
        "0:0:0:0:0:0:0:0",
        "127.0.0.1",
        "::1"
    )
    private val SINKHOLE_CNAME_MARKERS = listOf(
        "blockpage.",
        "sinkhole.",
        "blocked.",
        "nxdomain.",
        "block.opendns.com",
        "hit-block.opendns.com",
        "hit-phish.opendns.com",
        "hit-malware.opendns.com",
        "hit-adult.opendns.com"
    )

    @Volatile
    private var activeConfig: ActiveDnsConfig = ActiveDnsConfig()

    private val cache = ConcurrentHashMap<String, DnsLookupResult>()
    private val endpointBackoffUntil = ConcurrentHashMap<String, Long>()
    private val inFlightResolves = ConcurrentHashMap<String, CompletableFuture<DnsLookupResult>>()
    private val bootstrapHostCache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()
    private val cacheHits = AtomicLong(0L)
    private val cacheMisses = AtomicLong(0L)
    private val dohFallbacks = AtomicLong(0L)
    private val lastTtlSeconds = AtomicLong(0L)
    private val lastUsedFallback = AtomicBoolean(false)

    private val prefetchExecutor = ThreadPoolExecutor(
        2,
        8,
        20L,
        TimeUnit.SECONDS,
        LinkedBlockingQueue(256),
        { runnable ->
            Thread(runnable, "browson-dns-worker").apply { isDaemon = true }
        },
        ThreadPoolExecutor.DiscardOldestPolicy()
    ).apply {
        allowCoreThreadTimeOut(true)
    }

    private fun normalizeBrowserProvider(provider: DnsProvider): DnsProvider =
        if (provider == DnsProvider.SYSTEM) DnsProvider.CLOUDFLARE else provider

    private val bootstrapInProgress = ThreadLocal.withInitial { hashSetOf<String>() }

    private val dohBootstrapDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val clean = hostname.lowercase(Locale.US).trim().trimEnd('.')
            val bareHost = clean.removePrefix("[").removeSuffix("]")
            if (isIpLiteral(bareHost)) {
                val addr = runCatching { InetAddress.getByName(bareHost) }.getOrNull()
                if (addr != null) return listOf(addr)
            }
            STATIC_BOOTSTRAP_IPS[clean]?.let { ips ->
                val resolved = ips.mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
                if (resolved.isNotEmpty()) return resolved
            }
            val now = System.currentTimeMillis()
            bootstrapHostCache[clean]?.let { (ts, addrs) ->
                if (now - ts < MAX_CACHE_TTL_MS && addrs.isNotEmpty()) return addrs
            }
            // Never fall back to Dns.SYSTEM. Bootstrap non-static custom DoH hosts via
            // Cloudflare -> Google -> Quad9 DoH (all pinned via STATIC_BOOTSTRAP_IPS).
            val activeSet = bootstrapInProgress.get() ?: hashSetOf()
            if (clean !in DOH_HOSTS && clean.isNotEmpty() && activeSet.add(clean)) {
                try {
                    val dohResult = queryDohWirePost(
                        host = clean,
                        endpoint = DnsProvider.CLOUDFLARE.dohEndpoint,
                        provider = DnsProvider.CLOUDFLARE,
                        startMs = now,
                        treatNxDomainAsBlock = false,
                        bypassBackoff = true
                    )?.takeIf { it.ips.isNotEmpty() }
                        ?: queryDohJson(
                            host = clean,
                            endpoint = DnsProvider.CLOUDFLARE.dohEndpoint,
                            provider = DnsProvider.CLOUDFLARE,
                            startMs = now,
                            treatNxDomainAsBlock = false,
                            bypassBackoff = true
                        )?.takeIf { it.ips.isNotEmpty() }
                        ?: queryDohJson(
                            host = clean,
                            endpoint = DnsProvider.GOOGLE.dohEndpoint,
                            provider = DnsProvider.GOOGLE,
                            startMs = now,
                            treatNxDomainAsBlock = false,
                            bypassBackoff = true
                        )?.takeIf { it.ips.isNotEmpty() }
                        ?: queryDohWirePost(
                            host = clean,
                            endpoint = DnsProvider.QUAD9.dohEndpoint,
                            provider = DnsProvider.QUAD9,
                            startMs = now,
                            treatNxDomainAsBlock = false,
                            bypassBackoff = true
                        )?.takeIf { it.ips.isNotEmpty() }
                    val addrs = dohResult?.ips
                        ?.mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
                        .orEmpty()
                    if (addrs.isNotEmpty()) {
                        bootstrapHostCache[clean] = now to addrs
                        pruneBootstrapCacheIfNeeded(now)
                        return addrs
                    }
                } finally {
                    activeSet.remove(clean)
                }
                // Allow OS DNS fallback for private/LAN custom DoH hostnames (outside built-in DOH_HOSTS)
                val systemAddrs = runCatching { Dns.SYSTEM.lookup(clean) }.getOrNull().orEmpty()
                if (systemAddrs.isNotEmpty()) {
                    bootstrapHostCache[clean] = now to systemAddrs
                    pruneBootstrapCacheIfNeeded(now)
                    return systemAddrs
                }
            }
            throw java.net.UnknownHostException("System DNS is blocked for $clean")
        }
    }

    private val dohHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .proxy(Proxy.NO_PROXY)
            .dns(dohBootstrapDns)
            .connectionPool(ConnectionPool(5, 3, TimeUnit.MINUTES))
            .connectTimeout(DOH_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(DOH_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(DOH_CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun activeDohClient(): OkHttpClient =
        com.example.proxy.ProxyManager.getOkHttpClientForDoh(dohHttpClient)

    /**
     * OkHttp [Dns] adapter that routes download/media/suggestion lookups through Browson's
     * active DoH or custom DNS server while falling back to OS DNS only on transport failure.
     * Throws [java.net.UnknownHostException] when the active DNS explicitly blocks a domain.
     */
    val okHttpDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val clean = hostname.lowercase(Locale.US).trim().trimEnd('.')
            if (clean.isEmpty()) return Dns.SYSTEM.lookup(hostname)
            val bare = clean.removePrefix("[").removeSuffix("]")
            if (isIpLiteral(bare)) {
                return listOf(InetAddress.getByName(bare))
            }
            val cfg = activeConfig
            if (!cfg.enabled || clean in DOH_HOSTS || clean == "localhost" || clean.endsWith(".local")) {
                return Dns.SYSTEM.lookup(hostname)
            }
            val resolved = getCachedResult(clean, cfg.effectiveProvider, cfg.effectiveCustomDns)
                ?: resolveHostWithBriefWait(
                    host = clean,
                    provider = cfg.effectiveProvider,
                    customDns = cfg.effectiveCustomDns,
                    timeoutMs = 1_200L
                )
            if (resolved != null) {
                if (resolved.isBlocked) {
                    val label = cfg.effectiveCustomDns?.name ?: cfg.effectiveProvider.label
                    throw java.net.UnknownHostException("Blocked by DNS ($label): $hostname")
                }
                if (resolved.ips.isNotEmpty()) {
                    val addrs = resolved.ips.mapNotNull { ip ->
                        runCatching { InetAddress.getByName(ip) }.getOrNull()
                    }
                    if (addrs.isNotEmpty()) return addrs
                }
            }
            return Dns.SYSTEM.lookup(hostname)
        }
    }

    fun updateActiveConfig(
        enabled: Boolean,
        provider: DnsProvider,
        customDns: CustomDnsServer?
    ) {
        val next = ActiveDnsConfig(
            enabled = enabled,
            provider = normalizeBrowserProvider(provider),
            customDns = customDns
        )
        val changed = activeConfig != next
        activeConfig = next
        if (changed) {
            runCatching { com.example.proxy.ProxyManager.notifyDnsConfigChanged() }
        }
    }

    fun currentActiveConfig(): ActiveDnsConfig = activeConfig

    internal fun staticBootstrapAddresses(hostname: String): List<InetAddress> {
        val clean = hostname.lowercase(Locale.US).trim().trimEnd('.')
        val ips = STATIC_BOOTSTRAP_IPS[clean] ?: return emptyList()
        return ips.mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
    }

    fun onNetworkChanged() {
        endpointBackoffUntil.clear()
        val now = System.currentTimeMillis()
        cache.entries.removeIf { (_, entry) ->
            (entry.ips.isEmpty() && !entry.isBlocked) || (now - entry.timestampMs >= effectiveEntryTtlMs(entry))
        }
        runCatching { dohHttpClient.connectionPool.evictAll() }
    }

    fun clearCache() {
        cache.clear()
        endpointBackoffUntil.clear()
        bootstrapHostCache.clear()
        cacheHits.set(0L)
        cacheMisses.set(0L)
        dohFallbacks.set(0L)
        lastTtlSeconds.set(0L)
        lastUsedFallback.set(false)
    }

    fun getCacheStats(): DnsCacheStats = DnsCacheStats(
        cachedEntries = cache.size,
        cacheHits = cacheHits.get(),
        cacheMisses = cacheMisses.get(),
        dohFallbacks = dohFallbacks.get(),
        lastTtlSeconds = lastTtlSeconds.get(),
        lastUsedFallback = lastUsedFallback.get()
    )

    fun trimMemory(aggressive: Boolean = false) {
        if (aggressive) {
            clearCache()
            return
        }
        val now = System.currentTimeMillis()
        cache.entries.removeIf { (_, entry) -> now - entry.timestampMs >= effectiveEntryTtlMs(entry) }
        bootstrapHostCache.entries.removeIf { (_, pair) -> now - pair.first >= MAX_CACHE_TTL_MS }
        endpointBackoffUntil.entries.removeIf { (_, untilMs) -> untilMs <= now }
    }

    internal fun cacheEntryCount(): Int = cache.size

    private fun pruneBootstrapCacheIfNeeded(now: Long) {
        if (bootstrapHostCache.size <= MAX_BOOTSTRAP_CACHE_ENTRIES) return
        bootstrapHostCache.entries.removeIf { (_, pair) -> now - pair.first >= MAX_CACHE_TTL_MS }
        val overflow = bootstrapHostCache.size - MAX_BOOTSTRAP_CACHE_ENTRIES
        if (overflow > 0) {
            bootstrapHostCache.entries
                .sortedBy { it.value.first }
                .take(overflow)
                .forEach { bootstrapHostCache.remove(it.key) }
        }
    }

    private fun pruneDnsCacheIfNeeded(now: Long) {
        if (cache.size <= MAX_DNS_CACHE_ENTRIES) return
        cache.entries.removeIf { (_, entry) -> now - entry.timestampMs >= effectiveEntryTtlMs(entry) }
        val overflow = cache.size - MAX_DNS_CACHE_ENTRIES
        if (overflow > 0) {
            cache.entries
                .sortedBy { it.value.timestampMs }
                .take(overflow)
                .forEach { cache.remove(it.key) }
        }
        if (endpointBackoffUntil.size > MAX_BACKOFF_ENTRIES) {
            endpointBackoffUntil.entries.removeIf { (_, untilMs) -> untilMs <= now }
        }
    }

    private fun buildCacheKey(cleanHost: String, provider: DnsProvider, customDns: CustomDnsServer?): String {
        val effective = normalizeBrowserProvider(provider)
        return if (customDns != null) "custom:${customDns.id}:${customDns.address}:$cleanHost" else "${effective.id}:$cleanHost"
    }

    private fun shouldBypassResolver(cleanHost: String, customDns: CustomDnsServer?): Boolean {
        val normalized = cleanHost.trimEnd('.')
        val customHost = customDns?.hostPort()?.first?.lowercase(Locale.US)?.trimEnd('.').orEmpty()
        return normalized.isEmpty() ||
            normalized == "localhost" ||
            normalized.endsWith(".localhost") ||
            normalized.endsWith(".local") ||
            isIpLiteral(normalized) ||
            normalized in DOH_HOSTS ||
            (customHost.isNotEmpty() && normalized == customHost)
    }

    private fun effectiveEntryTtlMs(entry: DnsLookupResult): Long {
        if (entry.ips.isEmpty() && !entry.isBlocked) {
            return if (entry.rcode < 0) TRANSPORT_ERROR_TTL_MS else NEGATIVE_TTL_MS
        }
        val ttlMs = entry.ttlSeconds * 1000L
        return if (ttlMs > 0L) ttlMs.coerceIn(MIN_CACHE_TTL_MS, MAX_CACHE_TTL_MS) else DEFAULT_CACHE_TTL_MS
    }

    fun getCachedResult(
        host: String,
        provider: DnsProvider,
        customDns: CustomDnsServer? = null
    ): DnsLookupResult? {
        val cleanHost = host.lowercase(Locale.US).trim()
        val effectiveProvider = normalizeBrowserProvider(provider)
        if (shouldBypassResolver(cleanHost, customDns)) {
            return DnsLookupResult(
                host = cleanHost,
                ips = if (cleanHost.isEmpty()) emptyList() else listOf(cleanHost),
                isBlocked = false,
                provider = effectiveProvider,
                latencyMs = 0L,
                viaDoh = false,
                customDnsName = customDns?.name
            )
        }
        val cacheKey = buildCacheKey(cleanHost, effectiveProvider, customDns)
        val entry = cache[cacheKey] ?: return null
        val ttl = effectiveEntryTtlMs(entry)
        return if (System.currentTimeMillis() - entry.timestampMs < ttl) entry else null
    }

    private fun lookupCacheRecordingStats(
        cleanHost: String,
        provider: DnsProvider,
        customDns: CustomDnsServer?
    ): DnsLookupResult? {
        val hit = getCachedResult(cleanHost, provider, customDns)
        if (hit != null) {
            cacheHits.incrementAndGet()
            lastTtlSeconds.set(hit.ttlSeconds)
            return hit
        }
        return null
    }

    fun prefetchHostAsync(
        host: String,
        provider: DnsProvider,
        customDns: CustomDnsServer? = null,
        onResolved: ((DnsLookupResult) -> Unit)? = null
    ) {
        val cleanHost = host.lowercase(Locale.US).trim()
        if (shouldBypassResolver(cleanHost, customDns)) return
        if (getCachedResult(cleanHost, provider, customDns) != null) return
        val cacheKey = buildCacheKey(cleanHost, provider, customDns)
        if (inFlightResolves.containsKey(cacheKey)) return
        runCatching {
            prefetchExecutor.execute {
                val res = resolveHost(cleanHost, provider, customDns)
                onResolved?.invoke(res)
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
            ?.lowercase(Locale.US)
            .orEmpty()
        if (host.isNotEmpty()) {
            prefetchHostAsync(host, provider, customDns, onResolved)
        }
    }

    fun resolveHostWithBriefWait(
        host: String,
        provider: DnsProvider,
        customDns: CustomDnsServer? = null,
        timeoutMs: Long = 250L,
        onResolved: ((DnsLookupResult) -> Unit)? = null
    ): DnsLookupResult? {
        val cleanHost = host.lowercase(Locale.US).trim()
        val effectiveProvider = normalizeBrowserProvider(provider)
        lookupCacheRecordingStats(cleanHost, effectiveProvider, customDns)?.let { return it }
        cacheMisses.incrementAndGet()
        val cacheKey = buildCacheKey(cleanHost, effectiveProvider, customDns)
        val existingFuture = inFlightResolves[cacheKey]
        if (existingFuture != null) {
            return runCatching {
                existingFuture.get(timeoutMs.coerceIn(20L, 1_500L), TimeUnit.MILLISECONDS)
            }.getOrNull()
        }
        val newFuture = CompletableFuture<DnsLookupResult>()
        val prev = inFlightResolves.putIfAbsent(cacheKey, newFuture)
        val futureToAwait = if (prev != null) {
            prev
        } else {
            runCatching {
                prefetchExecutor.execute {
                    try {
                        val res = resolveHostDirect(cleanHost, effectiveProvider, customDns, cacheKey)
                        onResolved?.invoke(res)
                        newFuture.complete(res)
                    } catch (t: Throwable) {
                        newFuture.completeExceptionally(t)
                    } finally {
                        inFlightResolves.remove(cacheKey, newFuture)
                    }
                }
            }.onFailure {
                inFlightResolves.remove(cacheKey, newFuture)
                return null
            }
            newFuture
        }
        return runCatching {
            futureToAwait.get(timeoutMs.coerceIn(20L, 1_500L), TimeUnit.MILLISECONDS)
        }.getOrNull()
    }

    @JvmOverloads
    fun resolveHost(
        host: String,
        provider: DnsProvider,
        customDns: CustomDnsServer? = null
    ): DnsLookupResult {
        val cleanHost = host.lowercase(Locale.US).trim()
        val effectiveProvider = normalizeBrowserProvider(provider)
        if (shouldBypassResolver(cleanHost, customDns)) {
            return DnsLookupResult(
                host = cleanHost,
                ips = if (cleanHost.isEmpty()) emptyList() else listOf(cleanHost),
                isBlocked = false,
                provider = effectiveProvider,
                latencyMs = 0L,
                viaDoh = false,
                customDnsName = customDns?.name
            )
        }

        lookupCacheRecordingStats(cleanHost, effectiveProvider, customDns)?.let { return it }
        cacheMisses.incrementAndGet()

        val cacheKey = buildCacheKey(cleanHost, effectiveProvider, customDns)
        inFlightResolves[cacheKey]?.let { existing ->
            runCatching { existing.get(DOH_CALL_TIMEOUT_MS + 500L, TimeUnit.MILLISECONDS) }
                .getOrNull()
                ?.let { return it }
        }

        val ownFuture = CompletableFuture<DnsLookupResult>()
        val racer = inFlightResolves.putIfAbsent(cacheKey, ownFuture)
        if (racer != null) {
            runCatching { racer.get(DOH_CALL_TIMEOUT_MS + 500L, TimeUnit.MILLISECONDS) }
                .getOrNull()
                ?.let { return it }
        }

        return try {
            val res = resolveHostDirect(cleanHost, effectiveProvider, customDns, cacheKey)
            ownFuture.complete(res)
            res
        } catch (t: Throwable) {
            ownFuture.completeExceptionally(t)
            val unresolved = DnsLookupResult(
                host = cleanHost,
                ips = emptyList(),
                isBlocked = false,
                provider = effectiveProvider,
                latencyMs = 1L,
                viaDoh = customDns?.isDoh ?: true,
                customDnsName = customDns?.name,
                ttlSeconds = 15L
            )
            lastUsedFallback.set(false)
            lastTtlSeconds.set(unresolved.ttlSeconds)
            unresolved
        } finally {
            inFlightResolves.remove(cacheKey, ownFuture)
        }
    }

    fun resolveBypassingCustomBlock(host: String): DnsLookupResult {
        val cleanHost = host.lowercase(Locale.US).trim().trimEnd('.')
        val start = System.currentTimeMillis()
        val cfEndpoint = DnsProvider.CLOUDFLARE.dohEndpoint.orEmpty()
        return queryDohWirePost(cleanHost, cfEndpoint, DnsProvider.CLOUDFLARE, start)
            ?.takeIf { it.ips.isNotEmpty() }
            ?: queryDohJson(cleanHost, cfEndpoint, DnsProvider.CLOUDFLARE, start)
                ?.takeIf { it.ips.isNotEmpty() }
            ?: queryDohJson(cleanHost, DnsProvider.GOOGLE.dohEndpoint, DnsProvider.GOOGLE, start)
                ?.takeIf { it.ips.isNotEmpty() }
            ?: DnsLookupResult(
                host = cleanHost,
                ips = emptyList(),
                isBlocked = false,
                provider = DnsProvider.CLOUDFLARE,
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                viaDoh = true,
                ttlSeconds = 5L,
                rcode = -1
            )
    }

    private fun queryBuiltInProvider(
        cleanHost: String,
        provider: DnsProvider,
        startMs: Long,
        bypassBackoff: Boolean
    ): Pair<DnsLookupResult?, Boolean> {
        val effectiveProvider = normalizeBrowserProvider(provider)
        val primary = querySingleBuiltInProvider(cleanHost, effectiveProvider, startMs, bypassBackoff)
        if (primary != null && (primary.ips.isNotEmpty() || primary.isBlocked || primary.rcode == 3 || primary.rcode == 5)) {
            return primary to false
        }
        // Only fail over on transport errors (null or rcode < 0); never override authoritative answers.
        val fallbackProviders = listOf(DnsProvider.CLOUDFLARE, DnsProvider.GOOGLE, DnsProvider.QUAD9)
            .filter { it != effectiveProvider }
        for (fb in fallbackProviders) {
            val fbRes = querySingleBuiltInProvider(cleanHost, fb, startMs, bypassBackoff = false) ?: continue
            if (fbRes.ips.isNotEmpty() || fbRes.isBlocked || fbRes.rcode == 3 || fbRes.rcode == 5) {
                return fbRes.copy(provider = effectiveProvider) to true
            }
        }
        return primary to false
    }

    private fun querySingleBuiltInProvider(
        cleanHost: String,
        effectiveProvider: DnsProvider,
        startMs: Long,
        bypassBackoff: Boolean
    ): DnsLookupResult? {
        val endpoint = effectiveProvider.dohEndpoint
        val treatNx = effectiveProvider.blocksWithNxDomain
        val candidates: List<() -> DnsLookupResult?> = when (effectiveProvider) {
            DnsProvider.GOOGLE -> listOf(
                { queryDohJson(cleanHost, endpoint, effectiveProvider, startMs, treatNx, bypassBackoff = bypassBackoff) },
                { queryDohWirePost(cleanHost, "https://dns.google/dns-query", effectiveProvider, startMs, treatNx, bypassBackoff = bypassBackoff) },
                { queryDohWireGet(cleanHost, "https://dns.google/dns-query", effectiveProvider, startMs, treatNx, bypassBackoff = bypassBackoff) }
            )
            DnsProvider.CLOUDFLARE, DnsProvider.SYSTEM -> listOf(
                { queryDohWirePost(cleanHost, DnsProvider.CLOUDFLARE.dohEndpoint, DnsProvider.CLOUDFLARE, startMs, treatNx, bypassBackoff = bypassBackoff) },
                { queryDohJson(cleanHost, DnsProvider.CLOUDFLARE.dohEndpoint, DnsProvider.CLOUDFLARE, startMs, treatNx, bypassBackoff = bypassBackoff) },
                { queryDohWireGet(cleanHost, DnsProvider.CLOUDFLARE.dohEndpoint, DnsProvider.CLOUDFLARE, startMs, treatNx, bypassBackoff = bypassBackoff) }
            )
            DnsProvider.QUAD9, DnsProvider.ADGUARD, DnsProvider.OPENDNS, DnsProvider.CONTROLD -> listOf(
                { queryDohWirePost(cleanHost, endpoint, effectiveProvider, startMs, treatNx, bypassBackoff = bypassBackoff) },
                { queryDohWireGet(cleanHost, endpoint, effectiveProvider, startMs, treatNx, bypassBackoff = bypassBackoff) }
            )
        }
        var lastAuthoritative: DnsLookupResult? = null
        for (attempt in candidates) {
            val res = attempt() ?: continue
            if (res.ips.isNotEmpty() || res.isBlocked) return res
            if (res.rcode == 3 || res.rcode == 5) {
                lastAuthoritative = res
                if (treatNx && res.rcode == 3) return res
            } else if (lastAuthoritative == null) {
                lastAuthoritative = res
            }
        }
        return lastAuthoritative
    }

    private fun resolveHostDirect(
        cleanHost: String,
        provider: DnsProvider,
        customDns: CustomDnsServer?,
        cacheKey: String
    ): DnsLookupResult {
        val start = System.currentTimeMillis()
        val effectiveProvider = normalizeBrowserProvider(provider)
        val unresolved = DnsLookupResult(
            host = cleanHost,
            ips = emptyList(),
            isBlocked = false,
            provider = effectiveProvider,
            latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
            viaDoh = customDns?.isDoh ?: true,
            customDnsName = customDns?.name,
            ttlSeconds = 2L,
            rcode = -1
        )
        var usedFallback = false
        val result = if (customDns != null) {
            val resolved = when {
                customDns.isDoh -> queryCustomDoh(cleanHost, customDns, effectiveProvider, start)
                customDns.isDot -> queryDotDns(cleanHost, customDns, effectiveProvider, start)
                else -> queryUdpDns(cleanHost, customDns, effectiveProvider, start)
            }
            if (resolved != null) {
                reconcileCustomNxDomainBlock(cleanHost, resolved) { host ->
                    resolveBypassingCustomBlock(host)
                }
            } else {
                unresolved
            }
        } else {
            val (res, fb) = queryBuiltInProvider(cleanHost, effectiveProvider, start, bypassBackoff = false)
            usedFallback = fb
            res ?: unresolved
        }
        if (usedFallback) {
            dohFallbacks.incrementAndGet()
        }
        lastUsedFallback.set(usedFallback)
        lastTtlSeconds.set(result.ttlSeconds)
        cache[cacheKey] = result
        pruneDnsCacheIfNeeded(result.timestampMs)
        return result
    }

    internal fun reconcileCustomNxDomainBlock(
        cleanHost: String,
        result: DnsLookupResult,
        cleanLookup: (String) -> DnsLookupResult
    ): DnsLookupResult {
        if (result.isBlocked || result.ips.isNotEmpty() || result.rcode != 3) return result
        val verified = runCatching { cleanLookup(cleanHost) }.getOrNull() ?: return result
        return if (verified.ips.isNotEmpty()) {
            result.copy(isBlocked = true, ips = emptyList())
        } else {
            result
        }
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
        val cleanHost = testHost.trim().trimEnd('.').lowercase(Locale.US)
        val start = System.currentTimeMillis()
        if (customDns != null) {
            val serverLabel = customDns.name
            val protocol = when {
                customDns.isDoh -> "DoH (HTTPS)"
                customDns.isDot -> "DoT (TLS 853)"
                else -> "Custom UDP/TCP DNS"
            }
            val result = when {
                customDns.isDoh -> queryCustomDoh(
                    host = cleanHost,
                    customDns = customDns,
                    fallbackProvider = provider,
                    startMs = start,
                    bypassBackoff = true
                )
                customDns.isDot -> queryDotDns(cleanHost, customDns, provider, start)
                else -> queryUdpDns(cleanHost, customDns, provider, start)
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
                    errorMessage = if (result == null) {
                        "No DNS response from ${customDns.address} (timeout or blocked)"
                    } else {
                        "Empty DNS answer from ${customDns.address} (RCODE ${result.rcode})"
                    }
                )
            }
        }

        val effectiveProvider = normalizeBrowserProvider(provider)
        val protocol = "DoH (HTTPS)"
        val result = querySingleBuiltInProvider(cleanHost, effectiveProvider, start, bypassBackoff = true)
        return if (result != null && result.ips.isNotEmpty()) {
            DnsHealthCheckResult(
                serverLabel = effectiveProvider.label,
                protocol = protocol,
                isWorking = true,
                resolvedIps = result.ips,
                latencyMs = result.latencyMs
            )
        } else {
            DnsHealthCheckResult(
                serverLabel = effectiveProvider.label,
                protocol = protocol,
                isWorking = false,
                resolvedIps = emptyList(),
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                errorMessage = "Unable to reach ${effectiveProvider.label}"
            )
        }
    }

    private fun queryCustomDoh(
        host: String,
        customDns: CustomDnsServer,
        fallbackProvider: DnsProvider,
        startMs: Long,
        bypassBackoff: Boolean = false
    ): DnsLookupResult? {
        val endpoint = customDns.address
        val treatNx = false
        val attempts: List<() -> DnsLookupResult?> = if (endpoint.contains("/resolve", ignoreCase = true)) {
            listOf(
                { queryDohJson(host, endpoint, fallbackProvider, startMs, treatNx, customDns.name, bypassBackoff) },
                { queryDohWirePost(host, endpoint, fallbackProvider, startMs, treatNx, customDns.name, bypassBackoff) },
                { queryDohWireGet(host, endpoint, fallbackProvider, startMs, treatNx, customDns.name, bypassBackoff) }
            )
        } else {
            listOf(
                { queryDohWirePost(host, endpoint, fallbackProvider, startMs, treatNx, customDns.name, bypassBackoff) },
                { queryDohWireGet(host, endpoint, fallbackProvider, startMs, treatNx, customDns.name, bypassBackoff) },
                { queryDohJson(host, endpoint, fallbackProvider, startMs, treatNx, customDns.name, bypassBackoff) }
            )
        }
        var lastEmpty: DnsLookupResult? = null
        for (attempt in attempts) {
            val res = attempt() ?: continue
            if (res.ips.isNotEmpty() || res.isBlocked) return res
            if (lastEmpty == null) lastEmpty = res
        }
        return lastEmpty
    }

    private fun queryUdpDns(
        host: String,
        customDns: CustomDnsServer,
        fallbackProvider: DnsProvider,
        startMs: Long
    ): DnsLookupResult? {
        val (serverHost, port) = customDns.hostPort()
        if (serverHost.isBlank()) return null
        val serverAddr = runCatching {
            val bare = serverHost.removePrefix("[").removeSuffix("]")
            if (isIpLiteral(bare)) {
                InetAddress.getByName(bare)
            } else {
                dohBootstrapDns.lookup(bare).firstOrNull()
            }
        }.getOrNull() ?: return null

        val aResult = queryUdpWithTcpFallback(host, qType = 1, serverAddr, port, customDns.name, fallbackProvider, startMs)
        if (aResult != null && (aResult.ips.isNotEmpty() || aResult.isBlocked || aResult.rcode != 0)) {
            return aResult
        }
        // Dual-stack: query AAAA when A returns NOERROR with no IPv4 addresses.
        val aaaaResult = queryUdpWithTcpFallback(host, qType = 28, serverAddr, port, customDns.name, fallbackProvider, startMs)
        return aaaaResult?.takeIf { it.ips.isNotEmpty() || it.isBlocked } ?: aResult
    }

    private fun queryUdpWithTcpFallback(
        host: String,
        qType: Int,
        serverAddr: InetAddress,
        port: Int,
        customDnsName: String,
        fallbackProvider: DnsProvider,
        startMs: Long
    ): DnsLookupResult? {
        var truncated = false
        for (attemptIdx in 0 until 2) {
            val attempt = runCatching {
                val txId = ThreadLocalRandom.current().nextInt(1, 0xFFFF)
                val query = buildDnsQuery(host, qType = qType, txId = txId, includeEdns0 = false)
                DatagramSocket().use { socket ->
                    socket.soTimeout = UDP_DNS_TIMEOUT_MS
                    socket.send(DatagramPacket(query, query.size, serverAddr, port))
                    val buffer = ByteArray(1500)
                    val response = DatagramPacket(buffer, buffer.size)
                    socket.receive(response)
                    val respBytes = buffer.copyOf(response.length)
                    if (isTruncatedDnsPacket(respBytes)) {
                        truncated = true
                        return@runCatching null
                    }
                    parseDnsAResponse(
                        host = host,
                        data = respBytes,
                        expectedTxId = txId,
                        provider = fallbackProvider,
                        startMs = startMs,
                        viaDoh = false,
                        treatNxDomainAsBlock = false,
                        customDnsName = customDnsName
                    )
                }
            }.getOrNull()
            if (attempt != null) return attempt
            if (truncated) break
        }
        // RFC 1035 Section 4.2.2: fall back to TCP DNS on truncation or UDP failure.
        return queryTcpDns(host, qType, serverAddr, port, customDnsName, fallbackProvider, startMs)
    }

    internal fun queryTcpDns(
        host: String,
        qType: Int,
        serverAddr: InetAddress,
        port: Int,
        customDnsName: String,
        fallbackProvider: DnsProvider,
        startMs: Long
    ): DnsLookupResult? {
        return runCatching {
            val txId = ThreadLocalRandom.current().nextInt(1, 0xFFFF)
            val query = buildDnsQuery(host, qType = qType, txId = txId, includeEdns0 = true)
            java.net.Socket().use { socket ->
                socket.connect(java.net.InetSocketAddress(serverAddr, port), TCP_DNS_TIMEOUT_MS)
                socket.soTimeout = TCP_DNS_TIMEOUT_MS
                val out = socket.getOutputStream()
                out.write((query.size ushr 8) and 0xFF)
                out.write(query.size and 0xFF)
                out.write(query)
                out.flush()
                val input = socket.getInputStream()
                val lenBuf = ByteArray(2)
                if (readFullyBytes(input, lenBuf, 2) < 2) return@use null
                val msgLen = ((lenBuf[0].toInt() and 0xFF) shl 8) or (lenBuf[1].toInt() and 0xFF)
                if (msgLen < 12 || msgLen > 65535) return@use null
                val respBuf = ByteArray(msgLen)
                if (readFullyBytes(input, respBuf, msgLen) < 12) return@use null
                parseDnsAResponse(
                    host = host,
                    data = respBuf,
                    expectedTxId = txId,
                    provider = fallbackProvider,
                    startMs = startMs,
                    viaDoh = false,
                    treatNxDomainAsBlock = false,
                    customDnsName = customDnsName
                )
            }
        }.getOrNull()
    }

    /**
     * Queries a DNS-over-TLS (RFC 7858, port 853) server with SNI and strict hostname verification.
     */
    internal fun queryDotDns(
        host: String,
        customDns: CustomDnsServer,
        fallbackProvider: DnsProvider,
        startMs: Long
    ): DnsLookupResult? {
        val (serverHost, port) = customDns.hostPort()
        if (serverHost.isBlank()) return null
        val bareHost = serverHost.removePrefix("[").removeSuffix("]")
        val serverAddr = runCatching {
            if (isIpLiteral(bareHost)) {
                InetAddress.getByName(bareHost)
            } else {
                dohBootstrapDns.lookup(bareHost).firstOrNull()
            }
        }.getOrNull() ?: return null

        val aResult = queryDotSingleType(host, 1, serverHost, serverAddr, port, customDns.name, fallbackProvider, startMs)
        if (aResult != null && (aResult.ips.isNotEmpty() || aResult.isBlocked || aResult.rcode != 0)) {
            return aResult
        }
        val aaaaResult = queryDotSingleType(host, 28, serverHost, serverAddr, port, customDns.name, fallbackProvider, startMs)
        return aaaaResult?.takeIf { it.ips.isNotEmpty() || it.isBlocked } ?: aResult
    }

    private fun queryDotSingleType(
        host: String,
        qType: Int,
        tlsServerName: String,
        serverAddr: InetAddress,
        port: Int,
        customDnsName: String,
        fallbackProvider: DnsProvider,
        startMs: Long
    ): DnsLookupResult? {
        return runCatching {
            val txId = ThreadLocalRandom.current().nextInt(1, 0xFFFF)
            val query = buildDnsQuery(host, qType = qType, txId = txId, includeEdns0 = true)
            java.net.Socket().use { raw ->
                raw.connect(java.net.InetSocketAddress(serverAddr, port), TCP_DNS_TIMEOUT_MS)
                raw.soTimeout = TCP_DNS_TIMEOUT_MS
                val sslFactory = javax.net.ssl.SSLSocketFactory.getDefault() as javax.net.ssl.SSLSocketFactory
                val ssl = sslFactory.createSocket(raw, tlsServerName, port, true) as javax.net.ssl.SSLSocket
                ssl.use { tlsSock ->
                    runCatching {
                        val params = tlsSock.sslParameters
                        params.endpointIdentificationAlgorithm = "HTTPS"
                        tlsSock.sslParameters = params
                    }
                    tlsSock.soTimeout = TCP_DNS_TIMEOUT_MS
                    tlsSock.startHandshake()
                    val out = tlsSock.getOutputStream()
                    out.write((query.size ushr 8) and 0xFF)
                    out.write(query.size and 0xFF)
                    out.write(query)
                    out.flush()
                    val input = tlsSock.getInputStream()
                    val lenBuf = ByteArray(2)
                    if (readFullyBytes(input, lenBuf, 2) < 2) return@use null
                    val msgLen = ((lenBuf[0].toInt() and 0xFF) shl 8) or (lenBuf[1].toInt() and 0xFF)
                    if (msgLen < 12 || msgLen > 65535) return@use null
                    val respBuf = ByteArray(msgLen)
                    if (readFullyBytes(input, respBuf, msgLen) < 12) return@use null
                    parseDnsAResponse(
                        host = host,
                        data = respBuf,
                        expectedTxId = txId,
                        provider = fallbackProvider,
                        startMs = startMs,
                        viaDoh = true,
                        treatNxDomainAsBlock = false,
                        customDnsName = customDnsName
                    )
                }
            }
        }.getOrNull()
    }

    private fun readFullyBytes(input: java.io.InputStream, buffer: ByteArray, length: Int): Int {
        var total = 0
        while (total < length) {
            val n = input.read(buffer, total, length - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    internal fun isTruncatedDnsPacket(data: ByteArray): Boolean =
        data.size >= 12 && (data[2].toInt() and 0x02) != 0

    private fun isEndpointBackedOff(endpoint: String): Boolean {
        val until = endpointBackoffUntil[endpoint] ?: return false
        return System.currentTimeMillis() < until
    }

    private fun markEndpointFailure(endpoint: String, httpCode: Int = 0) {
        val durationMs = if (httpCode == 404 || httpCode == 405 || httpCode == 415) {
            METHOD_UNSUPPORTED_BACKOFF_MS
        } else {
            DOH_BACKOFF_MS
        }
        endpointBackoffUntil[endpoint] = System.currentTimeMillis() + durationMs
    }

    private fun markEndpointSuccess(endpoint: String) {
        endpointBackoffUntil.remove(endpoint)
    }

    private fun queryDohJson(
        host: String,
        endpoint: String?,
        provider: DnsProvider,
        startMs: Long,
        treatNxDomainAsBlock: Boolean = provider.blocksWithNxDomain,
        customDnsName: String? = null,
        bypassBackoff: Boolean = false
    ): DnsLookupResult? {
        val aResult = queryDohJsonType(host, "A", endpoint, provider, startMs, treatNxDomainAsBlock, customDnsName, bypassBackoff)
        if (aResult != null && (aResult.ips.isNotEmpty() || aResult.isBlocked || aResult.rcode != 0)) {
            return aResult
        }
        if (aResult == null) return null
        val aaaaResult = queryDohJsonType(host, "AAAA", endpoint, provider, startMs, treatNxDomainAsBlock, customDnsName, bypassBackoff)
        return aaaaResult?.takeIf { it.ips.isNotEmpty() || it.isBlocked } ?: aResult
    }

    private fun queryDohJsonType(
        host: String,
        recordType: String,
        endpoint: String?,
        provider: DnsProvider,
        startMs: Long,
        treatNxDomainAsBlock: Boolean,
        customDnsName: String?,
        bypassBackoff: Boolean
    ): DnsLookupResult? {
        if (endpoint.isNullOrBlank() || (!bypassBackoff && isEndpointBackedOff("json:$endpoint"))) return null
        return runCatching {
            val sep = if (endpoint.contains('?')) '&' else '?'
            val url = "$endpoint${sep}name=${URLEncoder.encode(host, "UTF-8")}&type=$recordType"
            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/dns-json")
                .header("User-Agent", "Browson-DoH/1.0")
                .build()
            activeDohClient().newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (!bypassBackoff) markEndpointFailure("json:$endpoint", resp.code)
                    return null
                }
                val bodyStr = resp.body?.string().orEmpty()
                if (bodyStr.isBlank()) {
                    if (!bypassBackoff) markEndpointFailure("json:$endpoint")
                    return null
                }
                val json = JSONObject(bodyStr)
                markEndpointSuccess("json:$endpoint")
                val status = json.optInt("Status", 0)
                val answers = json.optJSONArray("Answer")
                val ips = mutableListOf<String>()
                var sinkholed = false
                var minTtl = Long.MAX_VALUE
                if (answers != null) {
                    for (i in 0 until answers.length()) {
                        val ans = answers.optJSONObject(i) ?: continue
                        val type = ans.optInt("type", 0)
                        val data = ans.optString("data", "").trim()
                        val ttl = ans.optLong("TTL", 300L)
                        if (ttl > 0) minTtl = minOf(minTtl, ttl)
                        val lowerData = data.lowercase(Locale.US)
                        if (lowerData in SINKHOLE_IPS ||
                            isIpv6MappedSinkhole(lowerData) ||
                            (type == 5 && SINKHOLE_CNAME_MARKERS.any { lowerData.contains(it) })
                        ) {
                            sinkholed = true
                        } else if ((type == 1 || type == 28) && data.isNotEmpty()) {
                            ips.add(data)
                        }
                    }
                }
                val commentText = buildString {
                    val arr = json.optJSONArray("Comment")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            append(arr.optString(i)).append(' ')
                        }
                    } else {
                        append(json.optString("Comment"))
                    }
                }
                val edeBlocked = hasEdeBlockComment(commentText)
                val blocked = sinkholed ||
                    edeBlocked ||
                    (status == 5 && ips.isEmpty()) ||
                    (treatNxDomainAsBlock && status == 3 && ips.isEmpty())
                DnsLookupResult(
                    host = host,
                    ips = if (blocked) emptyList() else ips,
                    isBlocked = blocked,
                    provider = provider,
                    latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                    viaDoh = true,
                    customDnsName = customDnsName,
                    ttlSeconds = if (minTtl == Long.MAX_VALUE) 300L else minTtl,
                    rcode = status
                )
            }
        }.onFailure {
            if (!bypassBackoff) markEndpointFailure("json:$endpoint")
        }.getOrNull()
    }

    private fun queryDohWirePost(
        host: String,
        endpoint: String?,
        provider: DnsProvider,
        startMs: Long,
        treatNxDomainAsBlock: Boolean = provider.blocksWithNxDomain,
        customDnsName: String? = null,
        bypassBackoff: Boolean = false
    ): DnsLookupResult? {
        val aRes = queryDohWirePostType(host, 1, endpoint, provider, startMs, treatNxDomainAsBlock, customDnsName, bypassBackoff)
        if (aRes != null && (aRes.ips.isNotEmpty() || aRes.isBlocked || aRes.rcode != 0)) return aRes
        if (aRes == null) return null
        val aaaaRes = queryDohWirePostType(host, 28, endpoint, provider, startMs, treatNxDomainAsBlock, customDnsName, bypassBackoff)
        return aaaaRes?.takeIf { it.ips.isNotEmpty() || it.isBlocked } ?: aRes
    }

    private fun queryDohWirePostType(
        host: String,
        qType: Int,
        endpoint: String?,
        provider: DnsProvider,
        startMs: Long,
        treatNxDomainAsBlock: Boolean,
        customDnsName: String?,
        bypassBackoff: Boolean
    ): DnsLookupResult? {
        if (endpoint.isNullOrBlank() || (!bypassBackoff && isEndpointBackedOff("post:$endpoint"))) return null
        return runCatching {
            val queryBytes = buildDnsQuery(host, qType = qType, txId = 0)
            val request = Request.Builder()
                .url(endpoint)
                .post(queryBytes.toRequestBody(DNS_MESSAGE_MEDIA_TYPE))
                .header("Accept", "application/dns-message")
                .header("Content-Type", "application/dns-message")
                .header("User-Agent", "Browson-DoH/1.0")
                .build()
            activeDohClient().newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (!bypassBackoff) markEndpointFailure("post:$endpoint", resp.code)
                    return null
                }
                val respBytes = resp.body?.bytes() ?: ByteArray(0)
                if (respBytes.size < 12) {
                    if (!bypassBackoff) markEndpointFailure("post:$endpoint")
                    return null
                }
                val parsed = parseDnsAResponse(
                    host = host,
                    data = respBytes,
                    expectedTxId = 0,
                    provider = provider,
                    startMs = startMs,
                    viaDoh = true,
                    treatNxDomainAsBlock = treatNxDomainAsBlock,
                    customDnsName = customDnsName
                )
                if (parsed == null) {
                    if (!bypassBackoff) markEndpointFailure("post:$endpoint")
                    return null
                }
                markEndpointSuccess("post:$endpoint")
                parsed
            }
        }.onFailure {
            if (!bypassBackoff) markEndpointFailure("post:$endpoint")
        }.getOrNull()
    }

    private fun queryDohWireGet(
        host: String,
        endpoint: String?,
        provider: DnsProvider,
        startMs: Long,
        treatNxDomainAsBlock: Boolean = provider.blocksWithNxDomain,
        customDnsName: String? = null,
        bypassBackoff: Boolean = false
    ): DnsLookupResult? {
        val aRes = queryDohWireGetType(host, 1, endpoint, provider, startMs, treatNxDomainAsBlock, customDnsName, bypassBackoff)
        if (aRes != null && (aRes.ips.isNotEmpty() || aRes.isBlocked || aRes.rcode != 0)) return aRes
        if (aRes == null) return null
        val aaaaRes = queryDohWireGetType(host, 28, endpoint, provider, startMs, treatNxDomainAsBlock, customDnsName, bypassBackoff)
        return aaaaRes?.takeIf { it.ips.isNotEmpty() || it.isBlocked } ?: aRes
    }

    private fun queryDohWireGetType(
        host: String,
        qType: Int,
        endpoint: String?,
        provider: DnsProvider,
        startMs: Long,
        treatNxDomainAsBlock: Boolean,
        customDnsName: String?,
        bypassBackoff: Boolean
    ): DnsLookupResult? {
        if (endpoint.isNullOrBlank() || (!bypassBackoff && isEndpointBackedOff("get:$endpoint"))) return null
        return runCatching {
            val queryBytes = buildDnsQuery(host, qType = qType, txId = 0)
            val encodedDns = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(queryBytes)
            val sep = if (endpoint.contains('?')) '&' else '?'
            val request = Request.Builder()
                .url("$endpoint${sep}dns=$encodedDns")
                .get()
                .header("Accept", "application/dns-message")
                .header("User-Agent", "Browson-DoH/1.0")
                .build()
            activeDohClient().newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (!bypassBackoff) markEndpointFailure("get:$endpoint", resp.code)
                    return null
                }
                val respBytes = resp.body?.bytes() ?: ByteArray(0)
                if (respBytes.size < 12) {
                    if (!bypassBackoff) markEndpointFailure("get:$endpoint")
                    return null
                }
                val parsed = parseDnsAResponse(
                    host = host,
                    data = respBytes,
                    expectedTxId = 0,
                    provider = provider,
                    startMs = startMs,
                    viaDoh = true,
                    treatNxDomainAsBlock = treatNxDomainAsBlock,
                    customDnsName = customDnsName
                )
                if (parsed == null) {
                    if (!bypassBackoff) markEndpointFailure("get:$endpoint")
                    return null
                }
                markEndpointSuccess("get:$endpoint")
                parsed
            }
        }.onFailure {
            if (!bypassBackoff) markEndpointFailure("get:$endpoint")
        }.getOrNull()
    }

    internal fun buildDnsAQuery(host: String, txId: Int = 0, includeEdns0: Boolean = true): ByteArray =
        buildDnsQuery(host = host, qType = 1, txId = txId, includeEdns0 = includeEdns0)

    internal fun buildDnsQuery(
        host: String,
        qType: Int = 1,
        txId: Int = 0,
        includeEdns0: Boolean = true
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val arCountByte: Byte = if (includeEdns0) 0x01 else 0x00
        // Header: ID, Flags=0x0100 (RD), QDCOUNT=1, ANCOUNT=0, NSCOUNT=0, ARCOUNT=0 or 1 (EDNS0 OPT)
        out.write(
            byteArrayOf(
                ((txId ushr 8) and 0xFF).toByte(),
                (txId and 0xFF).toByte(),
                0x01, 0x00,
                0x00, 0x01,
                0x00, 0x00,
                0x00, 0x00,
                0x00, arCountByte
            )
        )
        val asciiHost = runCatching { java.net.IDN.toASCII(host.trim().trimEnd('.')) }.getOrDefault(host)
        asciiHost.split('.').filter { it.isNotEmpty() }.forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            val len = bytes.size.coerceAtMost(63)
            out.write(len)
            out.write(bytes, 0, len)
        }
        out.write(0) // root label
        out.write(
            byteArrayOf(
                ((qType ushr 8) and 0xFF).toByte(),
                (qType and 0xFF).toByte(),
                0x00, 0x01
            )
        ) // QTYPE, QCLASS=IN
        if (includeEdns0) {
            // OPT RR (EDNS0, UDP payload size 1232) so DoH servers can return EDE (RFC 8914) block reason codes
            out.write(byteArrayOf(0x00, 0x00, 0x29, 0x04, 0xD0.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        }
        return out.toByteArray()
    }

    internal fun parseDnsAResponse(
        host: String,
        data: ByteArray,
        expectedTxId: Int = 0,
        provider: DnsProvider,
        startMs: Long,
        viaDoh: Boolean = true,
        treatNxDomainAsBlock: Boolean = provider.blocksWithNxDomain,
        customDnsName: String? = null
    ): DnsLookupResult? {
        if (data.size < 12) return null
        val respTxId = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
        if (expectedTxId != 0 && respTxId != expectedTxId) return null
        // Verify QR (query/response) bit is set to 1 so non-DNS HTTP 200 bodies (e.g. HTML) are rejected.
        if ((data[2].toInt() and 0x80) == 0) return null
        val rcode = data[3].toInt() and 0x0F
        val qdCount = ((data[4].toInt() and 0xFF) shl 8) or (data[5].toInt() and 0xFF)
        val anCount = ((data[6].toInt() and 0xFF) shl 8) or (data[7].toInt() and 0xFF)
        val nsCount = ((data[8].toInt() and 0xFF) shl 8) or (data[9].toInt() and 0xFF)
        val arCount = ((data[10].toInt() and 0xFF) shl 8) or (data[11].toInt() and 0xFF)
        var pos = 12
        repeat(qdCount) {
            pos = skipDnsName(data, pos) + 4
            if (pos > data.size) return null
        }
        val ips = mutableListOf<String>()
        var sinkholed = false
        var edeBlocked = false
        var minTtl = Long.MAX_VALUE

        repeat(anCount) {
            if (pos >= data.size) return@repeat
            pos = skipDnsName(data, pos)
            if (pos + 10 > data.size) return@repeat
            val type = ((data[pos].toInt() and 0xFF) shl 8) or (data[pos + 1].toInt() and 0xFF)
            val ttl = ((data[pos + 4].toLong() and 0xFFL) shl 24) or
                ((data[pos + 5].toLong() and 0xFFL) shl 16) or
                ((data[pos + 6].toLong() and 0xFFL) shl 8) or
                (data[pos + 7].toLong() and 0xFFL)
            val rdLen = ((data[pos + 8].toInt() and 0xFF) shl 8) or (data[pos + 9].toInt() and 0xFF)
            pos += 10
            if (pos + rdLen > data.size) return@repeat
            if (ttl > 0) minTtl = minOf(minTtl, ttl)
            if (type == 1 && rdLen == 4) {
                val ip = "${data[pos].toInt() and 0xFF}.${data[pos + 1].toInt() and 0xFF}.${data[pos + 2].toInt() and 0xFF}.${data[pos + 3].toInt() and 0xFF}"
                if (ip in SINKHOLE_IPS) sinkholed = true else ips.add(ip)
            } else if (type == 28 && rdLen == 16) {
                val addr = runCatching {
                    InetAddress.getByAddress(data.copyOfRange(pos, pos + 16)).hostAddress
                }.getOrNull()
                val allZero = (0 until 16).all { idx -> data[pos + idx].toInt() == 0 }
                val isLoopbackV6 = (0 until 15).all { idx -> data[pos + idx].toInt() == 0 } && data[pos + 15].toInt() == 1
                val isMappedSinkhole = isIpv6MappedSinkhole(addr.orEmpty())
                if (allZero || isLoopbackV6 || isMappedSinkhole) {
                    sinkholed = true
                } else if (!addr.isNullOrBlank()) {
                    ips.add(addr)
                }
            } else if (type == 5 && rdLen > 0) {
                val cname = readDnsName(data, pos).lowercase(Locale.US)
                if (SINKHOLE_CNAME_MARKERS.any { cname.contains(it) }) {
                    sinkholed = true
                }
            }
            pos += rdLen
        }

        // Skip authority section
        repeat(nsCount) {
            if (pos >= data.size) return@repeat
            pos = skipDnsName(data, pos)
            if (pos + 10 > data.size) return@repeat
            val rdLen = ((data[pos + 8].toInt() and 0xFF) shl 8) or (data[pos + 9].toInt() and 0xFF)
            pos += 10 + rdLen
        }

        // Inspect Additional section for EDNS0 OPT Extended DNS Error (RFC 8914, option code 15)
        repeat(arCount) {
            if (pos >= data.size) return@repeat
            pos = skipDnsName(data, pos)
            if (pos + 10 > data.size) return@repeat
            val type = ((data[pos].toInt() and 0xFF) shl 8) or (data[pos + 1].toInt() and 0xFF)
            val rdLen = ((data[pos + 8].toInt() and 0xFF) shl 8) or (data[pos + 9].toInt() and 0xFF)
            pos += 10
            if (pos + rdLen > data.size) return@repeat
            if (type == 41 && rdLen >= 4) {
                var optPos = pos
                val optEnd = pos + rdLen
                while (optPos + 4 <= optEnd) {
                    val optCode = ((data[optPos].toInt() and 0xFF) shl 8) or (data[optPos + 1].toInt() and 0xFF)
                    val optLen = ((data[optPos + 2].toInt() and 0xFF) shl 8) or (data[optPos + 3].toInt() and 0xFF)
                    optPos += 4
                    if (optPos + optLen > optEnd) break
                    // EDE option code 15; info-code 15 (Blocked), 16 (Censored), 17 (Filtered), 18 (Prohibited)
                    if (optCode == 15 && optLen >= 2) {
                        val infoCode = ((data[optPos].toInt() and 0xFF) shl 8) or (data[optPos + 1].toInt() and 0xFF)
                        if (infoCode in 15..18) {
                            edeBlocked = true
                        }
                    }
                    optPos += optLen
                }
            }
            pos += rdLen
        }

        val blocked = sinkholed ||
            edeBlocked ||
            (rcode == 5 && ips.isEmpty()) ||
            (treatNxDomainAsBlock && rcode == 3 && ips.isEmpty())
        return DnsLookupResult(
            host = host,
            ips = if (blocked) emptyList() else ips,
            isBlocked = blocked,
            provider = provider,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
            viaDoh = viaDoh,
            customDnsName = customDnsName,
            ttlSeconds = if (minTtl == Long.MAX_VALUE) 300L else minTtl,
            rcode = rcode
        )
    }

    private fun readDnsName(data: ByteArray, start: Int): String {
        val sb = StringBuilder()
        var p = start
        var jumps = 0
        while (p < data.size && jumps < 16) {
            val len = data[p].toInt() and 0xFF
            if (len == 0) break
            if ((len and 0xC0) == 0xC0) {
                if (p + 1 >= data.size) break
                val offset = ((len and 0x3F) shl 8) or (data[p + 1].toInt() and 0xFF)
                if (offset >= data.size) break
                p = offset
                jumps++
                continue
            }
            p++
            if (p + len > data.size) break
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(data, p, len, Charsets.US_ASCII))
            p += len
        }
        return sb.toString()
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

    private val EDE_BLOCK_COMMENT_REGEX = Regex("\\bede\\s*\\(\\s*(15|16|17|18)\\b", RegexOption.IGNORE_CASE)

    internal fun hasEdeBlockComment(comment: String): Boolean {
        if (comment.isBlank()) return false
        return EDE_BLOCK_COMMENT_REGEX.containsMatchIn(comment)
    }

    internal fun isIpv6MappedSinkhole(ip: String): Boolean {
        val lower = ip.lowercase(Locale.US)
        return lower == "::ffff:0.0.0.0" ||
            lower == "::ffff:0:0" ||
            lower == "::ffff:127.0.0.1" ||
            lower == "::ffff:7f00:1"
    }

    internal fun isIpLiteralHost(host: String): Boolean = isIpLiteral(host)

    private fun isIpLiteral(host: String): Boolean {
        val bare = host.trim().removePrefix("[").removeSuffix("]")
        val v4 = IPV4_LITERAL_REGEX.matchEntire(bare)
        if (v4 != null) {
            return v4.groupValues.drop(1).all { octet ->
                val n = octet.toIntOrNull()
                n != null && n in 0..255
            }
        }
        return bare.contains(':') && bare.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }
    }
}
