package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MasterBackupPayload
import com.example.data.MasterBackupSection
import com.example.ui.BrowserUiState
import com.example.ui.theme.LocalAppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun sectionIcon(section: MasterBackupSection): ImageVector = when (section) {
    MasterBackupSection.BROWSER -> Icons.Filled.Tune
    MasterBackupSection.SPEED_DIALS -> Icons.Filled.Dashboard
    MasterBackupSection.BOOKMARKS -> Icons.Filled.Bookmarks
    MasterBackupSection.HOME_BOOKMARKS -> Icons.Filled.Bookmarks
    MasterBackupSection.PASSWORDS -> Icons.Filled.Lock
    MasterBackupSection.HISTORY -> Icons.Filled.History
}

private fun sectionTint(section: MasterBackupSection): Color = when (section) {
    MasterBackupSection.BROWSER -> Color(0xFF2563EB)
    MasterBackupSection.SPEED_DIALS -> Color(0xFF059669)
    MasterBackupSection.BOOKMARKS -> Color(0xFFF59E0B)
    MasterBackupSection.HOME_BOOKMARKS -> Color(0xFF10B981)
    MasterBackupSection.PASSWORDS -> Color(0xFF7C3AED)
    MasterBackupSection.HISTORY -> Color(0xFF0EA5E9)
}

private fun exportSectionMeta(section: MasterBackupSection, uiState: BrowserUiState): String = when (section) {
    MasterBackupSection.BROWSER -> "${uiState.customDnsServers.size} custom DNS • ${uiState.customSearchEngines.size} engines • shields & tools"
    MasterBackupSection.SPEED_DIALS -> "${uiState.speedDials.size} dials • ${uiState.speedDialFolders.size} folders"
    MasterBackupSection.BOOKMARKS -> "${uiState.bookmarks.size} bookmarks • ${uiState.bookmarkFolders.size} folders"
    MasterBackupSection.HOME_BOOKMARKS -> "${uiState.bookmarks.count { it.showOnHomeScreen }} home bookmarks • ${uiState.homeBookmarkFolders.size} folders"
    MasterBackupSection.PASSWORDS -> "${uiState.savedLogins.size} saved logins • optional AES-GCM password"
    MasterBackupSection.HISTORY -> "${uiState.historyItems.size} history visits • ${uiState.recentSearches.size} searches"
}

private fun restoreSectionMeta(section: MasterBackupSection, payload: MasterBackupPayload): String = when (section) {
    MasterBackupSection.BROWSER -> {
        val bp = payload.browserPayload
        if (bp != null) {
            "${bp.customDnsServers.size} custom DNS • ${bp.customSearchEngines.size} engines • ${bp.siteRules.size} site rules"
        } else {
            section.description
        }
    }
    MasterBackupSection.SPEED_DIALS -> "${payload.speedDials?.size ?: 0} dials • ${payload.speedDialFolders?.size ?: 0} folders"
    MasterBackupSection.BOOKMARKS -> "${payload.bookmarks?.size ?: 0} bookmarks • ${payload.bookmarkFolders?.size ?: 0} folders"
    MasterBackupSection.HOME_BOOKMARKS -> "${payload.homeBookmarks?.size ?: 0} home bookmarks • ${payload.homeBookmarkFolders?.size ?: 0} folders"
    MasterBackupSection.PASSWORDS -> "${payload.savedLogins?.size ?: 0} logins • ${payload.neverSaveDomains?.size ?: 0} blocked domains"
    MasterBackupSection.HISTORY -> "${payload.historyItems?.size ?: 0} history visits • ${payload.recentSearches?.size ?: 0} searches"
}

