package com.example.security

import com.example.blocker.ContentBlockerEngine
import com.example.blocker.FilterListParser
import java.net.URI
import java.util.Locale

enum class DownloadRiskLevel {
    SAFE,
    WARNING,
    DANGEROUS
}

data class WebsiteThreat(
    val title: String,
    val description: String,
    val host: String,
    val ruleId: String
)

data class DownloadSecurityVerdict(
    val riskLevel: DownloadRiskLevel,
    val title: String,
    val message: String,
    val ruleId: String
)

/**
 * Zero-bloat App Security shield protecting Browson against harmful websites,
 * phishing, lookalike domains, credential/brand spoofs, scareware, KYC scams,
 * obfuscated redirects, and disguised or dangerous downloads.
 * Operates completely in-memory with O(1) deterministic checks and zero extra permissions.
 */
object AppSecurityGuard {

    @Volatile
    var isEnabled: Boolean = true

    private val dangerousBinaryExtensions = setOf(
        "exe", "bat", "cmd", "scr", "vbs", "vbe", "pif", "msi", "msp",
        "ps1", "psm1", "hta", "cpl", "reg", "wsf", "wsh", "jse", "dll", "sys", "lnk",
        "msc", "chm", "scf", "pyw", "gadget", "application"
    )

    private val riskArchiveExtensions = setOf(
        "iso", "img", "vhd", "vhdx", "cab"
    )

