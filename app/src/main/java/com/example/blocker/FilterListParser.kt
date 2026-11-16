package com.example.blocker

import android.net.Uri
import java.io.BufferedReader
import java.io.Reader
import java.util.Locale

/**
 * Memory-efficient parser & matcher for Hosts files, EasyList/EasyPrivacy, and AdGuard/uBlock filter lists.
 */
class ParsedFilterBucket {
    val allPartyDomains: HashSet<String> = HashSet()
    val thirdPartyDomains: HashSet<String> = HashSet()
    val popupDomains: HashSet<String> = HashSet()
    val exceptionDomains: HashSet<String> = HashSet()
    val urlSubstrings: ArrayList<String> = ArrayList()
    val popupSubstrings: ArrayList<String> = ArrayList()

    var totalRuleCount: Int = 0
        private set

    fun mergeFrom(other: ParsedFilterBucket) {
        allPartyDomains.addAll(other.allPartyDomains)
        thirdPartyDomains.addAll(other.thirdPartyDomains)
        popupDomains.addAll(other.popupDomains)
        exceptionDomains.addAll(other.exceptionDomains)
        urlSubstrings.addAll(other.urlSubstrings)
        popupSubstrings.addAll(other.popupSubstrings)
        totalRuleCount += other.totalRuleCount
    }

    fun addDomainRule(domain: String, thirdPartyOnly: Boolean = false, isPopup: Boolean = false) {
        val clean = normalizeDomain(domain) ?: return
        if (isPopup) {
            popupDomains.add(clean)
        } else if (thirdPartyOnly) {
            thirdPartyDomains.add(clean)
        } else {
            allPartyDomains.add(clean)
        }
        totalRuleCount++
    }

    fun addExceptionDomain(domain: String) {
        val clean = normalizeDomain(domain) ?: return
        exceptionDomains.add(clean)
        totalRuleCount++
    }

    fun addUrlSubstring(pattern: String, isPopup: Boolean = false) {
        val clean = pattern.trim().lowercase(Locale.US)
        if (clean.length < 5) return
        if (isPopup) {
            if (popupSubstrings.size < MAX_SUBSTRING_RULES) {
                popupSubstrings.add(clean)
                totalRuleCount++
            }
        } else {
            if (urlSubstrings.size < MAX_SUBSTRING_RULES) {
                urlSubstrings.add(clean)
                totalRuleCount++
            }
        }
    }

    fun matches(
        requestHost: String,
        requestUrlLower: String,
        isThirdParty: Boolean,
        isPopupContext: Boolean = false
    ): String? {
        if (requestHost.isBlank()) return null

        // Check exception allowlist first
        if (matchesDomainSet(requestHost, exceptionDomains) != null) {
            return null
        }

        if (isPopupContext) {
            matchesDomainSet(requestHost, popupDomains)?.let { return "||$it^\$popup" }
            for (i in 0 until popupSubstrings.size) {
                val sub = popupSubstrings[i]
                if (requestUrlLower.contains(sub)) return sub
            }
        }

        matchesDomainSet(requestHost, allPartyDomains)?.let { return "||$it^" }

        if (isThirdParty) {
            matchesDomainSet(requestHost, thirdPartyDomains)?.let { return "||$it^\$third-party" }
        }

        if (isThirdParty || !isPopupContext) {
            for (i in 0 until urlSubstrings.size) {
                val sub = urlSubstrings[i]
                if (requestUrlLower.contains(sub)) return sub
            }
        }

        return null
    }

    companion object {
        private const val MAX_SUBSTRING_RULES = 2500

        private fun matchesDomainSet(host: String, domainSet: Set<String>): String? {
            if (domainSet.isEmpty()) return null
            var current = host
            while (true) {
                if (domainSet.contains(current)) return current
                val dotIndex = current.indexOf('.')
                if (dotIndex < 0 || dotIndex >= current.length - 1) break
                current = current.substring(dotIndex + 1)
            }
            return null
        }

        fun normalizeDomain(raw: String): String? {
            var d = raw.trim().lowercase(Locale.US)
            if (d.isEmpty()) return null
            if (d.startsWith("www.")) d = d.removePrefix("www.")
            if (d == "localhost" || d == "localhost.localdomain" || d == "broadcasthost" || d == "local") {
                return null
            }
            if (!d.contains('.')) return null
            if (d.any { it == '*' || it == '/' || it == '?' || it == ' ' || it == ':' }) return null
            return d
        }
    }
}

object FilterListParser {

