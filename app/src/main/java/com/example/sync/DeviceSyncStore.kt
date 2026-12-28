package com.example.sync

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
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

enum class DeviceSyncDirection(val wireValue: String, val label: String) {
    TWO_WAY("both", "Two-way merge"),
    SEND_ONLY("send", "Send only");

    companion object {
        fun fromWire(value: String?): DeviceSyncDirection =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: TWO_WAY
    }
}

data class DeviceSyncOptions(
    val syncBookmarks: Boolean = true,
    val syncHomeBookmarks: Boolean = true,
    val syncSpeedDials: Boolean = true,
    val syncSettings: Boolean = true,
    val syncHistory: Boolean = true,
    val syncPasswords: Boolean = true,
    val syncTabMenu: Boolean = true
) {
    val enabledCategoryCount: Int
        get() = listOf(
            syncBookmarks,
            syncHomeBookmarks,
            syncSpeedDials,
            syncSettings,
            syncHistory,
            syncPasswords,
            syncTabMenu
        ).count { it }
}

data class ActiveHostSession(
    val sessionId: String,
    val deviceName: String,
    val ipAddress: String,
    val port: Int,
    val qrPayload: String,
    val pairCode: String,
    val direction: DeviceSyncDirection,
    val expiresAtMillis: Long,
    val isOfflineFallback: Boolean = false
)

data class DeviceSyncState(
    val enabled: Boolean = true,
    val deviceName: String = defaultDeviceName(),
    val options: DeviceSyncOptions = DeviceSyncOptions(),
    val preferredDirection: DeviceSyncDirection = DeviceSyncDirection.TWO_WAY,
    val hasPassphrase: Boolean = false,
    val activeSession: ActiveHostSession? = null,
    val offlineSyncCode: String? = null,
    val isHosting: Boolean = false,
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val lastSyncAtMillis: Long = 0L,
    val lastSyncPeerName: String = "",
    val lastSyncStatus: String = "",
    val lastSyncSucceeded: Boolean = true,
    val errorMessage: String? = null
)

fun defaultDeviceName(): String {
    val model = Build.MODEL?.trim().orEmpty()
    val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
    return when {
        model.isBlank() -> "Browson Device"
        manufacturer.isNotBlank() && !model.startsWith(manufacturer, ignoreCase = true) ->
            "${manufacturer.replaceFirstChar { it.uppercaseChar() }} $model"
        else -> model
    }.take(32)
}

object DeviceSyncStore {
    const val PREFS_NAME = "browson_device_sync_prefs"

    private const val KEY_SYNC_ENABLED = "device_sync_enabled"
    private const val KEY_DEVICE_NAME = "device_name"
    private const val KEY_DIRECTION = "preferred_direction"
    private const val KEY_ENC_PASSPHRASE = "enc_sync_passphrase_v1"

    private const val KEY_SYNC_BOOKMARKS = "sync_bookmarks"
    private const val KEY_SYNC_HOME_BOOKMARKS = "sync_home_bookmarks"
    private const val KEY_SYNC_SPEED_DIALS = "sync_speed_dials"
    private const val KEY_SYNC_SETTINGS = "sync_settings"
    private const val KEY_SYNC_HISTORY = "sync_history"
    private const val KEY_SYNC_PASSWORDS = "sync_passwords"
    private const val KEY_SYNC_TAB_MENU = "sync_tab_menu"

    private const val KEY_LAST_SYNC_AT = "last_sync_at_ms"
    private const val KEY_LAST_SYNC_PEER = "last_sync_peer_name"
    private const val KEY_LAST_SYNC_STATUS = "last_sync_status"
    private const val KEY_LAST_SYNC_OK = "last_sync_succeeded"
    private const val KEY_SETTINGS_UPDATED_AT = "local_settings_updated_at_ms"

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "browson_device_sync_aes_key"
    private const val CIPHER_PREFIX = "v1:"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var boundAppContext: java.lang.ref.WeakReference<Context>? = null

    @Volatile
    private var ephemeralJvmFallbackKey: SecretKey? = null

