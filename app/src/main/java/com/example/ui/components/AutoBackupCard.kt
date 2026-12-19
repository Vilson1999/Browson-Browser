package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoBackupCard(
    config: AutoBackupConfig,
    isRunningBackup: Boolean,
    accentTint: Color,
    cardBgColor: Color,
    cardBorderColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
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
    onRestoreLatest: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val statusAccent = Color(0xFF0EA5E9)
    val lastTimeLabel = remember(config.lastBackupAtMillis) {
        if (config.lastBackupAtMillis > 0L) {
            SimpleDateFormat("MMM d, h:mm a", Locale.US).format(Date(config.lastBackupAtMillis))
        } else {
            "Never"
        }
    }
    val summaryText = remember(config.enabled, config.frequency, config.folderLabel, lastTimeLabel) {
        if (config.enabled) {
            "${config.frequency.label} • ${config.folderLabel} • $lastTimeLabel"
        } else {
            "Off • ${config.folderLabel}"
        }
    }
    val hasAnyCategory = config.includeSettings ||
        config.includeSpeedDials ||
        config.includeBookmarks ||
        config.includePasswords

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("auto_backup_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(
            width = if (config.enabled) 1.25.dp else 1.dp,
            color = if (config.enabled) statusAccent.copy(alpha = 0.45f) else cardBorderColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded }
                    .testTag("auto_backup_header_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsIconBadge(
                    icon = Icons.Filled.Backup,
                    tint = statusAccent,
                    size = 34.dp,
                    iconSize = 18.dp,
                    cornerRadius = 10.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto Backup",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryTextColor
                    )
                    Text(
                        text = summaryText,
                        fontSize = 11.sp,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("auto_backup_expand_btn")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse auto backup options" else "Expand auto backup options",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable) {
                            if (config.includePasswords && !config.hasPassphrase) {
                                expanded = true
                                onSetPassphrase()
                            } else {
                                onToggleEnabled(true)
                            }
                        } else {
                            onToggleEnabled(false)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = statusAccent
                    ),
                    modifier = Modifier.testTag("auto_backup_enabled_switch")
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = cardBorderColor.copy(alpha = 0.7f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Backup Folder",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryTextColor
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = statusAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = config.folderLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = primaryTextColor,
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
                                    fontSize = 10.sp,
                                    color = secondaryTextColor
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BouncyOutlinedButton(
                                onClick = onChooseFolder,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("auto_backup_choose_folder_btn")
                            ) {
                                Text("Choose Folder", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (!config.folderTreeUri.isNullOrBlank()) {
                                BouncyOutlinedButton(
                                    onClick = onResetDefaultFolder,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("auto_backup_default_folder_btn")
                                ) {
                                    Text(AutoBackupManager.DEFAULT_FOLDER_LABEL, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "What to Auto Back Up",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryTextColor
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AutoBackupCategoryChip(
                                label = "Settings",
                                selected = config.includeSettings,
                                accentColor = statusAccent,
                                testTag = "auto_backup_cat_settings",
                                onClick = { onToggleSettings(!config.includeSettings) }
                            )
                            AutoBackupCategoryChip(
                                label = "Speed Dials",
                                selected = config.includeSpeedDials,
                                accentColor = statusAccent,
                                testTag = "auto_backup_cat_speed_dials",
                                onClick = { onToggleSpeedDials(!config.includeSpeedDials) }
                            )
                            AutoBackupCategoryChip(
                                label = "Bookmarks",
                                selected = config.includeBookmarks,
                                accentColor = statusAccent,
                                testTag = "auto_backup_cat_bookmarks",
                                onClick = { onToggleBookmarks(!config.includeBookmarks) }
                            )
                            AutoBackupCategoryChip(
                                label = "Accounts & Passwords",
                                selected = config.includePasswords,
                                accentColor = Color(0xFF7C3AED),
                                testTag = "auto_backup_cat_passwords",
                                onClick = { onTogglePasswords(!config.includePasswords) }
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Schedule",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryTextColor
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AutoBackupFrequency.entries.forEach { freq ->
                                val selected = config.frequency == freq
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectFrequency(freq) },
                                    label = { Text(freq.label, fontSize = 11.sp) },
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
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (config.includePasswords && !config.hasPassphrase) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                                } else {
                                    Color(0xFF7C3AED).copy(alpha = 0.08f)
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            tint = if (config.includePasswords && !config.hasPassphrase) {
                                MaterialTheme.colorScheme.error
                            } else {
                                Color(0xFF7C3AED)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (config.hasPassphrase) {
                                    "Encryption passphrase set"
                                } else {
                                    "Passphrase needed for accounts & passwords"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = primaryTextColor
                            )
                            Text(
                                text = if (config.hasPassphrase) {
                                    "Backups are protected with AES-GCM encryption"
                                } else {
                                    "Required so saved logins stay encrypted in your folder"
                                },
                                fontSize = 10.sp,
                                color = secondaryTextColor
                            )
                        }
                        BouncyOutlinedButton(
                            onClick = onSetPassphrase,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("auto_backup_passphrase_btn")
                        ) {
                            Text(
                                text = if (config.hasPassphrase) "Change" else "Set",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (config.lastBackupStatus.isNotBlank()) {
                        Text(
                            text = if (config.lastBackupSucceeded) {
                                "${config.lastBackupStatus} • $lastTimeLabel"
                            } else {
                                config.lastBackupStatus
                            },
                            fontSize = 11.sp,
                            color = if (config.lastBackupSucceeded) secondaryTextColor else MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("auto_backup_status_text")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BouncyButton(
                            onClick = onBackupNow,
                            enabled = !isRunningBackup && hasAnyCategory,
                            colors = ButtonDefaults.buttonColors(containerColor = accentTint, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("auto_backup_now_btn")
                        ) {
                            if (isRunningBackup) {
                                Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            } else {
                                Icon(Icons.Filled.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isRunningBackup) "Saving..." else "Backup Now",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        BouncyOutlinedButton(
                            onClick = onRestoreLatest,
                            enabled = !isRunningBackup,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("auto_backup_restore_latest_btn")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore Latest", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun AutoBackupCategoryChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
        } else {
            null
        },
        label = { Text(label, fontSize = 11.sp) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accentColor.copy(alpha = 0.16f),
            selectedLabelColor = accentColor,
            selectedLeadingIconColor = accentColor
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    )
}