    fun parse(reader: Reader): ParsedFilterBucket {
        val bucket = ParsedFilterBucket()
        BufferedReader(reader, 16 * 1024).useLines { lines ->
            lines.forEach { rawLine ->
                parseLine(rawLine, bucket)
            }
        }
        return bucket
    }

    fun parseText(content: String): ParsedFilterBucket {
        return parse(content.reader())
    }

    internal fun parseLine(rawLine: String, bucket: ParsedFilterBucket) {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) return

        // Skip Adblock comments and headers
        if (trimmed.startsWith("!") || trimmed.startsWith("[")) return

        // Skip cosmetic / element hiding / scriptlet rules
        if (trimmed.contains("##") || trimmed.contains("#@#") ||
            trimmed.contains("#?#") || trimmed.contains("#$#") ||
            trimmed.contains("#@$#")
        ) {
            return
        }

        // Hosts-file format (e.g., StevenBlack hosts: "0.0.0.0 bad.domain" or "127.0.0.1 bad.domain")
        if (trimmed.startsWith("0.0.0.0 ") || trimmed.startsWith("127.0.0.1 ") ||
            trimmed.startsWith("0.0.0.0\t") || trimmed.startsWith("127.0.0.1\t")
        ) {
            val withoutComment = trimmed.substringBefore('#').trim()
            val parts = withoutComment.split(Regex("\\s+"), limit = 3)
            if (parts.size >= 2) {
                bucket.addDomainRule(parts[1], thirdPartyOnly = false, isPopup = false)
            }
            return
        }

        // Skip pure '#' comments
        if (trimmed.startsWith("#")) return

        // Exception rules (@@...)
        if (trimmed.startsWith("@@")) {
            val ruleBody = trimmed.removePrefix("@@").substringBefore('$')
            if (ruleBody.startsWith("||")) {
                val hostPart = extractAnchoredHost(ruleBody)
                if (hostPart != null) {
                    bucket.addExceptionDomain(hostPart)
                }
            }
            return
        }

        // Split options after '$'
        val dollarIdx = trimmed.indexOf('$')
        val patternPart = if (dollarIdx >= 0) trimmed.substring(0, dollarIdx) else trimmed
        val optionsPart = if (dollarIdx >= 0) trimmed.substring(dollarIdx + 1).lowercase(Locale.US) else ""

        // Ignore unsupported negated/complex options or pure cosmetic/csp rules
        if (optionsPart.contains("badfilter") || optionsPart.contains("removeparam")) return

        val isThirdParty = optionsPart.contains("third-party") || optionsPart.contains("3p")
        val isPopup = optionsPart.contains("popup")

        // Domain anchor syntax: ||example.com^ or ||example.com/path
        if (patternPart.startsWith("||")) {
            val afterAnchor = patternPart.removePrefix("||")
            val sepIdx = afterAnchor.indexOfAny(charArrayOf('^', '/', '*', '?'))
            if (sepIdx < 0) {
                bucket.addDomainRule(afterAnchor, thirdPartyOnly = isThirdParty, isPopup = isPopup)
                return
            }
            val host = afterAnchor.substring(0, sepIdx)
            val tail = afterAnchor.substring(sepIdx)
            if (tail == "^" || tail == "^*" || tail.isEmpty() || tail == "/") {
                bucket.addDomainRule(host, thirdPartyOnly = isThirdParty, isPopup = isPopup)
            } else {
                // Pattern includes a specific path on the host (e.g. ||example.com/ads/*)
                val cleanPattern = (host + tail).replace("^", "").replace("*", "")
                if (cleanPattern.length >= 6 && !cleanPattern.contains('$')) {
                    bucket.addUrlSubstring(cleanPattern, isPopup = isPopup)
                }
            }
            return
        }

