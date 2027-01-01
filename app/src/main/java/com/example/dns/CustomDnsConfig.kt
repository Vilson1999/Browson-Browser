package com.example.dns

import android.content.Context
import android.content.SharedPreferences
import com.example.network.DnsProvider
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale
import java.util.UUID

data class CustomDnsServer(
    val id: String,
    val name: String,
    val address: String,
    val isDoh: Boolean,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isDot: Boolean = false
) {
    val summary: String
        get() = when {
            isDoh -> "Custom DoH • $address"
            isDot -> "Custom DoT • $address"
            else -> "Custom DNS • $address"
        }

    fun hostPort(): Pair<String, Int> {
        if (isDoh) {
            val uri = runCatching { URI(address) }.getOrNull()
            val uriHost = uri?.host.orEmpty()
            val uriPort = uri?.port?.takeIf { it in 1..65535 } ?: 443
            return uriHost.lowercase(Locale.US) to uriPort
        }
        if (isDot) {
            val stripped = address.trim()
                .removePrefix("tls://")
                .removePrefix("TLS://")
                .substringBefore('/')
            val (host, port) = parseBareHostPort(stripped, defaultPort = 853)
            return host.lowercase(Locale.US) to port
        }
        return parseBareHostPort(address.trim(), defaultPort = 53)
    }

    private fun parseBareHostPort(trimmed: String, defaultPort: Int): Pair<String, Int> {
        if (trimmed.startsWith("[")) {
            val closeBracket = trimmed.indexOf(']')
            if (closeBracket > 1) {
                val host = trimmed.substring(1, closeBracket)
                val portPart = trimmed.substring(closeBracket + 1)
                val port = if (portPart.startsWith(":")) {
                    portPart.drop(1).toIntOrNull()?.takeIf { it in 1..65535 } ?: defaultPort
                } else {
                    defaultPort
                }
                return host to port
            }
        }
        val colonCount = trimmed.count { it == ':' }
        if (colonCount == 1) {
            val host = trimmed.substringBefore(':')
            val port = trimmed.substringAfter(':').toIntOrNull()?.takeIf { it in 1..65535 } ?: defaultPort
            return host to port
        }
        return trimmed to defaultPort
    }
}

object CustomDnsValidator {

