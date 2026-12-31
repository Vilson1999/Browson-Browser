package com.example.proxy

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.security.KeyStore
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class ProxyType(
    val label: String,
    val scheme: String,
    val defaultPort: Int,
    val description: String
) {
    HTTP("HTTP", "http", 8080, "Standard HTTP proxy"),
    HTTPS("HTTPS", "https", 443, "TLS-encrypted HTTP proxy"),
    SOCKS4("SOCKS4", "socks4", 1080, "SOCKS4 TCP proxy (IPv4)"),
    SOCKS4A("SOCKS4a", "socks4a", 1080, "SOCKS4a with remote DNS"),
    SOCKS5("SOCKS5", "socks5", 1080, "SOCKS5 TCP proxy with auth"),
    SOCKS5H("SOCKS5h", "socks5h", 1080, "SOCKS5h with remote DNS"),
    DIRECT("Direct", "direct", 0, "Bypass proxy (direct connection)");

    val webViewScheme: String
        get() = when (this) {
            SOCKS4A -> "socks4"
            SOCKS5H -> "socks5"
            else -> scheme
        }

    val requiresEndpoint: Boolean
        get() = this != DIRECT

    val supportsAuth: Boolean
        get() = this == HTTP || this == HTTPS || this == SOCKS5 || this == SOCKS5H

    companion object {
        fun fromScheme(raw: String): ProxyType? = when (raw.trim().lowercase(Locale.US)) {
            "http" -> HTTP
            "https" -> HTTPS
            "socks4" -> SOCKS4
            "socks4a" -> SOCKS4A
            "socks", "socks5" -> SOCKS5
            "socks5h" -> SOCKS5H
            "direct", "none" -> DIRECT
            else -> null
        }

        fun fromStorage(raw: String): ProxyType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: fromScheme(raw)
                ?: HTTP
    }
}

data class ProxyServer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: ProxyType,
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = "",
    val bypassRules: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val hasAuth: Boolean
        get() = username.isNotBlank() || password.isNotBlank()

    val requiresSocksAuthWarning: Boolean
        get() = hasAuth && (type == ProxyType.SOCKS5 || type == ProxyType.SOCKS5H)

    val formattedHost: String
        get() {
            val trimmed = host.trim().removePrefix("[").removeSuffix("]")
            return if (trimmed.contains(':')) "[$trimmed]" else trimmed
        }

    val displayEndpoint: String
        get() = if (!type.requiresEndpoint) "Direct connection" else "$formattedHost:$port"

    fun webViewRule(): String {
        if (!type.requiresEndpoint) return "direct://"
        return "${type.webViewScheme}://$formattedHost:$port"
    }
}

enum class ProxyCheckState {
    CHECKING,
    CONNECTED,
    FAILED
}

data class ProxyConnectionResult(
    val isConnected: Boolean,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null
)

data class ProxySettings(
    val enabled: Boolean = false,
    val servers: List<ProxyServer> = emptyList(),
    val activeProxyId: String? = null,
    val globalBypassRules: String = DEFAULT_BYPASS_RULES,
    val routeDownloads: Boolean = true,
    val routeSuggestions: Boolean = true,
    val directFallback: Boolean = false,
    val incognitoOnly: Boolean = false
) {
    val activeServer: ProxyServer?
        get() = servers.firstOrNull { it.id == activeProxyId }

    val activeLabel: String
        get() = activeServer?.name ?: "None"

    companion object {
        const val DEFAULT_BYPASS_RULES = "localhost, 127.0.0.1, ::1, <local>"
    }
}

object ProxyValidator {
    private val HOST_CHAR_REGEX = Regex("^[a-zA-Z0-9._:\\[\\]-]+$")
    private val SCHEME_PREFIX_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")

    fun parseBypassList(raw: String): List<String> = raw
        .split(',', ';', '\n', '\r')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

    fun normalizeBypassRules(raw: String): String =
        parseBypassList(raw).joinToString(", ")

