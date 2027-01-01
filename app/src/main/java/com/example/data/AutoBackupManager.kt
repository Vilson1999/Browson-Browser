package com.example.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.annotation.RequiresApi
import com.example.downloads.BrowserDownloadManager
import com.example.model.SavedLoginEntry
import com.example.ui.BrowserUiState
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class AutoBackupFrequency(
    val label: String,
    val intervalHours: Long?
) {
    ON_EXIT("On App Exit", null);

    companion object {
        fun fromName(raw: String?): AutoBackupFrequency = ON_EXIT
    }
}

data class AutoBackupConfig(
    val enabled: Boolean = false,
    val frequency: AutoBackupFrequency = AutoBackupFrequency.ON_EXIT,
    val folderTreeUri: String? = null,
    val folderLabel: String = AutoBackupManager.DEFAULT_FOLDER_LABEL,
    val includeSettings: Boolean = true,
    val includeSpeedDials: Boolean = true,
    val includeBookmarks: Boolean = true,
    val includeHomeBookmarks: Boolean = true,
    val includeHistory: Boolean = true,
    val includePasswords: Boolean = true,
    val keepCopies: Int = AutoBackupManager.DEFAULT_KEEP_COPIES,
    val lastBackupAtMillis: Long = 0L,
    val lastBackupStatus: String = "",
    val lastBackupSucceeded: Boolean = true,
    val hasPassphrase: Boolean = false
)

data class AutoBackupResult(
    val fileName: String,
    val locationLabel: String,
    val isEncrypted: Boolean,
    val timestampMillis: Long,
    val sectionsCount: Int,
    val skippedUnchanged: Boolean = false
)

object AutoBackupManager {
    private const val PREFS_NAME = "browson_auto_backup_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_FREQUENCY = "frequency"
    private const val KEY_FOLDER_TREE_URI = "folder_tree_uri"
    private const val KEY_FOLDER_LABEL = "folder_label"
    private const val KEY_INCLUDE_SETTINGS = "include_settings"
    private const val KEY_INCLUDE_SPEED_DIALS = "include_speed_dials"
    private const val KEY_INCLUDE_BOOKMARKS = "include_bookmarks"
    private const val KEY_INCLUDE_HOME_BOOKMARKS = "include_home_bookmarks"
    private const val KEY_INCLUDE_HISTORY = "include_history"
    private const val KEY_INCLUDE_PASSWORDS = "include_passwords"
    private const val KEY_KEEP_COPIES = "keep_copies"
    private const val KEY_LAST_BACKUP_AT = "last_backup_at_millis"
    private const val KEY_LAST_BACKUP_STATUS = "last_backup_status"
    private const val KEY_LAST_BACKUP_SUCCEEDED = "last_backup_succeeded"
    private const val KEY_LAST_BACKUP_HASH = "last_backup_sha256"
    private const val KEY_ENCRYPTED_PASSPHRASE = "encrypted_passphrase_v1"

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "browson_auto_backup_passphrase_key"
    private const val CIPHER_PREFIX = "v1:"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    const val AUTO_BACKUP_SUBFOLDER_NAME = "Auto Backup"
    const val DEFAULT_FOLDER_LABEL = "Downloads/Browson/$AUTO_BACKUP_SUBFOLDER_NAME"
    const val DEFAULT_RELATIVE_MEDIASTORE_PATH = "Downloads/Browson/backup"
    const val DEFAULT_KEEP_COPIES = 1
    const val LATEST_PLAIN_FILE_NAME = "browson-auto-backup-latest.json"
    const val LATEST_ENCRYPTED_FILE_NAME = "browson-auto-backup-latest.enc.json"
    const val PREVIOUS_PLAIN_FILE_NAME = "browson-auto-backup-previous.json"
    const val PREVIOUS_ENCRYPTED_FILE_NAME = "browson-auto-backup-previous.enc.json"
    private const val SNAPSHOT_PREFIX = "browson-auto-backup-"
    private const val MIN_EXIT_BACKUP_GAP_MS = 10_000L
    private const val DEFAULT_APP_DIR_SUBPATH = "Browson/backup"

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var boundAppContext: java.lang.ref.WeakReference<Context>? = null

    @Volatile
    private var ephemeralJvmFallbackKey: SecretKey? = null

    private val backupLock = Any()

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

    fun loadConfig(): AutoBackupConfig {
        val p = prefs ?: return AutoBackupConfig()
        val treeUri = p.getString(KEY_FOLDER_TREE_URI, null)?.takeIf { it.isNotBlank() }
        val label = p.getString(KEY_FOLDER_LABEL, null)?.takeIf { it.isNotBlank() }
            ?: DEFAULT_FOLDER_LABEL
        return AutoBackupConfig(
            enabled = p.getBoolean(KEY_ENABLED, false),
            frequency = AutoBackupFrequency.fromName(p.getString(KEY_FREQUENCY, null)),
            folderTreeUri = treeUri,
            folderLabel = if (treeUri == null) DEFAULT_FOLDER_LABEL else label,
            includeSettings = p.getBoolean(KEY_INCLUDE_SETTINGS, true),
            includeSpeedDials = p.getBoolean(KEY_INCLUDE_SPEED_DIALS, true),
            includeBookmarks = p.getBoolean(KEY_INCLUDE_BOOKMARKS, true),
            includeHomeBookmarks = p.getBoolean(KEY_INCLUDE_HOME_BOOKMARKS, true),
            includeHistory = p.getBoolean(KEY_INCLUDE_HISTORY, true),
            includePasswords = p.getBoolean(KEY_INCLUDE_PASSWORDS, true),
            keepCopies = p.getInt(KEY_KEEP_COPIES, DEFAULT_KEEP_COPIES).coerceIn(1, 1),
            lastBackupAtMillis = p.getLong(KEY_LAST_BACKUP_AT, 0L).coerceAtLeast(0L),
            lastBackupStatus = p.getString(KEY_LAST_BACKUP_STATUS, "").orEmpty(),
            lastBackupSucceeded = p.getBoolean(KEY_LAST_BACKUP_SUCCEEDED, true),
            hasPassphrase = !p.getString(KEY_ENCRYPTED_PASSPHRASE, null).isNullOrBlank()
        )
    }

