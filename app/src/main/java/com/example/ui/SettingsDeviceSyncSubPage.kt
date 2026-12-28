package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sync.ActiveHostSession
import com.example.sync.DeviceSyncCodec
import com.example.sync.DeviceSyncDirection
import com.example.sync.DeviceSyncOptions
import com.example.sync.DeviceSyncState
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.SettingsIconToggleRow
import com.example.ui.components.SettingsIconBadge
import com.example.ui.components.SettingsIconBadge
import com.example.ui.components.SettingsOptionCard
import com.example.ui.components.bouncyClickable
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsDeviceSyncRootCard(
    syncState: DeviceSyncState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val cardElevation = if (appTheme.isDark || appTheme.isAmoled) 0.dp else 1.5.dp
    val subtitle = when {
        !syncState.enabled -> "Device sync is turned off"
        syncState.isBusy -> syncState.busyLabel.ifBlank { "Syncing devices..." }
        syncState.isHosting -> "Sharing QR & code · Waiting for device"
        syncState.lastSyncAtMillis > 0L && syncState.lastSyncPeerName.isNotBlank() ->
            "Last synced with ${syncState.lastSyncPeerName}"
        else -> "Direct QR & code sync · No cloud"
    }
    val pillLabel = when {
        !syncState.enabled -> "Off"
        syncState.isBusy -> "Syncing"
        syncState.isHosting -> "Live"
        syncState.lastSyncAtMillis > 0L && syncState.lastSyncSucceeded -> "Synced"
        else -> "QR / Code"
    }
    val pillTint = when {
        !syncState.enabled -> appTheme.onSurfaceVariant
        syncState.isHosting -> Color(0xFF10B981)
        syncState.lastSyncAtMillis > 0L && syncState.lastSyncSucceeded -> Color(0xFF10B981)
        else -> appTheme.primary
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .bouncyClickable(pressedScale = 0.97f, onClick = onClick)
            .testTag("settings_menu_device_sync"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation),
        border = BorderStroke(
            1.dp,
            if (syncState.isHosting) pillTint.copy(alpha = 0.45f) else appTheme.cardBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                appTheme.primary.copy(alpha = 0.22f),
                                pillTint.copy(alpha = 0.14f)
                            )
                        )
                    )
                    .border(1.dp, appTheme.primary.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = "Device Sync",
                    tint = appTheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Device Sync",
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
                contentDescription = "Open Device Sync",
                tint = appTheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

internal fun LazyListScope.settingsDeviceSyncSubPage(
    syncState: DeviceSyncState,
    onToggleEnabled: (Boolean) -> Unit = {},
    onStartHostSession: (DeviceSyncDirection) -> Unit,
    onStopHostSession: () -> Unit,
    onGenerateOfflineCode: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onSubmitSyncCode: (String) -> Unit,
    onSelectDirection: (DeviceSyncDirection) -> Unit,
    onOpenEditDeviceName: () -> Unit,
    onUpdateOptions: ((DeviceSyncOptions) -> DeviceSyncOptions) -> Unit,
    onOpenPassphraseDialog: () -> Unit,
    onClearPassphrase: () -> Unit
) {
    item {
        DeviceSyncHeroCard(
            syncState = syncState,
            onStartHostSession = onStartHostSession,
            onStopHostSession = onStopHostSession,
            onGenerateOfflineCode = onGenerateOfflineCode,
            onOpenQrScanner = onOpenQrScanner,
            onSubmitSyncCode = onSubmitSyncCode,
            onSelectDirection = onSelectDirection,
            onOpenEditDeviceName = onOpenEditDeviceName
        )
    }

    item {
        val appTheme = LocalAppTheme.current
        val opts = syncState.options
        SettingsOptionCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconBadge(
                    icon = Icons.Filled.Sync,
                    tint = appTheme.primary,
                    size = 34.dp,
                    iconSize = 18.dp,
                    cornerRadius = 10.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Online Sync Backup",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = syncState.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = appTheme.primary
                    ),
                    modifier = Modifier
                        .semantics { contentDescription = "Toggle Online Sync Backup" }
                        .testTag("sync_toggle_enabled")
                )
            }
            HorizontalDivider(color = appTheme.cardBorder)
            Spacer(modifier = Modifier.height(6.dp))
            SettingsIconToggleRow(
                title = "Bookmarks",
                subtitle = "Saved bookmarks & folders",
                checked = opts.syncBookmarks,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncBookmarks = checked) } },
                icon = Icons.Filled.Bookmark,
                iconTint = Color(0xFF2563EB),
                enabled = syncState.enabled,
                modifier = Modifier.testTag("sync_toggle_bookmarks")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Home Bookmarks",
                subtitle = "Pinned home screen bookmarks",
                checked = opts.syncHomeBookmarks,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncHomeBookmarks = checked) } },
                icon = Icons.Filled.Bookmarks,
                iconTint = Color(0xFF10B981),
                enabled = syncState.enabled,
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
                enabled = syncState.enabled,
                modifier = Modifier.testTag("sync_toggle_speed_dials")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Tab Menu",
                subtitle = "Open tabs, pins & tab groups",
                checked = opts.syncTabMenu,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncTabMenu = checked) } },
                icon = Icons.Filled.Tab,
                iconTint = Color(0xFF0284C7),
                enabled = syncState.enabled,
                modifier = Modifier.testTag("sync_toggle_tab_menu")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Settings",
                subtitle = "Theme, DNS & browser controls",
                checked = opts.syncSettings,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncSettings = checked) } },
                icon = Icons.Filled.Tune,
                iconTint = Color(0xFF7C3AED),
                enabled = syncState.enabled,
                modifier = Modifier.testTag("sync_toggle_settings")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "History",
                subtitle = "Visited pages & recent searches",
                checked = opts.syncHistory,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncHistory = checked) } },
                icon = Icons.Filled.History,
                iconTint = Color(0xFFD97706),
                enabled = syncState.enabled,
                modifier = Modifier.testTag("sync_toggle_history")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Passwords & Login Info",
                subtitle = "End-to-end encrypted in transit",
                checked = opts.syncPasswords,
                onCheckedChange = { checked -> onUpdateOptions { it.copy(syncPasswords = checked) } },
                icon = Icons.Filled.Key,
                iconTint = Color(0xFFE11D48),
                enabled = syncState.enabled,
                modifier = Modifier.testTag("sync_toggle_passwords")
            )
        }
    }

    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Offline Code Encryption",
            icon = Icons.Filled.Lock,
            iconTint = Color(0xFF0EA5E9)
        ) {
            Text(
                text = if (syncState.hasPassphrase) {
                    "Offline sync codes are protected with AES-256-GCM. Direct Wi-Fi sync always uses a one-time encrypted key."
                } else {
                    "Direct Wi-Fi sync is always encrypted. Add an optional password to encrypt copied offline sync codes."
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
                    .testTag("device_sync_passphrase_btn"),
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
                        .testTag("device_sync_clear_password_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Remove Sync Password")
                }
            }
        }
    }
}

