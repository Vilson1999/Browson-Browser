package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.BackupRestoreManager
import com.example.data.MasterBackupManager
import com.example.data.MasterBackupPayload
import com.example.data.MasterBackupSection
import com.example.downloads.BrowserDownloadManager
import com.example.ui.components.AppNotificationBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
class BrowserActivityLaunchers(
    val launchVoiceSearch: () -> Unit,
    val launchCustomFolderPicker: () -> Unit,
    val launchAutoBackupFolderPicker: () -> Unit,
    val launchRestoreLatestAutoBackup: () -> Unit,
    val launchMasterBackupExport: (Set<MasterBackupSection>, String?) -> Unit,
    val launchMasterBackupImport: () -> Unit,
    val launchHomeBackupExport: () -> Unit,
    val launchHomeBackupImport: () -> Unit,
    val launchBackupExport: () -> Unit,
    val launchBackupImport: () -> Unit,
    val launchEncryptedBackupExport: (String) -> Unit,
    val launchEncryptedBackupImport: (String) -> Unit,
    val launchEncryptedLoginsExport: (String) -> Unit,
    val launchEncryptedLoginsImport: (String) -> Unit,
    val launchBookmarkExport: (String) -> Unit,
    val launchBookmarkImport: (folderId: String, folderName: String) -> Unit,
    val confirmDownloadWithNotificationPermission: (String) -> Unit,
    internal val pendingEncryptedBackupRawPayload: () -> String?,
    internal val clearPendingEncryptedBackupRawPayload: () -> Unit,
    internal val pendingMasterBackupEncryptedRawPayload: () -> String?,
    internal val clearPendingMasterBackupEncryptedRawPayload: () -> Unit,
    internal val pendingMasterBackupPayload: () -> MasterBackupPayload?,
    internal val setPendingMasterBackupPayload: (MasterBackupPayload?) -> Unit
)