    fun saveConfig(config: AutoBackupConfig, sync: Boolean = false): AutoBackupConfig {
        val sanitized = config.copy(
            folderTreeUri = config.folderTreeUri?.takeIf { it.isNotBlank() },
            folderLabel = if (config.folderTreeUri.isNullOrBlank()) {
                DEFAULT_FOLDER_LABEL
            } else {
                config.folderLabel.trim().ifBlank { DEFAULT_FOLDER_LABEL }
            },
            keepCopies = config.keepCopies.coerceIn(1, 1),
            hasPassphrase = hasPassphrase()
        )
        prefs?.edit()?.apply {
            putBoolean(KEY_ENABLED, sanitized.enabled)
            putString(KEY_FREQUENCY, sanitized.frequency.name)
            if (sanitized.folderTreeUri == null) {
                remove(KEY_FOLDER_TREE_URI)
            } else {
                putString(KEY_FOLDER_TREE_URI, sanitized.folderTreeUri)
            }
            putString(KEY_FOLDER_LABEL, sanitized.folderLabel)
            putBoolean(KEY_INCLUDE_SETTINGS, sanitized.includeSettings)
            putBoolean(KEY_INCLUDE_SPEED_DIALS, sanitized.includeSpeedDials)
            putBoolean(KEY_INCLUDE_BOOKMARKS, sanitized.includeBookmarks)
            putBoolean(KEY_INCLUDE_HOME_BOOKMARKS, sanitized.includeHomeBookmarks)
            putBoolean(KEY_INCLUDE_HISTORY, sanitized.includeHistory)
            putBoolean(KEY_INCLUDE_PASSWORDS, sanitized.includePasswords)
            putInt(KEY_KEEP_COPIES, sanitized.keepCopies)
            putLong(KEY_LAST_BACKUP_AT, sanitized.lastBackupAtMillis)
            putString(KEY_LAST_BACKUP_STATUS, sanitized.lastBackupStatus)
            putBoolean(KEY_LAST_BACKUP_SUCCEEDED, sanitized.lastBackupSucceeded)
            if (!sanitized.enabled) {
                remove(KEY_LAST_BACKUP_HASH)
            }
            if (sync) commit() else apply()
        }
        return sanitized
    }

    fun getLastBackupHash(): String? =
        prefs?.getString(KEY_LAST_BACKUP_HASH, null)?.takeIf { it.isNotBlank() }

    private fun saveLastBackupHash(hash: String) {
        prefs?.edit()?.putString(KEY_LAST_BACKUP_HASH, hash)?.commit()
    }

    fun hasPassphrase(): Boolean =
        !prefs?.getString(KEY_ENCRYPTED_PASSPHRASE, null).isNullOrBlank()

    fun savePassphrase(passphrase: String): Result<Unit> = runCatching {
        val cleaned = passphrase.trim()
        require(cleaned.length >= 4) { "Password must be at least 4 characters" }
        val p = prefs ?: error("Auto backup store is not initialized")
        val sealed = encryptPassphraseLocally(passphrase)
        p.edit().putString(KEY_ENCRYPTED_PASSPHRASE, sealed).commit()
    }

    fun clearPassphrase() {
        prefs?.edit()?.remove(KEY_ENCRYPTED_PASSPHRASE)?.apply()
    }