    private val decoyMediaDocExtensions = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "rtf",
        "jpg", "jpeg", "png", "gif", "webp", "svg", "mp3", "mp4", "mkv",
        "avi", "mov", "zip", "rar", "7z"
    )

    private val apkExtensions = setOf("apk", "xapk", "apks", "apkm")

    private val executableSpoofedMimeTokens = setOf(
        "application/x-msdownload",
        "application/x-dosexec",
        "application/x-msdos-program",
        "application/x-bat",
        "application/x-sh",
        "application/x-csh",
        "application/x-powershell",
        "application/x-msi",
        "application/x-executable",
        "application/vnd.microsoft.portable-executable",
        "application/x-java-archive",
        "application/x-hta",
        "application/hta"
    )

    private val scarewareUrlPatterns = listOf(
        "your-phone-has-virus",
        "your-device-is-infected",
        "android-virus-detected",
        "critical-virus-alert",
        "system-infected",
        "fake-flash-update",
        "download-antivirus-now",
        "trojan-alert",
        "claim-your-prize-now",
        "winner-giftcard-claim",
        "free-robux-generator",
        "claim-free-crypto",
        "airdrop-claim-now",
        "wallet-connect-verify",
        "update-your-kyc",
        "account-suspended-verify",
        "pan-card-update",
        "electricity-bill-urgent",
        "sim-block-urgent",
        "urgent-bank-verify",
        "toll-fee-unpaid",
        "package-delivery-fee",
        "browser-update-required",
        "chrome-update-patch",
        "fake-captcha-verify",
        "microsoft-defender-alert",
        "apple-security-alert",
        "ransomware-alert",
        "malware-detected",
        "spyware-detected",
        "device-hacked-now"
    )

    private val trustedInfoHosts = setOf(
        "google.com", "support.google.com", "github.com", "wikipedia.org",
        "en.wikipedia.org", "developer.android.com", "android.com", "microsoft.com",
        "stackoverflow.com", "reddit.com", "youtube.com", "bbc.com", "techcrunch.com",
        "paypal.com", "apple.com", "amazon.com", "amazon.in", "facebook.com",
        "instagram.com", "whatsapp.com", "binance.com", "coinbase.com", "netflix.com",
        "chase.com", "bankofamerica.com", "hdfcbank.com", "icicibank.com", "onlinesbi.sbi"
    )

    private val brandHomographTargets = listOf(
        "google", "paypal", "apple", "amazon", "microsoft", "github",
        "facebook", "instagram", "whatsapp", "binance", "coinbase", "netflix",
        "metamask", "phantom", "trustwallet", "telegram", "dropbox", "adobe",
        "hdfcbank", "icicibank", "onlinesbi", "paytm", "phonepe", "stripe"
    )

    private val sensitiveActionTokens = listOf(
        "login", "signin", "sign-in", "verify", "wallet", "bank",
        "password", "reset", "secure", "account", "billing", "checkout",
        "kyc", "otp", "refund", "unlock", "suspend", "recover"
    )

    private val highRiskAbuseTlds = setOf(
        "zip", "mov", "xyz", "top", "buzz", "click", "gq", "tk", "ml", "cf", "ga",
        "rest", "quest", "cam", "cfd", "sbs", "icu", "cyou", "beauty", "vip"
    )

    private val brandImpersonationDomains = listOf(
        "google.com", "paypal.com", "apple.com", "amazon.com", "microsoft.com",
        "facebook.com", "instagram.com", "whatsapp.com", "netflix.com",
        "binance.com", "coinbase.com", "github.com"
    )

    private val bidiOrZeroWidthChars = charArrayOf(
        '\u200B', '\u200C', '\u200D', '\u200E', '\u200F',
        '\u202A', '\u202B', '\u202C', '\u202D', '\u202E',
        '\u2066', '\u2067', '\u2068', '\u2069', '\uFEFF'
    )

    fun inspectWebsite(
        rawUrl: String,
        securityEnabled: Boolean = isEnabled
    ): WebsiteThreat? {
        if (!securityEnabled || rawUrl.isBlank()) return null
        val trimmed = rawUrl.trim()
        val lower = trimmed.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null

        val authority = extractRawAuthority(trimmed)
        val host = FilterListParser.extractHost(trimmed)
        if (host.isBlank()) return null
        if (ContentBlockerEngine.isUnsafeHostAllowedForSession(host)) return null

        // 1. Credential / phishing "@" userInfo spoofing (e.g. https://google.com@evil.xyz/login)
        if (authority.contains('@')) {
            return WebsiteThreat(
                title = "Phishing Spoof Blocked",
                description = "Suspicious hidden address (@ redirect) targeting $host.",
                host = host,
                ruleId = "app-security:credential-spoof"
            )
        }

        // 2. Invisible bidi/zero-width character spoofing in URL or host
        if (containsBidiOrZeroWidth(trimmed)) {
            return WebsiteThreat(
                title = "Deceptive URL Blocked",
                description = "$host contains hidden formatting characters used to disguise phishing links.",
                host = host,
                ruleId = "app-security:unicode-spoof"
            )
        }

        val trusted = isTrustedHost(host)

        // 3. Punycode homograph attack check with sensitive login/brand tokens
        val labels = host.split('.')
        val hasPunycode = labels.any { it.startsWith("xn--") }
        if (hasPunycode && !trusted) {
            val looksLikeAuthOrBrand = sensitiveActionTokens.any { lower.contains(it) } ||
                brandHomographTargets.any { brand -> host.contains(brand) }
            if (looksLikeAuthOrBrand) {
                return WebsiteThreat(
                    title = "Lookalike Domain Blocked",
                    description = "$host uses deceptive Punycode characters on a sensitive page.",
                    host = host,
                    ruleId = "app-security:punycode-homograph"
                )
            }
        }

        // 4. Brand subdomain/domain impersonation (e.g. paypal.com.evil.xyz or google-verify.top)
        if (!trusted) {
            val impersonatedSubdomain = brandImpersonationDomains.firstOrNull { domain ->
                host.contains("$domain.") && !host.endsWith(".$domain")
            }
            if (impersonatedSubdomain != null) {
                return WebsiteThreat(
                    title = "Impersonation Site Blocked",
                    description = "$host appears to impersonate $impersonatedSubdomain.",
                    host = host,
                    ruleId = "app-security:brand-subdomain-spoof"
                )
            }
            val tld = labels.lastOrNull().orEmpty()
            if (tld in highRiskAbuseTlds) {
                val brandHit = brandHomographTargets.firstOrNull { host.contains(it) }
                if (brandHit != null && sensitiveActionTokens.any { lower.contains(it) }) {
                    return WebsiteThreat(
                        title = "Phishing Domain Blocked",
                        description = "$host mimics $brandHit on a high-risk domain extension.",
                        host = host,
                        ruleId = "app-security:brand-abuse-tld"
                    )
                }
            }
        }

        val decodedLower = normalizeEncodedDotsAndSpaces(lower)
        val cleanPath = decodedLower.substringBefore('?').substringBefore('#')
        val lastSegment = cleanPath.substringAfterLast('/', "").trimEnd('.', ' ')

        // 5. Direct navigation to Windows/script virus payloads or double-extension malware lures
        val navExtension = extractLastExtension(lastSegment)
        if (navExtension in dangerousBinaryExtensions || hasDoubleExtensionDisguise(lastSegment)) {
            return WebsiteThreat(
                title = "Harmful File Link Blocked",
                description = "Direct link to potentially harmful executable ($lastSegment).",
                host = host,
                ruleId = "app-security:harmful-executable-url"
            )
        }

        // 6. Unencrypted HTTP raw or obfuscated public IPv4 serving apps, archives, or login lures
        if (lower.startsWith("http://") && (isPublicIpv4(host) || isObfuscatedPublicIp(host))) {
            val isRiskyPayload = navExtension in apkExtensions ||
                navExtension in dangerousBinaryExtensions ||
                navExtension in riskArchiveExtensions ||
                navExtension == "sh" || navExtension == "jar" || navExtension == "bin" ||
                lower.contains("login") || lower.contains("signin") ||
                lower.contains("verify") || lower.contains("wallet") ||
                lower.contains("update") || lower.contains("kyc") || lower.contains("otp")
            if (isRiskyPayload) {
                return WebsiteThreat(
                    title = "Unverified IP Threat Blocked",
                    description = "Blocked unencrypted HTTP IP address ($host) attempting risky payload or credential prompt.",
                    host = host,
                    ruleId = "app-security:insecure-ip-payload"
                )
            }
        }

        // 7. Scareware / fake virus warning / KYC / crypto-drainer URL lures (excluding trusted info domains)
        if (!trusted) {
            val matchedLure = scarewareUrlPatterns.firstOrNull { lower.contains(it) }
            if (matchedLure != null) {
                return WebsiteThreat(
                    title = "Scareware / Virus Lure Blocked",
                    description = "$host contains deceptive scam URL patterns.",
                    host = host,
                    ruleId = "app-security:scareware-$matchedLure"
                )
            }
        }

        return null
    }

    fun inspectDownload(
        url: String,
        fileName: String,
        mimeType: String? = null,
        securityEnabled: Boolean = isEnabled
    ): DownloadSecurityVerdict {
        if (!securityEnabled) {
            return DownloadSecurityVerdict(
                riskLevel = DownloadRiskLevel.SAFE,
                title = "Protection Paused",
                message = "App Security is currently turned off.",
                ruleId = "app-security:disabled"
            )
        }

        val lowerUrl = url.trim().lowercase(Locale.US)
        val rawName = fileName.trim()
        val lowerName = normalizeEncodedDotsAndSpaces(rawName.lowercase(Locale.US)).trimEnd('.', ' ')
        val lowerMime = mimeType?.trim()?.lowercase(Locale.US).orEmpty().substringBefore(';').trim()
        val ext = extractLastExtension(lowerName)

        // 0. Hidden bidi/zero-width character filename disguise (e.g. RLO extension spoof)
        if (containsBidiOrZeroWidth(rawName)) {
            return DownloadSecurityVerdict(
                riskLevel = DownloadRiskLevel.DANGEROUS,
                title = "Disguised Virus Risk",
                message = "\"$fileName\" uses hidden text-direction characters to disguise its true file type.",
                ruleId = "app-security:unicode-filename-spoof"
            )
        }

        // 1. Disguised double-extension virus filename (e.g. invoice.pdf.apk or photo.jpg.exe)
        if (hasDoubleExtensionDisguise(lowerName)) {
            return DownloadSecurityVerdict(
                riskLevel = DownloadRiskLevel.DANGEROUS,
                title = "Disguised Virus Risk",
                message = "\"$fileName\" uses a misleading double file extension often used by malware.",
                ruleId = "app-security:double-extension"
            )
        }

        // 1b. Suspicious inline data: URI executable/installer dropper
        if (lowerUrl.startsWith("data:") &&
            (ext in dangerousBinaryExtensions || ext in apkExtensions ||
                lowerMime in executableSpoofedMimeTokens ||
                lowerMime == "application/vnd.android.package-archive")
        ) {
            return DownloadSecurityVerdict(
                riskLevel = DownloadRiskLevel.DANGEROUS,
                title = "Blocked Embedded Installer",
                message = "Blocked an embedded data link trying to save an executable or app installer.",
                ruleId = "app-security:data-uri-dropper"
            )
        }

        // 2. Check host/URL security threats
        val urlThreat = inspectWebsite(url, securityEnabled = true)
            ?: ContentBlockerEngine.shouldBlockMainFrameSecurity(url)?.let { decision ->
                WebsiteThreat(
                    title = "Unsafe Source Blocked",
                    description = "${decision.matchedHost} matched Browson's security filter (${decision.matchedRule}).",
                    host = decision.matchedHost,
                    ruleId = decision.matchedRule
                )
            }
        if (urlThreat != null) {
            return DownloadSecurityVerdict(
                riskLevel = DownloadRiskLevel.DANGEROUS,
                title = "Harmful Download Source",
                message = urlThreat.description,
                ruleId = urlThreat.ruleId
            )
        }

        // 3. MIME-to-extension spoofing (e.g., executable/APK MIME pretending to be PDF/image)
        if (lowerMime in executableSpoofedMimeTokens && ext in decoyMediaDocExtensions) {
            return DownloadSecurityVerdict(
                riskLevel = DownloadRiskLevel.DANGEROUS,
                title = "Spoofed Executable Blocked",
                message = "File claims to be .$ext but server sent an executable program.",
                ruleId = "app-security:mime-spoof"
            )
        }
        if (lowerMime == "application/vnd.android.package-archive" && ext !in apkExtensions && ext in decoyMediaDocExtensions) {
            return DownloadSecurityVerdict(
                riskLevel = DownloadRiskLevel.DANGEROUS,
                title = "Disguised APK Risk",
                message = "File is named as .$ext but contains an Android app installer.",
                ruleId = "app-security:apk-mime-spoof"
            )
        }

        // 4. Dangerous script / Windows binary payloads
        if (ext in dangerousBinaryExtensions) {
            return DownloadSecurityVerdict(
                riskLevel = DownloadRiskLevel.DANGEROUS,
                title = "High-Risk Executable File",
                message = ".$ext files can contain harmful scripts or malware. Download only if fully trusted.",
                ruleId = "app-security:dangerous-ext-$ext"
            )
        }

        // 5. APK / installer security advisory (stronger warning over plain HTTP)
        if (ext in apkExtensions || lowerMime == "application/vnd.android.package-archive") {
            val isInsecureHttp = lowerUrl.startsWith("http://")
            return if (isInsecureHttp) {
                DownloadSecurityVerdict(
                    riskLevel = DownloadRiskLevel.WARNING,
                    title = "Unencrypted App Installer",
                    message = "This APK is downloading over insecure HTTP. Verify the source before installing.",
                    ruleId = "app-security:http-apk"
                )
            } else {
                DownloadSecurityVerdict(
                    riskLevel = DownloadRiskLevel.WARNING,
                    title = "Android App Package (.${ext.ifBlank { "apk" }})",
                    message = "App installers can modify device apps. Only install from trusted developers.",
                    ruleId = "app-security:apk-caution"
                )
            }
        }

        // 6. Unencrypted disk-image / script-container payloads
        if (ext in riskArchiveExtensions && lowerUrl.startsWith("http://")) {
            return DownloadSecurityVerdict(
                riskLevel = DownloadRiskLevel.WARNING,
                title = "Unencrypted Disk Image (.${ext})",
                message = "This .$ext archive is downloading over unencrypted HTTP. Verify its source before opening.",
                ruleId = "app-security:http-risk-archive"
            )
        }

        return DownloadSecurityVerdict(
            riskLevel = DownloadRiskLevel.SAFE,
            title = "Verified File Type",
            message = "No harmful patterns detected.",
            ruleId = "app-security:safe"
        )
    }

    internal fun hasDoubleExtensionDisguise(fileNameLower: String): Boolean {
        val clean = normalizeEncodedDotsAndSpaces(fileNameLower)
            .substringBefore('?')
            .substringBefore('#')
            .trimEnd('.', ' ')
        if (clean.endsWith(".tar.gz") || clean.endsWith(".tar.bz2") ||
            clean.endsWith(".tar.xz") || clean.endsWith(".tar.zst")
        ) {
            return false
        }
        val parts = clean.split('.')
        if (parts.size < 3) return false
        val finalExt = parts.last()
        val prevExt = parts[parts.size - 2]
        val riskyFinal = finalExt in dangerousBinaryExtensions ||
            finalExt in apkExtensions ||
            finalExt in riskArchiveExtensions ||
            finalExt == "sh" || finalExt == "jar"
        return riskyFinal && prevExt in decoyMediaDocExtensions
    }

    private fun containsBidiOrZeroWidth(text: String): Boolean {
        for (i in 0 until text.length) {
            val c = text[i]
            if (c in bidiOrZeroWidthChars) return true
        }
        return false
    }

    private fun normalizeEncodedDotsAndSpaces(value: String): String {
        if (!value.contains('%')) return value
        return value
            .replace("%2e", ".")
            .replace("%20", " ")
            .replace("%00", "")
    }

    private fun extractLastExtension(fileNameLower: String): String {
        val clean = fileNameLower.substringBefore('?').substringBefore('#').substringAfterLast('/').trimEnd('.', ' ')
        val dot = clean.lastIndexOf('.')
        if (dot <= 0 || dot >= clean.length - 1) return ""
        return clean.substring(dot + 1)
    }

    private fun extractRawAuthority(rawUrl: String): String {
        return runCatching {
            val schemeEnd = rawUrl.indexOf("://")
            if (schemeEnd < 0) return ""
            val afterScheme = rawUrl.substring(schemeEnd + 3)
            afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        }.getOrElse {
            runCatching { URI(rawUrl).rawAuthority.orEmpty() }.getOrDefault("")
        }
    }

    private fun isTrustedHost(host: String): Boolean {
        return host in trustedInfoHosts || trustedInfoHosts.any { host.endsWith(".$it") }
    }

    private fun isPrivateOrLoopbackIpv4(a: Int, b: Int): Boolean {
        if (a == 127 || a == 10 || a == 0) return true
        if (a == 192 && b == 168) return true
        if (a == 172 && b in 16..31) return true
        if (a == 169 && b == 254) return true
        return false
    }

    private fun isPublicIpv4(host: String): Boolean {
        val octets = host.split('.')
        if (octets.size != 4) return false
        val nums = IntArray(4)
        for (i in 0 until 4) {
            val n = octets[i].toIntOrNull() ?: return false
            if (n !in 0..255) return false
            nums[i] = n
        }
        return !isPrivateOrLoopbackIpv4(nums[0], nums[1])
    }

    private fun isObfuscatedPublicIp(host: String): Boolean {
        // Decimal integer IPv4 (e.g. 3405803821) or hex IPv4 (e.g. 0xcb00712d)
        val ipValue: Long = when {
            host.startsWith("0x") && host.length in 3..10 -> host.substring(2).toLongOrNull(16) ?: return false
            host.all { it.isDigit() } && host.length in 8..10 -> host.toLongOrNull() ?: return false
            else -> return false
        }
        if (ipValue !in 0L..0xFFFFFFFFL) return false
        val a = ((ipValue shr 24) and 0xFFL).toInt()
        val b = ((ipValue shr 16) and 0xFFL).toInt()
        return !isPrivateOrLoopbackIpv4(a, b)
    }
}