@Composable
fun rememberBrowserActivityLaunchers(
    viewModel: BrowserViewModel,
    coroutineScope: CoroutineScope
): BrowserActivityLaunchers {
    val context = LocalContext.current
    val contentResolver = context.contentResolver

    val customFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { contentResolver.takePersistableUriPermission(treeUri, flags) }
            val displayName = BrowserDownloadManager.resolveSafFolderName(context, treeUri.toString())
            viewModel.selectCustomDownloadTreeUri(treeUri.toString(), displayName)
        }
    }

    val autoBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { contentResolver.takePersistableUriPermission(treeUri, flags) }
            val displayName = com.example.data.AutoBackupManager.resolveFolderDisplayLabel(context, treeUri.toString())
            viewModel.setAutoBackupFolder(treeUri.toString(), displayName)
            AppNotificationBus.show("Auto backup folder: $displayName")
        }
    }

    val voiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                viewModel.submitSearch(spoken)
            }
        }
    }

    var pendingMasterBackupExportRequest by remember {
        mutableStateOf<Pair<Set<MasterBackupSection>, String?>?>(null)
    }
    var pendingMasterBackupEncryptedRawPayload by remember { mutableStateOf<String?>(null) }
    var pendingMasterBackupPayload by remember { mutableStateOf<MasterBackupPayload?>(null) }

    val masterBackupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val req = pendingMasterBackupExportRequest
        pendingMasterBackupExportRequest = null
        if (uri != null && req != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val (sections, passphrase) = req
                val exportResult = viewModel.exportMasterBackup(sections, passphrase)
                exportResult.onFailure { err ->
                    withContext(Dispatchers.Main) {
                        AppNotificationBus.show(err.message ?: "Master backup export failed", isError = true)
                    }
                }.onSuccess { (payloadText, isEncrypted) ->
                    val writeResult = runCatching {
                        contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(payloadText.toByteArray(Charsets.UTF_8))
                        }
                    }
                    withContext(Dispatchers.Main) {
                        writeResult.onSuccess {
                            val label = if (isEncrypted) {
                                "Encrypted Master Backup saved (${sections.size} categories)"
                            } else {
                                "Master Backup saved (${sections.size} categories)"
                            }
                            AppNotificationBus.show(label)
                        }.onFailure { err ->
                            AppNotificationBus.show(err.message ?: "Failed to write Master Backup", isError = true)
                        }
                    }
                }
            }
        }
    }

    val masterBackupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val raw = runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (raw.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        AppNotificationBus.show("Could not read Master Backup file", isError = true)
                    }
                } else if (MasterBackupManager.isEncryptedMasterBackupPayload(raw)) {
                    withContext(Dispatchers.Main) {
                        pendingMasterBackupEncryptedRawPayload = raw
                    }
                } else {
                    val parsed = viewModel.parseMasterBackup(raw)
                    withContext(Dispatchers.Main) {
                        parsed.onSuccess { payload ->
                            pendingMasterBackupPayload = payload
                        }.onFailure { err ->
                            AppNotificationBus.show(err.message ?: "Invalid Master Backup file", isError = true)
                        }
                    }
                }
            }
        }
    }

    val homeBackupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val result = runCatching {
                    val payload = viewModel.exportHomeBackupJson().toByteArray(Charsets.UTF_8)
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload)
                    }
                }
                withContext(Dispatchers.Main) {
                    result.onSuccess {
                        AppNotificationBus.show("Home backup exported successfully")
                    }.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Home backup export failed", isError = true)
                    }
                }
            }
        }
    }

    val homeBackupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val raw = runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (raw.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        AppNotificationBus.show("Could not read home backup file", isError = true)
                    }
                } else {
                    val result = viewModel.importHomeBackupJson(raw)
                    withContext(Dispatchers.Main) {
                        result.onSuccess { summary ->
                            AppNotificationBus.show(
                                "Restored ${summary.speedDialsCount} speed dials, ${summary.bookmarksCount} bookmarks"
                            )
                        }.onFailure { err ->
                            AppNotificationBus.show(err.message ?: "Invalid home backup JSON", isError = true)
                        }
                    }
                }
            }
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val result = runCatching {
                    val payload = viewModel.exportFullBackupJson().toByteArray(Charsets.UTF_8)
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload)
                    }
                }
                withContext(Dispatchers.Main) {
                    result.onSuccess {
                        AppNotificationBus.show("Backup exported successfully")
                    }.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Backup export failed", isError = true)
                    }
                }
            }
        }
    }

    var pendingEncryptedBackupExportPassphrase by remember { mutableStateOf<String?>(null) }
    var pendingEncryptedBackupImportPassphrase by remember { mutableStateOf<String?>(null) }
    var pendingEncryptedBackupRawPayload by remember { mutableStateOf<String?>(null) }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val raw = runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (raw.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        AppNotificationBus.show("Could not read backup file", isError = true)
                    }
                } else if (BackupRestoreManager.isEncryptedBackupPayload(raw)) {
                    withContext(Dispatchers.Main) {
                        pendingEncryptedBackupRawPayload = raw
                    }
                } else {
                    val result = viewModel.importFullBackupJson(raw)
                    withContext(Dispatchers.Main) {
                        result.onSuccess { summary ->
                            AppNotificationBus.show(
                                "Restored ${summary.bookmarksCount} bookmarks, ${summary.speedDialsCount} speed dials"
                            )
                        }.onFailure { err ->
                            AppNotificationBus.show(err.message ?: "Invalid backup JSON", isError = true)
                        }
                    }
                }
            }
        }
    }

    val encryptedBackupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val passphrase = pendingEncryptedBackupExportPassphrase
        pendingEncryptedBackupExportPassphrase = null
        if (uri != null && !passphrase.isNullOrEmpty()) {
            coroutineScope.launch(Dispatchers.IO) {
                val encResult = viewModel.exportEncryptedFullBackupJson(passphrase)
                withContext(Dispatchers.Main) {
                    encResult.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Backup encryption failed", isError = true)
                    }
                }
                encResult.onSuccess { encryptedPayload ->
                    val writeResult = runCatching {
                        contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(encryptedPayload.toByteArray(Charsets.UTF_8))
                        }
                    }
                    withContext(Dispatchers.Main) {
                        writeResult.onSuccess {
                            AppNotificationBus.show("Encrypted backup exported successfully")
                        }.onFailure { err ->
                            AppNotificationBus.show(err.message ?: "Encrypted backup export failed", isError = true)
                        }
                    }
                }
            }
        }
    }

    val encryptedBackupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val passphrase = pendingEncryptedBackupImportPassphrase
        pendingEncryptedBackupImportPassphrase = null
        if (uri != null && !passphrase.isNullOrEmpty()) {
            coroutineScope.launch(Dispatchers.IO) {
                val raw = runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (raw.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        AppNotificationBus.show("Could not read encrypted backup file", isError = true)
                    }
                } else {
                    val result = viewModel.importEncryptedFullBackupJson(raw, passphrase)
                    withContext(Dispatchers.Main) {
                        result.onSuccess { summary ->
                            AppNotificationBus.show(
                                "Restored ${summary.bookmarksCount} bookmarks, ${summary.speedDialsCount} speed dials"
                            )
                        }.onFailure { err ->
                            AppNotificationBus.show(err.message ?: "Encrypted backup restore failed", isError = true)
                        }
                    }
                }
            }
        }
    }

    var pendingEncryptedLoginExportPassphrase by remember { mutableStateOf<String?>(null) }
    var pendingEncryptedLoginImportPassphrase by remember { mutableStateOf<String?>(null) }

    val encryptedLoginsExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val passphrase = pendingEncryptedLoginExportPassphrase
        pendingEncryptedLoginExportPassphrase = null
        if (uri != null && !passphrase.isNullOrEmpty()) {
            coroutineScope.launch(Dispatchers.IO) {
                val encResult = viewModel.exportEncryptedSavedLogins(passphrase)
                withContext(Dispatchers.Main) {
                    encResult.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Encryption failed", isError = true)
                    }
                }
                encResult.onSuccess { encryptedPayload ->
                    val writeResult = runCatching {
                        contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(encryptedPayload.toByteArray(Charsets.UTF_8))
                        }
                    }
                    withContext(Dispatchers.Main) {
                        writeResult.onSuccess {
                            AppNotificationBus.show("Encrypted logins exported")
                        }.onFailure { err ->
                            AppNotificationBus.show(err.message ?: "Export failed", isError = true)
                        }
                    }
                }
            }
        }
    }

    val encryptedLoginsImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val passphrase = pendingEncryptedLoginImportPassphrase
        pendingEncryptedLoginImportPassphrase = null
        if (uri != null && !passphrase.isNullOrEmpty()) {
            coroutineScope.launch(Dispatchers.IO) {
                val raw = runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (raw.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        AppNotificationBus.show("Could not read encrypted logins file", isError = true)
                    }
                } else {
                    val importResult = viewModel.importEncryptedSavedLogins(raw, passphrase)
                    withContext(Dispatchers.Main) {
                        importResult.onSuccess { count ->
                            AppNotificationBus.show(
                                "Imported $count saved ${if (count == 1) "login" else "logins"}"
                            )
                        }.onFailure { err ->
                            AppNotificationBus.show(err.message ?: "Decryption failed", isError = true)
                        }
                    }
                }
            }
        }
    }

    var pendingBookmarkImportTarget by remember { mutableStateOf("folder-mobile" to "Mobile Bookmarks") }
    val bookmarkExportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val result = runCatching {
                    val bytes = viewModel.exportBookmarksAsJson().toByteArray(Charsets.UTF_8)
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    }
                }
                withContext(Dispatchers.Main) {
                    result.onSuccess {
                        AppNotificationBus.show("Bookmarks JSON saved")
                    }.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Bookmark export failed", isError = true)
                    }
                }
            }
        }
    }

    val bookmarkExportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val result = runCatching {
                    val bytes = viewModel.exportBookmarksAsHtml().toByteArray(Charsets.UTF_8)
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    }
                }
                withContext(Dispatchers.Main) {
                    result.onSuccess {
                        AppNotificationBus.show("Bookmarks HTML saved")
                    }.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Bookmark export failed", isError = true)
                    }
                }
            }
        }
    }

    val bookmarkImportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val (targetId, targetName) = pendingBookmarkImportTarget
            coroutineScope.launch(Dispatchers.IO) {
                val raw = runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (raw.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        AppNotificationBus.show("Could not read bookmarks file", isError = true)
                    }
                } else {
                    val count = viewModel.importBookmarks(raw, targetId, targetName)
                    val msg = if (count > 0) {
                        "Imported $count bookmark${if (count == 1) "" else "s"}"
                    } else {
                        "No bookmarks found in selected file"
                    }
                    withContext(Dispatchers.Main) {
                        AppNotificationBus.show(msg, isError = count <= 0, durationMs = 2800L)
                    }
                }
            }
        }
    }

    var pendingDownloadConfirmName by remember { mutableStateOf<String?>(null) }
    val downloadNotifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        val queuedName = pendingDownloadConfirmName
        pendingDownloadConfirmName = null
        if (queuedName != null) {
            viewModel.confirmPendingDownload(queuedName)
        }
    }

    return remember(context, viewModel, coroutineScope) {
        BrowserActivityLaunchers(
            launchVoiceSearch = {
                val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
                }
                runCatching { voiceSearchLauncher.launch(speechIntent) }.onFailure {
                    AppNotificationBus.show("Voice search unavailable on this device", isError = true)
                }
            },
            launchCustomFolderPicker = {
                runCatching { customFolderLauncher.launch(null) }.onFailure {
                    AppNotificationBus.show("Folder picker unavailable", isError = true, sizeScale = 1.3f)
                }
            },
            launchAutoBackupFolderPicker = {
                runCatching { autoBackupFolderLauncher.launch(null) }.onFailure {
                    AppNotificationBus.show("Folder picker unavailable", isError = true)
                }
            },
            launchRestoreLatestAutoBackup = {
                coroutineScope.launch(Dispatchers.IO) {
                    val stateSnapshot = viewModel.uiState.value
                    val readResult = com.example.data.AutoBackupManager.readLatestBackupFromFolder(
                        context = context,
                        downloadTreeUri = stateSnapshot.downloadTreeUri,
                        downloadDirectoryType = stateSnapshot.downloadDirectoryType,
                        downloadLocationLabel = stateSnapshot.downloadLocationLabel
                    )
                    readResult.onFailure { err ->
                        withContext(Dispatchers.Main) {
                            AppNotificationBus.show(err.message ?: "No auto backup found", isError = true)
                        }
                    }.onSuccess { (fileName, raw) ->
                        if (MasterBackupManager.isEncryptedMasterBackupPayload(raw)) {
                            withContext(Dispatchers.Main) {
                                pendingMasterBackupEncryptedRawPayload = raw
                                AppNotificationBus.show("Loaded $fileName — enter password to unlock")
                            }
                        } else {
                            val parsed = viewModel.parseMasterBackup(raw)
                            withContext(Dispatchers.Main) {
                                parsed.onSuccess { payload ->
                                    pendingMasterBackupPayload = payload
                                }.onFailure { err ->
                                    AppNotificationBus.show(err.message ?: "Invalid auto backup file", isError = true)
                                }
                            }
                        }
                    }
                }
            },
            launchMasterBackupExport = { sections, passphrase ->
                pendingMasterBackupExportRequest = sections to passphrase
                val isEnc = !passphrase.isNullOrBlank()
                val stamp = System.currentTimeMillis() / 1000
                val fileName = if (isEnc) {
                    "browson-master-backup-$stamp.enc.json"
                } else {
                    "browson-master-backup-$stamp.json"
                }
                runCatching { masterBackupExportLauncher.launch(fileName) }.onFailure {
                    pendingMasterBackupExportRequest = null
                    AppNotificationBus.show("File picker unavailable", isError = true)
                }
            },
            launchMasterBackupImport = {
                runCatching { masterBackupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }.onFailure {
                    AppNotificationBus.show("File picker unavailable", isError = true)
                }
            },
            launchHomeBackupExport = {
                val fileName = "browson-home-backup-${System.currentTimeMillis() / 1000}.json"
                runCatching { homeBackupExportLauncher.launch(fileName) }.onFailure {
                    AppNotificationBus.show("File picker unavailable", isError = true)
                }
            },
            launchHomeBackupImport = {
                runCatching { homeBackupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }.onFailure {
                    AppNotificationBus.show("File picker unavailable", isError = true)
                }
            },
            launchBackupExport = {
                val fileName = "browson-backup-${System.currentTimeMillis() / 1000}.json"
                runCatching { backupExportLauncher.launch(fileName) }.onFailure {
                    AppNotificationBus.show("File picker unavailable", isError = true)
                }
            },
            launchBackupImport = {
                runCatching { backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }.onFailure {
                    AppNotificationBus.show("File picker unavailable", isError = true)
                }
            },
            launchEncryptedBackupExport = { passphrase ->
                pendingEncryptedBackupExportPassphrase = passphrase
                val fileName = "browson-backup-${System.currentTimeMillis() / 1000}.enc.json"
                runCatching { encryptedBackupExportLauncher.launch(fileName) }.onFailure {
                    pendingEncryptedBackupExportPassphrase = null
                    AppNotificationBus.show("File picker unavailable", isError = true)
                }
            },
            launchEncryptedBackupImport = { passphrase ->
                pendingEncryptedBackupImportPassphrase = passphrase
                runCatching { encryptedBackupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }.onFailure {
                    pendingEncryptedBackupImportPassphrase = null
                    AppNotificationBus.show("File picker unavailable", isError = true)
                }
            },
            launchEncryptedLoginsExport = { passphrase ->
                pendingEncryptedLoginExportPassphrase = passphrase
                val fileName = "browson-logins-${System.currentTimeMillis() / 1000}.enc.json"
                runCatching { encryptedLoginsExportLauncher.launch(fileName) }.onFailure {
                    pendingEncryptedLoginExportPassphrase = null
                    AppNotificationBus.show("File picker unavailable", isError = true)
                }
            },
            launchEncryptedLoginsImport = { passphrase ->
                pendingEncryptedLoginImportPassphrase = passphrase
                runCatching { encryptedLoginsImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }.onFailure {
                    pendingEncryptedLoginImportPassphrase = null
                    AppNotificationBus.show("File picker unavailable", isError = true)
                }
            },
            launchBookmarkExport = { format ->
                val stamp = System.currentTimeMillis() / 1000
                if (format.equals("HTML", ignoreCase = true)) {
                    runCatching { bookmarkExportHtmlLauncher.launch("browson-bookmarks-$stamp.html") }.onFailure {
                        AppNotificationBus.show("File picker unavailable", isError = true)
                    }
                } else {
                    runCatching { bookmarkExportJsonLauncher.launch("browson-bookmarks-$stamp.json") }.onFailure {
                        AppNotificationBus.show("File picker unavailable", isError = true)
                    }
                }
            },
            launchBookmarkImport = { fId, fName ->
                pendingBookmarkImportTarget = fId to fName
                runCatching {
                    bookmarkImportFileLauncher.launch(arrayOf("text/html", "application/json", "text/plain", "*/*"))
                }.onFailure {
                    AppNotificationBus.show("File picker unavailable", isError = true)
                }
            },
            confirmDownloadWithNotificationPermission = { editedName ->
                val needsPostNotifPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                if (needsPostNotifPermission) {
                    pendingDownloadConfirmName = editedName
                    downloadNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.confirmPendingDownload(editedName)
                }
            },
            pendingEncryptedBackupRawPayload = { pendingEncryptedBackupRawPayload },
            clearPendingEncryptedBackupRawPayload = { pendingEncryptedBackupRawPayload = null },
            pendingMasterBackupEncryptedRawPayload = { pendingMasterBackupEncryptedRawPayload },
            clearPendingMasterBackupEncryptedRawPayload = { pendingMasterBackupEncryptedRawPayload = null },
            pendingMasterBackupPayload = { pendingMasterBackupPayload },
            setPendingMasterBackupPayload = { pendingMasterBackupPayload = it }
        )
    }
}