    fun getPassphraseForBackup(): String? {
        val raw = prefs?.getString(KEY_ENCRYPTED_PASSPHRASE, null)?.takeIf { it.isNotBlank() }
            ?: return null
        return decryptPassphraseLocally(raw)
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return existing
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            kg.init(spec)
            return kg.generateKey()
        }
        ephemeralJvmFallbackKey?.let { return it }
        val fallback = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        ephemeralJvmFallbackKey = fallback
        return fallback
    }

    private fun encryptPassphraseLocally(plain: String): String {
        val key = getOrCreateKeystoreKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ct.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ct, 0, combined, iv.size, ct.size)
        return CIPHER_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptPassphraseLocally(encoded: String): String? = runCatching {
        if (!encoded.startsWith(CIPHER_PREFIX)) return@runCatching null
        val combined = Base64.decode(encoded.removePrefix(CIPHER_PREFIX), Base64.NO_WRAP)
        if (combined.size <= GCM_IV_BYTES) return@runCatching null
        val iv = combined.copyOfRange(0, GCM_IV_BYTES)
        val ct = combined.copyOfRange(GCM_IV_BYTES, combined.size)
        val key = getOrCreateKeystoreKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    }.getOrNull()

    fun selectedSections(config: AutoBackupConfig): Set<MasterBackupSection> = buildSet {
        if (config.includeSettings) add(MasterBackupSection.BROWSER)
        if (config.includeSpeedDials) add(MasterBackupSection.SPEED_DIALS)
        if (config.includeBookmarks) add(MasterBackupSection.BOOKMARKS)
        if (config.includeHomeBookmarks) add(MasterBackupSection.HOME_BOOKMARKS)
        if (config.includeHistory) add(MasterBackupSection.HISTORY)
        if (config.includePasswords) add(MasterBackupSection.PASSWORDS)
    }

    fun shouldRunAutoBackup(
        config: AutoBackupConfig,
        nowMs: Long,
        isAppExit: Boolean
    ): Boolean {
        if (!config.enabled) return false
        if (selectedSections(config).isEmpty()) return false
        if (!isAppExit) return false
        val elapsedMs = (nowMs - config.lastBackupAtMillis).coerceAtLeast(0L)
        return config.lastBackupAtMillis == 0L || elapsedMs >= MIN_EXIT_BACKUP_GAP_MS
    }

    fun sanitizeBackupFileName(rawName: String): String {
        val base = rawName.replace('\\', '/').substringAfterLast('/').trim()
        val cleaned = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") {
            return LATEST_ENCRYPTED_FILE_NAME
        }
        return cleaned.take(120)
    }

    fun resolveFolderDisplayLabel(context: Context, treeUriString: String?): String {
        if (treeUriString.isNullOrBlank()) return DEFAULT_FOLDER_LABEL
        return BrowserDownloadManager.resolveSafFolderName(context, treeUriString)
            .ifBlank { DEFAULT_FOLDER_LABEL }
    }

    fun resolveEffectiveBackupFolderLabel(
        backupTreeUri: String?,
        backupLabel: String,
        downloadLocationLabel: String = "Downloads/Browson"
    ): String {
        if (!backupTreeUri.isNullOrBlank()) {
            return backupLabel.trim().ifBlank { DEFAULT_FOLDER_LABEL }
        }
        val base = downloadLocationLabel.trim().trimEnd('/').ifBlank { "Downloads/Browson" }
        return "$base/$AUTO_BACKUP_SUBFOLDER_NAME"
    }

    fun resolveFolderLocationDisplay(
        treeUriString: String?,
        fallbackLabel: String = DEFAULT_FOLDER_LABEL,
        downloadDirectoryType: String = android.os.Environment.DIRECTORY_DOWNLOADS,
        downloadTreeUri: String? = null,
        downloadLocationLabel: String = "Downloads/Browson"
    ): String {
        if (treeUriString.isNullOrBlank()) {
            val baseDownloadPath = BrowserDownloadManager.formatStorageLocationPreview(
                directoryType = downloadDirectoryType,
                treeUri = downloadTreeUri,
                locationLabel = downloadLocationLabel
            )
            return "$baseDownloadPath/${AUTO_BACKUP_SUBFOLDER_NAME.lowercase(java.util.Locale.US)}"
        }
        val decoded = runCatching {
            java.net.URLDecoder.decode(treeUriString, Charsets.UTF_8.name())
        }.getOrDefault(treeUriString)
        val treePart = when {
            decoded.contains("/tree/") -> decoded.substringAfter("/tree/")
            decoded.contains("/document/") -> decoded.substringAfter("/document/")
            else -> ""
        }.substringBefore('?').substringBefore("/document/").trim()

        if (treePart.isNotEmpty() && treePart.contains(':')) {
            val volume = treePart.substringBefore(':').trim()
            val relPath = treePart.substringAfter(':').trim().trim('/')
                .replace(Regex("/+"), "/")
            val isPrimary = volume.equals("primary", ignoreCase = true)
            val isHome = volume.equals("home", ignoreCase = true)
            val basePrefix = when {
                isPrimary -> "Internal"
                isHome -> "Internal/Documents"
                else -> "External"
            }
            return if (relPath.isNotEmpty()) "$basePrefix/$relPath" else basePrefix
        }

        val cleanedFallback = fallbackLabel.trim().trim('/')
            .replace(Regex("/+"), "/")
            .ifBlank { DEFAULT_FOLDER_LABEL }
        return "Internal/$cleanedFallback"
    }

    fun runAutoBackupNow(
        context: Context,
        uiState: BrowserUiState,
        savedLogins: List<SavedLoginEntry> = SavedLoginStore.getAllLogins(),
        neverSaveDomains: Set<String> = SavedLoginStore.getNeverSaveDomains(),
        configOverride: AutoBackupConfig? = null,
        skipIfRecentAtNowMs: Long? = null,
        skipIfUnchanged: Boolean = false
    ): Result<AutoBackupResult> = synchronized(backupLock) {
        init(context)
        SavedLoginStore.init(context)
        val config = configOverride ?: loadConfig()
        if (skipIfRecentAtNowMs != null) {
            val latestConfig = loadConfig()
            if (!shouldRunAutoBackup(latestConfig, skipIfRecentAtNowMs, isAppExit = true)) {
                return Result.success(
                    AutoBackupResult(
                        fileName = if (latestConfig.hasPassphrase) LATEST_ENCRYPTED_FILE_NAME else LATEST_PLAIN_FILE_NAME,
                        locationLabel = latestConfig.folderLabel,
                        isEncrypted = latestConfig.hasPassphrase,
                        timestampMillis = latestConfig.lastBackupAtMillis,
                        sectionsCount = selectedSections(latestConfig).size,
                        skippedUnchanged = true
                    )
                )
            }
        }
        val sections = selectedSections(config)
        if (sections.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one category for auto backup"))
        }
        val passphrase = getPassphraseForBackup()?.takeIf { it.isNotBlank() }
        val targetKey = config.folderTreeUri
            ?.takeIf { it.isNotBlank() }
            ?: "${uiState.downloadTreeUri.orEmpty()}|${uiState.downloadDirectoryType.orEmpty()}"
        val previousHash = if (config.lastBackupSucceeded && config.lastBackupAtMillis > 0L) {
            getLastBackupHash()
        } else {
            null
        }
        val nowMs = System.currentTimeMillis()
        val exportResult = MasterBackupManager.exportMasterBackupWithHash(
            uiState = uiState,
            sections = sections,
            savedLogins = savedLogins,
            neverSaveDomains = neverSaveDomains,
            passphrase = passphrase,
            targetKey = targetKey,
            previousHash = previousHash,
            skipIfUnchanged = skipIfUnchanged,
            exportedAtMillis = nowMs
        )
        val exported = exportResult.getOrElse { err ->
            val msg = err.message ?: "Could not build backup"
            recordOutcome(config, nowMs, msg, succeeded = false)
            return Result.failure(err)
        }
        if (exported == null) {
            val isEncrypted = passphrase != null
            val latestFileName = sanitizeBackupFileName(
                if (isEncrypted) LATEST_ENCRYPTED_FILE_NAME else LATEST_PLAIN_FILE_NAME
            )
            return Result.success(
                AutoBackupResult(
                    fileName = latestFileName,
                    locationLabel = config.folderLabel,
                    isEncrypted = isEncrypted,
                    timestampMillis = config.lastBackupAtMillis,
                    sectionsCount = sections.size,
                    skippedUnchanged = true
                )
            )
        }
        val (payloadJson, isEncrypted, contentHash) = exported
        val latestFileName = sanitizeBackupFileName(
            if (isEncrypted) LATEST_ENCRYPTED_FILE_NAME else LATEST_PLAIN_FILE_NAME
        )
        val payloadBytes = payloadJson.toByteArray(Charsets.UTF_8)

        val writeResult = if (!config.folderTreeUri.isNullOrBlank()) {
            writeToSafFolder(
                context = context,
                treeUriString = config.folderTreeUri,
                latestFileName = latestFileName,
                payloadBytes = payloadBytes
            )
        } else {
            writeToSelectedDownloadAutoBackupFolder(
                context = context,
                downloadTreeUriString = uiState.downloadTreeUri,
                downloadDirectoryType = uiState.downloadDirectoryType,
                downloadLocationLabel = uiState.downloadLocationLabel,
                latestFileName = latestFileName,
                payloadBytes = payloadBytes
            )
        }

        return writeResult.fold(
            onSuccess = { locationLabel ->
                val statusMsg = if (isEncrypted) {
                    "Encrypted backup saved to $locationLabel"
                } else {
                    "Backup saved to $locationLabel"
                }
                recordOutcome(config, nowMs, statusMsg, succeeded = true)
                saveLastBackupHash(contentHash)
                Result.success(
                    AutoBackupResult(
                        fileName = latestFileName,
                        locationLabel = locationLabel,
                        isEncrypted = isEncrypted,
                        timestampMillis = nowMs,
                        sectionsCount = sections.size,
                        skippedUnchanged = false
                    )
                )
            },
            onFailure = { err ->
                val msg = err.message ?: "Could not write backup file"
                recordOutcome(config, nowMs, msg, succeeded = false)
                Result.failure(err)
            }
        )
    }

    private fun recordOutcome(
        baseConfig: AutoBackupConfig,
        timestampMillis: Long,
        status: String,
        succeeded: Boolean
    ) {
        saveConfig(
            baseConfig.copy(
                lastBackupAtMillis = if (succeeded) timestampMillis else baseConfig.lastBackupAtMillis,
                lastBackupStatus = status,
                lastBackupSucceeded = succeeded
            ),
            sync = true
        )
    }

    fun readLatestBackupFromFolder(
        context: Context,
        config: AutoBackupConfig = loadConfig(),
        downloadTreeUri: String? = null,
        downloadDirectoryType: String? = null,
        downloadLocationLabel: String = "Downloads/Browson"
    ): Result<Pair<String, String>> = runCatching {
        if (!config.folderTreeUri.isNullOrBlank()) {
            val found = readLatestFromSafFolder(context, config.folderTreeUri)
            if (found != null) return@runCatching found
        }
        val downloadSubfolderFound = readLatestFromSelectedDownloadAutoBackupFolder(
            context = context,
            downloadTreeUriString = downloadTreeUri,
            downloadDirectoryType = downloadDirectoryType
        )
        if (downloadSubfolderFound != null) return@runCatching downloadSubfolderFound
        val defaultFound = readLatestFromDefaultFolder(context)
        if (defaultFound != null) return@runCatching defaultFound
        val effectiveLabel = resolveEffectiveBackupFolderLabel(
            backupTreeUri = config.folderTreeUri,
            backupLabel = config.folderLabel,
            downloadLocationLabel = downloadLocationLabel
        )
        error("No auto backup file found in $effectiveLabel")
    }

    private fun writeToSafFolder(
        context: Context,
        treeUriString: String,
        latestFileName: String,
        payloadBytes: ByteArray
    ): Result<String> = runCatching {
        val treeUri = Uri.parse(treeUriString)
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val label = resolveFolderDisplayLabel(context, treeUriString)
        writeToSafParent(
            context = context,
            treeUri = treeUri,
            parentDocId = parentDocId,
            latestFileName = latestFileName,
            payloadBytes = payloadBytes
        )
        label
    }

    private fun writeToSafParent(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        latestFileName: String,
        payloadBytes: ByteArray
    ) {
        val existingDocs = listSafDocumentsForParent(context, treeUri, parentDocId)
        val priorLatestDoc = findPreferredBackupEntry(existingDocs, includePrevious = false)
        if (priorLatestDoc != null) {
            val priorBytes = readBytesFromContentUri(context, priorLatestDoc.first)
            if (priorBytes != null && priorBytes.isNotEmpty()) {
                val previousFileName = previousFileNameFor(priorLatestDoc.second)
                val otherPreviousName = oppositePreviousFileName(previousFileName)
                existingDocs
                    .filter { (_, name) -> name.equals(otherPreviousName, ignoreCase = true) }
                    .forEach { (uri, _) ->
                        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                    }
                val previousUri = existingDocs
                    .firstOrNull { (_, name) -> name.equals(previousFileName, ignoreCase = true) }
                    ?.first
                    ?: createSafDocumentInParent(context, treeUri, parentDocId, previousFileName, "application/json")
                if (previousUri != null) {
                    writeBytesToContentUri(context, previousUri, priorBytes)
                }
            }
        }

        val otherLatestName = oppositeLatestFileName(latestFileName)
        val latestUri = existingDocs
            .firstOrNull { (_, name) -> name.equals(latestFileName, ignoreCase = true) }
            ?.first
            ?: createSafDocumentInParent(context, treeUri, parentDocId, latestFileName, "application/json")
            ?: error("Permission lost or cannot write to selected folder")
        writeBytesToContentUri(context, latestUri, payloadBytes)

        existingDocs
            .filter { (_, name) -> name.equals(otherLatestName, ignoreCase = true) }
            .forEach { (uri, _) ->
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
            }
        pruneLegacySafSnapshots(context, existingDocs)
    }

    private fun writeToSelectedDownloadAutoBackupFolder(
        context: Context,
        downloadTreeUriString: String?,
        downloadDirectoryType: String?,
        downloadLocationLabel: String,
        latestFileName: String,
        payloadBytes: ByteArray
    ): Result<String> = runCatching {
        val label = resolveEffectiveBackupFolderLabel(
            backupTreeUri = null,
            backupLabel = DEFAULT_FOLDER_LABEL,
            downloadLocationLabel = downloadLocationLabel
        )
        if (!downloadTreeUriString.isNullOrBlank()) {
            val safAttempt = runCatching {
                val treeUri = Uri.parse(downloadTreeUriString)
                val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val subfolderDocId = findOrCreateSafSubfolderDocId(
                    context = context,
                    treeUri = treeUri,
                    parentDocId = rootDocId,
                    folderName = AUTO_BACKUP_SUBFOLDER_NAME
                ) ?: error("Could not create '$AUTO_BACKUP_SUBFOLDER_NAME' folder inside selected download folder")
                writeToSafParent(
                    context = context,
                    treeUri = treeUri,
                    parentDocId = subfolderDocId,
                    latestFileName = latestFileName,
                    payloadBytes = payloadBytes
                )
            }
            if (safAttempt.isSuccess) {
                return@runCatching label
            }
        }

        val cleanDirType = downloadDirectoryType?.takeIf { it.isNotBlank() }
            ?: android.os.Environment.DIRECTORY_DOWNLOADS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val (collection, relPath) = resolveMediaStoreCollectionAndPath(cleanDirType)
            val mediaResult = runCatching {
                val existingEntries = listMediaStoreBackupsFor(context, collection, relPath)
                val priorLatestEntry = findPreferredBackupEntry(existingEntries, includePrevious = false)
                if (priorLatestEntry != null) {
                    val priorBytes = readBytesFromContentUri(context, priorLatestEntry.first)
                    if (priorBytes != null && priorBytes.isNotEmpty()) {
                        val previousFileName = previousFileNameFor(priorLatestEntry.second)
                        val otherPreviousName = oppositePreviousFileName(previousFileName)
                        deleteMediaStoreByName(context, existingEntries, otherPreviousName)
                        writeMediaStoreBackup(
                            context = context,
                            collection = collection,
                            relativePath = relPath,
                            fileName = previousFileName,
                            payloadBytes = priorBytes,
                            existingEntries = existingEntries,
                            replaceExisting = true
                        )
                    }
                }
                val otherLatestName = oppositeLatestFileName(latestFileName)
                writeMediaStoreBackup(
                    context = context,
                    collection = collection,
                    relativePath = relPath,
                    fileName = latestFileName,
                    payloadBytes = payloadBytes,
                    existingEntries = existingEntries,
                    replaceExisting = true
                )
                deleteMediaStoreByName(context, existingEntries, otherLatestName)
                pruneLegacyMediaStoreSnapshots(context, existingEntries)
            }
            if (mediaResult.isSuccess) {
                return@runCatching label
            }
        }

        val downloadDir = BrowserDownloadManager.getDownloadsDirectoryForType(context, cleanDirType)
        val backupDir = File(downloadDir, AUTO_BACKUP_SUBFOLDER_NAME)
        if (!backupDir.exists() && !backupDir.mkdirs()) {
            error("Cannot create backup folder ${backupDir.name}")
        }
        writeBackupToDirectory(backupDir, latestFileName, payloadBytes)
        label
    }

    internal fun resolveDownloadAutoBackupDir(
        context: Context,
        downloadDirectoryType: String?
    ): File {
        val cleanDirType = downloadDirectoryType?.takeIf { it.isNotBlank() }
            ?: android.os.Environment.DIRECTORY_DOWNLOADS
        val downloadDir = BrowserDownloadManager.getDownloadsDirectoryForType(context, cleanDirType)
        return File(downloadDir, AUTO_BACKUP_SUBFOLDER_NAME).apply { mkdirs() }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun resolveMediaStoreCollectionAndPath(directoryType: String): Pair<Uri, String> {
        return when (directoryType) {
            android.os.Environment.DIRECTORY_DOCUMENTS ->
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${android.os.Environment.DIRECTORY_DOCUMENTS}/$AUTO_BACKUP_SUBFOLDER_NAME"
            android.os.Environment.DIRECTORY_PICTURES ->
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${android.os.Environment.DIRECTORY_PICTURES}/$AUTO_BACKUP_SUBFOLDER_NAME"
            android.os.Environment.DIRECTORY_MOVIES ->
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${android.os.Environment.DIRECTORY_MOVIES}/$AUTO_BACKUP_SUBFOLDER_NAME"
            android.os.Environment.DIRECTORY_MUSIC ->
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${android.os.Environment.DIRECTORY_MUSIC}/$AUTO_BACKUP_SUBFOLDER_NAME"
            else ->
                MediaStore.Downloads.EXTERNAL_CONTENT_URI to
                    "${android.os.Environment.DIRECTORY_DOWNLOADS}/${BrowserDownloadManager.BROWSON_FOLDER_NAME}/$AUTO_BACKUP_SUBFOLDER_NAME"
        }
    }

    private fun writeBackupToDirectory(
        backupDir: File,
        latestFileName: String,
        payloadBytes: ByteArray
    ) {
        val baseCanonical = backupDir.canonicalPath + File.separator
        val existingFiles = backupDir.listFiles()?.filter { it.isFile }.orEmpty()
        val priorLatestFile = findPreferredBackupFile(existingFiles, includePrevious = false)
        if (priorLatestFile != null && priorLatestFile.length() > 0L) {
            val previousFileName = sanitizeBackupFileName(previousFileNameFor(priorLatestFile.name))
            val otherPreviousName = oppositePreviousFileName(previousFileName)
            existingFiles
                .filter { it.name.equals(otherPreviousName, ignoreCase = true) }
                .forEach { old -> runCatching { old.delete() } }
            val previousFile = File(backupDir, previousFileName)
            require(previousFile.canonicalPath.startsWith(baseCanonical)) { "Invalid previous backup path" }
            if (priorLatestFile.canonicalPath != previousFile.canonicalPath) {
                if (previousFile.exists()) {
                    runCatching { previousFile.delete() }
                }
                val renamed = runCatching { priorLatestFile.renameTo(previousFile) }.getOrDefault(false)
                if (!renamed) {
                    runCatching { priorLatestFile.copyTo(previousFile, overwrite = true) }
                }
            }
        }

        val latestFile = File(backupDir, sanitizeBackupFileName(latestFileName))
        require(latestFile.canonicalPath.startsWith(baseCanonical)) { "Invalid backup path" }
        latestFile.writeBytes(payloadBytes)

        val otherLatestName = oppositeLatestFileName(latestFileName)
        existingFiles
            .filter {
                it.name.equals(otherLatestName, ignoreCase = true) &&
                    it.canonicalPath != priorLatestFile?.canonicalPath
            }
            .forEach { old -> runCatching { old.delete() } }
        pruneLegacyFileSnapshots(existingFiles)
    }

    private fun resolveAppFallbackBackupDir(context: Context): File {
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        return File(root, DEFAULT_APP_DIR_SUBPATH)
    }

    private fun writeMediaStoreBackup(
        context: Context,
        collection: Uri,
        relativePath: String,
        fileName: String,
        payloadBytes: ByteArray,
        existingEntries: List<Pair<Uri, String>>,
        replaceExisting: Boolean
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val resolver = context.contentResolver
        val matchingUris = if (replaceExisting) {
            existingEntries
                .filter { (_, name) -> name.equals(fileName, ignoreCase = true) }
                .map { it.first }
        } else {
            emptyList()
        }
        if (matchingUris.isNotEmpty()) {
            val primaryUri = matchingUris.first()
            val overwrote = runCatching {
                writeBytesToContentUri(context, primaryUri, payloadBytes)
                true
            }.getOrDefault(false)
            if (overwrote) {
                for (i in 1 until matchingUris.size) {
                    runCatching { resolver.delete(matchingUris[i], null, null) }
                }
                return
            }
            matchingUris.forEach { uri -> runCatching { resolver.delete(uri, null, null) } }
        }
        val cleanRelPath = "${relativePath.trimEnd('/')}/"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, sanitizeBackupFileName(fileName))
            put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
            put(MediaStore.MediaColumns.RELATIVE_PATH, cleanRelPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: error("Could not create backup file in $relativePath")
        try {
            writeBytesToContentUri(context, uri, payloadBytes)
            val publishValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, publishValues, null, null)
        } catch (err: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw err
        }
    }

    private fun listMediaStoreBackups(context: Context): List<Pair<Uri, String>> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            listMediaStoreBackupsFor(
                context = context,
                collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                relativePath = DEFAULT_RELATIVE_MEDIASTORE_PATH
            )
        } else {
            emptyList()
        }

    private fun listMediaStoreBackupsFor(
        context: Context,
        collection: Uri,
        relativePath: String
    ): List<Pair<Uri, String>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val resolver = context.contentResolver
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DATE_MODIFIED
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("${relativePath.trimEnd('/')}%")
        val results = mutableListOf<Triple<Uri, String, Long>>()
        runCatching {
            resolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                while (cursor.moveToNext()) {
                    if (idCol < 0 || nameCol < 0) continue
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol).orEmpty()
                    val mod = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    results.add(Triple(ContentUris.withAppendedId(collection, id), name, mod))
                }
            }
        }
        return results.map { it.first to it.second }
    }

    private fun isReservedBackupFile(name: String): Boolean =
        name.equals(LATEST_PLAIN_FILE_NAME, ignoreCase = true) ||
            name.equals(LATEST_ENCRYPTED_FILE_NAME, ignoreCase = true) ||
            name.equals(PREVIOUS_PLAIN_FILE_NAME, ignoreCase = true) ||
            name.equals(PREVIOUS_ENCRYPTED_FILE_NAME, ignoreCase = true)

    private fun isLegacySnapshotFile(name: String): Boolean =
        name.startsWith(SNAPSHOT_PREFIX) && !isReservedBackupFile(name)

    private fun previousFileNameFor(sourceFileName: String): String =
        if (sourceFileName.endsWith(".enc.json", ignoreCase = true)) {
            PREVIOUS_ENCRYPTED_FILE_NAME
        } else {
            PREVIOUS_PLAIN_FILE_NAME
        }

    private fun oppositePreviousFileName(previousFileName: String): String =
        if (previousFileName.equals(PREVIOUS_ENCRYPTED_FILE_NAME, ignoreCase = true)) {
            PREVIOUS_PLAIN_FILE_NAME
        } else {
            PREVIOUS_ENCRYPTED_FILE_NAME
        }

    private fun oppositeLatestFileName(latestFileName: String): String =
        if (latestFileName.equals(LATEST_ENCRYPTED_FILE_NAME, ignoreCase = true)) {
            LATEST_PLAIN_FILE_NAME
        } else {
            LATEST_ENCRYPTED_FILE_NAME
        }

    private fun findPreferredBackupEntry(
        entries: List<Pair<Uri, String>>,
        includePrevious: Boolean
    ): Pair<Uri, String>? {
        val latest = entries.firstOrNull { (_, name) -> name.equals(LATEST_ENCRYPTED_FILE_NAME, ignoreCase = true) }
            ?: entries.firstOrNull { (_, name) -> name.equals(LATEST_PLAIN_FILE_NAME, ignoreCase = true) }
        if (latest != null) return latest
        if (includePrevious) {
            val previous = entries.firstOrNull { (_, name) -> name.equals(PREVIOUS_ENCRYPTED_FILE_NAME, ignoreCase = true) }
                ?: entries.firstOrNull { (_, name) -> name.equals(PREVIOUS_PLAIN_FILE_NAME, ignoreCase = true) }
            if (previous != null) return previous
        }
        return entries
            .filter { (_, name) -> isLegacySnapshotFile(name) && name.endsWith(".json", ignoreCase = true) }
            .maxByOrNull { it.second }
    }

    private fun findPreferredBackupFile(
        files: List<File>,
        includePrevious: Boolean
    ): File? {
        val latest = files.firstOrNull { it.name.equals(LATEST_ENCRYPTED_FILE_NAME, ignoreCase = true) }
            ?: files.firstOrNull { it.name.equals(LATEST_PLAIN_FILE_NAME, ignoreCase = true) }
        if (latest != null) return latest
        if (includePrevious) {
            val previous = files.firstOrNull { it.name.equals(PREVIOUS_ENCRYPTED_FILE_NAME, ignoreCase = true) }
                ?: files.firstOrNull { it.name.equals(PREVIOUS_PLAIN_FILE_NAME, ignoreCase = true) }
            if (previous != null) return previous
        }
        return files
            .filter { isLegacySnapshotFile(it.name) && it.name.endsWith(".json", ignoreCase = true) }
            .maxByOrNull { it.name }
    }

    private fun deleteMediaStoreByName(
        context: Context,
        entries: List<Pair<Uri, String>>,
        fileName: String
    ) {
        entries
            .filter { (_, name) -> name.equals(fileName, ignoreCase = true) }
            .forEach { (uri, _) -> runCatching { context.contentResolver.delete(uri, null, null) } }
    }

    private fun pruneLegacyMediaStoreSnapshots(
        context: Context,
        existingEntries: List<Pair<Uri, String>>
    ) {
        existingEntries
            .filter { (_, name) -> isLegacySnapshotFile(name) }
            .forEach { (uri, _) ->
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
    }

    private fun pruneLegacyFileSnapshots(existingFiles: List<File>) {
        existingFiles
            .filter { f -> isLegacySnapshotFile(f.name) }
            .forEach { old -> runCatching { old.delete() } }
    }

    private fun readLatestFromSafFolder(context: Context, treeUriString: String): Pair<String, String>? {
        val treeUri = Uri.parse(treeUriString)
        val parentDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        return readLatestFromSafParent(context, treeUri, parentDocId)
    }

    private fun readLatestFromSafParent(
        context: Context,
        treeUri: Uri,
        parentDocId: String
    ): Pair<String, String>? {
        val candidates = listSafDocumentsForParent(context, treeUri, parentDocId)
        val chosen = findPreferredBackupEntry(candidates, includePrevious = true) ?: return null
        val text = context.contentResolver.openInputStream(chosen.first)?.bufferedReader()?.use { it.readText() }
            ?.takeIf { it.isNotBlank() } ?: return null
        return chosen.second to text
    }

    private fun readLatestFromSelectedDownloadAutoBackupFolder(
        context: Context,
        downloadTreeUriString: String?,
        downloadDirectoryType: String?
    ): Pair<String, String>? {
        if (!downloadTreeUriString.isNullOrBlank()) {
            val safFound = runCatching {
                val treeUri = Uri.parse(downloadTreeUriString)
                val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val subfolderDocId = findSafSubfolderDocId(
                    context = context,
                    treeUri = treeUri,
                    parentDocId = rootDocId,
                    folderName = AUTO_BACKUP_SUBFOLDER_NAME
                ) ?: return@runCatching null
                readLatestFromSafParent(context, treeUri, subfolderDocId)
            }.getOrNull()
            if (safFound != null) return safFound
        }
        val cleanDirType = downloadDirectoryType?.takeIf { it.isNotBlank() }
            ?: android.os.Environment.DIRECTORY_DOWNLOADS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val (collection, relPath) = resolveMediaStoreCollectionAndPath(cleanDirType)
            val entries = listMediaStoreBackupsFor(context, collection, relPath)
            val chosen = findPreferredBackupEntry(entries, includePrevious = true)
            if (chosen != null) {
                val text = runCatching {
                    context.contentResolver.openInputStream(chosen.first)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (!text.isNullOrBlank()) return chosen.second to text
            }
        }
        val backupDir = File(
            BrowserDownloadManager.getDownloadsDirectoryForType(context, cleanDirType),
            AUTO_BACKUP_SUBFOLDER_NAME
        )
        if (!backupDir.exists()) return null
        val files = backupDir.listFiles()?.filter { it.isFile }.orEmpty()
        val chosen = findPreferredBackupFile(files, includePrevious = true) ?: return null
        val text = runCatching { chosen.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: return null
        return chosen.name to text
    }

    private fun readLatestFromDefaultFolder(context: Context): Pair<String, String>? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val entries = listMediaStoreBackups(context)
            val chosen = findPreferredBackupEntry(entries, includePrevious = true)
            if (chosen != null) {
                val text = runCatching {
                    context.contentResolver.openInputStream(chosen.first)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (!text.isNullOrBlank()) return chosen.second to text
            }
        }
        val backupDir = resolveAppFallbackBackupDir(context)
        if (!backupDir.exists()) return null
        val files = backupDir.listFiles()?.filter { it.isFile }.orEmpty()
        val chosen = findPreferredBackupFile(files, includePrevious = true) ?: return null
        val text = runCatching { chosen.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: return null
        return chosen.name to text
    }

    private fun readBytesFromContentUri(context: Context, uri: Uri): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull()

    private fun writeBytesToContentUri(context: Context, uri: Uri, bytes: ByteArray) {
        val out = context.contentResolver.openOutputStream(uri, "wt")
            ?: context.contentResolver.openOutputStream(uri)
            ?: error("Could not open output stream for backup file")
        out.use { stream ->
            stream.write(bytes)
            stream.flush()
        }
    }

    private fun listSafDocumentsForParent(
        context: Context,
        treeUri: Uri,
        parentDocId: String
    ): List<Pair<Uri, String>> = runCatching {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val list = mutableListOf<Pair<Uri, String>>()
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (idCol < 0 || nameCol < 0) continue
                val docId = cursor.getString(idCol) ?: continue
                val name = cursor.getString(nameCol) ?: continue
                list.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId) to name)
            }
        }
        list
    }.getOrDefault(emptyList())

    private fun findSafSubfolderDocId(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        folderName: String
    ): String? = runCatching {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                if (idCol < 0 || nameCol < 0) continue
                val docId = cursor.getString(idCol) ?: continue
                val name = cursor.getString(nameCol) ?: continue
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                if (name.equals(folderName, ignoreCase = true) &&
                    mime == DocumentsContract.Document.MIME_TYPE_DIR
                ) {
                    return@use docId
                }
            }
            null
        }
    }.getOrNull()

    private fun findOrCreateSafSubfolderDocId(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        folderName: String
    ): String? {
        findSafSubfolderDocId(context, treeUri, parentDocId, folderName)?.let { return it }
        return runCatching {
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                folderName
            ) ?: return@runCatching null
            DocumentsContract.getDocumentId(createdUri)
        }.getOrNull()
    }

    private fun createSafDocumentInParent(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        fileName: String,
        mimeType: String
    ): Uri? = runCatching {
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            mimeType,
            sanitizeBackupFileName(fileName)
        )
    }.getOrNull()

    private fun pruneLegacySafSnapshots(
        context: Context,
        existingDocs: List<Pair<Uri, String>>
    ) {
        existingDocs
            .filter { (_, name) -> isLegacySnapshotFile(name) }
            .forEach { (uri, _) ->
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
            }
    }
}
