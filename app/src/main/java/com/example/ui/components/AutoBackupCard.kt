package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AutoBackupConfig
import com.example.data.AutoBackupFrequency
import com.example.data.AutoBackupManager
import com.example.ui.theme.LocalAppTheme
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.settingsAutoBackupSection(
    config: AutoBackupConfig,
    isRunningBackup: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectFrequency: (AutoBackupFrequency) -> Unit,
    onToggleSettings: (Boolean) -> Unit,
    onToggleSpeedDials: (Boolean) -> Unit,
    onToggleBookmarks: (Boolean) -> Unit,
    onTogglePasswords: (Boolean) -> Unit,
    onChooseFolder: () -> Unit,
    onResetDefaultFolder: () -> Unit,
    onSetPassphrase: () -> Unit,
    onBackupNow: () -> Unit,
    onRestoreLatest: () -> Unit
) {
    val statusAccent = Color(0xFF0EA5E9)
    val hasAnyCategory = config.includeSettings ||
        config.includeSpeedDials ||
        config.includeBookmarks ||
        config.includePasswords

    item {
        SettingsSectionHeader(
            title = "Auto Backup",
            subtitle = "Local device backup & schedule",
            topPadding = 12
        )
    }

    // Overview & actions card matching Google Sync profile card style
    item {
        val appTheme = LocalAppTheme.current
        val cardElevation = if (appTheme.isDark || appTheme.isAmoled) 0.dp else 1.5.dp
        val lastTimeLabel = remember(config.lastBackupAtMillis) {
            if (config.lastBackupAtMillis > 0L) {
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(Date(config.lastBackupAtMillis))
            } else {
                ""
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auto_backup_card"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
            elevation = CardDefaults.cardElevation(defaultElevation = cardElevation),
            border = BorderStroke(
                width = if (config.enabled) 1.25.dp else 1.dp,
                color = if (config.enabled) statusAccent.copy(alpha = 0.45f) else appTheme.cardBorder
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SettingsIconBadge(
                    icon = Icons.Filled.Backup,
                    tint = statusAccent,
                    size = 56.dp,
                    iconSize = 28.dp,
                    cornerRadius = 18.dp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (config.enabled) "Auto Backup is On" else "Auto Backup is Off",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface
                )
                Text(
                    text = if (config.enabled) {
                        "${config.frequency.label} · ${config.folderLabel}"
                    } else {
                        "Saves encrypted backups to ${config.folderLabel}"
                    },
                    fontSize = 12.5.sp,
                    color = appTheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (config.lastBackupStatus.isNotBlank() || lastTimeLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (config.lastBackupSucceeded) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = if (config.lastBackupSucceeded) Color(0xFF10B981) else Color(0xFFEF4444),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val statusText = when {
                            !config.lastBackupSucceeded -> config.lastBackupStatus.ifBlank { "Last backup failed" }
                            config.lastBackupStatus.isNotBlank() && lastTimeLabel.isNotBlank() ->
                                "${config.lastBackupStatus} · $lastTimeLabel"
                            lastTimeLabel.isNotBlank() -> "Last backup · $lastTimeLabel"
                            else -> config.lastBackupStatus
                        }
                        Text(
                            text = statusText,
                            fontSize = 11.5.sp,
                            color = appTheme.onSurfaceVariant,
                            modifier = Modifier.testTag("auto_backup_status_text")
                        )
                    }
                }

                if (config.includePasswords && !config.hasPassphrase) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFEF4444).copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Set a backup passphrase below to enable encrypted password backups.",
                            fontSize = 12.sp,
                            color = Color(0xFFEF4444),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onBackupNow,
                        enabled = !isRunningBackup && hasAnyCategory,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appTheme.primary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("auto_backup_now_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isRunningBackup) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(Icons.Filled.Autorenew, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRunningBackup) "Saving..." else "Backup Now",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = onRestoreLatest,
                        enabled = !isRunningBackup,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("auto_backup_restore_latest_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore Latest", maxLines = 1)
                    }
                }
            }
        }
    }

    // Auto Backup Options card matching Google Sync Options toggle list verbatim
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Auto Backup Options",
            icon = Icons.Filled.Backup,
            iconTint = statusAccent
        ) {
            SettingsIconToggleRow(
                title = "Enable Auto Backup",
                subtitle = "Run local backups automatically on schedule",
                checked = config.enabled,
                onCheckedChange = { wantEnable ->
                    if (wantEnable && config.includePasswords && !config.hasPassphrase) {
                        onSetPassphrase()
                    } else {
                        onToggleEnabled(wantEnable)
                    }
                },
                icon = Icons.Filled.Autorenew,
                iconTint = Color(0xFF10B981),
                modifier = Modifier.testTag("auto_backup_enabled_switch")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Bookmarks",
                subtitle = "Bookmarks & folders",
                checked = config.includeBookmarks,
                onCheckedChange = onToggleBookmarks,
                icon = Icons.Filled.Bookmark,
                iconTint = Color(0xFF2563EB),
                modifier = Modifier.testTag("auto_backup_cat_bookmarks")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Speed Dials",
                subtitle = "Home shortcuts & folders",
                checked = config.includeSpeedDials,
                onCheckedChange = onToggleSpeedDials,
                icon = Icons.Filled.Dashboard,
                iconTint = Color(0xFF0D9488),
                modifier = Modifier.testTag("auto_backup_cat_speed_dials")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Settings",
                subtitle = "Theme, search, DNS & browser controls",
                checked = config.includeSettings,
                onCheckedChange = onToggleSettings,
                icon = Icons.Filled.Tune,
                iconTint = Color(0xFF7C3AED),
                modifier = Modifier.testTag("auto_backup_cat_settings")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Accounts & Passwords",
                subtitle = if (config.hasPassphrase) {
                    "Encrypted with your backup passphrase"
                } else {
                    "Set a passphrase below to encrypt passwords"
                },
                checked = config.includePasswords,
                onCheckedChange = onTogglePasswords,
                icon = Icons.Filled.Key,
                iconTint = Color(0xFFE11D48),
                modifier = Modifier.testTag("auto_backup_cat_passwords")
            )
        }
    }

    // Schedule & Folder card matching SettingsOptionCard aesthetic
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Schedule & Folder",
            icon = Icons.Filled.FolderOpen,
            iconTint = statusAccent
        ) {
            Text(
                text = "Backup Schedule",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = appTheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AutoBackupFrequency.entries.forEach { freq ->
                    val selected = config.frequency == freq
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFrequency(freq) },
                        label = { Text(freq.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = statusAccent.copy(alpha = 0.16f),
                            selectedLabelColor = statusAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("auto_backup_freq_${freq.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = appTheme.cardBorder)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(appTheme.primary.copy(alpha = 0.08f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = statusAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = config.folderLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = appTheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("auto_backup_folder_label")
                    )
                    Text(
                        text = if (config.folderTreeUri.isNullOrBlank()) {
                            "Default folder (Downloads > Browson > backup)"
                        } else {
                            "Custom selected folder"
                        },
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onChooseFolder,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("auto_backup_choose_folder_btn")
                ) {
                    Text("Choose Folder", fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                if (!config.folderTreeUri.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onResetDefaultFolder,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("auto_backup_default_folder_btn")
                    ) {
                        Text(AutoBackupManager.DEFAULT_FOLDER_LABEL, maxLines = 1)
                    }
                }
            }
        }
    }

    // Backup Encryption card matching Google Sync's Password Encryption card verbatim
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Backup Encryption",
            icon = Icons.Filled.Lock,
            iconTint = statusAccent
        ) {
            Text(
                text = if (config.hasPassphrase) {
                    "Local backups containing accounts and passwords are protected with AES-GCM encryption using your backup passphrase."
                } else {
                    "Choose a passphrase to encrypt local auto backups containing your accounts, logins, and passwords."
                },
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onSetPassphrase,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("auto_backup_passphrase_btn"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (config.hasPassphrase) "Change Backup Passphrase" else "Set Backup Passphrase")
            }
        }
    }
}