    private fun decodeUriComponent(raw: String): String {
        if (!raw.contains('%')) return raw
        return runCatching {
            java.net.URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(raw)
    }

    fun tryParseUri(raw: String): ProxyServer? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val looksLikeUri = trimmed.contains("://") || trimmed.contains('@')
        if (!looksLikeUri) return null

        val normalized = if (trimmed.contains("://")) trimmed else "http://$trimmed"
        val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        val type = ProxyType.fromScheme(scheme) ?: return null
        if (!type.requiresEndpoint) {
            return ProxyServer(name = "Direct", type = type, host = "", port = 0)
        }
        val rawHost = uri.host?.trim()?.removePrefix("[")?.removeSuffix("]").orEmpty()
        if (rawHost.isBlank()) return null
        val port = if (uri.port in 1..65535) uri.port else type.defaultPort
        val rawUserInfo = uri.rawUserInfo.orEmpty()
        val username = decodeUriComponent(
            if (rawUserInfo.contains(':')) rawUserInfo.substringBefore(':') else rawUserInfo
        )
        val password = decodeUriComponent(
            if (rawUserInfo.contains(':')) rawUserInfo.substringAfter(':') else ""
        )
        return ProxyServer(
            name = "$rawHost:$port",
            type = type,
            host = rawHost,
            port = port,
            username = username,
            password = password
        )
    }

    fun parseAndValidate(
        name: String,
        type: ProxyType,
        host: String,
        portText: String,
        username: String = "",
        password: String = "",
        bypassRules: String = ""
    ): Result<ProxyServer> {
        val cleanNameInput = name.trim()
        val cleanBypass = normalizeBypassRules(bypassRules)

        if (!type.requiresEndpoint) {
            val resolvedName = cleanNameInput.ifBlank { "Direct" }
            return Result.success(
                ProxyServer(
                    name = resolvedName,
                    type = ProxyType.DIRECT,
                    host = "",
                    port = 0,
                    bypassRules = cleanBypass
                )
            )
        }

        val rawHostInput = host.trim()
        if (rawHostInput.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a proxy host or IP address"))
        }

        // Allow pasting a full URI like socks5://user:pass@host:1080 directly in the host field.
        if (rawHostInput.contains("://") || rawHostInput.contains('@')) {
            val parsedUri = tryParseUri(rawHostInput)
                ?: return Result.failure(IllegalArgumentException("Invalid proxy URL format"))
            val resolvedName = cleanNameInput.ifBlank { "${parsedUri.type.label} ${parsedUri.displayEndpoint}" }
            val resolvedPort = portText.trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: parsedUri.port
            return Result.success(
                parsedUri.copy(
                    name = resolvedName,
                    port = resolvedPort,
                    username = username.trim().ifEmpty { parsedUri.username },
                    password = if (password.isNotEmpty()) password else parsedUri.password,
                    bypassRules = cleanBypass
                )
            )
        }

        var extractedHost = rawHostInput
        var extractedPortText = portText.trim()

        // Support host:port or [ipv6]:port entered in the host field when port is blank.
        if (extractedPortText.isEmpty()) {
            if (extractedHost.startsWith("[") && extractedHost.contains("]:")) {
                extractedPortText = extractedHost.substringAfter("]:")
                extractedHost = extractedHost.substringBefore("]:").removePrefix("[")
            } else if (extractedHost.count { it == ':' } == 1) {
                extractedPortText = extractedHost.substringAfter(":")
                extractedHost = extractedHost.substringBefore(":")
            }
        }

        val cleanHost = extractedHost.trim().removePrefix("[").removeSuffix("]")
        if (cleanHost.isEmpty() || SCHEME_PREFIX_REGEX.containsMatchIn(cleanHost)) {
            return Result.failure(IllegalArgumentException("Enter a valid hostname or IP address"))
        }
        if (cleanHost.any { it.isWhitespace() || it == '/' || it == '?' || it == '#' }) {
            return Result.failure(IllegalArgumentException("Host cannot contain spaces or paths"))
        }
        if (!HOST_CHAR_REGEX.matches(cleanHost)) {
            return Result.failure(IllegalArgumentException("Host contains invalid characters"))
        }

        val parsedPort = extractedPortText.toIntOrNull()
        if (parsedPort == null || parsedPort !in 1..65535) {
            return Result.failure(IllegalArgumentException("Port must be between 1 and 65535"))
        }

        val cleanUser = username.trim()
        val displayEndpoint = if (cleanHost.contains(':')) "[$cleanHost]:$parsedPort" else "$cleanHost:$parsedPort"
        val resolvedName = cleanNameInput.ifBlank { "${type.label} $displayEndpoint" }

        return Result.success(
            ProxyServer(
                name = resolvedName,
                type = type,
                host = cleanHost,
                port = parsedPort,
                username = if (type.supportsAuth) cleanUser else "",
                password = if (type.supportsAuth) password else "",
                bypassRules = cleanBypass
            )
        )
    }
}

