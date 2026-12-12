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
 * Lite, zero-bloat App Security shield protecting Browson against harmful websites,
 * phishing/credential-spoof links, scareware, and disguised virus/executable downloads.
 * Operates completely in-memory with O(1) deterministic checks and zero extra permissions.
 */
object AppSecurityGuard {

    @Volatile
    var isEnabled: Boolean = true

    private val dangerousBinaryExtensions = setOf(
        "exe", "bat", "cmd", "scr", "vbs", "vbe", "pif", "msi", "msp",
        "ps1", "psm1", "hta", "cpl", "reg", "wsf", "wsh", "jse", "dll", "sys", "lnk"
    )

    private val decoyMediaDocExtensions = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "rtf",
        "jpg", "jpeg", "png", "gif", "webp", "svg", "mp3", "mp4", "mkv",
        "avi", "mov", "zip", "rar", "7z"
    )

    private val apkExtensions = setOf("apk", "xapk", "apks", "apkm")

    private val executableSpoofedMimeTokens = listOf(
        "application/x-msdownload",
        "application/x-dosexec",
        "application/x-msdos-program",
        "application/x-bat",
        "application/x-sh",
        "application/vnd.microsoft.portable-executable"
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
        "free-robux-generator"
    )

    private val trustedInfoHosts = setOf(
        "google.com", "support.google.com", "github.com", "wikipedia.org",
        "en.wikipedia.org", "developer.android.com", "android.com", "microsoft.com",
        "stackoverflow.com", "reddit.com", "youtube.com", "bbc.com", "techcrunch.com"
    )

    private val brandHomographTargets = listOf(
        "google", "paypal", "apple", "amazon", "microsoft", "github",
        "facebook", "instagram", "whatsapp", "binance", "coinbase", "netflix"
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

        // 2. Punycode homograph attack check with sensitive login/brand tokens
        val labels = host.split('.')
        val hasPunycode = labels.any { it.startsWith("xn--") }
        if (hasPunycode) {
            val looksLikeAuthOrBrand = lower.contains("login") ||
                lower.contains("signin") ||
                lower.contains("verify") ||
                lower.contains("wallet") ||
                lower.contains("bank") ||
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

        val cleanPath = lower.substringBefore('?').substringBefore('#')
        val lastSegment = cleanPath.substringAfterLast('/', "")

        // 3. Direct navigation to Windows/script virus payloads or double-extension malware lures
        val navExtension = extractLastExtension(lastSegment)
        if (navExtension in dangerousBinaryExtensions || hasDoubleExtensionDisguise(lastSegment)) {
            return WebsiteThreat(
                title = "Harmful File Link Blocked",
                description = "Direct link to potentially harmful executable ($lastSegment).",
                host = host,
                ruleId = "app-security:harmful-executable-url"
            )
        }

        // 4. Unencrypted HTTP raw public IPv4 serving apps, archives, or login lures
        if (lower.startsWith("http://") && isPublicIpv4(host)) {
            val isRiskyPayload = navExtension in apkExtensions ||
                navExtension in dangerousBinaryExtensions ||
                navExtension == "sh" || navExtension == "jar" || navExtension == "bin" ||
                lower.contains("login") || lower.contains("signin") ||
                lower.contains("verify") || lower.contains("wallet") || lower.contains("update")
            if (isRiskyPayload) {
                return WebsiteThreat(
                    title = "Unverified IP Threat Blocked",
                    description = "Blocked unencrypted HTTP IP address ($host) attempting risky payload or credential prompt.",
                    host = host,
                    ruleId = "app-security:insecure-ip-payload"
                )
            }
        }

        // 5. Scareware / fake virus warning URL lures (excluding trusted info domains)
        if (!isTrustedHost(host)) {
            val matchedLure = scarewareUrlPatterns.firstOrNull { lower.contains(it) }
            if (matchedLure != null) {
                return WebsiteThreat(
                    title = "Scareware / Virus Lure Blocked",
                    description = "$host contains deceptive virus-scam URL patterns.",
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

        val lowerName = fileName.trim().lowercase(Locale.US)
        val lowerMime = mimeType?.trim()?.lowercase(Locale.US).orEmpty()
        val ext = extractLastExtension(lowerName)

        // 1. Disguised double-extension virus filename (e.g. invoice.pdf.apk or photo.jpg.exe)
        if (hasDoubleExtensionDisguise(lowerName)) {
            return DownloadSecurityVerdict(
                riskLevel = DownloadRiskLevel.DANGEROUS,
                title = "Disguised Virus Risk",
                message = "\"$fileName\" uses a misleading double file extension often used by malware.",
                ruleId = "app-security:double-extension"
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
            val isInsecureHttp = url.trim().lowercase(Locale.US).startsWith("http://")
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

        return DownloadSecurityVerdict(
            riskLevel = DownloadRiskLevel.SAFE,
            title = "Verified File Type",
            message = "No harmful patterns detected.",
            ruleId = "app-security:safe"
        )
    }

    internal fun hasDoubleExtensionDisguise(fileNameLower: String): Boolean {
        val clean = fileNameLower.substringBefore('?').substringBefore('#')
        if (clean.endsWith(".tar.gz") || clean.endsWith(".tar.bz2") ||
            clean.endsWith(".tar.xz") || clean.endsWith(".tar.zst")
        ) {
            return false
        }
        val parts = clean.split('.')
        if (parts.size < 3) return false
        val finalExt = parts.last()
        val prevExt = parts[parts.size - 2]
        val riskyFinal = finalExt in dangerousBinaryExtensions || finalExt in apkExtensions || finalExt == "sh" || finalExt == "jar"
        return riskyFinal && prevExt in decoyMediaDocExtensions
    }

    private fun extractLastExtension(fileNameLower: String): String {
        val clean = fileNameLower.substringBefore('?').substringBefore('#').substringAfterLast('/')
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

    private fun isPublicIpv4(host: String): Boolean {
        val octets = host.split('.')
        if (octets.size != 4) return false
        val nums = octets.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        val (a, b, _, _) = nums
        if (a == 127 || a == 10 || a == 0) return false
        if (a == 192 && b == 168) return false
        if (a == 172 && b in 16..31) return false
        if (a == 169 && b == 254) return false
        return true
    }
}