@Composable
fun MasterBackupExportDialog(
    uiState: BrowserUiState,
    onConfirmExport: (sections: Set<MasterBackupSection>, passphrase: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    var selectedSections by remember { mutableStateOf(MasterBackupSection.entries.toSet()) }
    var encryptBackup by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf("") }

    val effectiveEncrypted = encryptBackup
    val allSelected = selectedSections.size == MasterBackupSection.entries.size
    val canConfirm = selectedSections.isNotEmpty() && (!effectiveEncrypted || passphrase.trim().length >= 4)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("master_backup_export_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Master Backup", fontWeight = FontWeight.Bold)
                BouncyTextButton(
                    onClick = {
                        selectedSections = if (allSelected) emptySet() else MasterBackupSection.entries.toSet()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("master_backup_select_all_btn")
                ) {
                    Text(if (allSelected) "Clear All" else "Select All", fontSize = 12.sp)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Choose which data categories to include in your Master Backup file.",
                    fontSize = 13.sp,
                    color = appTheme.onSurfaceVariant
                )

                MasterBackupSection.entries.forEach { section ->
                    val checked = section in selectedSections
                    MasterBackupOptionRow(
                        section = section,
                        subtitle = exportSectionMeta(section, uiState),
                        checked = checked,
                        rowTestTag = "master_backup_option_${section.key}",
                        onToggle = {
                            selectedSections = if (checked) {
                                selectedSections - section
                            } else {
                                selectedSections + section
                            }
                        }
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = appTheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, appTheme.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Encrypt Backup (AES-256-GCM)",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = appTheme.onSurface
                                )
                                Text(
                                    text = if (effectiveEncrypted) {
                                        "AES-256-GCM encrypted with your password"
                                    } else {
                                        "Optional password protection for JSON backup"
                                    },
                                    fontSize = 11.sp,
                                    color = appTheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = effectiveEncrypted,
                                onCheckedChange = { encryptBackup = it },
                                modifier = Modifier.testTag("master_backup_encrypt_switch")
                            )
                        }

                        if (effectiveEncrypted) {
                            OutlinedTextField(
                                value = passphrase,
                                onValueChange = { passphrase = it },
                                label = { Text("Password (min 4 chars)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("master_backup_passphrase_input")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            BouncyTextButton(
                enabled = canConfirm,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("master_backup_export_confirm_btn"),
                onClick = {
                    onConfirmExport(
                        selectedSections,
                        if (effectiveEncrypted) passphrase else null
                    )
                }
            ) {
                Text("Choose Save Location")
            }
        },
        dismissButton = {
            BouncyTextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun MasterBackupUnlockDialog(
    onDecrypt: (passphrase: String) -> Result<MasterBackupPayload>,
    onUnlocked: (MasterBackupPayload) -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    var passphrase by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("master_backup_unlock_dialog"),
        title = { Text("Unlock Master Backup", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This Master Backup is encrypted. Enter its password to inspect and choose sections to restore.",
                    fontSize = 13.sp,
                    color = appTheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = {
                        passphrase = it
                        errorMessage = null
                    },
                    label = { Text("Password") },
                    singleLine = true,
                    isError = errorMessage != null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("master_backup_unlock_passphrase_input")
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage!!,
                        fontSize = 12.sp,
                        color = Color(0xFFDC2626)
                    )
                }
            }
        },
        confirmButton = {
            BouncyTextButton(
                enabled = passphrase.trim().length >= 4,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("master_backup_unlock_confirm_btn"),
                onClick = {
                    onDecrypt(passphrase).onSuccess { payload ->
                        onUnlocked(payload)
                    }.onFailure { err ->
                        errorMessage = err.message ?: "Incorrect password"
                    }
                }
            ) {
                Text("Unlock")
            }
        },
        dismissButton = {
            BouncyTextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun MasterBackupRestoreDialog(
    payload: MasterBackupPayload,
    onConfirmRestore: (selectedSections: Set<MasterBackupSection>) -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val availableSections = remember(payload) {
        MasterBackupSection.entries.filter { it in payload.includedSections }
    }
    var selectedSections by remember(payload) {
        mutableStateOf(availableSections.toSet())
    }
    val dateLabel = remember(payload.exportedAtMillis) {
        SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault()).format(Date(payload.exportedAtMillis))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("master_backup_restore_dialog"),
        title = {
            Column {
                Text("Restore Master Backup", fontWeight = FontWeight.Bold)
                Text(
                    text = "Exported $dateLabel",
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Select the categories you want to restore from this backup:",
                    fontSize = 13.sp,
                    color = appTheme.onSurfaceVariant
                )
                availableSections.forEach { section ->
                    val checked = section in selectedSections
                    MasterBackupOptionRow(
                        section = section,
                        subtitle = restoreSectionMeta(section, payload),
                        checked = checked,
                        rowTestTag = "master_restore_option_${section.key}",
                        onToggle = {
                            selectedSections = if (checked) {
                                selectedSections - section
                            } else {
                                selectedSections + section
                            }
                        }
                    )
                }
            }
        },
        confirmButton = {
            BouncyTextButton(
                enabled = selectedSections.isNotEmpty(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("master_backup_restore_confirm_btn"),
                onClick = { onConfirmRestore(selectedSections) }
            ) {
                Text("Restore Selected")
            }
        },
        dismissButton = {
            BouncyTextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun MasterBackupOptionRow(
    section: MasterBackupSection,
    subtitle: String,
    checked: Boolean,
    rowTestTag: String,
    onToggle: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val tint = sectionTint(section)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (checked) tint.copy(alpha = 0.08f) else appTheme.surface,
        border = BorderStroke(1.dp, if (checked) tint.copy(alpha = 0.4f) else appTheme.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .testTag(rowTestTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsIconBadge(
                icon = sectionIcon(section),
                tint = tint,
                size = 32.dp,
                iconSize = 17.dp,
                cornerRadius = 9.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = section.label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = appTheme.onSurfaceVariant
                )
            }
            Checkbox(
                checked = checked,
                onCheckedChange = null
            )
        }
    }
}