object ProxyStore {
    private const val PREFS_NAME = "browson_proxy_prefs"
    private const val KEY_ENABLED = "proxy_enabled"
    private const val KEY_ACTIVE_ID = "active_proxy_id"
    private const val KEY_GLOBAL_BYPASS = "proxy_global_bypass"
    private const val KEY_ROUTE_DOWNLOADS = "proxy_route_downloads"
    private const val KEY_ROUTE_SUGGESTIONS = "proxy_route_suggestions"
    private const val KEY_DIRECT_FALLBACK = "proxy_direct_fallback"
    private const val KEY_INCOGNITO_ONLY = "proxy_incognito_only"
    private const val KEY_ENCRYPTED_SERVERS = "encrypted_proxy_servers_v1"

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "browson_proxy_creds_aes_key"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val CIPHER_PREFIX = "v1:"

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var boundAppContext: java.lang.ref.WeakReference<Context>? = null

    @Volatile
    private var ephemeralJvmFallbackKey: SecretKey? = null

    fun init(context: Context) {
        val appCtx = context.applicationContext ?: context
        if (prefs == null || boundAppContext?.get() !== appCtx) {
            synchronized(this) {
                if (prefs == null || boundAppContext?.get() !== appCtx) {
                    prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    boundAppContext = java.lang.ref.WeakReference(appCtx)
                }
            }
        }
    }

    fun isInitialized(): Boolean = prefs != null

    fun loadSettings(): ProxySettings {
        val p = prefs ?: return ProxySettings()
        val servers = loadServers()
        val activeId = p.getString(KEY_ACTIVE_ID, null)?.takeIf { id -> servers.any { it.id == id } }
        return ProxySettings(
            enabled = p.getBoolean(KEY_ENABLED, false),
            servers = servers,
            activeProxyId = activeId,
            globalBypassRules = p.getString(KEY_GLOBAL_BYPASS, ProxySettings.DEFAULT_BYPASS_RULES)
                ?: ProxySettings.DEFAULT_BYPASS_RULES,
            routeDownloads = p.getBoolean(KEY_ROUTE_DOWNLOADS, true),
            routeSuggestions = p.getBoolean(KEY_ROUTE_SUGGESTIONS, true),
            directFallback = p.getBoolean(KEY_DIRECT_FALLBACK, false),
            incognitoOnly = p.getBoolean(KEY_INCOGNITO_ONLY, false)
        )
    }

    fun loadServers(): List<ProxyServer> {
        val stored = prefs?.getString(KEY_ENCRYPTED_SERVERS, null).orEmpty()
        if (stored.isBlank()) return emptyList()
        val plainJson = decryptString(stored) ?: return emptyList()
        return decodeServersJson(plainJson)
    }

    fun saveServers(servers: List<ProxyServer>, sync: Boolean = false) {
        val p = prefs ?: return
        val json = encodeServersJson(servers)
        val encrypted = encryptString(json) ?: return
        p.edit().putString(KEY_ENCRYPTED_SERVERS, encrypted).persist(sync)
    }