@Composable
private fun DeviceSyncHeroCard(
    syncState: DeviceSyncState,
    onStartHostSession: (DeviceSyncDirection) -> Unit,
    onStopHostSession: () -> Unit,
    onGenerateOfflineCode: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onSubmitSyncCode: (String) -> Unit,
    onSelectDirection: (DeviceSyncDirection) -> Unit,
    onOpenEditDeviceName: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val context = LocalContext.current
    // 0 = Share (Host QR & Code), 1 = Scan / Enter Code
    var selectedTab by remember { mutableIntStateOf(0) }
    var codeInput by remember { mutableStateOf("") }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_sync_hero_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (appTheme.isDark || appTheme.isAmoled) 0.dp else 2.dp
        ),
        border = BorderStroke(1.dp, appTheme.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            appTheme.primary.copy(alpha = 0.09f),
                            Color.Transparent
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Device Identity Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(appTheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Devices,
                            contentDescription = null,
                            tint = appTheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = syncState.deviceName,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (syncState.enabled) {
                                "Direct encrypted peer-to-peer sync"
                            } else {
                                "Turned off · Toggle on to sync devices"
                            },
                            fontSize = 12.sp,
                            color = appTheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onOpenEditDeviceName,
                    modifier = Modifier.testTag("device_sync_edit_name_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Rename this device",
                        tint = appTheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Status / Last sync chip
            if (syncState.lastSyncAtMillis > 0L) {
                val formattedTime = remember(syncState.lastSyncAtMillis) {
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(syncState.lastSyncAtMillis))
                }
                val tint = if (syncState.lastSyncSucceeded) Color(0xFF10B981) else Color(0xFFEF4444)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tint.copy(alpha = 0.1f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (syncState.lastSyncSucceeded) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Filled.ErrorOutline
                            },
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${syncState.lastSyncStatus.ifBlank { "Last synced" }} · $formattedTime",
                            fontSize = 11.5.sp,
                            color = appTheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!syncState.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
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

            // Segmented Mode Switcher: Share vs Join
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = appTheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ModeSegmentButton(
                        selected = selectedTab == 0,
                        label = "Share QR & Code",
                        icon = Icons.Filled.QrCode2,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("device_sync_tab_share")
                    )
                    ModeSegmentButton(
                        selected = selectedTab == 1,
                        label = "Scan / Join",
                        icon = Icons.Filled.QrCodeScanner,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("device_sync_tab_join")
                    )
                }
            }

            if (selectedTab == 0) {
                // Direction Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DeviceSyncDirection.entries.forEach { dir ->
                        val selected = syncState.preferredDirection == dir
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectDirection(dir) },
                            label = {
                                Text(
                                    text = dir.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = appTheme.primary.copy(alpha = 0.16f),
                                selectedLabelColor = appTheme.primary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("device_sync_dir_${dir.wireValue}")
                        )
                    }
                }

                val session = syncState.activeSession
                AnimatedVisibility(
                    visible = session != null,
                    enter = appTheme.panelEnterTransition(170),
                    exit = appTheme.panelExitTransition(130)
                ) {
                    if (session != null) {
                        ActiveSessionPanel(
                            session = session,
                            onStop = onStopHostSession,
                            onCopy = { label, value ->
                                copyTextToClipboard(context, label, value)
                                AppNotificationBus.show("$label copied")
                            },
                            onShare = { label, value ->
                                shareSyncText(context, label, value)
                            }
                        )
                    }
                }

                if (session == null) {
                    Button(
                        onClick = { onStartHostSession(syncState.preferredDirection) },
                        enabled = syncState.enabled && !syncState.isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("device_sync_start_host_btn")
                    ) {
                        if (syncState.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.QrCode2,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Show QR & Pair Code", fontWeight = FontWeight.SemiBold)
                    }
                }

                val offlineCode = syncState.offlineSyncCode
                if (!offlineCode.isNullOrBlank() && session?.isOfflineFallback != true) {
                    OfflineCodeSummaryBox(
                        code = offlineCode,
                        isEncrypted = syncState.hasPassphrase,
                        onCopy = {
                            copyTextToClipboard(context, "Offline Sync Code", offlineCode)
                            AppNotificationBus.show("Offline sync code copied")
                        },
                        onShare = {
                            shareSyncText(context, "Browson Offline Sync Code", offlineCode)
                        }
                    )
                }
            } else {
                // Scan / Enter Code Panel
                Button(
                    onClick = onOpenQrScanner,
                    enabled = syncState.enabled && !syncState.isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("device_sync_scan_qr_btn")
                ) {
                    if (syncState.isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.QrCodeScanner,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Scan Sync QR Code", fontWeight = FontWeight.SemiBold)
                }

                Text(
                    text = "Or paste a pair code (BWS1-...) or offline code (BWSO1:...)",
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )

                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text("Sync Code") },
                    placeholder = { Text("BWS1-XXXXX-...") },
                    maxLines = 3,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                                if (!pasted.isNullOrBlank()) {
                                    codeInput = pasted
                                } else {
                                    AppNotificationBus.show("Clipboard is empty")
                                }
                            },
                            modifier = Modifier.testTag("device_sync_paste_code_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = "Paste sync code"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("device_sync_code_input")
                )

                Button(
                    onClick = {
                        val trimmed = codeInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onSubmitSyncCode(trimmed)
                        }
                    },
                    enabled = syncState.enabled && !syncState.isBusy && codeInput.trim().isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("device_sync_connect_code_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Connect & Sync", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ModeSegmentButton(
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val bg = if (selected) appTheme.cardBg else Color.Transparent
    val fg = if (selected) appTheme.primary else appTheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = bg,
        shadowElevation = if (selected && !appTheme.isDark && !appTheme.isAmoled) 1.dp else 0.dp,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(11.dp))
            .bouncyClickable(pressedScale = 0.97f, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActiveSessionPanel(
    session: ActiveHostSession,
    onStop: () -> Unit,
    onCopy: (label: String, value: String) -> Unit,
    onShare: (label: String, value: String) -> Unit
) {
    val appTheme = LocalAppTheme.current
    val qrBitmap = remember(session.qrPayload) {
        if (session.qrPayload.isNotBlank()) {
            DeviceSyncCodec.generateQrBitmap(session.qrPayload, sizePx = 560)
        } else {
            null
        }
    }
    var remainingSec by remember(session.expiresAtMillis) {
        mutableLongStateOf(((session.expiresAtMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L))
    }
    LaunchedEffect(session.expiresAtMillis) {
        while (remainingSec > 0L) {
            delay(1000L)
            remainingSec = ((session.expiresAtMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        }
    }
    val mins = remainingSec / 60L
    val secs = remainingSec % 60L

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(appTheme.surfaceVariant.copy(alpha = 0.35f))
            .border(1.dp, appTheme.primary.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .padding(14.dp)
            .testTag("device_sync_active_session"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (session.isOfflineFallback) Icons.Filled.WifiOff else Icons.Filled.Wifi,
                    contentDescription = null,
                    tint = Color(0xFF10B981),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (session.isOfflineFallback) "Offline code ready" else "Same Wi-Fi · ${session.ipAddress}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface
                )
            }
            if (!session.isOfflineFallback) {
                Text(
                    text = String.format(Locale.US, "%d:%02d", mins, secs),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.primary
                )
            }
        }

        if (qrBitmap != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 2.dp
            ) {
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = "Browson Device Sync QR Code",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(210.dp)
                        .padding(10.dp)
                        .testTag("device_sync_qr_image")
                )
            }
        } else {
            Text(
                text = "Sync data is too large for a single offline QR code. Copy or share the code below.",
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        // Pair Code Box
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = appTheme.cardBg,
            border = BorderStroke(1.dp, appTheme.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (session.isOfflineFallback) "OFFLINE CODE" else "PAIR CODE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = session.pairCode,
                        fontSize = if (session.isOfflineFallback) 11.sp else 13.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = appTheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("device_sync_pair_code_text")
                    )
                }
                IconButton(
                    onClick = { onCopy("Sync Code", session.pairCode) },
                    modifier = Modifier.testTag("device_sync_copy_code_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy sync code",
                        tint = appTheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { onShare("Browson Sync Code", session.pairCode) },
                    modifier = Modifier.testTag("device_sync_share_code_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share sync code",
                        tint = appTheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onStop,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("device_sync_stop_host_btn")
        ) {
            Icon(Icons.Filled.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Close Sync Session")
        }
    }
}

@Composable
private fun OfflineCodeSummaryBox(
    code: String,
    isEncrypted: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = appTheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, appTheme.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_sync_offline_code_box")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isEncrypted) Icons.Filled.Lock else Icons.Filled.WifiOff,
                    contentDescription = null,
                    tint = appTheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (isEncrypted) "Encrypted offline code ready" else "Offline sync code ready",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface
                )
            }
            Text(
                text = code.take(96) + if (code.length > 96) "..." else "",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = appTheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCopy,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Code", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onShare,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", fontSize = 12.sp)
                }
            }
        }
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareSyncText(context: Context, title: String, text: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
