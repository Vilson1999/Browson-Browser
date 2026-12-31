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
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    onToggleHomeBookmarks: (Boolean) -> Unit = {},
    onToggleHistory: (Boolean) -> Unit = {},
    onTogglePasswords: (Boolean) -> Unit,
    onChooseFolder: () -> Unit,
    onResetDefaultFolder: () -> Unit,
    onSetPassphrase: () -> Unit,
    onClearPassphrase: () -> Unit = {},
    onBackupNow: () -> Unit,
    onRestoreLatest: () -> Unit,
    downloadDirectoryType: String = android.os.Environment.DIRECTORY_DOWNLOADS,
    downloadTreeUri: String? = null,
    downloadLocationLabel: String = "Downloads/Browson"
) {
    val statusAccent = Color(0xFF0EA5E9)
    val hasAnyCategory = config.includeSettings ||
        config.includeSpeedDials ||
        config.includeBookmarks ||
        config.includeHomeBookmarks ||
        config.includeHistory ||
        config.includePasswords

    item {
        SettingsSectionHeader(
            title = "Auto Backup",
            subtitle = "Local backup on exit",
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsIconBadge(
                        icon = Icons.Filled.Backup,
                        tint = statusAccent,
                        size = 48.dp,
                        iconSize = 24.dp,
                        cornerRadius = 15.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (config.enabled) "Auto Backup is On" else "Auto Backup is Off",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val effectiveFolderLabel = remember(config.folderTreeUri, config.folderLabel, downloadLocationLabel) {
                            AutoBackupManager.resolveEffectiveBackupFolderLabel(
                                backupTreeUri = config.folderTreeUri,
                                backupLabel = config.folderLabel,
                                downloadLocationLabel = downloadLocationLabel
                            )
                        }
                        Text(
                            text = if (config.enabled) {
                                "On Exit · $effectiveFolderLabel"
                            } else {
                                "Saves to $effectiveFolderLabel"
                            },
                            fontSize = 12.sp,
                            color = appTheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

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

    // Auto Backup heading card with master toggle and dependent category list
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconBadge(
                    icon = Icons.Filled.Backup,
                    tint = statusAccent,
                    size = 34.dp,
                    iconSize = 18.dp,
                    cornerRadius = 10.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Auto Backup",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = statusAccent
                    ),
                    modifier = Modifier
                        .semantics { contentDescription = "Toggle Auto Backup" }
                        .testTag("auto_backup_header_toggle")
                )
            }
            HorizontalDivider(color = appTheme.cardBorder)
            Spacer(modifier = Modifier.height(6.dp))
            SettingsIconToggleRow(
                title = "Bookmarks",
                subtitle = "Saved bookmarks",
                checked = config.includeBookmarks,
                onCheckedChange = onToggleBookmarks,
                icon = Icons.Filled.Bookmark,
                iconTint = Color(0xFF2563EB),
                enabled = config.enabled,
                modifier = Modifier.testTag("auto_backup_cat_bookmarks")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Home Bookmarks",
                subtitle = "Home screen bookmarks",
                checked = config.includeHomeBookmarks,
                onCheckedChange = onToggleHomeBookmarks,
                icon = Icons.Filled.Bookmarks,
                iconTint = Color(0xFF10B981),
                enabled = config.enabled,
                modifier = Modifier.testTag("auto_backup_cat_home_bookmarks")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Speed Dials",
                subtitle = "Home shortcuts",
                checked = config.includeSpeedDials,
                onCheckedChange = onToggleSpeedDials,
                icon = Icons.Filled.Dashboard,
                iconTint = Color(0xFF0D9488),
                enabled = config.enabled,
                modifier = Modifier.testTag("auto_backup_cat_speed_dials")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Settings",
                subtitle = "Theme, DNS & controls",
                checked = config.includeSettings,
                onCheckedChange = onToggleSettings,
                icon = Icons.Filled.Tune,
                iconTint = Color(0xFF7C3AED),
                enabled = config.enabled,
                modifier = Modifier.testTag("auto_backup_cat_settings")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "History",
                subtitle = "Visited pages & recent searches",
                checked = config.includeHistory,
                onCheckedChange = onToggleHistory,
                icon = Icons.Filled.History,
                iconTint = Color(0xFFD97706),
                enabled = config.enabled,
                modifier = Modifier.testTag("auto_backup_cat_history")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Accounts & Passwords",
                subtitle = if (config.hasPassphrase) "Encrypted" else "Optional password",
                checked = config.includePasswords,
                onCheckedChange = onTogglePasswords,
                icon = Icons.Filled.Key,
                iconTint = Color(0xFFE11D48),
                enabled = config.enabled,
                modifier = Modifier.testTag("auto_backup_cat_passwords")
            )
        }
    }

    // Folder selection card (no heading)
    item {
        val appTheme = LocalAppTheme.current
        val effectiveFolderLabel = remember(config.folderTreeUri, config.folderLabel, downloadLocationLabel) {
            AutoBackupManager.resolveEffectiveBackupFolderLabel(
                backupTreeUri = config.folderTreeUri,
                backupLabel = config.folderLabel,
                downloadLocationLabel = downloadLocationLabel
            )
        }
        val folderLocationText = remember(
            config.folderTreeUri,
            config.folderLabel,
            downloadDirectoryType,
            downloadTreeUri,
            downloadLocationLabel
        ) {
            AutoBackupManager.resolveFolderLocationDisplay(
                treeUriString = config.folderTreeUri,
                fallbackLabel = config.folderLabel,
                downloadDirectoryType = downloadDirectoryType,
                downloadTreeUri = downloadTreeUri,
                downloadLocationLabel = downloadLocationLabel
            )
        }
        SettingsOptionCard {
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
                        text = effectiveFolderLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = appTheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("auto_backup_folder_label")
                    )
                    Text(
                        text = folderLocationText,
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("auto_backup_folder_location")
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
                        Text("Reset", fontWeight = FontWeight.SemiBold, maxLines = 1)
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
                    "Protected with your password."
                } else {
                    "Optional AES-GCM encryption."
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
                Text(if (config.hasPassphrase) "Change Backup Password" else "Set Backup Password")
            }
            if (config.hasPassphrase) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onClearPassphrase,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("auto_backup_clear_password_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Remove Backup Password")
                }
            }
        }
    }
}