    fun saveEnabled(enabled: Boolean, sync: Boolean = false) {
        prefs?.edit()?.putBoolean(KEY_ENABLED, enabled)?.persist(sync)
    }

    fun saveActiveId(id: String?, sync: Boolean = false) {
        prefs?.edit()?.putString(KEY_ACTIVE_ID, id)?.persist(sync)
    }

    fun saveGlobalBypassRules(rules: String, sync: Boolean = false) {
        val normalized = ProxyValidator.normalizeBypassRules(rules)
        prefs?.edit()?.putString(KEY_GLOBAL_BYPASS, normalized)?.persist(sync)
    }

    fun saveRouteDownloads(enabled: Boolean, sync: Boolean = false) {
        prefs?.edit()?.putBoolean(KEY_ROUTE_DOWNLOADS, enabled)?.persist(sync)
    }

    fun saveRouteSuggestions(enabled: Boolean, sync: Boolean = false) {
        prefs?.edit()?.putBoolean(KEY_ROUTE_SUGGESTIONS, enabled)?.persist(sync)
    }

    fun saveDirectFallback(enabled: Boolean, sync: Boolean = false) {
        prefs?.edit()?.putBoolean(KEY_DIRECT_FALLBACK, enabled)?.persist(sync)
    }

    fun saveIncognitoOnly(enabled: Boolean, sync: Boolean = false) {
        prefs?.edit()?.putBoolean(KEY_INCOGNITO_ONLY, enabled)?.persist(sync)
    }

    private fun SharedPreferences.Editor.persist(sync: Boolean) {
        if (sync) commit() else apply()
    }

    fun encodeServersJson(servers: List<ProxyServer>): String {
        val arr = JSONArray()
        servers.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("type", s.type.name)
                    .put("host", s.host)
                    .put("port", s.port)
                    .put("username", s.username)
                    .put("password", s.password)
                    .put("bypassRules", s.bypassRules)
                    .put("createdAtMillis", s.createdAtMillis)
            )
        }
        return arr.toString()
    }

    fun decodeServersJson(raw: String): List<ProxyServer> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val type = ProxyType.fromStorage(obj.optString("type", "HTTP"))
                    val host = obj.optString("host", "").trim()
                    val port = obj.optInt("port", type.defaultPort)
                    if (type.requiresEndpoint && (host.isEmpty() || port !in 1..65535)) continue
                    add(
                        ProxyServer(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            name = obj.optString("name", if (type.requiresEndpoint) "$host:$port" else "Direct"),
                            type = type,
                            host = host,
                            port = if (type.requiresEndpoint) port else 0,
                            username = obj.optString("username", ""),
                            password = obj.optString("password", ""),
                            bypassRules = obj.optString("bypassRules", ""),
                            createdAtMillis = obj.optLong("createdAtMillis", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ksKey = runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        }.getOrNull()
        if (ksKey != null) return ksKey

        ephemeralJvmFallbackKey?.let { return it }
        synchronized(this) {
            ephemeralJvmFallbackKey?.let { return it }
            val gen = KeyGenerator.getInstance("AES")
            gen.init(256)
            return gen.generateKey().also { ephemeralJvmFallbackKey = it }
        }
    }

    private fun encryptString(plainText: String): String? {
        return runCatching {
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            "$CIPHER_PREFIX$ivB64:$dataB64"
        }.getOrNull()
    }

    private fun decryptString(stored: String): String? {
        if (!stored.startsWith(CIPHER_PREFIX)) return null
        val body = stored.removePrefix(CIPHER_PREFIX)
        val sep = body.indexOf(':')
        if (sep <= 0) return null
        val ivB64 = body.substring(0, sep)
        val dataB64 = body.substring(sep + 1)
        return runCatching {
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            if (iv.size < GCM_IV_BYTES) return null
            val encryptedBytes = Base64.decode(dataB64, Base64.NO_WRAP)
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(encryptedBytes), Charsets.UTF_8)
        }.getOrNull()
    }
}
