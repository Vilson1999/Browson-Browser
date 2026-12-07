package com.example.blocker

import android.net.Uri
import java.io.BufferedReader
import java.io.Reader
import java.util.Locale

data class SubstringRule(
    val pattern: String,
    val thirdPartyOnly: Boolean = false,
    val typeMask: Int = BlockerResourceType.MASK_ALL,
    val includeDomains: Set<String> = emptySet(),
    val excludeDomains: Set<String> = emptySet(),
    val isPopup: Boolean = false
)

/**
 * Memory-efficient parser & matcher for Hosts files, EasyList/EasyPrivacy, and AdGuard/uBlock filter lists.
 */
class ParsedFilterBucket {
    val allPartyDomains: HashSet<String> = HashSet()
    val thirdPartyDomains: HashSet<String> = HashSet()
    val popupDomains: HashSet<String> = HashSet()
    val exceptionDomains: HashSet<String> = HashSet()
    val exceptionSubstrings: ArrayList<String> = ArrayList()
    val urlSubstrings: ArrayList<String> = ArrayList()
    val popupSubstrings: ArrayList<String> = ArrayList()
    val substringRules: ArrayList<SubstringRule> = ArrayList()
    val domainTypeMasks: HashMap<String, Int> = HashMap()

    private val seenUrlSubstrings: HashSet<String> = HashSet()
    private val seenPopupSubstrings: HashSet<String> = HashSet()
    private val seenExceptionSubstrings: HashSet<String> = HashSet()
    private val seenRuleKeys: HashSet<String> = HashSet()

    var totalRuleCount: Int = 0
        private set

    fun mergeFrom(other: ParsedFilterBucket) {
        allPartyDomains.addAll(other.allPartyDomains)
        thirdPartyDomains.addAll(other.thirdPartyDomains)
        popupDomains.addAll(other.popupDomains)
        exceptionDomains.addAll(other.exceptionDomains)

        other.domainTypeMasks.forEach { (domain, mask) ->
            val existing = domainTypeMasks[domain]
            domainTypeMasks[domain] = if (existing == null) mask else (existing or mask)
        }

        other.exceptionSubstrings.forEach { sub ->
            if (exceptionSubstrings.size < MAX_SUBSTRING_RULES && seenExceptionSubstrings.add(sub)) {
                exceptionSubstrings.add(sub)
            }
        }

        other.urlSubstrings.forEach { sub ->
            if (urlSubstrings.size < MAX_SUBSTRING_RULES && seenUrlSubstrings.add(sub)) {
                urlSubstrings.add(sub)
            }
        }

        other.popupSubstrings.forEach { sub ->
            if (popupSubstrings.size < MAX_SUBSTRING_RULES && seenPopupSubstrings.add(sub)) {
                popupSubstrings.add(sub)
            }
        }

        other.substringRules.forEach { rule ->
            if (substringRules.size < MAX_SUBSTRING_RULES) {
                val key = "${rule.pattern}|${rule.thirdPartyOnly}|${rule.typeMask}"
                if (seenRuleKeys.add(key)) {
                    substringRules.add(rule)
                }
            }
        }

        totalRuleCount += other.totalRuleCount
    }

    fun addDomainRule(
        domain: String,
        thirdPartyOnly: Boolean = false,
        isPopup: Boolean = false,
        typeMask: Int = BlockerResourceType.MASK_ALL
    ) {
        val clean = normalizeDomain(domain) ?: return
        if (isPopup) {
            popupDomains.add(clean)
        } else if (thirdPartyOnly) {
            thirdPartyDomains.add(clean)
        } else {
            allPartyDomains.add(clean)
        }
        if (typeMask != BlockerResourceType.MASK_ALL) {
            val existing = domainTypeMasks[clean]
            domainTypeMasks[clean] = if (existing == null) typeMask else (existing or typeMask)
        } else {
            domainTypeMasks.remove(clean)
        }
        totalRuleCount++
    }

