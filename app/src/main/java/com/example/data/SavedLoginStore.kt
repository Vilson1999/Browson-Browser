package com.example.data

import com.example.debug.BrowsonLog

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.model.SavedLoginEntry
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object SavedLoginStore {
    private const val PREFS_NAME = "browson_saved_logins"
    private const val KEY_ENCRYPTED_LOGINS = "encrypted_saved_logins_v1"
    private const val KEY_NEVER_SAVE_DOMAINS = "never_save_domains_json"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "browson_saved_logins_aes_key"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val CIPHER_PREFIX = "v1:"
    private const val EXPORT_FORMAT_V1 = "browson-encrypted-logins-v1"
    private const val EXPORT_PBKDF2_ITERATIONS = 120_000

    private val MULTI_PART_TLDS = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au",
        "co.in", "net.in", "org.in", "gov.in",
        "co.jp", "ne.jp", "or.jp",
        "com.br", "net.br", "org.br",
        "com.mx", "co.kr", "com.sg", "com.hk", "co.nz", "co.za"
    )

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var boundAppContext: java.lang.ref.WeakReference<Context>? = null

    @Volatile
    private var cachedEntries: List<SavedLoginEntry>? = null

    @Volatile
    private var cachedNeverDomains: Set<String>? = null

    // Process-local AES key used strictly if AndroidKeyStore is unavailable (e.g. JVM unit tests)
    @Volatile
    private var ephemeralJvmFallbackKey: SecretKey? = null

    fun init(context: Context) {
        val appCtx = context.applicationContext ?: context
        if (prefs == null || boundAppContext?.get() !== appCtx) {
            synchronized(this) {
                if (prefs == null || boundAppContext?.get() !== appCtx) {
                    prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    boundAppContext = java.lang.ref.WeakReference(appCtx)
                    cachedEntries = null
                    cachedNeverDomains = null
                }
            }
        }
    }

    fun isInitialized(): Boolean = prefs != null

    fun clearInMemoryCacheForTest() {
        cachedEntries = null
        cachedNeverDomains = null
    }

    fun normalizeLoginDomain(urlOrDomain: String): String {
        val raw = urlOrDomain.trim().lowercase(Locale.US)
        if (raw.isEmpty()) return ""
        val host = if (raw.contains("://")) {
            runCatching { Uri.parse(raw).host }.getOrNull().orEmpty()
                .ifBlank {
                    raw.substringAfter("://")
                        .substringBefore("/")
                        .substringBefore("?")
                        .substringBefore("#")
                }
        } else {
            raw.substringBefore("/").substringBefore("?").substringBefore("#")
        }
        val cleanHost = host.substringBefore(":").trimEnd('.').lowercase(Locale.US)
        return when {
            cleanHost.startsWith("www.") -> cleanHost.removePrefix("www.")
            else -> cleanHost
        }
    }

    fun registrableDomain(hostOrUrl: String): String {
        val host = normalizeLoginDomain(hostOrUrl)
        if (host.isBlank()) return ""
        val parts = host.split('.').filter { it.isNotBlank() }
        if (parts.size <= 2) return host
        val lastTwo = "${parts[parts.size - 2]}.${parts.last()}"
        return if (lastTwo in MULTI_PART_TLDS && parts.size >= 3) {
            "${parts[parts.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    private fun canonicalFamilyDomain(hostOrUrl: String): String {
        val reg = registrableDomain(hostOrUrl)
        return if (reg == "twitter.com") "x.com" else reg
    }

    fun domainsMatch(firstUrlOrDomain: String, secondUrlOrDomain: String): Boolean {
        val h1 = normalizeLoginDomain(firstUrlOrDomain)
        val h2 = normalizeLoginDomain(secondUrlOrDomain)
        if (h1.isBlank() || h2.isBlank()) return false
        if (h1 == h2) return true
        val r1 = canonicalFamilyDomain(h1)
        val r2 = canonicalFamilyDomain(h2)
        return r1.isNotBlank() && r1 == r2
    }

    @Synchronized
    fun getAllLogins(): List<SavedLoginEntry> {
        cachedEntries?.let { return it }
        val p = prefs ?: return emptyList()
        val encrypted = runCatching { p.getString(KEY_ENCRYPTED_LOGINS, null) }.getOrNull()
        val loaded = if (encrypted.isNullOrBlank()) {
            emptyList()
        } else {
            decryptEntries(encrypted)
        }
        cachedEntries = loaded
        return loaded
    }

    fun getLoginsForUrl(url: String): List<SavedLoginEntry> {
        val pageHost = normalizeLoginDomain(url)
        if (pageHost.isBlank()) return emptyList()
        return getAllLogins()
            .filter { entry -> domainsMatch(entry.domain, pageHost) }
            .sortedWith(
                compareByDescending<SavedLoginEntry> { it.domain == pageHost }
                    .thenByDescending { it.updatedAtMillis }
            )
    }

    fun findMatchingEntry(url: String, username: String): SavedLoginEntry? {
        val cleanUser = username.trim()
        if (cleanUser.isBlank()) return null
        return getLoginsForUrl(url).firstOrNull {
            it.username.equals(cleanUser, ignoreCase = true)
        }
    }

    fun isNeverSaveSite(urlOrDomain: String): Boolean {
        val reg = canonicalFamilyDomain(urlOrDomain)
        if (reg.isBlank()) return false
        val exact = normalizeLoginDomain(urlOrDomain)
        val blocked = getNeverSaveDomains()
        return exact in blocked || reg in blocked
    }

    @Synchronized
    fun addNeverSaveSite(urlOrDomain: String, sync: Boolean = false) {
        val target = canonicalFamilyDomain(urlOrDomain).ifBlank { normalizeLoginDomain(urlOrDomain) }
        if (target.isBlank()) return
        val updated = (getNeverSaveDomains() + target).toSortedSet()
        saveNeverSaveDomains(updated, sync)
    }

    @Synchronized
    fun clearNeverSaveSites(sync: Boolean = false) {
        saveNeverSaveDomains(emptySet(), sync)
    }

    @Synchronized
    fun getNeverSaveDomains(): Set<String> {
        cachedNeverDomains?.let { return it }
        val p = prefs ?: return emptySet()
        val raw = runCatching { p.getString(KEY_NEVER_SAVE_DOMAINS, null) }.getOrNull().orEmpty()
        val decodedJson = when {
            raw.isBlank() -> ""
            raw.startsWith(CIPHER_PREFIX) -> decryptString(raw).orEmpty()
            else -> raw
        }
        val set = runCatching {
            if (decodedJson.isBlank()) emptySet()
            else {
                val arr = JSONArray(decodedJson)
                buildSet {
                    for (i in 0 until arr.length()) {
                        val d = arr.optString(i).trim().lowercase(Locale.US)
                        if (d.isNotEmpty()) add(d)
                    }
                }
            }
        }.getOrDefault(emptySet())
        cachedNeverDomains = set
        if (raw.isNotBlank() && !raw.startsWith(CIPHER_PREFIX) && set.isNotEmpty()) {
            saveNeverSaveDomains(set, sync = false)
        }
        return set
    }

    @Synchronized
    fun saveLogin(
        originUrl: String,
        username: String,
        password: String,
        sync: Boolean = false
    ): SavedLoginEntry? {
        val cleanUser = username.trim()
        if (cleanUser.isEmpty() || password.isEmpty()) return null
        val domain = normalizeLoginDomain(originUrl)
        if (domain.isEmpty()) return null
        val cleanOrigin = originUrl.trim().ifBlank { "https://$domain" }
        val now = System.currentTimeMillis()
        val current = getAllLogins()
        val existing = current.firstOrNull { entry ->
            domainsMatch(entry.domain, domain) && entry.username.equals(cleanUser, ignoreCase = true)
        }
        val saved = if (existing != null) {
            existing.copy(
                domain = domain,
                originUrl = cleanOrigin,
                username = cleanUser,
                password = password,
                updatedAtMillis = now
            )
        } else {
            SavedLoginEntry(
                id = UUID.randomUUID().toString(),
                domain = domain,
                originUrl = cleanOrigin,
                username = cleanUser,
                password = password,
                updatedAtMillis = now
            )
        }
        val nextList = listOf(saved) + current.filterNot { it.id == saved.id }
        persistEntries(nextList, sync)
        // Re-allow prompts if user explicitly saved
        val fam = canonicalFamilyDomain(domain)
        val blocked = getNeverSaveDomains()
        if (domain in blocked || fam in blocked) {
            saveNeverSaveDomains(blocked - domain - fam, sync)
        }
        return saved
    }

    @Synchronized
    fun deleteLogin(id: String, sync: Boolean = false): List<SavedLoginEntry> {
        val next = getAllLogins().filterNot { it.id == id }
        persistEntries(next, sync)
        return next
    }

    @Synchronized
    fun clearAllLogins(sync: Boolean = false) {
        persistEntries(emptyList(), sync)
    }

    @Synchronized
    fun flush(sync: Boolean = true) {
        val entries = cachedEntries ?: getAllLogins()
        persistEntries(entries, sync)
    }

    fun exportEncryptedLoginsPayload(passphrase: String): Result<String> = runCatching {
        require(passphrase.length >= 4) { "Password must be at least 4 characters" }
        val entries = getAllLogins()
        require(entries.isNotEmpty()) { "No saved logins to export" }
        val plainJson = encodeEntriesJson(entries)
        val rng = SecureRandom()
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val iv = ByteArray(GCM_IV_BYTES).also { rng.nextBytes(it) }
        val secretKey = deriveExportAesKey(passphrase, salt, EXPORT_PBKDF2_ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encryptedBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        JSONObject()
            .put("format", EXPORT_FORMAT_V1)
            .put("kdf", "PBKDF2WithHmacSHA256")
            .put("iterations", EXPORT_PBKDF2_ITERATIONS)
            .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(encryptedBytes, Base64.NO_WRAP))
            .toString(2)
    }

    @Synchronized
    fun importEncryptedLoginsPayload(rawPayload: String, passphrase: String): Result<Int> = runCatching {
        require(passphrase.isNotEmpty()) { "Password is required" }
        val obj = JSONObject(rawPayload.trim())
        require(obj.optString("format") == EXPORT_FORMAT_V1) { "Unsupported logins backup format" }
        val iterations = obj.optInt("iterations", EXPORT_PBKDF2_ITERATIONS).coerceIn(10_000, 500_000)
        val salt = Base64.decode(obj.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(obj.getString("iv"), Base64.NO_WRAP)
        val encryptedBytes = Base64.decode(obj.getString("data"), Base64.NO_WRAP)
        require(salt.size >= 8 && iv.size >= GCM_IV_BYTES && encryptedBytes.isNotEmpty()) {
            "Corrupted encrypted logins file"
        }

        val secretKey = deriveExportAesKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainJson = try {
            String(cipher.doFinal(encryptedBytes), Charsets.UTF_8)
        } catch (e: Exception) {
            BrowsonLog.d("SavedLoginStore") { "Encrypted logins decrypt failed: ${e::class.java.simpleName}" }
            throw IllegalArgumentException("Incorrect password or corrupted backup file")
        }

        val imported = decodeEntriesJson(plainJson)
        var count = 0
        imported.reversed().forEach { entry ->
            if (saveLogin(entry.originUrl, entry.username, entry.password, sync = false) != null) {
                count++
            }
        }
        flush(sync = true)
        count
    }

    @Synchronized
    fun mergeImportedLoginsAndNeverDomains(
        entries: List<SavedLoginEntry>,
        neverDomains: Set<String> = emptySet(),
        sync: Boolean = true
    ): Int {
        var count = 0
        entries.reversed().forEach { entry ->
            if (saveLogin(entry.originUrl, entry.username, entry.password, sync = false) != null) {
                count++
            }
        }
        if (neverDomains.isNotEmpty()) {
            val cleaned = neverDomains.mapNotNull { raw ->
                normalizeLoginDomain(raw).takeIf { it.isNotEmpty() }
            }.toSet()
            if (cleaned.isNotEmpty()) {
                saveNeverSaveDomains(getNeverSaveDomains() + cleaned, sync = false)
            }
        }
        flush(sync = sync)
        return count
    }

    private fun deriveExportAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKey {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        val keyBytes = try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun saveNeverSaveDomains(domains: Set<String>, sync: Boolean) {
        cachedNeverDomains = domains
        val p = prefs ?: return
        val arr = JSONArray()
        domains.forEach { arr.put(it) }
        val plain = arr.toString()
        val stored = encryptString(plain) ?: plain
        val editor = p.edit().putString(KEY_NEVER_SAVE_DOMAINS, stored)
        if (sync) editor.commit() else editor.apply()
    }

    private fun persistEntries(entries: List<SavedLoginEntry>, sync: Boolean) {
        cachedEntries = entries
        val p = prefs ?: return
        val json = encodeEntriesJson(entries)
        val encrypted = encryptString(json) ?: return
        val editor = p.edit().putString(KEY_ENCRYPTED_LOGINS, encrypted)
        if (sync) editor.commit() else editor.apply()
    }

    private fun encodeEntriesJson(entries: List<SavedLoginEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("domain", e.domain)
                    .put("originUrl", e.originUrl)
                    .put("username", e.username)
                    .put("password", e.password)
                    .put("updatedAtMillis", e.updatedAtMillis)
            )
        }
        return arr.toString()
    }

    private fun decodeEntriesJson(rawJson: String): List<SavedLoginEntry> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val domain = obj.optString("domain").trim()
                    val username = obj.optString("username").trim()
                    val password = obj.optString("password")
                    if (id.isEmpty() || domain.isEmpty() || username.isEmpty() || password.isEmpty()) continue
                    add(
                        SavedLoginEntry(
                            id = id,
                            domain = domain,
                            originUrl = obj.optString("originUrl", "https://$domain"),
                            username = username,
                            password = password,
                            updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
                        )
                    )
                }
            }.sortedByDescending { it.updatedAtMillis }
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

    private fun decryptEntries(stored: String): List<SavedLoginEntry> {
        val plain = decryptString(stored) ?: return emptyList()
        return decodeEntriesJson(plain)
    }
}
