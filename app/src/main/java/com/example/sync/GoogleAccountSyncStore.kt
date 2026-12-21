package com.example.sync

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class GoogleSyncAccount(
    val sub: String,
    val email: String,
    val displayName: String,
    val photoUrl: String? = null
)

data class GoogleSyncOptions(
    val syncBookmarks: Boolean = true,
    val syncHomeBookmarks: Boolean = true,
    val syncSpeedDials: Boolean = true,
    val syncSettings: Boolean = true,
    val syncHistory: Boolean = true,
    val syncPasswords: Boolean = true,
    val autoSyncEnabled: Boolean = true
) {
    val enabledCategoryCount: Int
        get() = listOf(
            syncBookmarks,
            syncHomeBookmarks,
            syncSpeedDials,
            syncSettings,
            syncHistory,
            syncPasswords
        ).count { it }
}

data class GoogleSyncState(
    val isSignedIn: Boolean = false,
    val account: GoogleSyncAccount? = null,
    val options: GoogleSyncOptions = GoogleSyncOptions(),
    val hasPassphrase: Boolean = false,
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val lastSyncAtMillis: Long = 0L,
    val lastSyncStatus: String = "",
    val lastSyncSucceeded: Boolean = true,
    val errorMessage: String? = null
)

data class GoogleOAuthTokens(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtMillis: Long
)

data class PendingOAuthRequest(
    val state: String,
    val codeVerifier: String,
    val createdAtMillis: Long
)

object GoogleAccountSyncStore {
    const val PREFS_NAME = "browson_google_sync_prefs"

    private const val KEY_ACCOUNT_SUB = "account_sub"
    private const val KEY_ACCOUNT_EMAIL = "account_email"
    private const val KEY_ACCOUNT_NAME = "account_name"
    private const val KEY_ACCOUNT_PHOTO = "account_photo"

    private const val KEY_ENC_ACCESS_TOKEN = "enc_access_token_v1"
    private const val KEY_ENC_REFRESH_TOKEN = "enc_refresh_token_v1"
    private const val KEY_TOKEN_EXPIRES_AT = "token_expires_at_ms"
    private const val KEY_ENC_PASSPHRASE = "enc_sync_passphrase_v1"

    private const val KEY_PENDING_STATE = "enc_pending_oauth_state_v1"
    private const val KEY_PENDING_VERIFIER = "enc_pending_oauth_verifier_v1"
    private const val KEY_PENDING_CREATED_AT = "pending_oauth_created_at_ms"

    private const val KEY_SYNC_BOOKMARKS = "sync_bookmarks"
    private const val KEY_SYNC_HOME_BOOKMARKS = "sync_home_bookmarks"
    private const val KEY_SYNC_SPEED_DIALS = "sync_speed_dials"
    private const val KEY_SYNC_SETTINGS = "sync_settings"
    private const val KEY_SYNC_HISTORY = "sync_history"
    private const val KEY_SYNC_PASSWORDS = "sync_passwords"
    private const val KEY_AUTO_SYNC = "auto_sync_enabled"

    private const val KEY_LAST_SYNC_AT = "last_sync_at_ms"
    private const val KEY_LAST_SYNC_STATUS = "last_sync_status"
    private const val KEY_LAST_SYNC_OK = "last_sync_succeeded"
    private const val KEY_SETTINGS_UPDATED_AT = "local_settings_updated_at_ms"

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "browson_google_sync_aes_key"
    private const val CIPHER_PREFIX = "v1:"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var boundAppContext: java.lang.ref.WeakReference<Context>? = null

    @Volatile
    private var ephemeralJvmFallbackKey: SecretKey? = null

    private val _state = MutableStateFlow(GoogleSyncState())
    val state: StateFlow<GoogleSyncState> = _state.asStateFlow()

    fun init(context: Context) {
        val appCtx = context.applicationContext ?: context
        if (prefs == null || boundAppContext?.get() !== appCtx) {
            synchronized(this) {
                if (prefs == null || boundAppContext?.get() !== appCtx) {
                    prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    boundAppContext = java.lang.ref.WeakReference(appCtx)
                    reloadState()
                }
            }
        }
    }

