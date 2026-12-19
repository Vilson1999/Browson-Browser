package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AutoBackupConfig
import com.example.data.AutoBackupFrequency
import com.example.ui.components.AutoBackupCard
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyOutlinedButton
import com.example.ui.components.SettingsIconBadge
import com.example.ui.components.SettingsOptionCard
import com.example.ui.theme.LocalAppTheme

internal fun LazyListScope.settingsBackupRestoreSubPage(
    autoBackupConfig: AutoBackupConfig = AutoBackupConfig(),
    isRunningAutoBackup: Boolean = false,
    onToggleAutoBackupEnabled: (Boolean) -> Unit = {},
    onSelectAutoBackupFrequency: (AutoBackupFrequency) -> Unit = {},
    onToggleAutoBackupCategory: (settings: Boolean?, speedDials: Boolean?, bookmarks: Boolean?, passwords: Boolean?) -> Unit = { _, _, _, _ -> },
    onChooseAutoBackupFolder: () -> Unit = {},
    onResetAutoBackupFolder: () -> Unit = {},
    onSetAutoBackupPassphraseClick: () -> Unit = {},
    onRunAutoBackupNow: () -> Unit = {},
    onRestoreLatestAutoBackup: () -> Unit = {},
    speedDialsCount: Int = 0,
    bookmarksCount: Int = 0,
    savedLoginsCount: Int,
    historyCount: Int = 0,
    accentTint: Color,
    cardBgColor: Color,
    cardBorderColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onOpenMasterBackupExport: () -> Unit = {},
    onImportMasterBackup: () -> Unit = {},
    onExportHomeBackup: () -> Unit = {},
    onImportHomeBackup: () -> Unit = {},
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportEncryptedBackup: (() -> Unit)? = null,
    onImportEncryptedBackup: (() -> Unit)? = null,
    onRequireSavedLoginAuth: ((() -> Unit) -> Unit)? = null,
    onExportEncryptedLogins: (() -> Unit)? = null,
    onImportEncryptedLogins: (() -> Unit)? = null
) {
    item {
        AutoBackupCard(
            config = autoBackupConfig,
            isRunningBackup = isRunningAutoBackup,
            accentTint = accentTint,
            cardBgColor = cardBgColor,
            cardBorderColor = cardBorderColor,
            primaryTextColor = primaryTextColor,
            secondaryTextColor = secondaryTextColor,
            onToggleEnabled = onToggleAutoBackupEnabled,
            onSelectFrequency = onSelectAutoBackupFrequency,
            onToggleSettings = { onToggleAutoBackupCategory(it, null, null, null) },
            onToggleSpeedDials = { onToggleAutoBackupCategory(null, it, null, null) },
            onToggleBookmarks = { onToggleAutoBackupCategory(null, null, it, null) },
            onTogglePasswords = { onToggleAutoBackupCategory(null, null, null, it) },
            onChooseFolder = onChooseAutoBackupFolder,
            onResetDefaultFolder = onResetAutoBackupFolder,
            onSetPassphrase = onSetAutoBackupPassphraseClick,
            onBackupNow = onRunAutoBackupNow,
            onRestoreLatest = onRestoreLatestAutoBackup
        )
    }

    item {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("master_backup_restore_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBgColor),
            border = BorderStroke(1.25.dp, Color(0xFF4F46E5).copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsIconBadge(
                        icon = Icons.Filled.DoneAll,
                        tint = Color(0xFF4F46E5),
                        size = 36.dp,
                        iconSize = 19.dp,
                        cornerRadius = 10.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Master Backup & Restore",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor
                        )
                        Text(
                            text = "$speedDialsCount dials • $bookmarksCount bookmarks • $savedLoginsCount logins • $historyCount history",
                            fontSize = 11.sp,
                            color = secondaryTextColor
                        )
                    }
                }
                Text(
                    text = "Pick exactly what to back up or restore with tick marks: Browser settings, Speed Dials, Bookmarks, Passwords, and History.",
                    fontSize = 12.sp,
                    color = secondaryTextColor
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BouncyButton(
                        onClick = onOpenMasterBackupExport,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5), contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_export_master_backup_btn")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Master Backup", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    BouncyOutlinedButton(
                        onClick = onImportMasterBackup,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_import_master_backup_btn")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Restore Master", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    item {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_backup_restore_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBgColor),
            border = BorderStroke(1.dp, cardBorderColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsIconBadge(
                        icon = Icons.Filled.Home,
                        tint = Color(0xFF059669),
                        size = 34.dp,
                        iconSize = 18.dp,
                        cornerRadius = 10.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Home Backup & Restore",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor
                        )
                        Text(
                            text = "$speedDialsCount speed ${if (speedDialsCount == 1) "dial" else "dials"} • $bookmarksCount ${if (bookmarksCount == 1) "bookmark" else "bookmarks"}",
                            fontSize = 11.sp,
                            color = secondaryTextColor
                        )
                    }
                }
                Text(
                    text = "Back up and restore only your Home screen speed dials, bookmarks, and home folders separately without overwriting browser settings.",
                    fontSize = 12.sp,
                    color = secondaryTextColor
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BouncyButton(
                        onClick = onExportHomeBackup,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669), contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_export_home_backup_btn")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export Home", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    BouncyOutlinedButton(
                        onClick = onImportHomeBackup,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_import_home_backup_btn")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import Home", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Browser Backup & Restore",
            icon = Icons.Filled.SettingsBackupRestore,
            iconTint = Color(0xFF2563EB)
        ) {
            Text(
                text = "Export or import your full browser profile—custom DNS, search engines, site shields, settings, speed dials, and bookmarks—as JSON or encrypted AES-GCM. Saved passwords stay excluded.",
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BouncyButton(
                    onClick = onExportBackup,
                    colors = ButtonDefaults.buttonColors(containerColor = appTheme.primary, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_export_backup_btn")
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export JSON", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                BouncyOutlinedButton(
                    onClick = onImportBackup,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_import_backup_btn")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import JSON", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (onExportEncryptedBackup != null || onImportEncryptedBackup != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BouncyOutlinedButton(
                        onClick = { onExportEncryptedBackup?.invoke() },
                        enabled = onExportEncryptedBackup != null,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_export_encrypted_backup_btn")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export Encrypted", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    BouncyOutlinedButton(
                        onClick = { onImportEncryptedBackup?.invoke() },
                        enabled = onImportEncryptedBackup != null,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_import_encrypted_backup_btn")
                    ) {
                        Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import Encrypted", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (onExportEncryptedLogins != null || onImportEncryptedLogins != null) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("encrypted_logins_backup_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBgColor),
                border = BorderStroke(1.dp, cardBorderColor),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsIconBadge(
                            icon = Icons.Filled.Lock,
                            tint = Color(0xFF7C3AED),
                            size = 34.dp,
                            iconSize = 18.dp,
                            cornerRadius = 10.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Encrypted Passwords Backup",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryTextColor
                            )
                            Text(
                                text = if (savedLoginsCount > 0) {
                                    "$savedLoginsCount saved credential(s) ready to export"
                                } else {
                                    "No saved logins to export yet"
                                },
                                fontSize = 11.sp,
                                color = secondaryTextColor
                            )
                        }
                    }
                    Text(
                        text = "Export or import saved logins protected with AES-GCM encryption and a passphrase you choose.",
                        fontSize = 12.sp,
                        color = secondaryTextColor
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onExportEncryptedLogins != null) {
                            BouncyButton(
                                onClick = {
                                    if (onRequireSavedLoginAuth != null) {
                                        onRequireSavedLoginAuth(onExportEncryptedLogins)
                                    } else {
                                        onExportEncryptedLogins()
                                    }
                                },
                                enabled = savedLoginsCount > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = accentTint, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("export_encrypted_logins_btn")
                            ) {
                                Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (onImportEncryptedLogins != null) {
                            BouncyOutlinedButton(
                                onClick = onImportEncryptedLogins,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("import_encrypted_logins_btn")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