        // Generic URL path/substring rule (e.g. /pagead/ or /adservice.)
        if (!patternPart.startsWith("/") && !patternPart.startsWith("|")) {
            val clean = patternPart.replace("^", "").replace("*", "").trim()
            if (clean.length >= 8 && (clean.contains('/') || clean.contains('.'))) {
                bucket.addUrlSubstring(clean, isPopup = isPopup)
            }
        }
    }

    private fun extractAnchoredHost(ruleBody: String): String? {
        val after = ruleBody.removePrefix("||")
        val sepIdx = after.indexOfAny(charArrayOf('^', '/', '*', '?'))
        return if (sepIdx < 0) after else after.substring(0, sepIdx)
    }

    fun extractHost(url: String): String {
        return try {
            val host = Uri.parse(url).host?.lowercase(Locale.US)
            if (!host.isNullOrBlank()) {
                host.removePrefix("www.")
            } else {
                extractHostFallback(url)
            }
        } catch (_: Exception) {
            extractHostFallback(url)
        }
    }

    private fun extractHostFallback(url: String): String {
        val noScheme = url.substringAfter("://", url)
        val authority = noScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val hostPort = authority.substringAfter('@')
        return hostPort.substringBefore(':').lowercase(Locale.US).removePrefix("www.")
    }

    /**
     * Checks if requestHost is third-party relative to pageHost using eTLD+1 heuristic.
     */
    fun isThirdPartyRequest(requestHost: String, pageHost: String): Boolean {
        if (pageHost.isBlank() || requestHost.isBlank()) return false
        if (requestHost == pageHost) return false
        val reqRoot = approximateRootDomain(requestHost)
        val pageRoot = approximateRootDomain(pageHost)
        return reqRoot != pageRoot
    }

    private fun approximateRootDomain(host: String): String {
        val parts = host.split('.')
        return if (parts.size >= 2) {
            "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
        } else {
            host
        }
    }
}

object BuiltInBaselineFilters {

    fun buildBaseline(category: BlockerCategory, adMode: AdBlockerMode = AdBlockerMode.NORMAL): ParsedFilterBucket {
        val bucket = ParsedFilterBucket()
        when (category) {
            BlockerCategory.ADS -> {
                val baseAdDomains = listOf(
                    "doubleclick.net",
                    "googlesyndication.com",
                    "googleadservices.com",
                    "adservice.google.com",
                    "pagead2.googlesyndication.com",
                    "ads.yahoo.com",
                    "adnxs.com",
                    "adsrvr.org",
                    "advertising.com",
                    "pubmatic.com",
                    "rubiconproject.com",
                    "openx.net",
                    "criteo.com",
                    "outbrain.com",
                    "taboola.com",
                    "amazon-adsystem.com",
                    "media.net",
                    "mopub.com",
                    "unityads.unity3d.com",
                    "applovin.com",
                    "admob.com",
                    "ads-twitter.com",
                    "adcolony.com"
                )
                baseAdDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = true) }

                if (adMode == AdBlockerMode.EXTREME) {
                    val extremeAdDomains = listOf(
                        "mgid.com",
                        "revcontent.com",
                        "zergnet.com",
                        "smartadserver.com",
                        "casalemedia.com",
                        "bidswitch.net",
                        "yieldmo.com",
                        "sharethrough.com",
                        "triplelift.com",
                        "indexexchange.com",
                        "spotxchange.com",
                        "teads.tv"
                    )
                    extremeAdDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = false) }
                    bucket.addUrlSubstring("/pagead/")
                    bucket.addUrlSubstring("/adserver/")
                    bucket.addUrlSubstring("/banner_ads/")
                }
            }

            BlockerCategory.TRACKERS -> {
                val trackerDomains = listOf(
                    "google-analytics.com",
                    "googletagmanager.com",
                    "connect.facebook.net",
                    "pixel.facebook.com",
                    "analytics.twitter.com",
                    "scorecardresearch.com",
                    "quantserve.com",
                    "hotjar.com",
                    "mixpanel.com",
                    "segment.io",
                    "segment.com",
                    "amplitude.com",
                    "clarity.ms",
                    "mc.yandex.ru",
                    "newrelic.com",
                    "nr-data.net",
                    "chartbeat.com",
                    "omtrdc.net",
                    "demdex.net",
                    "krxd.net",
                    "bluekai.com",
                    "adsymptotic.com"
                )
                trackerDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = true) }
            }

            BlockerCategory.MALWARE -> {
                val malwareDomains = listOf(
                    "malware-check.disconnect.me",
                    "phishing.example.invalid",
                    "coinhive.com",
                    "coin-hive.com",
                    "authedmine.com",
                    "crypto-loot.com",
                    "cryptoloot.pro",
                    "jsecoin.com",
                    "minero.cc",
                    "webminepool.com"
                )
                malwareDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = false) }
            }

            BlockerCategory.POPUPS -> {
                val popupDomains = listOf(
                    "popads.net",
                    "popcash.net",
                    "propellerads.com",
                    "propellerpops.com",
                    "adcash.com",
                    "exoclick.com",
                    "juicyads.com",
                    "clickadu.com",
                    "hilltopads.net",
                    "trafficjunky.net",
                    "adsterra.com",
                    "onclkds.com",
                    "pushengage.com"
                )
                popupDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = false, isPopup = true) }
            }
        }
        return bucket
    }
}
