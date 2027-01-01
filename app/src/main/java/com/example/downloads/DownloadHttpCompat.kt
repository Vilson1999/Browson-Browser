package com.example.downloads

import android.webkit.CookieManager
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

internal enum class CrossHostRedirectRefererMode {
    KEEP,
    STRIP,
    TARGET_ORIGIN
}

internal class DownloadRedirectState(
    val initialHost: String,
    val includeCookies: Boolean,
    val crossHostRedirectRefererMode: CrossHostRedirectRefererMode = CrossHostRedirectRefererMode.KEEP,
    private val cookieLookup: (String) -> String? = { url ->
        runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
    },
    val allowRedirectCookies: Boolean = includeCookies
) {
    private val hopCookies = ConcurrentHashMap<String, MutableMap<String, String>>()

    fun recordSetCookies(host: String, setCookieHeaders: List<String>) {
        if ((!includeCookies && !allowRedirectCookies) || setCookieHeaders.isEmpty()) return
        val normalizedHost = host.lowercase(Locale.US)
        for (raw in setCookieHeaders) {
            val segments = raw.split(';')
            val firstPair = segments.firstOrNull()?.trim().orEmpty()
            val eqIdx = firstPair.indexOf('=')
            if (eqIdx <= 0) continue
            val name = firstPair.substring(0, eqIdx).trim()
            val value = firstPair.substring(eqIdx + 1).trim()
            if (name.isEmpty()) continue
            var targetDomain = normalizedHost
            var isExpired = false
            for (i in 1 until segments.size) {
                val attr = segments[i].trim()
                when {
                    attr.startsWith("domain=", ignoreCase = true) -> {
                        val candidate = attr.substringAfter('=').trim().trimStart('.').lowercase(Locale.US)
                        if (candidate.isNotEmpty() &&
                            (normalizedHost == candidate || normalizedHost.endsWith(".$candidate"))
                        ) {
                            targetDomain = candidate
                        }
                    }
                    attr.startsWith("max-age=", ignoreCase = true) -> {
                        val maxAge = attr.substringAfter('=').trim().toLongOrNull()
                        if (maxAge != null && maxAge <= 0L) isExpired = true
                    }
                }
            }
            val jar = hopCookies.getOrPut(targetDomain) { ConcurrentHashMap() }
            if (value.isEmpty() || isExpired) {
                jar.remove(name)
            } else {
                jar[name] = value
            }
        }
    }

    fun cookieHeaderFor(url: String, host: String): String? {
        val isRedirectedHost = !host.equals(initialHost, ignoreCase = true)
        val allowLookup = if (isRedirectedHost) (includeCookies || allowRedirectCookies) else includeCookies
        val allowHopCookies = includeCookies || allowRedirectCookies
        if (!allowLookup && !allowHopCookies) return null
        val merged = linkedMapOf<String, String>()
        if (allowLookup) {
            cookieLookup(url)?.split(';')?.forEach { pair ->
                val eqIdx = pair.indexOf('=')
                if (eqIdx > 0) {
                    val name = pair.substring(0, eqIdx).trim()
                    val value = pair.substring(eqIdx + 1).trim()
                    if (name.isNotEmpty()) merged[name] = value
                }
            }
        }
        if (allowHopCookies) {
            val normalizedHost = host.lowercase(Locale.US)
            hopCookies.entries.forEach { (cookieHost, jar) ->
                if (normalizedHost == cookieHost || normalizedHost.endsWith(".$cookieHost")) {
                    merged.putAll(jar)
                }
            }
        }
        if (merged.isEmpty()) return null
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }
}

internal object DownloadHttpCompat {