    private val _state = MutableStateFlow(DeviceSyncState())
    val state: StateFlow<DeviceSyncState> = _state.asStateFlow()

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
        val deviceName = p.getString(KEY_DEVICE_NAME, null)?.trim()?.takeIf { it.isNotEmpty() }
            ?: defaultDeviceName()
        val direction = DeviceSyncDirection.fromWire(p.getString(KEY_DIRECTION, null))
        val options = DeviceSyncOptions(
            syncBookmarks = p.getBoolean(KEY_SYNC_BOOKMARKS, true),
            syncHomeBookmarks = p.getBoolean(KEY_SYNC_HOME_BOOKMARKS, true),
            syncSpeedDials = p.getBoolean(KEY_SYNC_SPEED_DIALS, true),
            syncSettings = p.getBoolean(KEY_SYNC_SETTINGS, true),
            syncHistory = p.getBoolean(KEY_SYNC_HISTORY, true),
            syncPasswords = p.getBoolean(KEY_SYNC_PASSWORDS, true),
            syncTabMenu = p.getBoolean(KEY_SYNC_TAB_MENU, true)
        )
        val enabled = p.getBoolean(KEY_SYNC_ENABLED, true)
        _state.update {
            it.copy(
                enabled = enabled,
                deviceName = deviceName,
                options = options,
                preferredDirection = direction,
                hasPassphrase = !decryptSecret(p.getString(KEY_ENC_PASSPHRASE, null)).isNullOrBlank(),
                lastSyncAtMillis = p.getLong(KEY_LAST_SYNC_AT, 0L),
                lastSyncPeerName = p.getString(KEY_LAST_SYNC_PEER, "") ?: "",
                lastSyncStatus = p.getString(KEY_LAST_SYNC_STATUS, "") ?: "",
                lastSyncSucceeded = p.getBoolean(KEY_LAST_SYNC_OK, true)
            )
        }
    }

    fun setEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_SYNC_ENABLED, enabled)?.apply()
        _state.update {
            it.copy(
                enabled = enabled,
                errorMessage = if (enabled && it.errorMessage == DISABLED_MESSAGE) null else it.errorMessage
            )
        }
    }

    const val DISABLED_MESSAGE = "Turn on Device Sync first"

    fun updateDeviceName(name: String): Result<String> = runCatching {
        val clean = name.trim().replace(Regex("\\s+"), " ").take(32)
        require(clean.isNotEmpty()) { "Device name cannot be empty" }
        prefs?.edit()?.putString(KEY_DEVICE_NAME, clean)?.apply()
        _state.update { it.copy(deviceName = clean) }
        clean
    }

    fun updateDirection(direction: DeviceSyncDirection) {
        prefs?.edit()?.putString(KEY_DIRECTION, direction.wireValue)?.apply()
        _state.update { it.copy(preferredDirection = direction) }
    }

    fun updateOption(transform: (DeviceSyncOptions) -> DeviceSyncOptions) {
        val next = transform(_state.value.options)
        prefs?.edit()
            ?.putBoolean(KEY_SYNC_BOOKMARKS, next.syncBookmarks)
            ?.putBoolean(KEY_SYNC_HOME_BOOKMARKS, next.syncHomeBookmarks)
            ?.putBoolean(KEY_SYNC_SPEED_DIALS, next.syncSpeedDials)
            ?.putBoolean(KEY_SYNC_SETTINGS, next.syncSettings)
            ?.putBoolean(KEY_SYNC_HISTORY, next.syncHistory)
            ?.putBoolean(KEY_SYNC_PASSWORDS, next.syncPasswords)
            ?.putBoolean(KEY_SYNC_TAB_MENU, next.syncTabMenu)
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

    fun setActiveSession(session: ActiveHostSession?) {
        _state.update {
            it.copy(
                activeSession = session,
                isHosting = session != null && !session.isOfflineFallback,
                errorMessage = null
            )
        }
    }

    fun setOfflineSyncCode(code: String?) {
        _state.update { it.copy(offlineSyncCode = code, errorMessage = null) }
    }

    fun setBusy(busy: Boolean, label: String = "") {
        _state.update {
            it.copy(
                isBusy = busy,
                busyLabel = if (busy) label else "",
                errorMessage = if (busy) null else it.errorMessage
            )
        }
    }

    fun setError(message: String?) {
        _state.update { it.copy(errorMessage = message, isBusy = false, busyLabel = "") }
    }

    fun recordSyncResult(
        succeeded: Boolean,
        status: String,
        peerName: String = "",
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        val effectivePeer = peerName.ifBlank { _state.value.lastSyncPeerName }
        prefs?.edit()
            ?.putLong(KEY_LAST_SYNC_AT, timestampMillis)
            ?.putString(KEY_LAST_SYNC_PEER, effectivePeer)
            ?.putString(KEY_LAST_SYNC_STATUS, status)
            ?.putBoolean(KEY_LAST_SYNC_OK, succeeded)
            ?.apply()
        _state.update {
            it.copy(
                lastSyncAtMillis = timestampMillis,
                lastSyncPeerName = effectivePeer,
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

    fun resetForTesting() {
        prefs?.edit()?.clear()?.commit()
        _state.value = DeviceSyncState()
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