    fun isInitialized(): Boolean = prefs != null

    fun reloadState() {
        val p = prefs ?: return
        val email = p.getString(KEY_ACCOUNT_EMAIL, null)?.takeIf { it.isNotBlank() }
        val sub = p.getString(KEY_ACCOUNT_SUB, null)?.takeIf { it.isNotBlank() }
        val account = if (email != null && sub != null) {
            GoogleSyncAccount(
                sub = sub,
                email = email,
                displayName = p.getString(KEY_ACCOUNT_NAME, null)?.takeIf { it.isNotBlank() }
                    ?: email.substringBefore("@"),
                photoUrl = p.getString(KEY_ACCOUNT_PHOTO, null)?.takeIf { it.isNotBlank() }
            )
        } else {
            null
        }
        val hasToken = !decryptSecret(p.getString(KEY_ENC_ACCESS_TOKEN, null)).isNullOrBlank() ||
            !decryptSecret(p.getString(KEY_ENC_REFRESH_TOKEN, null)).isNullOrBlank()
        val options = GoogleSyncOptions(
            syncBookmarks = p.getBoolean(KEY_SYNC_BOOKMARKS, true),
            syncHomeBookmarks = p.getBoolean(KEY_SYNC_HOME_BOOKMARKS, true),
            syncSpeedDials = p.getBoolean(KEY_SYNC_SPEED_DIALS, true),
            syncSettings = p.getBoolean(KEY_SYNC_SETTINGS, true),
            syncHistory = p.getBoolean(KEY_SYNC_HISTORY, true),
            syncPasswords = p.getBoolean(KEY_SYNC_PASSWORDS, true),
            autoSyncEnabled = p.getBoolean(KEY_AUTO_SYNC, true)
        )
        _state.update {
            it.copy(
                isSignedIn = account != null && hasToken,
                account = account.takeIf { hasToken },
                options = options,
                hasPassphrase = !decryptSecret(p.getString(KEY_ENC_PASSPHRASE, null)).isNullOrBlank(),
                lastSyncAtMillis = p.getLong(KEY_LAST_SYNC_AT, 0L),
                lastSyncStatus = p.getString(KEY_LAST_SYNC_STATUS, "") ?: "",
                lastSyncSucceeded = p.getBoolean(KEY_LAST_SYNC_OK, true)
            )
        }
    }

    fun savePendingOAuthRequest(stateToken: String, codeVerifier: String) {
        val p = prefs ?: return
        p.edit()
            .putString(KEY_PENDING_STATE, encryptSecret(stateToken))
            .putString(KEY_PENDING_VERIFIER, encryptSecret(codeVerifier))
            .putLong(KEY_PENDING_CREATED_AT, System.currentTimeMillis())
            .commit()
    }

    fun consumePendingOAuthRequest(): PendingOAuthRequest? {
        val p = prefs ?: return null
        val stateToken = decryptSecret(p.getString(KEY_PENDING_STATE, null))
        val verifier = decryptSecret(p.getString(KEY_PENDING_VERIFIER, null))
        val createdAt = p.getLong(KEY_PENDING_CREATED_AT, 0L)
        p.edit()
            .remove(KEY_PENDING_STATE)
            .remove(KEY_PENDING_VERIFIER)
            .remove(KEY_PENDING_CREATED_AT)
            .commit()
        if (stateToken.isNullOrBlank() || verifier.isNullOrBlank()) return null
        // Reject stale OAuth callbacks older than 10 minutes
        if (System.currentTimeMillis() - createdAt > 10L * 60L * 1000L) return null
        return PendingOAuthRequest(state = stateToken, codeVerifier = verifier, createdAtMillis = createdAt)
    }

