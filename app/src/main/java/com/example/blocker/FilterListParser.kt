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
    val cosmeticGenericSelectors: ArrayList<String> = ArrayList()
    val cosmeticDomainSelectors: HashMap<String, ArrayList<String>> = HashMap()
    val trackingQueryParams: HashSet<String> = HashSet()

    private val seenUrlSubstrings: HashSet<String> = HashSet()
    private val seenPopupSubstrings: HashSet<String> = HashSet()
    private val seenExceptionSubstrings: HashSet<String> = HashSet()
    private val seenRuleKeys: HashSet<String> = HashSet()
    private val seenGenericCosmetics: HashSet<String> = HashSet()

    var totalRuleCount: Int = 0
        private set

    @Volatile
    private var isSealed: Boolean = false

    @Volatile
    private var exceptionMatcher: CompactSubstringAutomaton? = null

    @Volatile
    private var popupMatcher: CompactSubstringAutomaton? = null

    @Volatile
    private var urlMatcher: CompactSubstringAutomaton? = null

    @Volatile
    private var ruleMatcher: CompactSubstringAutomaton? = null

    fun sealForRead(): ParsedFilterBucket {
        if (isSealed) return this
        exceptionSubstrings.trimToSize()
        urlSubstrings.trimToSize()
        popupSubstrings.trimToSize()
        substringRules.trimToSize()
        cosmeticGenericSelectors.trimToSize()
        cosmeticDomainSelectors.values.forEach { it.trimToSize() }

        seenUrlSubstrings.clear()
        seenPopupSubstrings.clear()
        seenExceptionSubstrings.clear()
        seenRuleKeys.clear()
        seenGenericCosmetics.clear()

        exceptionMatcher = CompactSubstringAutomaton.build(exceptionSubstrings)
        popupMatcher = CompactSubstringAutomaton.build(popupSubstrings)
        urlMatcher = CompactSubstringAutomaton.build(urlSubstrings)
        ruleMatcher = if (substringRules.size >= CompactSubstringAutomaton.MIN_PATTERNS) {
            CompactSubstringAutomaton.build(substringRules.map { it.pattern })
        } else {
            null
        }
        isSealed = true
        return this
    }

    private fun ensureUnsealedForWrite() {
        if (!isSealed) return
        exceptionMatcher = null
        popupMatcher = null
        urlMatcher = null
        ruleMatcher = null
        seenExceptionSubstrings.addAll(exceptionSubstrings)
        seenUrlSubstrings.addAll(urlSubstrings)
        seenPopupSubstrings.addAll(popupSubstrings)
        substringRules.forEach { rule ->
            seenRuleKeys.add("${rule.pattern}|${rule.thirdPartyOnly}|${rule.typeMask}|${rule.isPopup}|${rule.includeDomains.size}")
        }
        seenGenericCosmetics.addAll(cosmeticGenericSelectors)
        isSealed = false
    }

    fun mergeFrom(other: ParsedFilterBucket) {
        ensureUnsealedForWrite()
        other.allPartyDomains.forEach { d ->
            if (allPartyDomains.size < MAX_DOMAIN_RULES) allPartyDomains.add(d)
        }
        other.thirdPartyDomains.forEach { d ->
            if (thirdPartyDomains.size < MAX_DOMAIN_RULES) thirdPartyDomains.add(d)
        }
        other.popupDomains.forEach { d ->
            if (popupDomains.size < MAX_DOMAIN_RULES) popupDomains.add(d)
        }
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

        other.cosmeticGenericSelectors.forEach { sel ->
            if (cosmeticGenericSelectors.size < MAX_COSMETIC_GENERIC && seenGenericCosmetics.add(sel)) {
                cosmeticGenericSelectors.add(sel)
            }
        }

        other.cosmeticDomainSelectors.forEach { (domain, selectors) ->
            val list = cosmeticDomainSelectors[domain] ?: if (cosmeticDomainSelectors.size < MAX_COSMETIC_DOMAINS) {
                ArrayList<String>(4).also { cosmeticDomainSelectors[domain] = it }
            } else {
                null
            }
            if (list != null) {
                selectors.forEach { sel ->
                    if (list.size < MAX_SELECTORS_PER_DOMAIN && sel !in list) {
                        list.add(sel)
                    }
                }
            }
        }

        other.trackingQueryParams.forEach { param ->
            if (trackingQueryParams.size < MAX_TRACKING_PARAMS) {
                trackingQueryParams.add(param)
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
        ensureUnsealedForWrite()
        val clean = normalizeDomain(domain) ?: return
        val added = when {
            isPopup -> popupDomains.size < MAX_DOMAIN_RULES && popupDomains.add(clean)
            thirdPartyOnly -> thirdPartyDomains.size < MAX_DOMAIN_RULES && thirdPartyDomains.add(clean)
            else -> allPartyDomains.size < MAX_DOMAIN_RULES && allPartyDomains.add(clean)
        }
        if (typeMask != BlockerResourceType.MASK_ALL) {
            val existing = domainTypeMasks[clean]
            domainTypeMasks[clean] = if (existing == null) typeMask else (existing or typeMask)
        } else {
            domainTypeMasks.remove(clean)
        }
        if (added) totalRuleCount++
    }

    fun addExceptionDomain(domain: String) {
        ensureUnsealedForWrite()
        val clean = normalizeDomain(domain) ?: return
        if (exceptionDomains.add(clean)) {
            totalRuleCount++
        }
    }

    fun addExceptionSubstring(pattern: String) {
        ensureUnsealedForWrite()
        val clean = pattern.trim().lowercase(Locale.US)
        if (clean.length < 5) return
        if (exceptionSubstrings.size < MAX_SUBSTRING_RULES && seenExceptionSubstrings.add(clean)) {
            exceptionSubstrings.add(clean)
            totalRuleCount++
        }
    }

    fun addUrlSubstring(pattern: String, isPopup: Boolean = false) {
        ensureUnsealedForWrite()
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
        ensureUnsealedForWrite()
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

    fun addCosmeticSelector(selector: String, domains: List<String> = emptyList()) {
        ensureUnsealedForWrite()
        val clean = selector.trim()
        if (!isSafeCssSelector(clean)) return
        if (domains.isEmpty()) {
            if (cosmeticGenericSelectors.size < MAX_COSMETIC_GENERIC && seenGenericCosmetics.add(clean)) {
                cosmeticGenericSelectors.add(clean)
                totalRuleCount++
            }
            return
        }
        var anyAdded = false
        domains.forEach { rawDomain ->
            if (rawDomain.startsWith("~")) return@forEach
            val cleanDomain = normalizeDomain(rawDomain) ?: return@forEach
            val list = cosmeticDomainSelectors[cleanDomain] ?: if (cosmeticDomainSelectors.size < MAX_COSMETIC_DOMAINS) {
                ArrayList<String>(4).also { cosmeticDomainSelectors[cleanDomain] = it }
            } else {
                null
            }
            if (list != null && list.size < MAX_SELECTORS_PER_DOMAIN && clean !in list) {
                list.add(clean)
                anyAdded = true
            }
        }
        if (anyAdded) totalRuleCount++
    }

    fun addTrackingQueryParam(rawParam: String) {
        ensureUnsealedForWrite()
        val clean = rawParam.trim()
        if (clean.isEmpty() || clean.length > 40) return
        if (clean.startsWith("/") || clean.startsWith("~")) return
        if (!SAFE_QUERY_PARAM_REGEX.matches(clean)) return
        val lower = clean.lowercase(Locale.US)
        if (lower in PROTECTED_QUERY_PARAMS) return
        if (trackingQueryParams.size < MAX_TRACKING_PARAMS && trackingQueryParams.add(clean)) {
            totalRuleCount++
        }
    }

    fun cosmeticSelectorsForHost(pageHost: String, limit: Int = 180): List<String> {
        if (cosmeticGenericSelectors.isEmpty() && cosmeticDomainSelectors.isEmpty()) return emptyList()
        val result = ArrayList<String>(limit.coerceAtMost(400))
        val seen = HashSet<String>()
        if (pageHost.isNotBlank() && cosmeticDomainSelectors.isNotEmpty()) {
            var current = pageHost.lowercase(Locale.US).removePrefix("www.")
            while (current.isNotEmpty()) {
                cosmeticDomainSelectors[current]?.forEach { sel ->
                    if (result.size < limit && seen.add(sel)) {
                        result.add(sel)
                    }
                }
                val dotIdx = current.indexOf('.')
                if (dotIdx < 0 || dotIdx >= current.length - 1) break
                current = current.substring(dotIdx + 1)
            }
        }
        for (i in 0 until cosmeticGenericSelectors.size) {
            if (result.size >= limit) break
            val sel = cosmeticGenericSelectors[i]
            if (seen.add(sel)) result.add(sel)
        }
        return result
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
        val excAc = exceptionMatcher
        if (excAc != null) {
            if (excAc.containsAny(requestUrlLower)) return null
        } else {
            for (i in 0 until exceptionSubstrings.size) {
                if (requestUrlLower.contains(exceptionSubstrings[i])) {
                    return null
                }
            }
        }

        if (isPopupContext) {
            matchesDomainSet(requestHost, popupDomains)?.let { return "||$it^\$popup" }
            val popAc = popupMatcher
            if (popAc != null) {
                val idx = popAc.findLowestIndex(requestUrlLower)
                if (idx >= 0) return popupSubstrings[idx]
            } else {
                for (i in 0 until popupSubstrings.size) {
                    val sub = popupSubstrings[i]
                    if (requestUrlLower.contains(sub)) return sub
                }
            }
        }

        matchesDomainSet(requestHost, allPartyDomains)?.let { matched ->
            val allowedMask = domainTypeMasks[matched] ?: BlockerResourceType.MASK_ALL
            val matchesContext = if (isPopupContext) {
                allowedMask == BlockerResourceType.MASK_ALL
            } else {
                resourceType == BlockerResourceType.OTHER || (allowedMask and resourceType.mask) != 0
            }
            if (matchesContext) {
                return "||$matched^"
            }
        }

        if (isThirdParty) {
            matchesDomainSet(requestHost, thirdPartyDomains)?.let { matched ->
                val allowedMask = domainTypeMasks[matched] ?: BlockerResourceType.MASK_ALL
                val matchesContext = if (isPopupContext) {
                    allowedMask == BlockerResourceType.MASK_ALL
                } else {
                    resourceType == BlockerResourceType.OTHER || (allowedMask and resourceType.mask) != 0
                }
                if (matchesContext) {
                    return "||$matched^\$third-party"
                }
            }
        }

        if (isThirdParty || !isPopupContext) {
            val urlAc = urlMatcher
            if (urlAc != null) {
                val idx = urlAc.findLowestIndex(requestUrlLower)
                if (idx >= 0) return urlSubstrings[idx]
            } else {
                for (i in 0 until urlSubstrings.size) {
                    val sub = urlSubstrings[i]
                    if (requestUrlLower.contains(sub)) return sub
                }
            }
        }

        val ruleAc = ruleMatcher
        if (ruleAc != null) {
            val idx = ruleAc.findLowestMatchingIndex(requestUrlLower) { candidateIdx ->
                matchesRuleContext(
                    rule = substringRules[candidateIdx],
                    pageHost = pageHost,
                    isThirdParty = isThirdParty,
                    resourceType = resourceType,
                    isPopupContext = isPopupContext
                )
            }
            if (idx >= 0) return substringRules[idx].pattern
        } else {
            for (i in 0 until substringRules.size) {
                val rule = substringRules[i]
                if (!matchesRuleContext(rule, pageHost, isThirdParty, resourceType, isPopupContext)) {
                    continue
                }
                if (requestUrlLower.contains(rule.pattern)) {
                    return rule.pattern
                }
            }
        }

        return null
    }

    private fun matchesRuleContext(
        rule: SubstringRule,
        pageHost: String,
        isThirdParty: Boolean,
        resourceType: BlockerResourceType,
        isPopupContext: Boolean
    ): Boolean {
        if (rule.isPopup) {
            if (!isPopupContext) return false
        } else if (isPopupContext) {
            if (!isThirdParty || rule.typeMask != BlockerResourceType.MASK_ALL) return false
        }
        if (rule.thirdPartyOnly && !isThirdParty) return false
        if (!isPopupContext && resourceType != BlockerResourceType.OTHER && (rule.typeMask and resourceType.mask) == 0) {
            return false
        }
        if (rule.includeDomains.isNotEmpty()) {
            if (pageHost.isBlank() || matchesDomainSet(pageHost, rule.includeDomains) == null) {
                return false
            }
        }
        if (rule.excludeDomains.isNotEmpty() && pageHost.isNotBlank()) {
            if (matchesDomainSet(pageHost, rule.excludeDomains) != null) {
                return false
            }
        }
        return true
    }

    companion object {
        private const val MAX_DOMAIN_RULES = 120_000
        private const val MAX_SUBSTRING_RULES = 3_500
        private const val MAX_COSMETIC_GENERIC = 3_000
        private const val MAX_COSMETIC_DOMAINS = 2_000
        private const val MAX_SELECTORS_PER_DOMAIN = 16
        private const val MAX_TRACKING_PARAMS = 500
        private val SAFE_QUERY_PARAM_REGEX = Regex("^[A-Za-z0-9_.-]+$")
        private val PROTECTED_QUERY_PARAMS = setOf(
            "v", "t", "list", "index", "q", "query", "search_query", "p", "page", "id",
            "s", "sort", "tab", "lang", "hl", "gl", "code", "token", "state",
            "url", "u", "target", "next", "redirect", "redirect_uri", "redirect_url",
            "return", "return_to", "returnto", "dest", "destination", "to", "link",
            "continue", "callback", "r", "goto", "eurl", "link_source"
        )

        private fun isSafeCssSelector(selector: String): Boolean {
            if (selector.length < 3 || selector.length > 160) return false
            if (selector.startsWith("+js(") || selector.startsWith("script:")) return false
            val lower = selector.lowercase(Locale.US)
            if (lower.contains(":has(") || lower.contains(":has-text(") ||
                lower.contains(":matches-") || lower.contains(":xpath(") ||
                lower.contains(":upward(") || lower.contains(":remove(") ||
                lower.contains(":-abp-") || lower.contains(":style(") ||
                lower.contains(":nth-ancestor(") || lower.contains(":watch-attr") ||
                lower.contains("{") || lower.contains("}") ||
                lower.contains(";") || lower.contains("<") || lower.contains(">")
            ) {
                return false
            }
            return selector.firstOrNull()?.let { ch ->
                ch == '.' || ch == '#' || ch == '[' || ch.isLetter()
            } == true
        }

        internal val PUBLIC_SECOND_LEVEL_DOMAINS = setOf(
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
            if (clean.contains('<') || clean.contains('>') ||
                clean.contains('"') || clean.contains('\'') ||
                clean.contains('`') || clean.contains('{') ||
                clean.contains('}') || clean.startsWith("href") ||
                clean.startsWith("src=") || clean.startsWith("[")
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

        // Skip WebView-incompatible procedural, scriptlet, and exception cosmetic rules
        if (trimmed.contains("#@#") || trimmed.contains("#?#") ||
            trimmed.contains("#$#") || trimmed.contains("#@$#")
        ) {
            return
        }

        // Parse standard CSS element-hiding cosmetic rules (e.g., ##.cookie-banner or site.com##.ad-overlay)
        val cosmeticIdx = trimmed.indexOf("##")
        if (cosmeticIdx >= 0) {
            val domainsPart = trimmed.substring(0, cosmeticIdx).trim()
            val selectorPart = trimmed.substring(cosmeticIdx + 2).trim()
            if (selectorPart.isNotEmpty() && !selectorPart.startsWith("+js(")) {
                val domains = if (domainsPart.isEmpty()) {
                    emptyList()
                } else {
                    domainsPart.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                }
                bucket.addCosmeticSelector(selectorPart, domains)
            }
            return
        }

        // Hosts-file format (e.g., Peter Lowe / Disconnect / Hosts: "0.0.0.0 bad.domain", "127.0.0.1 bad.domain", "::1 bad.domain")
        if (trimmed.startsWith("0.0.0.0 ") || trimmed.startsWith("127.0.0.1 ") ||
            trimmed.startsWith("0.0.0.0\t") || trimmed.startsWith("127.0.0.1\t") ||
            trimmed.startsWith("::1 ") || trimmed.startsWith("::1\t")
        ) {
            val withoutComment = trimmed.substringBefore('#').trim()
            val parts = withoutComment.split(WHITESPACE_REGEX)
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

            // Never whitelist domains globally for cosmetic-only, $badfilter, $removeparam,
            // site-scoped domain=, party-scoped (~third-party/~3p/first-party/1p), or
            // resource-type-scoped exceptions (they must not disable third-party blocking everywhere).
            val isScopedOrUnsupportedException = exOptions.any { opt ->
                opt == "badfilter" || opt == "elemhide" || opt == "generichide" || opt == "specifichide" ||
                    opt == "ehide" || opt == "ghide" || opt == "shide" ||
                    opt == "removeparam" || opt.startsWith("removeparam=") ||
                    opt == "csp" || opt.startsWith("csp=") ||
                    opt == "~third-party" || opt == "~3p" || opt == "first-party" || opt == "1p" ||
                    opt == "script" || opt == "image" || opt == "xmlhttprequest" || opt == "xhr" ||
                    opt == "media" || opt == "stylesheet" || opt == "subdocument" || opt == "popup" ||
                    opt == "document" || opt == "font" || opt == "object" || opt == "ping" ||
                    opt == "websocket" ||
                    opt.startsWith("domain=")
            }
            if (isScopedOrUnsupportedException) return

            // Ignore malformed exceptions like "@@://googleadservices.com^|"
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
                    val lowerClean = clean.lowercase(Locale.US)
                    val isBroadCoreAdException = lowerClean.contains("googlesyndication.com") ||
                        lowerClean.contains("googleadservices.com") ||
                        lowerClean.contains("doubleclick.net") ||
                        lowerClean.contains("amazon-adsystem.com") ||
                        lowerClean.contains("media.net") ||
                        lowerClean.contains("adcolony.com")
                    if (clean.length >= 6 && (!isBroadCoreAdException || (clean.length >= 40 && clean.contains("?")))) {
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
        val rawOptionsPart = if (dollarIdx >= 0) trimmed.substring(dollarIdx + 1) else ""
        val optionsPart = rawOptionsPart.lowercase(Locale.US)

        // Extract literal $removeparam=<name> tracking query params for WebView URL Cleaning (AdGuard URL Tracking filters/17.txt)
        if (optionsPart.contains("removeparam=")) {
            if (patternPart.isEmpty() || patternPart == "*" || patternPart == "||*" || patternPart == "|http") {
                rawOptionsPart.split(',').forEach { rawOpt ->
                    val opt = rawOpt.trim()
                    if (opt.startsWith("removeparam=", ignoreCase = true)) {
                        val paramName = opt.substringAfter("=")
                        bucket.addTrackingQueryParam(paramName)
                    }
                }
            }
            return
        }

        // Ignore modifiers unsupported by Android WebView
        if (optionsPart.contains("badfilter") || optionsPart.contains("removeparam") || optionsPart.contains("csp=")) return

        var isThirdParty = false
        var isFirstPartyOnly = false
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
                        opt.startsWith("to=") ||
                        opt.startsWith("method=") || opt.startsWith("denyallow=") ||
                        opt.startsWith("permissions=") ||
                        opt == "empty" || opt == "mp4" ||
                        opt == "websocket" ||
                        opt == "inline-script" || opt == "inline-font" -> {
                        hasUnsupportedModifier = true
                    }
                    opt == "third-party" || opt == "3p" -> isThirdParty = true
                    opt == "~third-party" || opt == "~3p" || opt == "first-party" || opt == "1p" -> isFirstPartyOnly = true
                    opt == "popup" || opt == "popunder" -> isPopup = true
                    opt == "document" || opt == "doc" || opt == "all" -> hasDocumentOrAll = true
                    opt == "script" -> {
                        hasExplicitType = true
                        typeMask = typeMask or BlockerResourceType.SCRIPT.mask
                    }
                    opt == "xmlhttprequest" || opt == "xhr" || opt == "fetch" || opt == "ping" -> {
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
                    opt.startsWith("domain=") || opt.startsWith("from=") -> {
                        val rawDomains = if (opt.startsWith("from=")) {
                            opt.removePrefix("from=")
                        } else {
                            opt.removePrefix("domain=")
                        }
                        rawDomains.split('|').forEach { d ->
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

        // Single-pipe scheme-anchored rules (e.g. |https://ads.example/script.js or |http://ad.example/)
        if (patternPart.startsWith("|") && !patternPart.startsWith("||")) {
            val anchored = patternPart.removePrefix("|").replace("^", "").replace("*", "").trim().lowercase(Locale.US)
            if ((anchored.startsWith("http://") || anchored.startsWith("https://")) && anchored.length >= 12) {
                bucket.addStructuredSubstringRule(
                    SubstringRule(
                        pattern = anchored,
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

        // Generic URL path/substring rule (e.g. /pagead/*, /adservice., /gtag/js)
        if (!patternPart.startsWith("|")) {
            val clean = patternPart.replace("^", "").replace("*", "").trim().lowercase(Locale.US)
            val minLen = if (clean.startsWith("/")) 7 else 8
            if (clean.length >= minLen && (clean.contains('/') || clean.contains('.'))) {
                val forceThirdParty = !isFirstPartyOnly &&
                    clean.startsWith("/") &&
                    UNAMBIGUOUS_FIRST_PARTY_AD_PATHS.none { clean.startsWith(it) }
                bucket.addStructuredSubstringRule(
                    SubstringRule(
                        pattern = clean,
                        thirdPartyOnly = isThirdParty || forceThirdParty,
                        typeMask = effectiveMask,
                        includeDomains = includeDomains,
                        excludeDomains = excludeDomains,
                        isPopup = isPopup
                    )
                )
            }
        }
    }

    private val UNAMBIGUOUS_FIRST_PARTY_AD_PATHS = listOf(
        "/pagead/",
        "/adsbygoogle",
        "/gpt/pubads_impl",
        "/pubads_impl",
        "/show_ads.js",
        "/adservice.",
        "/adserver/",
        "/banner_ads/",
        "/ads/prebid",
        "/partner-taboola-",
        "/taboola-footer",
        "/adblock-detect",
        "/popunder",
        "/pop_under",
        "/pop-under"
    )

    private val WHITESPACE_REGEX = Regex("\\s+")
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
        val raw = url.trim()
        if (raw.isEmpty()) return ""
        val isHttps = raw.regionMatches(0, "https://", 0, 8, ignoreCase = true)
        val isHttp = !isHttps && raw.regionMatches(0, "http://", 0, 7, ignoreCase = true)
        if (isHttps || isHttp) {
            val authStart = if (isHttps) 8 else 7
            var authEnd = raw.length
            var hasUserInfoOrBracket = false
            for (i in authStart until raw.length) {
                val c = raw[i]
                if (c == '/' || c == '?' || c == '#') {
                    authEnd = i
                    break
                } else if (c == '@' || c == '[') {
                    hasUserInfoOrBracket = true
                }
            }
            if (!hasUserInfoOrBracket && authEnd > authStart) {
                var hostEnd = authEnd
                for (i in authStart until authEnd) {
                    if (raw[i] == ':') {
                        hostEnd = i
                        break
                    }
                }
                while (hostEnd > authStart && raw[hostEnd - 1] == '.') {
                    hostEnd--
                }
                if (hostEnd > authStart) {
                    val start = if (hostEnd - authStart > 4 && raw.regionMatches(authStart, "www.", 0, 4, ignoreCase = true)) {
                        authStart + 4
                    } else {
                        authStart
                    }
                    return raw.substring(start, hostEnd).lowercase(Locale.US)
                }
            }
        }
        return try {
            val host = Uri.parse(raw).host?.lowercase(Locale.US)?.trimEnd('.')
            if (!host.isNullOrBlank()) {
                host.removePrefix("www.")
            } else {
                extractHostFallback(raw)
            }
        } catch (_: Exception) {
            extractHostFallback(raw)
        }
    }

    private fun extractHostFallback(url: String): String {
        val noScheme = url.substringAfter("://", url)
        val authority = noScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val hostPort = authority.substringAfter('@')
        return hostPort.substringBefore(':').lowercase(Locale.US).trimEnd('.').removePrefix("www.")
    }

    /**
     * Checks if requestHost is third-party relative to pageHost using eTLD+1 heuristic.
     */
    fun isThirdPartyRequest(requestHost: String, pageHost: String): Boolean {
        if (pageHost.isBlank() || requestHost.isBlank()) return false
        if (requestHost == pageHost) return false
        val reqStart = rootDomainStartIndex(requestHost)
        val pageStart = rootDomainStartIndex(pageHost)
        val reqLen = requestHost.length - reqStart
        val pageLen = pageHost.length - pageStart
        if (reqLen != pageLen) return true
        return !requestHost.regionMatches(reqStart, pageHost, pageStart, reqLen, ignoreCase = true)
    }

    private fun rootDomainStartIndex(host: String): Int {
        val lastDot = host.lastIndexOf('.')
        if (lastDot <= 0) return 0
        val prevDot = host.lastIndexOf('.', lastDot - 1)
        if (prevDot < 0) return 0
        val twoLabelSuffix = host.substring(prevDot + 1).lowercase(Locale.US)
        if (twoLabelSuffix in ParsedFilterBucket.PUBLIC_SECOND_LEVEL_DOMAINS) {
            val thirdDot = host.lastIndexOf('.', prevDot - 1)
            return if (thirdDot < 0) 0 else thirdDot + 1
        }
        return prevDot + 1
    }
}

private class CompactSubstringAutomaton private constructor(
    private val rootAscii: IntArray,
    private val nodeEdgeStart: IntArray,
    private val nodeEdgeCount: IntArray,
    private val edgeChars: CharArray,
    private val edgeTargets: IntArray,
    private val fail: IntArray,
    val dictFail: IntArray,
    val outHead: IntArray,
    val outPatternIdx: IntArray,
    val outNext: IntArray
) {
    private fun findChildRaw(node: Int, ch: Char): Int {
        val start = nodeEdgeStart[node]
        val count = nodeEdgeCount[node]
        if (count == 0) return -1
        if (count <= 4) {
            val end = start + count
            for (i in start until end) {
                if (edgeChars[i] == ch) return edgeTargets[i]
            }
            return -1
        }
        var lo = start
        var hi = start + count - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val mc = edgeChars[mid]
            if (mc == ch) return edgeTargets[mid]
            if (mc < ch) lo = mid + 1 else hi = mid - 1
        }
        return -1
    }

    fun step(state: Int, ch: Char): Int {
        if (state == 0) {
            if (ch.code < 128) return rootAscii[ch.code]
            val child = findChildRaw(0, ch)
            return if (child >= 0) child else 0
        }
        var cur = state
        while (cur != 0) {
            val child = findChildRaw(cur, ch)
            if (child >= 0) return child
            cur = fail[cur]
        }
        if (ch.code < 128) return rootAscii[ch.code]
        val rootChild = findChildRaw(0, ch)
        return if (rootChild >= 0) rootChild else 0
    }

    fun containsAny(text: String): Boolean {
        var state = 0
        val len = text.length
        for (i in 0 until len) {
            state = step(state, text[i])
            if (outHead[state] != -1 || dictFail[state] != -1) {
                return true
            }
        }
        return false
    }

    fun findLowestIndex(text: String): Int {
        var best = Int.MAX_VALUE
        var state = 0
        val len = text.length
        for (i in 0 until len) {
            state = step(state, text[i])
            var u = if (outHead[state] != -1) state else dictFail[state]
            while (u != -1) {
                var e = outHead[u]
                while (e != -1) {
                    val idx = outPatternIdx[e]
                    if (idx < best) {
                        best = idx
                        if (best == 0) return 0
                    }
                    e = outNext[e]
                }
                u = dictFail[u]
            }
        }
        return if (best == Int.MAX_VALUE) -1 else best
    }

    inline fun findLowestMatchingIndex(text: String, predicate: (Int) -> Boolean): Int {
        var best = Int.MAX_VALUE
        var state = 0
        val len = text.length
        for (i in 0 until len) {
            state = step(state, text[i])
            var u = if (outHead[state] != -1) state else dictFail[state]
            while (u != -1) {
                var e = outHead[u]
                while (e != -1) {
                    val idx = outPatternIdx[e]
                    if (idx < best && predicate(idx)) {
                        best = idx
                        if (best == 0) return 0
                    }
                    e = outNext[e]
                }
                u = dictFail[u]
            }
        }
        return if (best == Int.MAX_VALUE) -1 else best
    }

    companion object {
        const val MIN_PATTERNS = 8

        fun build(patterns: List<String>): CompactSubstringAutomaton? {
            if (patterns.size < MIN_PATTERNS) return null
            var estNodes = 1
            for (i in 0 until patterns.size) {
                estNodes += patterns[i].length
            }
            val initCap = estNodes.coerceIn(64, 65536)

            var headEdge = IntArray(initCap) { -1 }
            var nodeOutHead = IntArray(initCap) { -1 }
            var edgeCh = CharArray(initCap)
            var edgeNext = IntArray(initCap)
            var edgeTo = IntArray(initCap)
            var outPat = IntArray(patterns.size + 16)
            var outNxt = IntArray(patterns.size + 16)
            var nodeCount = 1
            var edgeCount = 0
            var outCount = 0

            fun ensureNodeCap(needed: Int) {
                if (needed <= headEdge.size) return
                val newCap = maxOf(needed, headEdge.size * 2)
                val prevSize = headEdge.size
                headEdge = headEdge.copyOf(newCap).apply { fill(-1, prevSize, newCap) }
                nodeOutHead = nodeOutHead.copyOf(newCap).apply { fill(-1, prevSize, newCap) }
            }

            fun ensureEdgeCap(needed: Int) {
                if (needed <= edgeCh.size) return
                val newCap = maxOf(needed, edgeCh.size * 2)
                edgeCh = edgeCh.copyOf(newCap)
                edgeNext = edgeNext.copyOf(newCap)
                edgeTo = edgeTo.copyOf(newCap)
            }

            fun ensureOutCap(needed: Int) {
                if (needed <= outPat.size) return
                val newCap = maxOf(needed, outPat.size * 2)
                outPat = outPat.copyOf(newCap)
                outNxt = outNxt.copyOf(newCap)
            }

            for (patIdx in 0 until patterns.size) {
                val pat = patterns[patIdx]
                if (pat.isEmpty()) continue
                var cur = 0
                for (cIdx in 0 until pat.length) {
                    val ch = pat[cIdx]
                    var found = -1
                    var e = headEdge[cur]
                    while (e != -1) {
                        if (edgeCh[e] == ch) {
                            found = edgeTo[e]
                            break
                        }
                        e = edgeNext[e]
                    }
                    if (found == -1) {
                        val nextNode = nodeCount++
                        ensureNodeCap(nodeCount)
                        val eIdx = edgeCount++
                        ensureEdgeCap(edgeCount)
                        edgeCh[eIdx] = ch
                        edgeTo[eIdx] = nextNode
                        edgeNext[eIdx] = headEdge[cur]
                        headEdge[cur] = eIdx
                        cur = nextNode
                    } else {
                        cur = found
                    }
                }
                val oIdx = outCount++
                ensureOutCap(outCount)
                outPat[oIdx] = patIdx
                outNxt[oIdx] = nodeOutHead[cur]
                nodeOutHead[cur] = oIdx
            }

            val nodeEdgeStart = IntArray(nodeCount)
            val nodeEdgeCount = IntArray(nodeCount)
            val flatEdgeChars = CharArray(edgeCount)
            val flatEdgeTargets = IntArray(edgeCount)
            val rootAscii = IntArray(128)
            var cursor = 0
            for (n in 0 until nodeCount) {
                nodeEdgeStart[n] = cursor
                var cnt = 0
                var e = headEdge[n]
                while (e != -1) {
                    flatEdgeChars[cursor + cnt] = edgeCh[e]
                    flatEdgeTargets[cursor + cnt] = edgeTo[e]
                    cnt++
                    e = edgeNext[e]
                }
                nodeEdgeCount[n] = cnt
                if (cnt > 1) {
                    val end = cursor + cnt
                    for (i in cursor + 1 until end) {
                        val keyChar = flatEdgeChars[i]
                        val keyTarget = flatEdgeTargets[i]
                        var j = i - 1
                        while (j >= cursor && flatEdgeChars[j] > keyChar) {
                            flatEdgeChars[j + 1] = flatEdgeChars[j]
                            flatEdgeTargets[j + 1] = flatEdgeTargets[j]
                            j--
                        }
                        flatEdgeChars[j + 1] = keyChar
                        flatEdgeTargets[j + 1] = keyTarget
                    }
                }
                if (n == 0) {
                    for (i in cursor until cursor + cnt) {
                        val code = flatEdgeChars[i].code
                        if (code < 128) {
                            rootAscii[code] = flatEdgeTargets[i]
                        }
                    }
                }
                cursor += cnt
            }

            val finalOutHead = nodeOutHead.copyOf(nodeCount)
            val finalOutPat = outPat.copyOf(outCount)
            val finalOutNext = outNxt.copyOf(outCount)
            val fail = IntArray(nodeCount)
            val dictFail = IntArray(nodeCount) { -1 }

            val queue = IntArray(nodeCount)
            var qHead = 0
            var qTail = 0

            val rStart = nodeEdgeStart[0]
            val rEnd = rStart + nodeEdgeCount[0]
            for (i in rStart until rEnd) {
                val child = flatEdgeTargets[i]
                fail[child] = 0
                dictFail[child] = -1
                queue[qTail++] = child
            }

            fun findSortedChild(node: Int, ch: Char): Int {
                if (node == 0 && ch.code < 128) {
                    val v = rootAscii[ch.code]
                    return if (v != 0) v else -1
                }
                val start = nodeEdgeStart[node]
                val count = nodeEdgeCount[node]
                if (count == 0) return -1
                if (count <= 4) {
                    val end = start + count
                    for (i in start until end) {
                        if (flatEdgeChars[i] == ch) return flatEdgeTargets[i]
                    }
                    return -1
                }
                var lo = start
                var hi = start + count - 1
                while (lo <= hi) {
                    val mid = (lo + hi) ushr 1
                    val mc = flatEdgeChars[mid]
                    if (mc == ch) return flatEdgeTargets[mid]
                    if (mc < ch) lo = mid + 1 else hi = mid - 1
                }
                return -1
            }

            while (qHead < qTail) {
                val u = queue[qHead++]
                val start = nodeEdgeStart[u]
                val end = start + nodeEdgeCount[u]
                for (i in start until end) {
                    val ch = flatEdgeChars[i]
                    val v = flatEdgeTargets[i]
                    var f = fail[u]
                    var target = findSortedChild(f, ch)
                    while (f != 0 && target == -1) {
                        f = fail[f]
                        target = findSortedChild(f, ch)
                    }
                    val resolvedFail = if (target >= 0) target else 0
                    fail[v] = resolvedFail
                    dictFail[v] = if (finalOutHead[resolvedFail] != -1) resolvedFail else dictFail[resolvedFail]
                    queue[qTail++] = v
                }
            }

            return CompactSubstringAutomaton(
                rootAscii = rootAscii,
                nodeEdgeStart = nodeEdgeStart,
                nodeEdgeCount = nodeEdgeCount,
                edgeChars = flatEdgeChars,
                edgeTargets = flatEdgeTargets,
                fail = fail,
                dictFail = dictFail,
                outHead = finalOutHead,
                outPatternIdx = finalOutPat,
                outNext = finalOutNext
            )
        }
    }
}

object BuiltInBaselineFilters {

    fun buildBaseline(category: BlockerCategory, adMode: AdBlockerMode = AdBlockerMode.NORMAL): ParsedFilterBucket {
        val bucket = ParsedFilterBucket()

        when (category) {
            BlockerCategory.ADS -> {
                // Core major, SSP, header-bidding, and mobile ad networks (Lite: 85%–90%)
                val liteAdDomains = listOf(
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
                    "indexexchange.com",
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
                    "smaato.net",
                    "smartadserver.com",
                    "casalemedia.com",
                    "bidswitch.net",
                    "yieldmo.com",
                    "sharethrough.com",
                    "triplelift.com",
                    "3lift.com",
                    "teads.tv",
                    "spotxchange.com",
                    "lijit.com",
                    "contextweb.com",
                    "undertone.com",
                    "sonobi.com",
                    "sovrn.com",
                    "gumgum.com",
                    "primis.tech",
                    "connatix.com",
                    "yieldlab.net",
                    "improvedigital.com",
                    "adtech.de",
                    "adtechus.com",
                    "adtrafficquality.google",
                    // Additional curated EasyList / AdGuard / uBlock core exchanges & verification
                    "equativ.com",
                    "sascdn.com",
                    "doubleverify.com",
                    "adsafeprotected.com",
                    "iasds01.com",
                    "onetag-sys.com",
                    "nextmillennium.io",
                    "risecodes.com",
                    "kueezrtb.com",
                    "missena.io",
                    "publift.com",
                    "fuseplatform.net",
                    "htlbid.com",
                    "nitropay.com",
                    "cafemedia.com",
                    "refinery89.com",
                    "yieldlift.com",
                    "adplay.io",
                    "andbeyond.media",
                    "confiant-integrations.net",
                    "geoedge.be",
                    "ad-score.com",
                    // Curated EasyList / uBlock / AdGuard ad buckets & regional/social ad endpoints
                    "adtago.s3.amazonaws.com",
                    "analyticsengine.s3.amazonaws.com",
                    "advice-ads.s3.amazonaws.com",
                    "advertising-api-eu.amazon.com",
                    "aan.amazon.com",
                    "ads.pinterest.com",
                    "ads.youtube.com",
                    "ads-api.tiktok.com",
                    "ads-sg.tiktok.com",
                    "business-api.tiktok.com",
                    "partnerads.ysm.yahoo.com",
                    "gemini.yahoo.com",
                    "adtech.yahooinc.com",
                    "adfox.yandex.ru",
                    "offerwall.yandex.net",
                    "samsungads.com",
                    "an.facebook.com"
                )
                // Additional native, content-recommendation, and publisher networks (Normal: 90%–95%)
                val normalExtraAdDomains = listOf(
                    "mgid.com",
                    "revcontent.com",
                    "zergnet.com",
                    "fundingchoicesmessages.google.com",
                    "bidgear.com",
                    "a-ads.com",
                    "acscdn.com",
                    "adskeeper.com",
                    "nativo.com",
                    "adblade.com",
                    "adpushup.com",
                    "ezoic.net",
                    "ezoic.com",
                    "mediavine.com",
                    "adthrive.com",
                    "raptive.com",
                    "freestar.com",
                    "playwire.com",
                    "snigelweb.com",
                    "venatusmedia.com",
                    "setupad.com",
                    "optad360.com",
                    "aniview.com",
                    "springserve.com",
                    "lkqd.net",
                    "vidible.tv",
                    "tremorhub.com",
                    "stickyadstv.com",
                    "smartclip.net",
                    "flashtalking.com",
                    "innovid.com",
                    "celtra.com",
                    "sizmek.com",
                    "tribalfusion.com",
                    "conversantmedia.com",
                    "valueclick.com",
                    "chitika.com",
                    "infolinks.com",
                    "kontera.com",
                    "vibrantmedia.com",
                    // Additional curated EasyList / AdGuard publisher, native, anti-adblock & regional networks
                    "ezodn.com",
                    "aditude.io",
                    "aditude.cloud",
                    "dianomi.com",
                    "playbuzz.com",
                    "ex.co",
                    "minute.ly",
                    "vidazoo.com",
                    "adtarget.com",
                    "adsterra.com",
                    "colombiaonline.com",
                    "clmbtech.com",
                    "tilanalytics.com",
                    "jioads.akamaized.net",
                    "mercury.akamaized.net",
                    "izooto.com",
                    "webpushs.com",
                    "pushcrew.com",
                    "pushnami.com",
                    "blockthrough.com",
                    "getadmiral.com",
                    "admiral.com",
                    "adligature.com",
                    "clean.gg",
                    "buysellads.net",
                    "carbonads.net",
                    "bsa-optimize.com"
                )
                // Aggressive CPM, popunder, streaming & regional networks (High: 95%–99%)
                val highExtraAdDomains = listOf(
                    "effectivegatecpm.com",
                    "highperformanceformat.com",
                    "topcreativeformat.com",
                    "profitableratecpm.com",
                    "monetag.com",
                    "onclickmega.com",
                    "wayfarerorthodox.com",
                    "exdynsrv.com",
                    "realsrv.com",
                    "magsrv.com",
                    "tsyndicate.com",
                    "adtng.com",
                    "yllix.com",
                    "ad-maven.com",
                    "admaven.com",
                    "adxpansion.com",
                    "plugrush.com",
                    "ero-advertising.com",
                    "clicksor.com",
                    "adversal.com",
                    "cpmstar.com",
                    "galaksion.com",
                    "evadav.com",
                    "richads.com",
                    "richpush.co",
                    "kadam.net",
                    "rollerads.com",
                    "trafficstars.com",
                    "exosrv.com",
                    "syndication.exdynsrv.com",
                    "adskeeper.co.uk",
                    "mgid.org",
                    "adsterra.org",
                    "adcash.net",
                    "bidswitch.com",
                    "acint.net",
                    "adfox.ru",
                    "an.yandex.ru",
                    "ssp.rambler.ru",
                    "adhigh.net",
                    "admixer.net",
                    "adtarget.me",
                    "adtrue.com",
                    "adnow.com",
                    "bidr.io",
                    "c1exchange.com",
                    "districtm.io",
                    "emxdgt.com",
                    "getpublica.com",
                    "loopme.com",
                    "magnite.com",
                    "openads.org",
                    "pubgenius.io",
                    "rhythmone.com",
                    "rtbhouse.com",
                    "seedtag.com",
                    "smilewanted.com",
                    "sortable.com",
                    "unruly.co",
                    "vdo.ai",
                    "yieldbird.com",
                    "zemanta.net",
                    // Rotating Adsterra / Monetag / Propeller / ExoClick / push / streaming ad domains
                    "highcpmgate.com",
                    "highcpmrevenuenetwork.com",
                    "highrevenuegate.com",
                    "effectivecpmrate.com",
                    "revenuecpmgate.com",
                    "cpmrevenuegate.com",
                    "profitabledisplaynetwork.com",
                    "profitablegatecpm.com",
                    "highperformancecpmgate.com",
                    "profitableratecpmnetwork.com",
                    "profitablecreativeformat.com",
                    "effectiveperformanceformat.com",
                    "topqualitylink.com",
                    "gizokraijaw.net",
                    "dolohen.com",
                    "al5sm.com",
                    "nap5k.com",
                    "groleegni.net",
                    "propu.sh",
                    "pushwhy.com",
                    "d3iz6lralvg779.cloudfront.net",
                    "onclkds.com",
                    "onclickperformance.com",
                    "onclickmax.com",
                    "onclicksuper.com",
                    "onclickalgo.com",
                    "pemsrv.com",
                    "exoclick.com",
                    "adcash.com",
                    "adoperator.com",
                    "clickadu.com",
                    "hilltopads.net",
                    "hilltopads.com",
                    "popads.net",
                    "popcash.net",
                    "propellerads.com",
                    "in-page-push.com",
                    "pushame.com",
                    "notifpush.com",
                    "juicyads.com",
                    "trafficjunky.net",
                    "adsterra.net"
                )

                val liteUrlPatterns = listOf(
                    "/pagead/",
                    "/pagead/managed/js/",
                    "/ads/prebid",
                    "/adserver/",
                    "/banner_ads/",
                    "/gpt.js",
                    "/gpt/pubads_impl",
                    "/pubads_impl",
                    "/adsbygoogle",
                    "/show_ads.js",
                    "/adservice.",
                    "/safeframe/",
                    "/gampad/ads",
                    "/pcs/activeview",
                    "s.yimg.com/rq/darla"
                )
                val normalExtraUrlPatterns = listOf(
                    "/prebid.js",
                    "/prebid-",
                    "/pbjs",
                    "/openrtb",
                    "/hbopenbid",
                    "/header-bidding",
                    "/admanager/",
                    "/adsense/",
                    "/native-ad",
                    "/nativeads/",
                    "/sponsor-widget",
                    "/sponsor_",
                    "/sponsored_",
                    "/in-article-ad",
                    "/sticky-ad",
                    "/outstream",
                    "/instream/ad_status.js",
                    "/ads_iframe",
                    "/adframe",
                    "/dfp/",
                    "/adunit/",
                    "/ad-unit/",
                    "/banner-ad"
                )
                val highExtraUrlPatterns = listOf(
                    "/popunder",
                    "/pop_under",
                    "/pop-under",
                    "/aclib",
                    "/adblock-detect",
                    "/anti-adblock",
                    "/blockadblock",
                    "/vast.xml",
                    "/vpaid/",
                    "/afu.php",
                    "/invoke.js",
                    "/interstitial",
                    "/floating-ad",
                    "/ad-banner/",
                    "/adclick",
                    "/adserve",
                    "/adview",
                    "/adv.js",
                    "/ads.php",
                    "/ad.php",
                    "/ads.json",
                    "/directlink",
                    "/smartlink",
                    "/in-page-push",
                    "/ad-slot"
                )

                val liteSelectors = listOf(
                    "ins.adsbygoogle",
                    ".adsbygoogle",
                    "[data-ad-slot]",
                    "[data-ad-client]",
                    "[data-ad-unit]",
                    "[data-google-query-id]",
                    "[id^=\"div-gpt-ad\"]",
                    "[id^=\"google_ads_iframe\"]",
                    "iframe[id^=\"aswift_\"]",
                    "iframe[src*=\"googlesyndication\"]",
                    "iframe[src*=\"doubleclick\"]",
                    "iframe[src*=\"safeframe\"]",
                    "[aria-label=\"Advertisement\"]",
                    "amp-ad",
                    "amp-sticky-ad",
                    "amp-auto-ads",
                    ".ad-banner",
                    ".advertisement",
                    ".ad-container",
                    ".ad-slot",
                    ".ad-unit",
                    ".sponsored-ad",
                    ".adsbox",
                    ".ad-placeholder",
                    ".ad-label",
                    ".ad-section"
                )
                val normalExtraSelectors = listOf(
                    ".ad-wrapper",
                    ".ad-box",
                    ".ad-leaderboard",
                    ".ad-sidebar",
                    ".sticky-ad",
                    ".taboola-widget",
                    ".taboola-placeholder",
                    ".trc_related_container",
                    ".trc_rbox_container",
                    ".mgid-widget",
                    ".mgid-container",
                    ".outbrain-widget",
                    ".OUTBRAIN",
                    ".ob-widget",
                    ".revcontent-widget",
                    ".native-ad",
                    "amp-embed[type=\"outbrain\"]",
                    "amp-embed[type=\"taboola\"]",
                    "amp-embed[type=\"mgid\"]",
                    "amp-embed[type=\"revcontent\"]",
                    ".ad-slot-wrapper",
                    ".ad-leaderboard-wrap",
                    ".sponsored-post",
                    ".sponsored-card",
                    ".dfp-ad",
                    ".gpt-ad",
                    ".adhesion-ad",
                    ".adthrive-ad",
                    ".mediavine-ad",
                    ".ezoic-ad"
                )
                val highExtraSelectors = listOf(
                    ".interstitial-ad",
                    ".ad-interstitial",
                    ".floating-ad",
                    ".anchor-ad",
                    ".bottom-ad",
                    ".top-ad-banner",
                    ".sticky-bottom-ad",
                    ".sticky-footer-ad",
                    ".mobile-sticky-ad",
                    ".in-content-ad",
                    ".between-post-ad",
                    ".mid-article-ad",
                    ".sponsored-content",
                    ".adskeeper-widget",
                    ".video-ad-overlay",
                    ".pop-under-overlay",
                    "iframe[src*=\"adsterra\"]",
                    "iframe[src*=\"exoclick\"]",
                    "iframe[src*=\"magsrv\"]",
                    "iframe[src*=\"realsrv\"]",
                    "iframe[src*=\"pemsrv\"]",
                    "iframe[src*=\"effectivegatecpm\"]",
                    "iframe[src*=\"highperformanceformat\"]",
                    "iframe[src*=\"profitableratecpm\"]",
                    "iframe[src*=\"mgid\"]",
                    "iframe[src*=\"revcontent\"]",
                    "iframe[src*=\"propellerads\"]",
                    "iframe[src*=\"monetag\"]",
                    "iframe[src*=\"hilltopads\"]"
                )

                when (adMode) {
                    AdBlockerMode.LITE -> {
                        // Diamond Ads Lite (85%–90% ads): Core, SSP, header-bidding & mobile ad networks + first-party unambiguous ad endpoints
                        liteAdDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = true) }
                        liteUrlPatterns.forEach { bucket.addUrlSubstring(it) }
                        liteSelectors.forEach { bucket.addCosmeticSelector(it) }
                    }

                    AdBlockerMode.NORMAL -> {
                        // Diamond Ads Normal (90%–95% ads): Lite + native, content-rec & publisher networks
                        (liteAdDomains + normalExtraAdDomains).forEach {
                            bucket.addDomainRule(it, thirdPartyOnly = false)
                        }
                        (liteUrlPatterns + normalExtraUrlPatterns).forEach {
                            bucket.addUrlSubstring(it)
                        }
                        (liteSelectors + normalExtraSelectors).forEach {
                            bucket.addCosmeticSelector(it)
                        }
                    }

                    AdBlockerMode.HIGH -> {
                        // Diamond Ads High (95%–99% ads): Normal + aggressive CPM, popunder & streaming networks
                        (liteAdDomains + normalExtraAdDomains + highExtraAdDomains).forEach {
                            bucket.addDomainRule(it, thirdPartyOnly = false)
                        }
                        (liteUrlPatterns + normalExtraUrlPatterns).forEach {
                            bucket.addUrlSubstring(it)
                        }
                        highExtraUrlPatterns.forEach {
                            if (it == "/popunder" || it == "/pop_under" || it == "/pop-under" || it == "/aclib") {
                                bucket.addUrlSubstring(it)
                            } else {
                                bucket.addStructuredSubstringRule(
                                    SubstringRule(pattern = it, thirdPartyOnly = true)
                                )
                            }
                        }
                        (liteSelectors + normalExtraSelectors + highExtraSelectors).forEach {
                            bucket.addCosmeticSelector(it)
                        }
                    }
                }
            }

            BlockerCategory.TRACKERS -> {
                // Diamond Tracker Filter: analytics, telemetry, session-replay, attribution, CNAME-cloaking, beacons & fingerprinting
                val diamondTrackerDomains = listOf(
                    "google-analytics.com",
                    "analytics.google.com",
                    "region1.google-analytics.com",
                    "ssl.google-analytics.com",
                    "googletagmanager.com",
                    "connect.facebook.net",
                    "pixel.facebook.com",
                    "tr.facebook.com",
                    "analytics.twitter.com",
                    "ads-api.twitter.com",
                    "static.ads-twitter.com",
                    "analytics.tiktok.com",
                    "bat.bing.com",
                    "c.bing.com",
                    "snap.licdn.com",
                    "px.ads.linkedin.com",
                    "tr.snapchat.com",
                    "sc-static.net",
                    "ct.pinterest.com",
                    "analytics.pinterest.com",
                    "analytics.reddit.com",
                    "events.redditmedia.com",
                    "pixel.redditmedia.com",
                    "alb.reddit.com",
                    "analytics.yahoo.com",
                    "sp.analytics.yahoo.com",
                    "udc.yahoo.com",
                    "chartbeat.com",
                    "chartbeat.net",
                    "scorecardresearch.com",
                    "sb.scorecardresearch.com",
                    "b.scorecardresearch.com",
                    "quantserve.com",
                    "pixel.quantserve.com",
                    "sync.quantcount.com",
                    "hotjar.com",
                    "script.hotjar.com",
                    "vars.hotjar.com",
                    "static.hotjar.com",
                    "mixpanel.com",
                    "mixpanel.net",
                    "cdn.mxpnl.com",
                    "segment.io",
                    "api.segment.io",
                    "segment.com",
                    "cdn.segment.com",
                    "amplitude.com",
                    "api.amplitude.com",
                    "api2.amplitude.com",
                    "cdn.amplitude.com",
                    "clarity.ms",
                    "www.clarity.ms",
                    "c.clarity.ms",
                    "o.clarity.ms",
                    "clarity.microsoft.com",
                    "mc.yandex.ru",
                    "mc.webvisor.org",
                    "top-fwz1.mail.ru",
                    "hm.baidu.com",
                    "cnzz.com",
                    "umeng.com",
                    "sensorsdata.cn",
                    "growingio.com",
                    "newrelic.com",
                    "js-agent.newrelic.com",
                    "nr-data.net",
                    "bam.nr-data.net",
                    "browser-intake-datadoghq.com",
                    "browser-intake-datadoghq.eu",
                    "omtrdc.net",
                    "sc.omtrdc.net",
                    "2o7.net",
                    "adobedtm.com",
                    "assets.adobedtm.com",
                    "demdex.net",
                    "dpm.demdex.net",
                    "everesttech.net",
                    "cm.everesttech.net",
                    "c.oracleinfinity.io",
                    "d.oracleinfinity.io",
                    "dc.oracleinfinity.io",
                    "fullstory.com",
                    "edge.fullstory.com",
                    "rs.fullstory.com",
                    "logrocket.com",
                    "logrocket.io",
                    "lr-ingest.io",
                    "lr-in.com",
                    "smartlook.com",
                    "smartlook.cloud",
                    "inspectlet.com",
                    "sessioncam.com",
                    "quantummetric.com",
                    "glassboxdigital.io",
                    "decibelinsight.net",
                    "contentsquare.net",
                    "contentsquare.com",
                    "mouseflow.com",
                    "cdn.mouseflow.com",
                    "luckyorange.com",
                    "cdn.luckyorange.com",
                    "settings.luckyorange.net",
                    "cs.luckyorange.net",
                    "crazyegg.com",
                    "krxd.net",
                    "bluekai.com",
                    "adsymptotic.com",
                    "imrworldwide.com",
                    "imrworldwide.net",
                    "rlcdn.com",
                    "liadm.com",
                    "pippio.com",
                    "mathtag.com",
                    "pixel.mathtag.com",
                    "sync.mathtag.com",
                    "turn.com",
                    "exelator.com",
                    "eyeota.net",
                    "appsflyer.com",
                    "app.appsflyer.com",
                    "inapps.appsflyer.com",
                    "conversions.appsflyer.com",
                    "launches.appsflyer.com",
                    "branch.io",
                    "cdn.branch.io",
                    "api2.branch.io",
                    "adjust.com",
                    "app.adjust.com",
                    "singular.net",
                    "kochava.com",
                    "tenjin.io",
                    "mparticle.com",
                    "doubleverify.com",
                    "adsafeprotected.com",
                    "permutive.com",
                    "api.permutive.com",
                    "cdn.permutive.com",
                    "fpjs.io",
                    "fpnpmcdn.net",
                    "fptls.com",
                    "fpapi.io",
                    "openfpcdn.io",
                    "fingerprintjs.com",
                    "bounceexchange.com",
                    "tag.bounceexchange.com",
                    "api.bounceexchange.com",
                    "tapad.com",
                    "pixel.tapad.com",
                    "tapad.net",
                    "crwdcntrl.net",
                    "crwdcntrl.com",
                    "bcp.crwdcntrl.net",
                    "tags.crwdcntrl.net",
                    "lotame.com",
                    "agkn.com",
                    "heapanalytics.com",
                    "cdn.heapanalytics.com",
                    "pendo.io",
                    "kissmetrics.com",
                    "woopra.com",
                    "statcounter.com",
                    "clicky.com",
                    "piwik.pro",
                    "yadro.ru",
                    "counter.yadro.ru",
                    "liveinternet.ru",
                    "s-onetag.com",
                    "id5-sync.com",
                    "uidapi.com",
                    "euid.eu",
                    "sharedid.org",
                    "pubcid.org",
                    "liveintent.com",
                    "histats.com",
                    "whos.amung.us",
                    "flurry.com",
                    "stats.wp.com",
                    "pixel.wp.com",
                    "parsely.com",
                    "pixel.parsely.com",
                    "revsci.net",
                    "tealiumiq.com",
                    "tiqcdn.com",
                    "ensighten.com",
                    "tagcommander.com",
                    "eulerian.net",
                    "eulerian.com",
                    "atinternet.com",
                    "xiti.com",
                    "webtrekk.net",
                    "munchkin.marketo.net",
                    "marketo.net",
                    "mktoresp.com",
                    "hs-analytics.net",
                    "hs-scripts.com",
                    "hsadspixel.net",
                    "hscollectedforms.net",
                    "track.hubspot.com",
                    "cta-redirect.hubspot.com",
                    "pardot.com",
                    "pi.pardot.com",
                    "eloqua.com",
                    "en25.com",
                    "static-tracking.klaviyo.com",
                    "a.klaviyo.com",
                    "scarabresearch.com",
                    "emarsys.net",
                    "bronto.com",
                    "sailthru.com",
                    "horizon.sailthru.com",
                    "lytics.io",
                    "in.treasuredata.com",
                    "cdp.customer.io",
                    "track.customer.io",
                    "api.iterable.com",
                    "analytics.zoho.com",
                    "pagesense.zoho.com",
                    "cdn.pagesense.io",
                    "browser.events.data.microsoft.com",
                    "v10.events.data.microsoft.com",
                    "telemetry.microsoft.com",
                    "watson.telemetry.microsoft.com",
                    "vortex.data.microsoft.com",
                    "metrics.icloud.com",
                    "metrics.apple.com",
                    "securemetrics.apple.com",
                    "iadsdk.apple.com",
                    "telemetry.mozilla.org",
                    "incoming.telemetry.mozilla.org",
                    "unagi.amazon.com",
                    "fls-na.amazon.com",
                    "fls-eu.amazon.com",
                    "device-metrics-us.amazon.com",
                    "device-metrics-us-2.amazon.com",
                    "pixel.advertising.com",
                    "pixel.rubiconproject.com",
                    "eus.rubiconproject.com",
                    "fastlane.rubiconproject.com",
                    "sync.outbrain.com",
                    "tr.outbrain.com",
                    "log.outbrainimg.com",
                    "trc.taboola.com",
                    "trc-events.taboola.com",
                    "pips.taboola.com",
                    "ib.adnxs.com",
                    "secure.adnxs.com",
                    "match.adsrvr.org",
                    "cm.g.doubleclick.net",
                    // Curated EasyList / uBlock / AdGuard privacy, crash, analytics & OEM telemetry
                    "analytics.s3.amazonaws.com",
                    "click.googleanalytics.com",
                    "browser.sentry-cdn.com",
                    "sentry.io",
                    "notify.bugsnag.com",
                    "sessions.bugsnag.com",
                    "matomo.org",
                    "freshmarketer.com",
                    "optimizely.com",
                    "analytics-sg.tiktok.com",
                    "log.byteoversea.com",
                    "metrika.yandex.ru",
                    "adfstat.yandex.ru",
                    "udcm.yahoo.com",
                    "log.fc.yahoo.com",
                    "geo.yahoo.com",
                    "events.reddit.com",
                    "d.reddit.com",
                    "log.pinterest.com",
                    "trk.pinterest.com",
                    "app-measurement.com",
                    "firebaselogging-pa.googleapis.com",
                    "crashlyticsreports-pa.googleapis.com",
                    "smetrics.samsung.com",
                    "nmetrics.samsung.com",
                    "samsung-com.112.2o7.net",
                    "metrics.mzstatic.com",
                    "books-analytics-events.apple.com",
                    "weather-analytics-events.apple.com",
                    "notes-analytics-events.apple.com",
                    "data.mistat.xiaomi.com",
                    "data.mistat.india.xiaomi.com",
                    "data.mistat.rus.xiaomi.com",
                    "sdkconfig.ad.xiaomi.com",
                    "sdkconfig.ad.intl.xiaomi.com",
                    "tracking.rus.miui.com",
                    "metrics.data.hicloud.com",
                    "metrics2.data.hicloud.com",
                    "grs.hicloud.com",
                    "logservice.hicloud.com",
                    "logservice1.hicloud.com",
                    "logbak.hicloud.com",
                    "iot-eu-logser.realme.com",
                    "iot-logser.realme.com",
                    "bdapi-ads.realmemobile.com",
                    "bdapi-in-ads.realmemobile.com",
                    "adsfs.oppomobile.com",
                    "adx.ads.oppomobile.com",
                    "ck.ads.oppomobile.com",
                    "data.ads.oppomobile.com",
                    "open.oneplus.net",
                    "click.oneplus.cn",
                    "metrics.data.oneplus.cn",
                    "stats.g.doubleclick.net",
                    "dsum-sec.casalemedia.com",
                    "ssum-sec.casalemedia.com",
                    "x.bidswitch.net",
                    "us-u.openx.net",
                    "sync.srv.stackadapt.com",
                    "tags.srv.stackadapt.com",
                    "sync.teads.tv",
                    "criteo-sync.teads.tv",
                    "sync.1rx.io",
                    "1rx.io",
                    "360yield.com",
                    "gum.criteo.com",
                    "dis.criteo.com",
                    "sync.richaudience.com",
                    "sync.bfmio.com",
                    "z.moatads.com",
                    "mb.moatads.com",
                    "px.moatads.com",
                    "fwmrm.net",
                    "bs.serving-sys.com",
                    "secure-ds.serving-sys.com",
                    "adserver.adtechus.com",
                    "geolocation.onetrust.com",
                    "collector.github.com"
                )
                diamondTrackerDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = true) }
                listOf(
                    "/gtag/js",
                    "/analytics.js",
                    "/fbevents.js",
                    "/uwt.js",
                    "/ga.js",
                    "/gtm.js",
                    "/g/collect",
                    "/collect?",
                    "/tr/?id=",
                    "/pixel.js",
                    "/tracker.js",
                    "/tracking.js",
                    "/telemetry.js",
                    "/fingerprint.js",
                    "/fp.js",
                    "/matomo.js",
                    "/piwik.js",
                    "/hotjar-",
                    "/clarity.js",
                    "/bat.js",
                    "/insight.min.js",
                    "/scevent.min.js",
                    "/beacon.js",
                    "/beacon.min.js",
                    "/amplitude-",
                    "/mixpanel-",
                    "/fullstory.js",
                    "/fs.js",
                    "/mouseflow",
                    "/luckyorange",
                    "/crazyegg",
                    "/doubleverify",
                    "/prebid-sync",
                    "/usersync",
                    "/cookie-sync",
                    "/idsync",
                    "/rtb/sync"
                ).forEach {
                    bucket.addStructuredSubstringRule(
                        SubstringRule(
                            pattern = it,
                            thirdPartyOnly = true,
                            typeMask = BlockerResourceType.SCRIPT.mask or BlockerResourceType.XHR.mask
                        )
                    )
                }
                listOf("/__utm.gif", "/i/adsct", "/p.gif").forEach {
                    bucket.addStructuredSubstringRule(
                        SubstringRule(
                            pattern = it,
                            thirdPartyOnly = true,
                            typeMask = BlockerResourceType.IMAGE.mask or BlockerResourceType.XHR.mask
                        )
                    )
                }
                DEFAULT_TRACKING_PARAMS.forEach { bucket.addTrackingQueryParam(it) }
            }

            BlockerCategory.MALWARE -> {
                // Diamond Privacy Filter: malware, phishing, cryptominers, affiliate/link trackers, ad-shorteners & URL params
                val diamondPrivacyDomains = listOf(
                    "awstrack.me",
                    "l.facebook.com",
                    "lm.facebook.com",
                    "l.instagram.com",
                    "lm.instagram.com",
                    "l.threads.net",
                    "l.messenger.com",
                    "out.reddit.com",
                    "click.linksynergy.com",
                    "click.pstmrk.it",
                    "track.pstmrk.it",
                    "links.iterable.com",
                    "clicks.aweber.com",
                    "click.convertkit-mail.com",
                    "click.mailchimp.com",
                    "clicks.beehiiv.com",
                    "link.mail.beehiiv.com",
                    "go.redirectingat.com",
                    "redirectingat.com",
                    "go.skimresources.com",
                    "skimresources.com",
                    "skimlinks.com",
                    "redirect.viglink.com",
                    "viglink.com",
                    "linkbux.com",
                    "ad.doubleclick.net",
                    "adclick.g.doubleclick.net",
                    "googleads.g.doubleclick.net",
                    "clickserve.dartsearch.net",
                    "prf.hn",
                    "anrdoezrs.net",
                    "dpbolvw.net",
                    "jdoqocy.com",
                    "kqzyfj.com",
                    "tkqlhce.com",
                    "emjcd.com",
                    "evyy.net",
                    "ojrq.net",
                    "awin1.com",
                    "shareasale.com",
                    "avantlink.com",
                    "impact.com",
                    "impactradius.com",
                    "pjatr.com",
                    "pjtra.com",
                    "pntra.com",
                    "pntrs.com",
                    "pntrac.com",
                    "gopjn.com",
                    "tradedoubler.com",
                    "clk.tradedoubler.com",
                    "webgains.com",
                    "flexlinks.com",
                    "track.flexlinkspro.com",
                    "t.adcell.com",
                    "howl.me",
                    "rstyle.me",
                    "shop-links.co",
                    "go.magik.ly",
                    "magik.ly",
                    "fave.co",
                    "track.adform.net",
                    "adf.ly",
                    "ad.fly",
                    "adfoc.us",
                    "bc.vc",
                    "sh.st",
                    "shorte.st",
                    "festyy.com",
                    "gestyy.com",
                    "destyy.com",
                    "corneey.com",
                    "ceesty.com",
                    "cur.lv",
                    "ity.im",
                    "j.gs",
                    "q.gs",
                    "linkshrink.net",
                    "shrinkme.io",
                    "shrinkearn.com",
                    "clk.sh",
                    "ouo.io",
                    "ouo.press",
                    "exe.io",
                    "fc.lc",
                    "gplinks.co",
                    "gplinks.in",
                    "droplink.co",
                    "linksly.co",
                    "za.gl",
                    "ay.gy",
                    "tr2link.com",
                    "rocklinks.net",
                    "shareus.io",
                    "ez4short.com",
                    "modijiurl.com",
                    "omegalinks.in",
                    "adpaylink.com",
                    "earn4link.in",
                    "mdiskshortner.link",
                    "pdiskshortener.com",
                    "adbooth.com",
                    "popunder.bid",
                    "trafficforce.com",
                    "wigetmedia.com",
                    "cryptonight.me",
                    "s3.cryptonight.me",
                    "malware-check.disconnect.me",
                    "phishing.example.invalid",
                    "testmalware.example.invalid",
                    "coinhive.com",
                    "wss.coinhive.com",
                    "coin-hive.com",
                    "cnhv.co",
                    "authedmine.com",
                    "crypto-loot.com",
                    "cryptoloot.pro",
                    "browsermine.com",
                    "ppoi.org",
                    "statdynamic.com",
                    "jsecoin.com",
                    "load.jsecoin.com",
                    "minero.cc",
                    "webminepool.com",
                    "webminerpool.com",
                    "coinerra.com",
                    "minr.pw",
                    "deepminer.net",
                    "coinimp.com",
                    "webmine.pro",
                    "webmine.cz",
                    "moneroocean.stream",
                    "monerominer.rocks",
                    "monerise.com",
                    "monerotools.com",
                    "coinnebula.com",
                    "coinblind.com",
                    "minemytraffic.com",
                    "minergate.com",
                    "minecrunch.co",
                    "xmrig.com",
                    "cpu-miner.com",
                    "afminer.com",
                    "ajcryptominer.com",
                    "hashing.win",
                    "static.reasedoper.pw",
                    "mataharirama.xyz",
                    "listat.biz",
                    "lmodr.biz",
                    "papoto.com",
                    "rocks.io",
                    "sparechange.io",
                    "webassembly.stream",
                    "service.minexmr.com",
                    "1q2w3.me",
                    "freecontent.bid",
                    "freecontent.date",
                    "freecontent.racing",
                    "freecontent.science",
                    "freecontent.stream",
                    "freecontent.trade",
                    "freecontent.win",
                    "hostingcloud.bid",
                    "hostingcloud.date",
                    "hostingcloud.racing",
                    "hostingcloud.science",
                    "hostingcloud.stream",
                    "hostingcloud.trade",
                    "hostingcloud.win",
                    "krypton.pw"
                )
                diamondPrivacyDomains.forEach { bucket.addDomainRule(it, thirdPartyOnly = false) }
                DEFAULT_TRACKING_PARAMS.forEach { bucket.addTrackingQueryParam(it) }
                listOf(
                    "/coinhive.min.js",
                    "/cryptonight.wasm",
                    "/miner.min.js",
                    "/webmine.js",
                    "/webminer.js",
                    "/coinimp.js",
                    "/jsecoin.js",
                    "/cryptoloot.js",
                    "/minero.js",
                    "/authedmine.min.js",
                    "/deepminer.js",
                    "/monero.wasm",
                    "/cn.wasm",
                    "/libcoin.wasm"
                ).forEach { bucket.addUrlSubstring(it) }
            }

            BlockerCategory.POPUPS -> {
                // Diamond Pop-up Filter: popunder/redirect/push/in-page-push networks + CMP & overlay CSS
                val diamondPopupDomains = listOf(
                    "popads.net",
                    "popads.com",
                    "serve.popads.net",
                    "delivery.popads.net",
                    "popcash.net",
                    "popcash.org",
                    "popcash.com",
                    "propellerads.com",
                    "propellerpops.com",
                    "propellerclick.com",
                    "propeller-tracking.com",
                    "adcash.com",
                    "adcash.net",
                    "adsterra.com",
                    "adsterra.org",
                    "exoclick.com",
                    "exoclick.net",
                    "exosrv.com",
                    "exdynsrv.com",
                    "realsrv.com",
                    "magsrv.com",
                    "a.realsrv.com",
                    "a.magsrv.com",
                    "a.exdynsrv.com",
                    "s.magsrv.com",
                    "s.exdynsrv.com",
                    "syndication.realsrv.com",
                    "syndication.magsrv.com",
                    "juicyads.com",
                    "popunderjs.com",
                    "popunder.net",
                    "popunder.ru",
                    "popunder.click",
                    "popunder.pro",
                    "popmyads.com",
                    "popon.io",
                    "popundertotal.com",
                    "popmagic.com",
                    "poponclick.com",
                    "onclickalgo.com",
                    "onclickmega.com",
                    "onclickperformance.com",
                    "onclickmax.com",
                    "onclicksuper.com",
                    "onclicktop.com",
                    "onclickpredictiv.com",
                    "onclkds.com",
                    "onclckmn.com",
                    "onclckin.com",
                    "go.onclasrv.com",
                    "go.oclasrv.com",
                    "go.ad2up.com",
                    "ad2up.com",
                    "go.mobisla.com",
                    "in-page-push.com",
                    "pushame.com",
                    "notifpush.com",
                    "pushub.net",
                    "pushwhy.com",
                    "pushtop.net",
                    "pushwelcome.com",
                    "push-ad.com",
                    "pushassist.com",
                    "pushground.com",
                    "pushhouse.com",
                    "push.house",
                    "pushmonetization.com",
                    "pushnotify.net",
                    "pushprofit.net",
                    "pushsmart.net",
                    "pushtwo.com",
                    "pushcrew.com",
                    "pushengage.com",
                    "mobpush.com",
                    "izooto.com",
                    "webpushr.com",
                    "aimtell.com",
                    "subscribers.com",
                    "onesignal.com",
                    "cdn.onesignal.com",
                    "clickadu.com",
                    "clickaine.com",
                    "clickaine.net",
                    "hilltopads.net",
                    "hilltopads.com",
                    "trafficjunky.net",
                    "trafficjunky.com",
                    "trafficstars.com",
                    "trafficfactory.biz",
                    "trafficforce.com",
                    "trafficholder.com",
                    "tsyndicate.com",
                    "adsco.re",
                    "adscore.com",
                    "c.adsco.re",
                    "s2s.adsco.re",
                    "galaksion.com",
                    "evadav.com",
                    "richads.com",
                    "richpush.co",
                    "rollerads.com",
                    "monetag.com",
                    "alwingulla.com",
                    "grookilteepsou.net",
                    "choupsee.com",
                    "glizauvo.net",
                    "oamoa.net",
                    "phengung.net",
                    "dooloust.net",
                    "dolohen.com",
                    "deloplen.com",
                    "stootsou.net",
                    "upskittyan.com",
                    "gloaphoo.net",
                    "aucheene.net",
                    "tzegilo.com",
                    "ad-maven.com",
                    "admaven.com",
                    "effectivegatecpm.com",
                    "highperformanceformat.com",
                    "topcreativeformat.com",
                    "profitableratecpm.com",
                    "highcpmgate.com",
                    "highrevenuegate.com",
                    "highrevenueformat.com",
                    "profitabledisplaynetwork.com",
                    "profitablecpmrate.com",
                    "plugrush.com",
                    "ero-advertising.com",
                    "eroadvertising.com",
                    "yllix.com",
                    "adxpansion.com",
                    "doublepimp.com",
                    "adtng.com",
                    "bidvertiser.com",
                    "kadam.net",
                    "zeroredirect.com",
                    "zeropark.com",
                    "zeropark.net",
                    "acscdn.com",
                    "wayfarerorthodox.com",
                    "bidgear.com",
                    "a-ads.com",
                    "adspyglass.com",
                    "asg-cdn.com",
                    "adnium.com",
                    "adxprts.com",
                    "deloton.com",
                    "etoads.net",
                    "nativeads.com",
                    "mobidea.com",
                    "directrev.com",
                    "my.rtmark.net",
                    "rtmark.net",
                    "vidoomy.com",
                    "vidverto.io",
                    // Modern rotating popunder, smartlink, directlink & in-page-push networks
                    "highperformancecpm.com",
                    "highperformancecpmgate.com",
                    "profitableratecpmnetwork.com",
                    "profitablecpm.com",
                    "effectivecpm.com",
                    "revenuecpmgate.com",
                    "cpmrevenue.com",
                    "adsterra.biz",
                    "adsterratech.com",
                    "socialbar.net",
                    "pemsrv.com",
                    "a.pemsrv.com",
                    "s.pemsrv.com",
                    "syndication.pemsrv.com",
                    "onclickrev.com",
                    "onclk.net",
                    "onclck.com",
                    "onclckvd.com",
                    "propush.me",
                    "propu.sh",
                    "pushsdk.net",
                    "inpagepush.com",
                    "realpush.media",
                    "pushnotifications.click",
                    "push-notifications.net",
                    "notification-push.com",
                    "webpush.cc",
                    "al5sm.com",
                    "groleegni.net",
                    "vemtouten.com",
                    "pertawee.net",
                    "thaudray.com",
                    "whoursie.com",
                    "otieu.com",
                    "quge5.com",
                    "pampopholf.com",
                    "boudja.com",
                    "clkrev.com",
                    "clksite.com",
                    "clkmr.com",
                    "clkmon.com",
                    "clickmen.com",
                    "clicksor.com",
                    "admaven.net",
                    "ad-maven.net",
                    "ad-maven.org",
                    "go.xlirdr.com",
                    "go.xlivrdr.com",
                    "go.xlviiirdr.com",
                    "go.xlviirdr.com",
                    "go.mxbtr.com",
                    "go.rmhfrtnd.com",
                    "go.bbrdbr.com",
                    "go.mnaspm.com",
                    "go.zybrdr.com",
                    "d3iz6lralvg77g.cloudfront.net"
                )
                val highTierAdOnlySubresources = setOf(
                    "effectivegatecpm.com",
                    "highperformanceformat.com",
                    "topcreativeformat.com",
                    "profitableratecpm.com",
                    "highperformancecpm.com",
                    "highperformancecpmgate.com",
                    "profitableratecpmnetwork.com",
                    "monetag.com",
                    "onclickmega.com",
                    "wayfarerorthodox.com"
                )
                diamondPopupDomains.forEach {
                    bucket.addDomainRule(it, thirdPartyOnly = false, isPopup = true)
                    if (it !in highTierAdOnlySubresources) {
                        bucket.addDomainRule(it, thirdPartyOnly = true, isPopup = false)
                    }
                }
                listOf(
                    "/popunder",
                    "/pop-under",
                    "/pop_under",
                    "/popunder.js",
                    "/popunder.min.js",
                    "/popup.js",
                    "/popup.min.js",
                    "/pop.js",
                    "/pop.min.js",
                    "/pop.php",
                    "/popads",
                    "/popcash",
                    "/popclick",
                    "/popscript",
                    "/pop-script",
                    "/pop/invoke.js",
                    "/script/pop",
                    "/ad/pop",
                    "/ads/pop",
                    "/clickunder",
                    "/click-under",
                    "/clickadu",
                    "/afu.php",
                    "/jump/next.php",
                    "/click?zoneid=",
                    "/click?z=",
                    "/r?zoneid=",
                    "/r?z=",
                    "/serve?zoneid=",
                    "/direct?zoneid=",
                    "/out?zone=",
                    "/p.php?z=",
                    "/go.php?z=",
                    "/smartlink",
                    "/directlink",
                    "/inpagepush",
                    "/in-page-push",
                    "/push-notification.js",
                    "/sw-check-permissions",
                    "?popunder=",
                    "&popunder=",
                    "?pop=1",
                    "&pop=1"
                ).forEach { bucket.addUrlSubstring(it, isPopup = true) }
                listOf(
                    ".cookie-banner",
                    "#cookie-banner",
                    "#cookiebanner",
                    ".cookie-consent",
                    "#cookieConsent",
                    ".cookie-consent-modal",
                    ".cookie-popup",
                    ".cookie-bar",
                    ".cookie-notice",
                    ".cookie-policy-banner",
                    "#cookie-law-info-bar",
                    ".consent-banner",
                    ".consent-modal",
                    ".consent-overlay",
                    "#consent-bump",
                    "[class*='cookie-banner']",
                    "#onetrust-consent-sdk",
                    "#onetrust-banner-sdk",
                    ".onetrust-pc-dark-filter",
                    "#CybotCookiebotDialog",
                    "#CybotCookiebotDialogBodyUnderlay",
                    ".CookiebotWidget",
                    ".cc-window",
                    ".cc-banner",
                    "#didomi-host",
                    ".didomi-popup-container",
                    "#sp_message_container",
                    "[id^='sp_message_container_']",
                    ".fc-consent-root",
                    ".fc-dialog-overlay",
                    ".qc-cmp2-container",
                    ".qc-cmp2-ui",
                    ".truste_overlay",
                    ".truste_box_overlay",
                    "#truste-consent-track",
                    ".trustarc-banner",
                    ".evidon-banner",
                    "#evidon-banner",
                    "#usercentrics-root",
                    ".osano-cm-window",
                    ".osano-cm-dialog",
                    "#iubenda-cs-banner",
                    ".iubenda-cs-container",
                    "#termly-code-snippet-support",
                    ".cky-consent-container",
                    ".cky-overlay",
                    ".cmplz-cookiebanner",
                    "#borlabs-cookie-box",
                    "#gdpr-banner",
                    "#gdpr-cookie-message",
                    "#gdpr-consent-notice",
                    "#accept-cookies-banner",
                    ".privacy-warning",
                    ".privacy-banner",
                    "#privacy-banner",
                    "#cmpbox",
                    "#cmpbox2",
                    ".cmp-banner",
                    ".newsletter-popup",
                    ".newsletter-modal",
                    ".newsletter-overlay",
                    ".subscribe-popup",
                    ".subscribe-modal",
                    ".email-popup",
                    ".exit-intent-popup",
                    ".exit-popup",
                    ".app-install-banner",
                    ".smartbanner",
                    ".smart-app-banner",
                    ".app-banner",
                    ".app-download-banner",
                    ".open-in-app-banner",
                    ".sticky-bottom-ad",
                    ".sticky-footer-ad",
                    ".bottom-sticky-ad",
                    ".floating-video-ad",
                    ".push-notification-banner",
                    ".push-prompt",
                    ".push-popup",
                    ".web-push-prompt",
                    ".notification-prompt",
                    ".izooto-optin-prompt",
                    ".onesignal-slidedown-container",
                    "#onesignal-slidedown-container",
                    ".adblock-modal",
                    ".adblock-overlay",
                    ".adblock-banner",
                    ".adblock-popup",
                    ".anti-adblock",
                    ".fc-ab-root",
                    ".tp-modal",
                    ".tp-backdrop",
                    ".pn-modal",
                    ".pw-overlay",
                    ".paywall-overlay",
                    ".paywall-banner",
                    ".regwall-overlay",
                    ".signin-interstitial",
                    ".popup-overlay",
                    ".popunder-overlay",
                    "div[class*='interstitial']"
                ).forEach { bucket.addCosmeticSelector(it) }
            }
        }
        return bucket
    }

    private val DEFAULT_TRACKING_PARAMS = listOf(
        // Google / Ads / GA
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "utm_id", "utm_source_platform", "utm_creative_format", "utm_marketing_tactic",
        "utm_name", "utm_reader", "utm_viz_id", "utm_pubreferrer",
        "gclid", "gclsrc", "gbraid", "wbraid", "dclid", "gad_source", "gad_campaignid",
        "srsltid", "_gl", "_ga",
        // Social / Ad-click IDs
        "fbclid", "fb_action_ids", "fb_action_types", "fb_source", "fb_ref",
        "fbadid", "mibextid", "igshid", "igsh", "twclid", "li_fat_id", "ttclid",
        "sccid", "ScCid", "epik", "pin_unauth", "rdt_cid", "ref_src", "ref_url",
        // Microsoft / Yandex / Yahoo / Amazon
        "msclkid", "yclid", "ymclid", "ysclid", "ycid", "_openstat",
        "guccounter", "guce_referrer", "guce_referrer_sig",
        "pd_rd_r", "pd_rd_w", "pd_rd_wg", "pf_rd_r", "pf_rd_p", "ascsubtag",
        "linkCode", "creativeASIN",
        // Email / CRM / Analytics / Matomo
        "mc_cid", "mc_eid", "mc_tc", "_hsenc", "_hsmi", "hsCtaTracking",
        "mkt_tok", "wickedid", "s_cid", "rb_clickid", "vero_id", "vero_conv",
        "oly_enc_id", "oly_anon_id", "ck_subscriber_id",
        "pk_campaign", "pk_kwd", "pk_source", "pk_medium", "pk_content",
        "piwik_campaign", "piwik_kwd",
        "mtm_campaign", "mtm_source", "mtm_medium", "mtm_kwd", "mtm_content",
        "mtm_cid", "mtm_group", "mtm_placement",
        "hsa_acc", "hsa_cam", "hsa_grp", "hsa_ad", "hsa_src", "hsa_tgt",
        "hsa_kw", "hsa_mt", "hsa_net", "hsa_ver",
        "elqTrackId", "elqTrack", "elqaid", "elqat", "elqcst", "elqcsid",
        "trk_contact", "trk_msg", "trk_module", "trk_sid",
        "sc_lid", "sc_uid", "sc_llid", "sc_eh", "sc_src", "sc_customer",
        "cmpid", "icid", "ncid", "ocid", "intcid",
        "itm_source", "itm_medium", "itm_campaign", "itm_term", "itm_content",
        "aff_id", "af_id", "affiliate_id", "cjdata", "irclickid", "irgwc",
        "awc", "s_kwcid", "ef_id", "k_clickid", "cvosrc", "dm_i", "zanpid",
        "ml_subscriber", "ml_subscriber_hash",
        "oft_id", "oft_k", "oft_lk", "oft_d", "oft_c", "oft_ck", "oft_ids", "oft_sk",
        "spm", "scm", "algo_exp_id", "algo_pvid", "btsid", "ws_ab_test"
    )
}