    private const val DEFAULT_ACCEPT_LANGUAGE = "en-US,en;q=0.9"
    private val CHROME_MAJOR_REGEX = Regex("""Chrome/(\d+)""")
    private val URL_RESOLUTION_REGEX = Regex(
        """(?i)(?:^|[^a-z0-9])(4320|2160|1440|1080|720|540|480|360|240|144)p?(?:[^a-z0-9]|$)"""
    )
    private val URL_RESOLUTION_PARAM_REGEX = Regex(
        """(?i)(?:[?&](?:res|resolution|quality|q|height|h)=)(4320|2160|1440|1080|720|540|480|360|240|144)p?(?:$|&)"""
    )
    private val http1Cache = WeakHashMap<OkHttpClient, OkHttpClient>()
    private val http1FreshCache = WeakHashMap<OkHttpClient, OkHttpClient>()
    private val MULTI_PART_PUBLIC_SUFFIXES = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au", "edu.au",
        "co.in", "net.in", "org.in", "gen.in",
        "co.jp", "ne.jp", "or.jp",
        "com.br", "net.br", "org.br",
        "co.nz", "net.nz", "org.nz",
        "co.za", "com.mx", "com.tr", "com.sg", "com.hk", "com.tw", "co.kr"
    )

    val redirectCookieInterceptor = Interceptor { chain ->
        val req = chain.request()
        val state = req.tag(DownloadRedirectState::class.java) ?: return@Interceptor chain.proceed(req)
        val hopUrl = req.url.toString()
        val hopHost = req.url.host
        val isRedirectedHost = !hopHost.equals(state.initialHost, ignoreCase = true)

        val outgoingReq = if (isRedirectedHost) {
            val builder = req.newBuilder()
            // Avoid leaking the previous host's Origin or Cookies to a third-party storage CDN
            builder.removeHeader("Origin")
            when (state.crossHostRedirectRefererMode) {
                CrossHostRedirectRefererMode.KEEP -> {
                    if (req.header("Sec-Fetch-Site") != null) {
                        val updatedFetchSite = deriveSecFetchSite(hopUrl, req.header("Referer"))
                        builder.header("Sec-Fetch-Site", updatedFetchSite)
                    }
                }
                CrossHostRedirectRefererMode.STRIP -> {
                    builder.removeHeader("Referer")
                    if (req.header("Sec-Fetch-Site") != null) {
                        builder.header("Sec-Fetch-Site", "none")
                    }
                }
                CrossHostRedirectRefererMode.TARGET_ORIGIN -> {
                    val targetOrigin = deriveOriginHeader(hopUrl)
                    if (!targetOrigin.isNullOrBlank()) {
                        builder.header("Referer", "$targetOrigin/")
                        if (req.header("Sec-Fetch-Site") != null) {
                            builder.header("Sec-Fetch-Site", "same-origin")
                        }
                    } else {
                        builder.removeHeader("Referer")
                        if (req.header("Sec-Fetch-Site") != null) {
                            builder.header("Sec-Fetch-Site", "none")
                        }
                    }
                }
            }
            if (state.includeCookies || state.allowRedirectCookies) {
                val targetCookie = state.cookieHeaderFor(hopUrl, hopHost)
                if (!targetCookie.isNullOrBlank()) {
                    builder.header("Cookie", targetCookie)
                } else {
                    builder.removeHeader("Cookie")
                }
            } else {
                builder.removeHeader("Cookie")
            }
            builder.build()
        } else {
            val sameHostMerged = if (state.includeCookies || state.allowRedirectCookies) {
                state.cookieHeaderFor(hopUrl, hopHost)
            } else null
            if (!sameHostMerged.isNullOrBlank() && req.header("Cookie") != sameHostMerged) {
                req.newBuilder().header("Cookie", sameHostMerged).build()
            } else {
                req
            }
        }

        val resp: Response = chain.proceed(outgoingReq)
        val setCookies = resp.headers("Set-Cookie")
        if (setCookies.isNotEmpty()) {
            state.recordSetCookies(hopHost, setCookies)
        }
        resp
    }

    fun http1ClientFor(base: OkHttpClient): OkHttpClient {
        synchronized(http1Cache) {
            http1Cache[base]?.let { return it }
            val derived = base.newBuilder()
                .protocols(listOf(Protocol.HTTP_1_1))
                .connectionPool(okhttp3.ConnectionPool(4, 30L, java.util.concurrent.TimeUnit.SECONDS))
                .build()
            http1Cache[base] = derived
            return derived
        }
    }

    fun http1FreshClientFor(base: OkHttpClient): OkHttpClient {
        synchronized(http1FreshCache) {
            http1FreshCache[base]?.let { return it }
            val derived = base.newBuilder()
                .protocols(listOf(Protocol.HTTP_1_1))
                .connectionPool(okhttp3.ConnectionPool(0, 1L, java.util.concurrent.TimeUnit.SECONDS))
                .build()
            http1FreshCache[base] = derived
            return derived
        }
    }

    fun deriveOriginHeader(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = trimmed.substring(0, schemeEnd).lowercase(Locale.US)
        if (scheme != "http" && scheme != "https") return null
        val rest = trimmed.substring(schemeEnd + 3)
        val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.isBlank()) return null
        return "$scheme://$authority"
    }

    fun deriveSecFetchSite(targetUrl: String?, refererUrl: String?): String {
        val refOrigin = deriveOriginHeader(refererUrl) ?: return "none"
        val targetOrigin = deriveOriginHeader(targetUrl) ?: return "cross-site"
        if (targetOrigin.equals(refOrigin, ignoreCase = true)) return "same-origin"
        val targetHost = extractHostLower(targetUrl)
        val refHost = extractHostLower(refererUrl)
        if (targetHost != null && refHost != null && isSameSiteHost(targetHost, refHost)) {
            return "same-site"
        }
        return "cross-site"
    }

    private fun extractHostLower(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val httpHost = trimmed.toHttpUrlOrNull()?.host?.lowercase(Locale.US)?.trimEnd('.')
        if (!httpHost.isNullOrBlank()) return httpHost
        val origin = deriveOriginHeader(trimmed) ?: return null
        val authority = origin.substringAfter("://")
        return if (authority.startsWith("[")) {
            authority.substringBefore("]") + "]"
        } else {
            authority.substringBefore(':')
        }.lowercase(Locale.US).trimEnd('.').takeIf { it.isNotBlank() }
    }

    private fun isSameSiteHost(hostA: String, hostB: String): Boolean {
        if (hostA == hostB) return true
        val regA = registrableDomain(hostA) ?: return false
        val regB = registrableDomain(hostB) ?: return false
        return regA == regB
    }

    private fun registrableDomain(host: String): String? {
        if (host.isBlank() || host.contains(':') || host.all { it.isDigit() || it == '.' }) {
            return null
        }
        val labels = host.split('.').filter { it.isNotBlank() }
        if (labels.size < 2) return null
        val lastTwo = "${labels[labels.size - 2]}.${labels.last()}"
        return if (labels.size >= 3 && lastTwo in MULTI_PART_PUBLIC_SUFFIXES) {
            "${labels[labels.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    fun hasNonRootPath(url: String?): Boolean {
        val trimmed = url?.trim().orEmpty()
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd <= 0) return false
        val rest = trimmed.substring(schemeEnd + 3)
        val slash = rest.indexOf('/')
        if (slash < 0) return false
        val path = rest.substring(slash)
        return path != "/" && path.isNotBlank()
    }

    fun applyAcceptLanguageAndClientHints(
        builder: Request.Builder,
        userAgent: String,
        includeClientHints: Boolean
    ) {
        builder.header("Accept-Language", DEFAULT_ACCEPT_LANGUAGE)
        if (!includeClientHints) return
        val major = CHROME_MAJOR_REGEX.find(userAgent)?.groupValues?.getOrNull(1)
            ?: if (userAgent.isBlank()) "131" else null
        if (major != null) {
            val isMobile = userAgent.isBlank() ||
                userAgent.contains("Mobile", ignoreCase = true) ||
                userAgent.contains("Android", ignoreCase = true) ||
                userAgent.contains("iPhone", ignoreCase = true) ||
                userAgent.contains("iPod", ignoreCase = true)
            val platform = when {
                userAgent.isBlank() || userAgent.contains("Android", ignoreCase = true) -> "\"Android\""
                userAgent.contains("Windows", ignoreCase = true) -> "\"Windows\""
                userAgent.contains("CrOS", ignoreCase = true) -> "\"Chrome OS\""
                userAgent.contains("Mac OS X", ignoreCase = true) || userAgent.contains("Macintosh", ignoreCase = true) -> "\"macOS\""
                userAgent.contains("Linux", ignoreCase = true) -> "\"Linux\""
                else -> "\"Android\""
            }
            builder.header("Sec-CH-UA", "\"Chromium\";v=\"$major\", \"Google Chrome\";v=\"$major\", \"Not-A.Brand\";v=\"99\"")
            builder.header("Sec-CH-UA-Mobile", if (isMobile) "?1" else "?0")
            builder.header("Sec-CH-UA-Platform", platform)
        }
    }

    fun inferResolutionHeightFromUrl(url: String?): Int {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return 0
        URL_RESOLUTION_PARAM_REGEX.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { h ->
            if (h in setOf(144, 240, 360, 480, 540, 720, 1080, 1440, 2160, 4320)) return h
        }
        val pathPart = if (raw.contains("://")) {
            raw.substringAfter("://").substringAfter('/', "").substringBefore('?').substringBefore('#')
        } else {
            raw.substringBefore('?').substringBefore('#')
        }
        if (pathPart.isNotEmpty()) {
            val matches = URL_RESOLUTION_REGEX.findAll(pathPart).mapNotNull { it.groupValues.getOrNull(1)?.toIntOrNull() }
                .filter { it in setOf(144, 240, 360, 480, 540, 720, 1080, 1440, 2160, 4320) }
                .toList()
            if (matches.isNotEmpty()) {
                return matches.last()
            }
        }
        return 0
    }

    data class StreamHeaderProfile(
        val includeReferer: Boolean = true,
        val includeOrigin: Boolean = true,
        val useOriginOnlyReferer: Boolean = false,
        val useTargetOriginReferer: Boolean = false,
        val includeCookies: Boolean = true,
        val useCorsHeaders: Boolean = false,
        val forceHttp1: Boolean = false,
        val crossHostRedirectRefererMode: CrossHostRedirectRefererMode = CrossHostRedirectRefererMode.KEEP,
        val allowRedirectCookies: Boolean = true,
        val forceNewConnection: Boolean = false
    )

    fun buildStreamHeaderFallbackOrder(
        referer: String?,
        hasCookies: Boolean
    ): List<StreamHeaderProfile> {
        val hasReferer = !referer.isNullOrBlank()
        val hasDeepReferer = hasReferer && hasNonRootPath(referer)
        return buildList {
            // 1. Default CORS-style stream request (matches existing player XHR behavior)
            add(StreamHeaderProfile(includeReferer = hasReferer, includeOrigin = hasReferer, includeCookies = hasCookies))
            // 2. Referer without Origin (CDNs that reject unexpected Origin header)
            if (hasReferer) {
                add(StreamHeaderProfile(includeReferer = true, includeOrigin = false, includeCookies = hasCookies))
                add(StreamHeaderProfile(includeReferer = true, includeOrigin = false, includeCookies = hasCookies, useCorsHeaders = true))
                // 2b. Keep Referer for redirector hop, strip/rewrite after cross-host redirect to CDN
                add(StreamHeaderProfile(includeReferer = true, includeOrigin = false, includeCookies = hasCookies, crossHostRedirectRefererMode = CrossHostRedirectRefererMode.STRIP))
                add(StreamHeaderProfile(includeReferer = true, includeOrigin = false, includeCookies = hasCookies, crossHostRedirectRefererMode = CrossHostRedirectRefererMode.TARGET_ORIGIN))
                if (hasDeepReferer) {
                    add(StreamHeaderProfile(includeReferer = true, includeOrigin = true, useOriginOnlyReferer = true, includeCookies = hasCookies))
                    add(StreamHeaderProfile(includeReferer = true, includeOrigin = false, useOriginOnlyReferer = true, includeCookies = hasCookies))
                }
            }
            // 3. Target-origin Referer (self-hosted stream proxies expecting their own origin)
            add(StreamHeaderProfile(includeReferer = false, includeOrigin = false, useTargetOriginReferer = true, includeCookies = hasCookies))
            // 4. Drop Referer/Origin completely (signed CDN URLs that reject foreign referers)
            add(StreamHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = hasCookies))
            // 5. Drop cookies in case stale cookies trigger 403
            if (hasCookies) {
                add(StreamHeaderProfile(includeReferer = hasReferer, includeOrigin = false, includeCookies = false, allowRedirectCookies = false))
                add(StreamHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = false, allowRedirectCookies = false))
            }
            // 6. Final HTTP/1.1 fallbacks (avoids HTTP/2 WAF fingerprint 403s & gateway 502s)
            add(StreamHeaderProfile(includeReferer = hasReferer, includeOrigin = false, includeCookies = hasCookies, forceHttp1 = true))
            if (hasReferer) {
                add(StreamHeaderProfile(includeReferer = true, includeOrigin = false, includeCookies = hasCookies, forceHttp1 = true, crossHostRedirectRefererMode = CrossHostRedirectRefererMode.STRIP))
                add(StreamHeaderProfile(includeReferer = false, includeOrigin = false, useTargetOriginReferer = true, includeCookies = hasCookies, forceHttp1 = true))
                add(StreamHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = hasCookies, forceHttp1 = true))
            }
            add(StreamHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = false, forceHttp1 = true, allowRedirectCookies = false, forceNewConnection = true))
        }.distinct()
    }

    fun applyStreamHeaderProfile(
        builder: Request.Builder,
        url: String,
        userAgent: String,
        referer: String?,
        cookies: String?,
        profile: StreamHeaderProfile
    ) {
        builder.header("User-Agent", userAgent.ifBlank { DEFAULT_STREAM_UA })
        builder.header("Accept", "*/*")
        applyAcceptLanguageAndClientHints(builder, userAgent, includeClientHints = profile.useCorsHeaders)

        val cleanReferer = referer?.trim()?.takeIf { it.isNotBlank() }
        val resolvedReferer = when {
            profile.useTargetOriginReferer -> deriveOriginHeader(url)?.let { "$it/" }
            profile.includeReferer && cleanReferer != null -> {
                if (profile.useOriginOnlyReferer) deriveOriginHeader(cleanReferer)?.let { "$it/" } ?: cleanReferer
                else cleanReferer
            }
            else -> null
        }
        if (!resolvedReferer.isNullOrBlank()) {
            builder.header("Referer", resolvedReferer)
            if (profile.includeOrigin) {
                deriveOriginHeader(resolvedReferer)?.let { origin ->
                    builder.header("Origin", origin)
                }
            }
        }
        if (profile.useCorsHeaders) {
            val fetchSite = deriveSecFetchSite(url, resolvedReferer)
            builder.header("Sec-Fetch-Dest", "empty")
            builder.header("Sec-Fetch-Mode", "cors")
            builder.header("Sec-Fetch-Site", fetchSite)
        }
        if (profile.includeCookies && !cookies.isNullOrBlank()) {
            builder.header("Cookie", cookies)
        }
        if (profile.forceHttp1 && profile.forceNewConnection) {
            builder.header("Connection", "close")
        }
        val initialHost = url.toHttpUrlOrNull()?.host.orEmpty()
        if (initialHost.isNotBlank()) {
            builder.tag(
                DownloadRedirectState::class.java,
                DownloadRedirectState(
                    initialHost = initialHost,
                    includeCookies = profile.includeCookies,
                    crossHostRedirectRefererMode = profile.crossHostRedirectRefererMode,
                    allowRedirectCookies = profile.allowRedirectCookies
                )
            )
        }
    }

    fun isRetryableHttpCode(code: Int): Boolean =
        code == 408 || code == 425 || code == 429 || code in 500..504 || code in 520..526

    fun parseRetryAfterMillis(
        headerValue: String?,
        maxMs: Long = 5_000L,
        nowMs: Long = System.currentTimeMillis()
    ): Long? {
        val raw = headerValue?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val seconds = raw.toLongOrNull()
        if (seconds != null) {
            return (seconds.coerceAtLeast(0L) * 1000L).coerceIn(250L, maxMs)
        }
        val parsedDateMs = parseHttpDateMillis(raw) ?: return null
        val deltaMs = (parsedDateMs - nowMs).coerceAtLeast(250L)
        return deltaMs.coerceIn(250L, maxMs)
    }

    private fun parseHttpDateMillis(raw: String): Long? {
        val patterns = arrayOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz", // IMF-fixdate (RFC 7231)
            "EEEE, dd-MMM-yy HH:mm:ss zzz",  // obsolete RFC 850
            "EEE MMM d HH:mm:ss yyyy"        // ANSI C asctime()
        )
        for (pattern in patterns) {
            val sdf = java.text.SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("GMT")
                isLenient = false
            }
            val parsed = runCatching { sdf.parse(raw)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun shouldRetryWithHttp1OnFailure(t: Throwable): Boolean {
        val className = t::class.java.name
        val msg = t.message.orEmpty()
        return t is java.net.ProtocolException ||
            t is java.io.EOFException ||
            className.contains("StreamResetException", ignoreCase = true) ||
            msg.contains("HTTP/2", ignoreCase = true) ||
            msg.contains("RST_STREAM", ignoreCase = true) ||
            msg.contains("STREAM_REFUSED", ignoreCase = true) ||
            msg.contains("PROTOCOL_ERROR", ignoreCase = true)
    }

    fun formatHttpErrorMessage(code: Int, notFoundLabel: String = "File not found"): String = when (code) {
        401, 403 -> "Access denied (HTTP $code)"
        404, 410 -> "$notFoundLabel (HTTP $code)"
        425 -> "Server asked to retry (HTTP 425)"
        429 -> "Too many requests (HTTP 429)"
        502, 503, 504 -> "Server gateway error (HTTP $code)"
        else -> "HTTP $code"
    }

    private const val DEFAULT_STREAM_UA =
        "Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
}