    fun saveSession(account: GoogleSyncAccount, tokens: GoogleOAuthTokens) {
        val p = prefs ?: return
        val effectiveRefresh = tokens.refreshToken?.takeIf { it.isNotBlank() }
            ?: decryptSecret(p.getString(KEY_ENC_REFRESH_TOKEN, null))
        val editor = p.edit()
            .putString(KEY_ACCOUNT_SUB, account.sub)
            .putString(KEY_ACCOUNT_EMAIL, account.email)
            .putString(KEY_ACCOUNT_NAME, account.displayName)
            .putString(KEY_ENC_ACCESS_TOKEN, encryptSecret(tokens.accessToken))
            .putLong(KEY_TOKEN_EXPIRES_AT, tokens.expiresAtMillis)
        if (account.photoUrl.isNullOrBlank()) {
            editor.remove(KEY_ACCOUNT_PHOTO)
        } else {
            editor.putString(KEY_ACCOUNT_PHOTO, account.photoUrl)
        }
        if (effectiveRefresh.isNullOrBlank()) {
            editor.remove(KEY_ENC_REFRESH_TOKEN)
        } else {
            editor.putString(KEY_ENC_REFRESH_TOKEN, encryptSecret(effectiveRefresh))
        }
        editor.commit()
        _state.update {
            it.copy(
                isSignedIn = true,
                account = account,
                errorMessage = null
            )
        }
    }

    fun updateAccessToken(accessToken: String, expiresAtMillis: Long, refreshToken: String? = null) {
        val p = prefs ?: return
        val editor = p.edit()
            .putString(KEY_ENC_ACCESS_TOKEN, encryptSecret(accessToken))
            .putLong(KEY_TOKEN_EXPIRES_AT, expiresAtMillis)
        if (!refreshToken.isNullOrBlank()) {
            editor.putString(KEY_ENC_REFRESH_TOKEN, encryptSecret(refreshToken))
        }
        editor.commit()
    }

    fun loadTokens(): GoogleOAuthTokens? {
        val p = prefs ?: return null
        val access = decryptSecret(p.getString(KEY_ENC_ACCESS_TOKEN, null))
        val refresh = decryptSecret(p.getString(KEY_ENC_REFRESH_TOKEN, null))
        if (access.isNullOrBlank() && refresh.isNullOrBlank()) return null
        return GoogleOAuthTokens(
            accessToken = access.orEmpty(),
            refreshToken = refresh?.takeIf { it.isNotBlank() },
            expiresAtMillis = p.getLong(KEY_TOKEN_EXPIRES_AT, 0L)
        )
    }

    fun updateOption(transform: (GoogleSyncOptions) -> GoogleSyncOptions) {
        val next = transform(_state.value.options)
        val p = prefs
        p?.edit()
            ?.putBoolean(KEY_SYNC_BOOKMARKS, next.syncBookmarks)
            ?.putBoolean(KEY_SYNC_HOME_BOOKMARKS, next.syncHomeBookmarks)
            ?.putBoolean(KEY_SYNC_SPEED_DIALS, next.syncSpeedDials)
            ?.putBoolean(KEY_SYNC_SETTINGS, next.syncSettings)
            ?.putBoolean(KEY_SYNC_HISTORY, next.syncHistory)
            ?.putBoolean(KEY_SYNC_PASSWORDS, next.syncPasswords)
            ?.putBoolean(KEY_AUTO_SYNC, next.autoSyncEnabled)
            ?.apply()
        _state.update { it.copy(options = next) }
    }

    fun savePassphrase(passphrase: String): Result<Unit> = runCatching {
        val clean = passphrase.trim()
        require(clean.length >= 6) { "Password must be at least 6 characters" }
        val p = prefs ?: error("Sync storage not initialized")
        val encrypted = encryptSecret(clean) ?: error("Unable to protect password on this device")
        p.edit().putString(KEY_ENC_PASSPHRASE, encrypted).commit()
        _state.update { it.copy(hasPassphrase = true, errorMessage = null) }
    }

    fun clearPassphrase() {
        prefs?.edit()?.remove(KEY_ENC_PASSPHRASE)?.commit()
        _state.update { it.copy(hasPassphrase = false) }
    }