    private val IPV4_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val HOSTNAME_REGEX = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)*$")

    fun parseAndValidate(
        rawName: String,
        rawAddress: String,
        forceDoh: Boolean? = null
    ): Result<CustomDnsServer> {
        val trimmedAddr = rawAddress.trim()
        if (trimmedAddr.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a DNS server IP, hostname, or DoH URL"))
        }
        if (trimmedAddr.any { it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("DNS address cannot contain spaces"))
        }
        if (trimmedAddr.startsWith("http://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("DoH endpoints must use https://"))
        }

        if (forceDoh != true && trimmedAddr.startsWith("tls://", ignoreCase = true)) {
            val withoutScheme = trimmedAddr.substring(6).substringBefore('/').trim()
            val (dotHost, dotPort) = splitHostAndPort(withoutScheme)
                ?: return Result.failure(IllegalArgumentException("Invalid DoT server address or port"))
            if (!isValidHostOrIp(dotHost)) {
                return Result.failure(IllegalArgumentException("Enter a valid DoT hostname or IP address"))
            }
            val effectivePort = dotPort ?: 853
            val normalizedHost = if (dotHost.contains(':') && !dotHost.startsWith("[")) "[$dotHost]" else dotHost
            val normalizedUrl = if (effectivePort == 853) "tls://$normalizedHost" else "tls://$normalizedHost:$effectivePort"
            val label = rawName.trim().ifBlank { dotHost }
            return Result.success(
                CustomDnsServer(
                    id = "custom_dns_${UUID.randomUUID().toString().take(8)}",
                    name = label,
                    address = normalizedUrl,
                    isDoh = false,
                    isDot = true
                )
            )
        }

        val treatAsDoh = forceDoh ?: (
            trimmedAddr.startsWith("https://", ignoreCase = true) ||
                trimmedAddr.contains("/")
            )

        if (treatAsDoh) {
            val normalizedUrl = if (trimmedAddr.startsWith("https://", ignoreCase = true)) {
                "https://" + trimmedAddr.substring(8)
            } else if (!trimmedAddr.contains("://")) {
                "https://$trimmedAddr"
            } else {
                return Result.failure(IllegalArgumentException("Unsupported URL scheme; use https://"))
            }

            val uri = runCatching { URI(normalizedUrl) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid DoH URL format"))
            val host = uri.host?.lowercase(Locale.US)?.trim().orEmpty()
            if (host.isEmpty() || !isValidHostOrIp(host)) {
                return Result.failure(IllegalArgumentException("Invalid DoH hostname"))
            }
            val finalUrl = if (uri.rawPath.isNullOrEmpty() || uri.rawPath == "/") {
                URI(
                    uri.scheme,
                    uri.rawUserInfo,
                    uri.host,
                    uri.port,
                    "/dns-query",
                    uri.rawQuery,
                    uri.rawFragment
                ).toString()
            } else {
                normalizedUrl
            }
            val label = rawName.trim().ifBlank { host }
            return Result.success(
                CustomDnsServer(
                    id = "custom_dns_${UUID.randomUUID().toString().take(8)}",
                    name = label,
                    address = finalUrl,
                    isDoh = true
                )
            )
        }

        if (trimmedAddr.contains("://") || trimmedAddr.contains("/")) {
            return Result.failure(IllegalArgumentException("Use a plain IP/hostname (e.g. 1.1.1.1) or select DoH"))
        }

        val (hostPart, portPart) = splitHostAndPort(trimmedAddr)
            ?: return Result.failure(IllegalArgumentException("Invalid DNS server address or port"))
        if (!isValidHostOrIp(hostPart)) {
            return Result.failure(IllegalArgumentException("Enter a valid IPv4, IPv6, or DNS hostname"))
        }
        val isImplicitDot = forceDoh != true && portPart == 853
        val normalizedAddress = if (isImplicitDot) {
            val hostWrapped = if (hostPart.contains(':')) "[$hostPart]" else hostPart
            "tls://$hostWrapped"
        } else if (portPart != null) {
            if (hostPart.contains(':') && !trimmedAddr.startsWith("[")) "[$hostPart]:$portPart"
            else if (trimmedAddr.startsWith("[")) "[$hostPart]:$portPart"
            else "$hostPart:$portPart"
        } else {
            hostPart
        }
        val label = rawName.trim().ifBlank { if (isImplicitDot) hostPart else normalizedAddress }
        return Result.success(
            CustomDnsServer(
                id = "custom_dns_${UUID.randomUUID().toString().take(8)}",
                name = label,
                address = normalizedAddress,
                isDoh = false,
                isDot = isImplicitDot
            )
        )
    }

    private fun splitHostAndPort(raw: String): Pair<String, Int?>? {
        if (raw.startsWith("[")) {
            val closeIdx = raw.indexOf(']')
            if (closeIdx <= 1) return null
            val host = raw.substring(1, closeIdx)
            val rest = raw.substring(closeIdx + 1)
            if (rest.isEmpty()) return host to null
            if (!rest.startsWith(":")) return null
            val port = rest.drop(1).toIntOrNull() ?: return null
            if (port !in 1..65535) return null
            return host to port
        }
        val colons = raw.count { it == ':' }
        if (colons == 1) {
            val host = raw.substringBefore(':')
            val port = raw.substringAfter(':').toIntOrNull() ?: return null
            if (port !in 1..65535) return null
            return host to port
        }
        return raw to null
    }

    private fun isValidHostOrIp(host: String): Boolean {
        val lower = host.lowercase(Locale.US)
        val v4 = IPV4_REGEX.matchEntire(lower)
        if (v4 != null) {
            return v4.groupValues.drop(1).all { octet ->
                val n = octet.toIntOrNull()
                n != null && n in 0..255
            }
        }
        if (lower.contains(':')) {
            // Basic IPv6 literal validation
            return lower.all { it in '0'..'9' || it in 'a'..'f' || it == ':' } &&
                lower.count { it == ':' } >= 2
        }
        if (!lower.contains('.')) return false
        if (lower.all { it.isDigit() || it == '.' }) return false
        return HOSTNAME_REGEX.matches(lower)
    }
}

object CustomDnsStore {
    private const val PREFS_NAME = "browson_dns_prefs"
    private const val KEY_PROVIDER = "selected_dns_provider"
    private const val KEY_ACTIVE_CUSTOM_ID = "active_custom_dns_id"
    private const val KEY_CUSTOM_LIST_JSON = "custom_dns_list_json"
    private const val KEY_DNS_ENABLED = "dns_enabled"

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isInitialized(): Boolean = prefs != null

    fun loadDnsEnabled(): Boolean {
        val p = prefs ?: return true
        return p.getBoolean(KEY_DNS_ENABLED, true)
    }

    @JvmOverloads
    fun saveDnsEnabled(enabled: Boolean, sync: Boolean = false) {
        val editor = prefs?.edit()?.putBoolean(KEY_DNS_ENABLED, enabled) ?: return
        if (sync) editor.commit() else editor.apply()
    }

    fun loadProvider(): DnsProvider {
        val p = prefs ?: return DnsProvider.CLOUDFLARE
        val raw = p.getString(KEY_PROVIDER, DnsProvider.CLOUDFLARE.name) ?: return DnsProvider.CLOUDFLARE
        val loaded = runCatching { DnsProvider.valueOf(raw) }.getOrDefault(DnsProvider.CLOUDFLARE)
        return if (loaded == DnsProvider.SYSTEM) DnsProvider.CLOUDFLARE else loaded
    }

    @JvmOverloads
    fun saveProvider(provider: DnsProvider, sync: Boolean = false) {
        val p = prefs ?: return
        val normalized = if (provider == DnsProvider.SYSTEM) DnsProvider.CLOUDFLARE else provider
        val editor = p.edit().putString(KEY_PROVIDER, normalized.name)
        if (sync) editor.commit() else editor.apply()
    }

    fun loadActiveCustomId(): String? {
        val p = prefs ?: return null
        return p.getString(KEY_ACTIVE_CUSTOM_ID, null)?.takeIf { it.isNotBlank() }
    }

    @JvmOverloads
    fun saveActiveCustomId(id: String?, sync: Boolean = false) {
        val editor = prefs?.edit() ?: return
        if (id.isNullOrBlank()) {
            editor.remove(KEY_ACTIVE_CUSTOM_ID)
        } else {
            editor.putString(KEY_ACTIVE_CUSTOM_ID, id)
        }
        if (sync) editor.commit() else editor.apply()
    }

    fun loadCustomServers(): List<CustomDnsServer> {
        val p = prefs ?: return emptyList()
        val raw = p.getString(KEY_CUSTOM_LIST_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    val address = obj.optString("address")
                    if (id.isBlank() || name.isBlank() || address.isBlank()) continue
                    add(
                        CustomDnsServer(
                            id = id,
                            name = name,
                            address = address,
                            isDoh = obj.optBoolean("isDoh", address.startsWith("https://")),
                            createdAtMillis = obj.optLong("createdAtMillis", 0L),
                            isDot = obj.optBoolean("isDot", address.startsWith("tls://", ignoreCase = true))
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @JvmOverloads
    fun saveCustomServers(servers: List<CustomDnsServer>, sync: Boolean = false) {
        val p = prefs ?: return
        val arr = JSONArray()
        servers.forEach { server ->
            arr.put(
                JSONObject()
                    .put("id", server.id)
                    .put("name", server.name)
                    .put("address", server.address)
                    .put("isDoh", server.isDoh)
                    .put("isDot", server.isDot)
                    .put("createdAtMillis", server.createdAtMillis)
            )
        }
        val editor = p.edit().putString(KEY_CUSTOM_LIST_JSON, arr.toString())
        if (sync) editor.commit() else editor.apply()
    }
}