@Composable
fun EncryptedBackupUnlockDialog(
    encryptedRaw: String,
    viewModel: BrowserViewModel,
    coroutineScope: CoroutineScope,
    onDismiss: () -> Unit
) {
    var passphraseInput by remember(encryptedRaw) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("main_encrypted_backup_passphrase_dialog"),
        title = { Text("Unlock Encrypted Backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This backup file is encrypted. Enter the password used during export to restore it.",
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = passphraseInput,
                    onValueChange = { passphraseInput = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("main_encrypted_backup_passphrase_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = passphraseInput.trim().length >= 4,
                modifier = Modifier.testTag("main_encrypted_backup_confirm_btn"),
                onClick = {
                    val passphrase = passphraseInput
                    onDismiss()
                    coroutineScope.launch(Dispatchers.IO) {
                        val result = viewModel.importEncryptedFullBackupJson(encryptedRaw, passphrase)
                        withContext(Dispatchers.Main) {
                            result.onSuccess { summary ->
                                AppNotificationBus.show(
                                    "Restored ${summary.bookmarksCount} bookmarks, ${summary.speedDialsCount} speed dials"
                                )
                            }.onFailure { err ->
                                AppNotificationBus.show(
                                    err.message ?: "Encrypted backup restore failed",
                                    isError = true
                                )
                            }
                        }
                    }
                }
            ) {
                Text("Restore")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
