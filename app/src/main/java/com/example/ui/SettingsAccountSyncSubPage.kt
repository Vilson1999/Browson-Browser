package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AutoBackupConfig
import com.example.data.AutoBackupFrequency
import com.example.sync.GoogleSyncOptions
import com.example.sync.GoogleSyncState
import com.example.ui.components.SettingsIconToggleRow
import com.example.ui.components.SettingsOptionCard
import com.example.ui.components.bouncyClickable
import com.example.ui.components.settingsAutoBackupSection
import com.example.ui.theme.LocalAppTheme
import java.text.DateFormat
import java.util.Date

@Composable
fun UserSyncAvatar(
    photoUrl: String?,
    displayName: String?,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val initial = displayName?.trim()?.firstOrNull()?.uppercaseChar()?.toString()
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(appTheme.primary.copy(alpha = 0.14f))
            .border(1.5.dp, appTheme.primary.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = "Google account profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        } else if (!initial.isNullOrBlank()) {
            Text(
                text = initial,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
                color = appTheme.primary
            )
        } else {
            Icon(
                imageVector = Icons.Filled.AccountCircle,
                contentDescription = "Google account",
                tint = appTheme.primary,
                modifier = Modifier.size(size * 0.72f)
            )
        }
    }
}

@Composable
fun SettingsAccountSyncRootCard(
    syncState: GoogleSyncState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val cardElevation = if (appTheme.isDark || appTheme.isAmoled) 0.dp else 1.5.dp
    val title = if (syncState.isSignedIn && syncState.account != null) {
        syncState.account.displayName
    } else {
        "Account & Sync"
    }
    val subtitle = when {
        syncState.isBusy -> syncState.busyLabel.ifBlank { "Syncing..." }
        syncState.isSignedIn && syncState.account != null -> {
            "${syncState.account.email} · ${syncState.options.enabledCategoryCount} sync on"
        }
        else -> "Sign in to sync data"
    }
    val pillLabel = when {
        syncState.isBusy -> "Syncing"
        syncState.isSignedIn -> "Synced"
        else -> "Sign in"
    }
    val pillTint = when {
        syncState.isSignedIn -> Color(0xFF10B981)
        else -> appTheme.primary
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .bouncyClickable(pressedScale = 0.97f, onClick = onClick)
            .testTag("settings_menu_account_sync"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation),
        border = BorderStroke(1.dp, if (syncState.isSignedIn) pillTint.copy(alpha = 0.35f) else appTheme.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserSyncAvatar(
                photoUrl = syncState.account?.photoUrl,
                displayName = syncState.account?.displayName,
                size = 48.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = pillTint.copy(alpha = 0.14f)
            ) {
                Text(
                    text = pillLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pillTint,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open Account & Sync",
                tint = appTheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

internal fun LazyListScope.settingsAccountSyncSubPage(
    syncState: GoogleSyncState,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onUpdateOptions: ((GoogleSyncOptions) -> GoogleSyncOptions) -> Unit,
    onOpenPassphraseDialog: () -> Unit,
    onRequestDeleteCloudData: () -> Unit,
    autoBackupConfig: AutoBackupConfig = AutoBackupConfig(),
    isRunningAutoBackup: Boolean = false,
    onToggleAutoBackupEnabled: (Boolean) -> Unit = {},
    onSelectAutoBackupFrequency: (AutoBackupFrequency) -> Unit = {},
    onToggleAutoBackupCategory: (settings: Boolean?, speedDials: Boolean?, bookmarks: Boolean?, passwords: Boolean?) -> Unit = { _, _, _, _ -> },
    onToggleAutoBackupHomeBookmarks: (Boolean) -> Unit = {},
    onChooseAutoBackupFolder: () -> Unit = {},
    onResetAutoBackupFolder: () -> Unit = {},
    onSetAutoBackupPassphraseClick: () -> Unit = {},
    onClearAutoBackupPassphrase: () -> Unit = {},
    onClearPassphrase: () -> Unit = {},
    onRunAutoBackupNow: () -> Unit = {},
    onRestoreLatestAutoBackup: () -> Unit = {}
) {
    item {
        val appTheme = LocalAppTheme.current
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
            elevation = CardDefaults.cardElevation(defaultElevation = if (appTheme.isDark || appTheme.isAmoled) 0.dp else 1.5.dp),
            border = BorderStroke(1.dp, appTheme.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                UserSyncAvatar(
                    photoUrl = syncState.account?.photoUrl,
                    displayName = syncState.account?.displayName,
                    size = 68.dp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = syncState.account?.displayName ?: "Not signed in",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface
                )
                Text(
                    text = syncState.account?.email ?: "Sign in with Google",
                    fontSize = 12.5.sp,
                    color = appTheme.onSurfaceVariant
                )

                if (syncState.isSignedIn && syncState.lastSyncAtMillis > 0L) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val formattedTime = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(syncState.lastSyncAtMillis))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (syncState.lastSyncSucceeded) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                            contentDescription = null,
                            tint = if (syncState.lastSyncSucceeded) Color(0xFF10B981) else Color(0xFFEF4444),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${syncState.lastSyncStatus.ifBlank { "Last synced" }} · $formattedTime",
                            fontSize = 11.5.sp,
                            color = appTheme.onSurfaceVariant
                        )
                    }
                }

                if (!syncState.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFEF4444).copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = syncState.errorMessage,
                            fontSize = 12.sp,
                            color = Color(0xFFEF4444),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                if (!syncState.isSignedIn) {
                    Button(
                        onClick = onSignIn,
                        enabled = !syncState.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("google_sync_sign_in_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (syncState.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign in with Google", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onSyncNow,
                            enabled = !syncState.isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("google_sync_now_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (syncState.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sync Now", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            enabled = !syncState.isBusy,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("google_sync_sign_out_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }
    }

    item {
        val appTheme = LocalAppTheme.current
        val opts = syncState.options
        SettingsOptionCard(
            title = "Sync Options",
            icon = Icons.Filled.Sync,
            iconTint = appTheme.primary
        ) {
            SettingsIconToggleRow(
                title = "Bookmarks",
                subtitle = "Saved bookmarks",
                checked = opts.syncBookmarks,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncBookmarks = checked) } },
                icon = Icons.Filled.Bookmark,
                iconTint = Color(0xFF2563EB),
                modifier = Modifier.testTag("sync_toggle_bookmarks")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Home Bookmarks",
                subtitle = "Home screen bookmarks",
                checked = opts.syncHomeBookmarks,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncHomeBookmarks = checked) } },
                icon = Icons.Filled.Bookmarks,
                iconTint = Color(0xFF10B981),
                modifier = Modifier.testTag("sync_toggle_home_bookmarks")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Speed Dials",
                subtitle = "Home shortcuts",
                checked = opts.syncSpeedDials,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncSpeedDials = checked) } },
                icon = Icons.Filled.Dashboard,
                iconTint = Color(0xFF0D9488),
                modifier = Modifier.testTag("sync_toggle_speed_dials")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Settings",
                subtitle = "Theme, DNS & controls",
                checked = opts.syncSettings,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncSettings = checked) } },
                icon = Icons.Filled.Tune,
                iconTint = Color(0xFF7C3AED),
                modifier = Modifier.testTag("sync_toggle_settings")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "History",
                subtitle = "Pages & searches",
                checked = opts.syncHistory,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncHistory = checked) } },
                icon = Icons.Filled.History,
                iconTint = Color(0xFFD97706),
                modifier = Modifier.testTag("sync_toggle_history")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Passwords & Login Info",
                subtitle = if (syncState.hasPassphrase) "Encrypted" else "Optional password",
                checked = opts.syncPasswords,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncPasswords = checked) } },
                icon = Icons.Filled.Key,
                iconTint = Color(0xFFE11D48),
                modifier = Modifier.testTag("sync_toggle_passwords")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Auto-Sync on Exit",
                subtitle = "Sync when leaving app",
                checked = opts.autoSyncEnabled,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(autoSyncEnabled = checked) } },
                icon = Icons.Filled.Sync,
                iconTint = Color(0xFF10B981),
                modifier = Modifier.testTag("sync_toggle_auto")
            )
        }
    }

    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Password Encryption",
            icon = Icons.Filled.Lock,
            iconTint = Color(0xFF0EA5E9)
        ) {
            Text(
                text = if (syncState.hasPassphrase) {
                    "Protected with your password."
                } else {
                    "Optional AES-256 encryption."
                },
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenPassphraseDialog,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("google_sync_passphrase_btn"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (syncState.hasPassphrase) "Change Sync Password" else "Set Sync Password")
            }
            if (syncState.hasPassphrase) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onClearPassphrase,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("google_sync_clear_password_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Remove Sync Password")
                }
            }
        }
    }

    if (syncState.isSignedIn) {
        item {
            val appTheme = LocalAppTheme.current
            SettingsOptionCard(
                title = "Cloud Storage",
                icon = Icons.Filled.DeleteOutline,
                iconTint = Color(0xFFEF4444)
            ) {
                Text(
                    text = "Private Google Drive app data only.",
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onRequestDeleteCloudData,
                    enabled = !syncState.isBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("google_sync_delete_cloud_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Delete Cloud Sync Data")
                }
            }
        }
    }

    settingsAutoBackupSection(
        config = autoBackupConfig,
        isRunningBackup = isRunningAutoBackup,
        onToggleEnabled = onToggleAutoBackupEnabled,
        onSelectFrequency = onSelectAutoBackupFrequency,
        onToggleSettings = { onToggleAutoBackupCategory(it, null, null, null) },
        onToggleSpeedDials = { onToggleAutoBackupCategory(null, it, null, null) },
        onToggleBookmarks = { onToggleAutoBackupCategory(null, null, it, null) },
        onToggleHomeBookmarks = onToggleAutoBackupHomeBookmarks,
        onTogglePasswords = { onToggleAutoBackupCategory(null, null, null, it) },
        onChooseFolder = onChooseAutoBackupFolder,
        onResetDefaultFolder = onResetAutoBackupFolder,
        onSetPassphrase = onSetAutoBackupPassphraseClick,
        onClearPassphrase = onClearAutoBackupPassphrase,
        onBackupNow = onRunAutoBackupNow,
        onRestoreLatest = onRestoreLatestAutoBackup
    )
}