    fun loadPassphrase(): String? {
        val p = prefs ?: return null
        return decryptSecret(p.getString(KEY_ENC_PASSPHRASE, null))?.takeIf { it.isNotBlank() }
    }

    fun setBusy(busy: Boolean, label: String = "") {
        _state.update { it.copy(isBusy = busy, busyLabel = if (busy) label else "") }
    }

    fun setError(message: String?) {
        _state.update { it.copy(errorMessage = message, isBusy = false, busyLabel = "") }
    }

    fun recordSyncResult(succeeded: Boolean, status: String, timestampMillis: Long = System.currentTimeMillis()) {
        val p = prefs
        p?.edit()
            ?.putLong(KEY_LAST_SYNC_AT, timestampMillis)
            ?.putString(KEY_LAST_SYNC_STATUS, status)
            ?.putBoolean(KEY_LAST_SYNC_OK, succeeded)
            ?.apply()
        _state.update {
            it.copy(
                lastSyncAtMillis = timestampMillis,
                lastSyncStatus = status,
                lastSyncSucceeded = succeeded,
                errorMessage = if (succeeded) null else status,
                isBusy = false,
                busyLabel = ""
            )
        }
    }

    fun markLocalSettingsChanged(timestampMillis: Long = System.currentTimeMillis()) {
        prefs?.edit()?.putLong(KEY_SETTINGS_UPDATED_AT, timestampMillis)?.apply()
    }

    fun getLocalSettingsUpdatedAt(): Long = prefs?.getLong(KEY_SETTINGS_UPDATED_AT, 0L) ?: 0L

    fun clearSession() {
        val p = prefs
        p?.edit()
            ?.remove(KEY_ACCOUNT_SUB)
            ?.remove(KEY_ACCOUNT_EMAIL)
            ?.remove(KEY_ACCOUNT_NAME)
            ?.remove(KEY_ACCOUNT_PHOTO)
            ?.remove(KEY_ENC_ACCESS_TOKEN)
            ?.remove(KEY_ENC_REFRESH_TOKEN)
            ?.remove(KEY_TOKEN_EXPIRES_AT)
            ?.remove(KEY_ENC_PASSPHRASE)
            ?.remove(KEY_PENDING_STATE)
            ?.remove(KEY_PENDING_VERIFIER)
            ?.remove(KEY_PENDING_CREATED_AT)
            ?.remove(KEY_LAST_SYNC_AT)
            ?.remove(KEY_LAST_SYNC_STATUS)
            ?.remove(KEY_LAST_SYNC_OK)
            ?.commit()
        _state.update {
            it.copy(
                isSignedIn = false,
                account = null,
                hasPassphrase = false,
                isBusy = false,
                busyLabel = "",
                lastSyncAtMillis = 0L,
                lastSyncStatus = "",
                lastSyncSucceeded = true,
                errorMessage = null
            )
        }
    }

    private fun getOrCreateKey(): SecretKey {
        return runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER)
            ks.load(null)
            (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey) ?: run {
                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
                generator.init(
                    KeyGenParameterSpec.Builder(
                        KEYSTORE_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
                generator.generateKey()
            }
        }.getOrElse {
            ephemeralJvmFallbackKey ?: synchronized(this) {
                ephemeralJvmFallbackKey ?: KeyGenerator.getInstance("AES").apply {
                    init(256)
                }.generateKey().also { ephemeralJvmFallbackKey = it }
            }
        }
    }

    private fun encryptSecret(plain: String): String? {
        if (plain.isEmpty()) return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            CIPHER_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun decryptSecret(encoded: String?): String? {
        if (encoded.isNullOrBlank() || !encoded.startsWith(CIPHER_PREFIX)) return null
        return runCatching {
            val raw = Base64.decode(encoded.removePrefix(CIPHER_PREFIX), Base64.NO_WRAP)
            if (raw.size <= GCM_IV_BYTES) return null
            val iv = raw.copyOfRange(0, GCM_IV_BYTES)
            val body = raw.copyOfRange(GCM_IV_BYTES, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(body), Charsets.UTF_8)
        }.getOrNull()
    }
}