    fun addExceptionDomain(domain: String) {
        val clean = normalizeDomain(domain) ?: return
        exceptionDomains.add(clean)
        totalRuleCount++
    }

    fun addExceptionSubstring(pattern: String) {
        val clean = pattern.trim().lowercase(Locale.US)
        if (clean.length < 5) return
        if (exceptionSubstrings.size < MAX_SUBSTRING_RULES && seenExceptionSubstrings.add(clean)) {
            exceptionSubstrings.add(clean)
            totalRuleCount++
        }
    }

    fun addUrlSubstring(pattern: String, isPopup: Boolean = false) {
        val clean = pattern.trim().lowercase(Locale.US)
        if (!isSafeSubstringPattern(clean)) return
        if (isPopup) {
            if (popupSubstrings.size < MAX_SUBSTRING_RULES && seenPopupSubstrings.add(clean)) {
                popupSubstrings.add(clean)
                totalRuleCount++
            }
        } else {
            if (urlSubstrings.size < MAX_SUBSTRING_RULES && seenUrlSubstrings.add(clean)) {
                urlSubstrings.add(clean)
                totalRuleCount++
            }
        }
    }

    fun addStructuredSubstringRule(rule: SubstringRule) {
        val clean = rule.pattern.trim().lowercase(Locale.US)
        if (!isSafeSubstringPattern(clean)) return
        val normalizedRule = if (clean == rule.pattern) rule else rule.copy(pattern = clean)
        if (normalizedRule.includeDomains.isEmpty() &&
            normalizedRule.excludeDomains.isEmpty() &&
            !normalizedRule.thirdPartyOnly &&
            normalizedRule.typeMask == BlockerResourceType.MASK_ALL
        ) {
            addUrlSubstring(clean, isPopup = normalizedRule.isPopup)
            return
        }
        if (substringRules.size < MAX_SUBSTRING_RULES) {
            val key = "${normalizedRule.pattern}|${normalizedRule.thirdPartyOnly}|${normalizedRule.typeMask}|${normalizedRule.isPopup}|${normalizedRule.includeDomains.size}"
            if (seenRuleKeys.add(key)) {
                substringRules.add(normalizedRule)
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
        return matches(
            requestHost = requestHost,
            requestUrlLower = requestUrlLower,
            pageHost = "",
            isThirdParty = isThirdParty,
            resourceType = BlockerResourceType.OTHER,
            isPopupContext = isPopupContext
        )
    }

    fun matches(
        requestHost: String,
        requestUrlLower: String,
        pageHost: String,
        isThirdParty: Boolean,
        resourceType: BlockerResourceType,
        isPopupContext: Boolean = false
    ): String? {
        if (requestHost.isBlank()) return null

        // Check exception allowlist first
        if (matchesDomainSet(requestHost, exceptionDomains) != null) {
            return null
        }
        for (i in 0 until exceptionSubstrings.size) {
            if (requestUrlLower.contains(exceptionSubstrings[i])) {
                return null
            }
        }

        if (isPopupContext) {
            matchesDomainSet(requestHost, popupDomains)?.let { return "||$it^\$popup" }
            for (i in 0 until popupSubstrings.size) {
                val sub = popupSubstrings[i]
                if (requestUrlLower.contains(sub)) return sub
            }
        }

        matchesDomainSet(requestHost, allPartyDomains)?.let { matched ->
            val allowedMask = domainTypeMasks[matched] ?: BlockerResourceType.MASK_ALL
            if (resourceType == BlockerResourceType.OTHER || (allowedMask and resourceType.mask) != 0) {
                return "||$matched^"
            }
        }

        if (isThirdParty) {
            matchesDomainSet(requestHost, thirdPartyDomains)?.let { matched ->
                val allowedMask = domainTypeMasks[matched] ?: BlockerResourceType.MASK_ALL
                if (resourceType == BlockerResourceType.OTHER || (allowedMask and resourceType.mask) != 0) {
                    return "||$matched^\$third-party"
                }
            }
        }

        if (isThirdParty || !isPopupContext) {
            for (i in 0 until urlSubstrings.size) {
                val sub = urlSubstrings[i]
                if (requestUrlLower.contains(sub)) return sub
            }
        }

        for (i in 0 until substringRules.size) {
            val rule = substringRules[i]
            if (rule.isPopup) {
                if (!isPopupContext) continue
            } else if (!isThirdParty && isPopupContext) {
                continue
            }
            if (rule.thirdPartyOnly && !isThirdParty) continue
            if (resourceType != BlockerResourceType.OTHER && (rule.typeMask and resourceType.mask) == 0) {
                continue
            }
            if (rule.includeDomains.isNotEmpty()) {
                if (pageHost.isBlank() || matchesDomainSet(pageHost, rule.includeDomains) == null) {
                    continue
                }
            }
            if (rule.excludeDomains.isNotEmpty() && pageHost.isNotBlank()) {
                if (matchesDomainSet(pageHost, rule.excludeDomains) != null) {
                    continue
                }
            }
            if (requestUrlLower.contains(rule.pattern)) {
                return rule.pattern
            }
        }

        return null
    }

    companion object {
        private const val MAX_SUBSTRING_RULES = 4000
        private val PUBLIC_SECOND_LEVEL_DOMAINS = setOf(
            "co.uk", "org.uk", "ac.uk", "gov.uk", "co.in", "org.in", "net.in", "gov.in",
            "nic.in", "ac.in", "edu.in", "com.au", "net.au", "org.au", "gov.au",
            "co.jp", "ne.jp", "or.jp", "ac.jp", "com.br", "com.cn", "org.cn", "net.cn",
            "com.ru", "net.ru", "org.ru", "co.za", "com.mx", "com.tr", "com.tw",
            "github.io", "gitlab.io", "pages.dev", "workers.dev", "blogspot.com", "wordpress.com"
        )

        private fun isSafeSubstringPattern(clean: String): Boolean {
            if (clean.length < 5) return false
            if (clean == "://" || clean == "http://" || clean == "https://" ||
                clean == "http:///" || clean == "https:///" ||
                clean == "http://www." || clean == "https://www."
            ) {
                return false
            }
            if (clean.startsWith("http://") || clean.startsWith("https://")) {
                val remainder = clean.substringAfter("://").trimStart('/')
                if (remainder.length < 6 || (!remainder.contains('.') && !remainder.contains('/'))) {
                    return false
                }
            }
            return true
        }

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
            if (d in PUBLIC_SECOND_LEVEL_DOMAINS) return null
            if (!d.contains('.') || d.startsWith('.') || d.endsWith('.') || d.contains("..")) return null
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

        // Hosts-file format (e.g., StevenBlack hosts: "0.0.0.0 bad.domain", "127.0.0.1 bad.domain", "::1 bad.domain")
        if (trimmed.startsWith("0.0.0.0 ") || trimmed.startsWith("127.0.0.1 ") ||
            trimmed.startsWith("0.0.0.0\t") || trimmed.startsWith("127.0.0.1\t") ||
            trimmed.startsWith("::1 ") || trimmed.startsWith("::1\t")
        ) {
            val withoutComment = trimmed.substringBefore('#').trim()
            val parts = withoutComment.split(Regex("\\s+"))
            for (i in 1 until parts.size) {
                bucket.addDomainRule(parts[i], thirdPartyOnly = false, isPopup = false)
            }
            return
        }

        // Skip pure '#' comments
        if (trimmed.startsWith("#")) return

        // Exception rules (@@...)
        if (trimmed.startsWith("@@")) {
            val rawAfterPrefix = trimmed.removePrefix("@@")
            val exDollarIdx = rawAfterPrefix.indexOf('$')
            val ruleBody = if (exDollarIdx >= 0) rawAfterPrefix.substring(0, exDollarIdx) else rawAfterPrefix
            val exOptions = if (exDollarIdx >= 0) {
                rawAfterPrefix.substring(exDollarIdx + 1).lowercase(Locale.US).split(',').map { it.trim() }
            } else {
                emptyList()
            }

            // Never whitelist domains for cosmetic-only modifiers, $badfilter, $removeparam, or site-scoped domain= rules
            val isCosmeticOrUnsupportedException = exOptions.any { opt ->
                opt == "badfilter" || opt == "elemhide" || opt == "generichide" || opt == "specifichide" ||
                    opt == "ehide" || opt == "ghide" || opt == "shide" ||
                    opt == "removeparam" || opt.startsWith("removeparam=") ||
                    opt == "csp" || opt.startsWith("csp=") ||
                    opt.startsWith("domain=")
            }
            if (isCosmeticOrUnsupportedException) return

            if (ruleBody.startsWith("||")) {
                val after = ruleBody.removePrefix("||")
                val sepIdx = after.indexOfAny(charArrayOf('^', '/', '*', '?'))
                if (sepIdx < 0 || after.substring(sepIdx) in setOf("^", "^*", "/")) {
                    val hostPart = extractAnchoredHost(ruleBody)
                    if (hostPart != null) {
                        bucket.addExceptionDomain(hostPart)
                    }
                } else {
                    val clean = after.replace("^", "").replace("*", "").trim()
                    if (clean.length >= 6) {
                        bucket.addExceptionSubstring(clean)
                    }
                }
            }
            return
        }

        // Split options after '$'
        val dollarIdx = trimmed.indexOf('$')
        val patternPart = (if (dollarIdx >= 0) trimmed.substring(0, dollarIdx) else trimmed)
            .substringBefore('#')
            .trim()
        val optionsPart = if (dollarIdx >= 0) trimmed.substring(dollarIdx + 1).lowercase(Locale.US) else ""

        // Ignore unsupported modifiers or pure cosmetic/csp rules
        if (optionsPart.contains("badfilter") || optionsPart.contains("removeparam") || optionsPart.contains("csp=")) return

        var isThirdParty = false
        var isPopup = false
        var hasDocumentOrAll = false
        var hasUnsupportedModifier = false
        var typeMask = 0
        var hasExplicitType = false
        val includeDomains = HashSet<String>()
        val excludeDomains = HashSet<String>()

        if (optionsPart.isNotEmpty()) {
            optionsPart.split(',').forEach { rawOpt ->
                val opt = rawOpt.trim()
                when {
                    opt == "badfilter" || opt == "elemhide" || opt == "ehide" ||
                        opt == "generichide" || opt == "ghide" || opt == "specifichide" || opt == "shide" ||
                        opt == "removeparam" || opt.startsWith("removeparam=") ||
                        opt == "csp" || opt.startsWith("csp=") ||
                        opt.startsWith("redirect=") || opt.startsWith("redirect-rule=") ||
                        opt.startsWith("rewrite=") || opt.startsWith("header=") ||
                        opt.startsWith("replace=") || opt.startsWith("urltransform=") ||
                        opt.startsWith("to=") || opt.startsWith("from=") ||
                        opt.startsWith("method=") || opt.startsWith("denyallow=") ||
                        opt.startsWith("permissions=") ||
                        opt == "empty" || opt == "mp4" ||
                        opt == "inline-script" || opt == "inline-font" -> {
                        hasUnsupportedModifier = true
                    }
                    opt == "third-party" || opt == "3p" -> isThirdParty = true
                    opt == "popup" || opt == "popunder" -> isPopup = true
                    opt == "document" || opt == "doc" || opt == "all" -> hasDocumentOrAll = true
                    opt == "script" -> {
                        hasExplicitType = true
                        typeMask = typeMask or BlockerResourceType.SCRIPT.mask
                    }
                    opt == "xmlhttprequest" || opt == "xhr" || opt == "fetch" -> {
                        hasExplicitType = true
                        typeMask = typeMask or BlockerResourceType.XHR.mask
                    }
                    opt == "image" || opt == "media" -> {
                        hasExplicitType = true
                        typeMask = typeMask or BlockerResourceType.IMAGE.mask
                    }
                    opt == "stylesheet" || opt == "css" -> {
                        hasExplicitType = true
                        typeMask = typeMask or BlockerResourceType.STYLESHEET.mask
                    }
                    opt == "subdocument" || opt == "frame" -> {
                        hasExplicitType = true
                        typeMask = typeMask or BlockerResourceType.SUBDOCUMENT.mask
                    }
                    opt.startsWith("domain=") -> {
                        opt.removePrefix("domain=").split('|').forEach { d ->
                            if (d.startsWith("~")) {
                                ParsedFilterBucket.normalizeDomain(d.removePrefix("~"))?.let { excludeDomains.add(it) }
                            } else {
                                ParsedFilterBucket.normalizeDomain(d)?.let { includeDomains.add(it) }
                            }
                        }
                    }
                }
            }
        }
        if (hasUnsupportedModifier) return

        if (hasDocumentOrAll) {
            isPopup = false
        }
        val effectiveMask = if (!hasDocumentOrAll && hasExplicitType && typeMask != 0) typeMask else BlockerResourceType.MASK_ALL

        // Domain anchor syntax: ||example.com^ or ||example.com/path
        if (patternPart.startsWith("||")) {
            val afterAnchor = patternPart.removePrefix("||")
            val sepIdx = afterAnchor.indexOfAny(charArrayOf('^', '/', '*', '?'))
            if (sepIdx < 0) {
                if (includeDomains.isEmpty()) {
                    bucket.addDomainRule(afterAnchor, thirdPartyOnly = isThirdParty, isPopup = isPopup, typeMask = effectiveMask)
                } else {
                    bucket.addStructuredSubstringRule(
                        SubstringRule(
                            pattern = afterAnchor.lowercase(Locale.US),
                            thirdPartyOnly = isThirdParty,
                            typeMask = effectiveMask,
                            includeDomains = includeDomains,
                            excludeDomains = excludeDomains,
                            isPopup = isPopup
                        )
                    )
                }
                return
            }
            val host = afterAnchor.substring(0, sepIdx)
            val tail = afterAnchor.substring(sepIdx)
            if ((tail == "^" || tail == "^*" || tail.isEmpty() || tail == "/") && includeDomains.isEmpty()) {
                bucket.addDomainRule(host, thirdPartyOnly = isThirdParty, isPopup = isPopup, typeMask = effectiveMask)
            } else {
                // Pattern includes a specific path on the host (e.g. ||example.com/ads/*)
                val cleanPattern = (host + tail).replace("^", "").replace("*", "").lowercase(Locale.US)
                if (cleanPattern.length >= 6 && !cleanPattern.contains('$')) {
                    bucket.addStructuredSubstringRule(
                        SubstringRule(
                            pattern = cleanPattern,
                            thirdPartyOnly = isThirdParty,
                            typeMask = effectiveMask,
                            includeDomains = includeDomains,
                            excludeDomains = excludeDomains,
                            isPopup = isPopup
                        )
                    )
                }
            }
            return
        }

        // Ignore regex rules like /regex/ while supporting path prefix/substring rules like /pagead/* or /analytics.js
        val isRegexLike = patternPart.length >= 2 && patternPart.startsWith("/") && patternPart.endsWith("/") &&
            (patternPart.contains('[') || patternPart.contains('(') || patternPart.contains('\\') || patternPart.contains('+'))
        if (isRegexLike) return

        // Plain-domain blocklist lines (e.g. Phishing Army / domain-only feeds)
        if (dollarIdx < 0 && !patternPart.startsWith("|") && !patternPart.startsWith("/") &&
            !patternPart.contains('*') && !patternPart.contains('^') && !patternPart.contains('?')
        ) {
            val candidate = patternPart.lowercase(Locale.US)
            if (isPlainDomainCandidate(candidate)) {
                bucket.addDomainRule(candidate, thirdPartyOnly = false, isPopup = false)
                return
            }
        }

        // Generic URL path/substring rule (e.g. /pagead/*, /adservice., /gtag/js)
        if (!patternPart.startsWith("|")) {
            val clean = patternPart.replace("^", "").replace("*", "").trim().lowercase(Locale.US)
            val minLen = if (clean.startsWith("/")) 7 else 8
            if (clean.length >= minLen && (clean.contains('/') || clean.contains('.'))) {
                bucket.addStructuredSubstringRule(
                    SubstringRule(
                        pattern = clean,
                        thirdPartyOnly = isThirdParty || clean.startsWith("/"),
                        typeMask = effectiveMask,
                        includeDomains = includeDomains,
                        excludeDomains = excludeDomains,
                        isPopup = isPopup
                    )
                )
            }
        }
    }

    private val PLAIN_DOMAIN_REGEX = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+$")
    private val ASSET_FILE_EXTENSIONS = setOf(
        "js", "mjs", "css", "png", "jpg", "jpeg", "gif", "webp", "svg", "ico",
        "html", "htm", "php", "asp", "aspx", "json", "txt", "xml", "woff", "woff2",
        "ttf", "otf", "eot", "mp4", "mp3", "webm", "wasm", "swf"
    )

    private fun isPlainDomainCandidate(candidate: String): Boolean {
        if (candidate.length < 4 || candidate.length > 253) return false
        if (!PLAIN_DOMAIN_REGEX.matches(candidate)) return false
        val tld = candidate.substringAfterLast('.')
        if (tld.length < 2 || tld.all { it.isDigit() }) return false
        if (tld in ASSET_FILE_EXTENSIONS) return false
        return ParsedFilterBucket.normalizeDomain(candidate) != null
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
        val isHighOrAbove = adMode.tierOrder >= AdBlockerMode.HIGH.tierOrder
        val isExtreme = adMode.tierOrder >= AdBlockerMode.EXTREME.tierOrder

        when (category) {
            BlockerCategory.ADS -> {
                // NORMAL: EasyList core baseline
                val normalAdDomains = listOf(
                    "doubleclick.net",
                    "googlesyndication.com",
                    "googleadservices.com",
                    "googletagservices.com",
                    "adservice.google.com",
                    "ads.google.com",
                    "pagead2.googlesyndication.com",
                    "tpc.googlesyndication.com",
                    "ads.yahoo.com",
                    "adnxs.com",
                    "adsrvr.org",
                    "advertising.com",
                    "pubmatic.com",
                    "rubiconproject.com",
                    "openx.net",
                    "indexww.com",
                    "criteo.com",
                    "criteo.net",
                    "outbrain.com",
                    "taboola.com",
                    "amazon-adsystem.com",
                    "media.net",
                    "mopub.com",
                    "unityads.unity3d.com",
                    "applovin.com",
                    "admob.com",
                    "ads-twitter.com",
                    "ads.linkedin.com",
                    "ads.tiktok.com",
                    "adcolony.com",
                    "adform.net",
                    "adroll.com",
                    "moatads.com",
                    "serving-sys.com",
                    "2mdn.net",
                    "bidvertiser.com",
                    "buysellads.com",
                    "carbonads.com",
                    "chartboost.com",
                    "inmobi.com",
                    "vungle.com",
                    "tapjoy.com",
                    "zemanta.com",
                    "kargo.com",
                    "33across.com",
                    "mediamath.com",
                    "smaato.net"
                )
                normalAdDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = true) }
                bucket.addDomainRule("ads.youtube.com", thirdPartyOnly = false)

                val normalAdPaths = listOf(
                    "/pagead/js/adsbygoogle.js",
                    "/pagead/show_ads.js",
                    "/adserver/",
                    "/banner_ads/"
                )
                normalAdPaths.forEach {
                    bucket.addStructuredSubstringRule(
                        SubstringRule(pattern = it, thirdPartyOnly = true)
                    )
                }

                // HIGH (cumulative: Normal + High): AdGuard Base Filter baseline
                if (isHighOrAbove) {
                    val highAdDomains = listOf(
                        "mgid.com",
                        "revcontent.com",
                        "zergnet.com",
                        "smartadserver.com",
                        "casalemedia.com",
                        "bidswitch.net",
                        "yieldmo.com",
                        "sharethrough.com",
                        "triplelift.com",
                        "fundingchoicesmessages.google.com",
                        "adtrafficquality.google",
                        "bidgear.com",
                        "a-ads.com",
                        "acscdn.com"
                    )
                    highAdDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = false) }
                    bucket.addUrlSubstring("/pagead/")
                    bucket.addUrlSubstring("/ads/prebid")
                    bucket.addUrlSubstring("/api/stats/ads")
                    bucket.addUrlSubstring("/get_midroll_info")
                    bucket.addUrlSubstring("/ptracking")
                    bucket.addUrlSubstring("/youtubei/v1/player/ad_break")
                }

                // EXTREME (cumulative: Normal + High + Extreme): AdGuard Mobile Ads baseline
                if (isExtreme) {
                    val extremeAdDomains = listOf(
                        "indexexchange.com",
                        "spotxchange.com",
                        "teads.tv",
                        "3lift.com",
                        "lijit.com",
                        "contextweb.com",
                        "undertone.com",
                        "sonobi.com",
                        "effectivegatecpm.com",
                        "highperformanceformat.com",
                        "topcreativeformat.com",
                        "profitableratecpm.com",
                        "monetag.com",
                        "onclickmega.com",
                        "wayfarerorthodox.com",
                        "adskeeper.com",
                        "nativo.com",
                        "exdynsrv.com",
                        "realsrv.com",
                        "magsrv.com",
                        "tsyndicate.com",
                        "adtng.com",
                        "yllix.com",
                        "ad-maven.com",
                        "admaven.com"
                    )
                    extremeAdDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = false) }
                    bucket.addUrlSubstring("/ad_data_204")
                    bucket.addUrlSubstring("/popunder")
                }
            }

            BlockerCategory.TRACKERS -> {
                // NORMAL: Peter Lowe's Ad & Tracking Server List baseline
                val normalTrackerDomains = listOf(
                    "google-analytics.com",
                    "googletagmanager.com",
                    "connect.facebook.net",
                    "pixel.facebook.com",
                    "analytics.twitter.com",
                    "analytics.tiktok.com",
                    "bat.bing.com",
                    "snap.licdn.com",
                    "sc-static.net",
                    "chartbeat.com",
                    "histats.com",
                    "whos.amung.us",
                    "flurry.com"
                )
                normalTrackerDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = true) }
                listOf("/gtag/js", "/analytics.js").forEach {
                    bucket.addStructuredSubstringRule(
                        SubstringRule(
                            pattern = it,
                            thirdPartyOnly = true,
                            typeMask = BlockerResourceType.SCRIPT.mask or BlockerResourceType.XHR.mask
                        )
                    )
                }

                // HIGH (cumulative: Normal + High): EasyPrivacy baseline
                if (isHighOrAbove) {
                    val highTrackerDomains = listOf(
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
                        "omtrdc.net",
                        "demdex.net",
                        "fullstory.com",
                        "mouseflow.com",
                        "luckyorange.com",
                        "crazyegg.com"
                    )
                    highTrackerDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = true) }
                    listOf("/fbevents.js", "/uwt.js").forEach {
                        bucket.addStructuredSubstringRule(
                            SubstringRule(
                                pattern = it,
                                thirdPartyOnly = true,
                                typeMask = BlockerResourceType.SCRIPT.mask or BlockerResourceType.XHR.mask
                            )
                        )
                    }
                }

                // EXTREME (cumulative: Normal + High + Extreme): Disconnect.me Privacy List baseline
                if (isExtreme) {
                    val extremeTrackerDomains = listOf(
                        "krxd.net",
                        "bluekai.com",
                        "adsymptotic.com",
                        "imrworldwide.com",
                        "rlcdn.com",
                        "liadm.com",
                        "pippio.com",
                        "mathtag.com",
                        "turn.com",
                        "exelator.com",
                        "eyeota.net",
                        "appsflyer.com",
                        "branch.io",
                        "adjust.com",
                        "doubleverify.com",
                        "adsafeprotected.com"
                    )
                    extremeTrackerDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = true) }
                }
            }

            BlockerCategory.MALWARE -> {
                // NORMAL: AdGuard URL Tracking Protection + critical security baseline
                val normalPrivacyDomains = listOf(
                    "malware-check.disconnect.me",
                    "phishing.example.invalid",
                    "testmalware.example.invalid",
                    "awstrack.me",
                    "l.facebook.com",
                    "lm.facebook.com"
                )
                normalPrivacyDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = false) }
                bucket.addUrlSubstring("utm_source=")
                bucket.addUrlSubstring("fbclid=")

                // HIGH (cumulative: Normal + High): Steven Black's Unified Hosts baseline
                if (isHighOrAbove) {
                    val highPrivacyDomains = listOf(
                        "coinhive.com",
                        "coin-hive.com",
                        "authedmine.com",
                        "crypto-loot.com",
                        "cryptoloot.pro",
                        "browsermine.com",
                        "ppoi.org",
                        "statdynamic.com"
                    )
                    highPrivacyDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = false) }
                }

                // EXTREME (cumulative: Normal + High + Extreme): Malware Domain Blocklist baseline
                if (isExtreme) {
                    val extremePrivacyDomains = listOf(
                        "jsecoin.com",
                        "minero.cc",
                        "webminepool.com",
                        "coinerra.com",
                        "minr.pw",
                        "deepminer.net",
                        "coinimp.com",
                        "webmine.pro",
                        "moneroocean.stream",
                        "coinnebula.com"
                    )
                    extremePrivacyDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = false) }
                    bucket.addUrlSubstring("/coinhive.min.js")
                    bucket.addUrlSubstring("/cryptonight.wasm")
                }
            }

            BlockerCategory.POPUPS -> {
                // NORMAL: Fanboy's Annoyance baseline
                val normalPopupDomains = listOf(
                    "popads.net",
                    "popcash.net",
                    "propellerads.com",
                    "adcash.com",
                    "adsterra.com",
                    "exoclick.com"
                )
                normalPopupDomains.forEach {
                    bucket.addDomainRule(it, thirdPartyOnly = false, isPopup = true)
                    bucket.addDomainRule(it, thirdPartyOnly = true, isPopup = false)
                }

                // HIGH (cumulative: Normal + High): uBlock Annoyances baseline
                if (isHighOrAbove) {
                    val highPopupDomains = listOf(
                        "juicyads.com",
                        "clickadu.com",
                        "hilltopads.net",
                        "trafficjunky.net",
                        "pushengage.com",
                        "onclkds.com"
                    )
                    highPopupDomains.forEach {
                        bucket.addDomainRule(it, thirdPartyOnly = false, isPopup = true)
                        bucket.addDomainRule(it, thirdPartyOnly = true, isPopup = false)
                    }
                }

                // EXTREME (cumulative: Normal + High + Extreme): uBlock Origin Main Filter List baseline
                if (isExtreme) {
                    val extremePopupDomains = listOf(
                        "propellerpops.com",
                        "popunderjs.com",
                        "onclickalgo.com",
                        "in-page-push.com",
                        "pushame.com",
                        "notifpush.com"
                    )
                    extremePopupDomains.forEach {
                        bucket.addDomainRule(it, thirdPartyOnly = false, isPopup = true)
                        bucket.addDomainRule(it, thirdPartyOnly = true, isPopup = false)
                    }
                }
            }
        }
        return bucket
    }
}
