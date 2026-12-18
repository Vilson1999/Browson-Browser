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
import androidx.compose.material.icons.filled.Download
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
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyOutlinedButton
import com.example.ui.components.SettingsIconBadge
import com.example.ui.components.SettingsOptionCard
import com.example.ui.theme.LocalAppTheme

internal fun LazyListScope.settingsBackupRestoreSubPage(
    savedLoginsCount: Int,
    accentTint: Color,
    cardBgColor: Color,
    cardBorderColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportEncryptedBackup: (() -> Unit)? = null,
    onImportEncryptedBackup: (() -> Unit)? = null,
    onRequireSavedLoginAuth: ((() -> Unit) -> Unit)? = null,
    onExportEncryptedLogins: (() -> Unit)? = null,
    onImportEncryptedLogins: (() -> Unit)? = null
) {
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Browser Backup & Restore",
            icon = Icons.Filled.SettingsBackupRestore,
            iconTint = Color(0xFF2563EB)
        ) {
            Text(
                text = "Export or import your bookmarks, speed dials, custom DNS, custom search engines, site shields, and settings as JSON or a passphrase-encrypted AES-GCM archive. Saved passwords stay excluded for security.",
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
