package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SavedLoginEntry

fun LazyListScope.savedLoginsSettingsItems(
    saveLoginDetailsEnabled: Boolean,
    savedLogins: List<SavedLoginEntry>,
    neverSaveDomains: Set<String>,
    onToggleSaveLoginDetails: (Boolean) -> Unit,
    onDeleteLogin: (String) -> Unit,
    onClearAllLogins: () -> Unit,
    onClearNeverSaveDomains: () -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onRequireAuth: ((() -> Unit) -> Unit)? = null,
    onExportEncryptedLogins: (() -> Unit)? = null,
    onImportEncryptedLogins: (() -> Unit)? = null
) {
    item {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBgColor),
            border = BorderStroke(1.dp, cardBorderColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsIconBadge(
                        icon = Icons.Filled.Key,
                        tint = accentTint,
                        size = 34.dp,
                        iconSize = 18.dp,
                        cornerRadius = 10.dp
                    )
                    Text(
                        text = "Sessions & Credential Saving",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryTextColor
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                LoginToggleItemRow(
                    title = "Offer to Save Login Details",
                    checked = saveLoginDetailsEnabled,
                    onCheckedChange = onToggleSaveLoginDetails,
                    primaryTextColor = primaryTextColor,
                    accentTint = accentTint,
                    modifier = Modifier.testTag("toggle_save_login_details")
                )
            }
        }
    }

    item {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Saved Logins (${savedLogins.size})",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = primaryTextColor
            )
            if (savedLogins.isNotEmpty()) {
                BouncyButton(
                    onClick = {
                        if (onRequireAuth != null) onRequireAuth(onClearAllLogins) else onClearAllLogins()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFE53935).copy(alpha = 0.12f),
                        contentColor = Color(0xFFE53935)
                    ),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("clear_all_saved_logins_button")
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear All", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (savedLogins.isEmpty()) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("saved_logins_empty_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBgColor),
                border = BorderStroke(1.dp, cardBorderColor),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsIconBadge(
                        icon = Icons.Filled.Key,
                        tint = accentTint,
                        size = 48.dp,
                        iconSize = 24.dp,
                        cornerRadius = 15.dp
                    )
                    Text(
                        text = "No saved login details yet",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryTextColor
                    )
                }
            }
        }
    } else {
        itemsIndexed(savedLogins, key = { _, item -> item.id }) { index, entry ->
            SavedLoginCardItem(
                entry = entry,
                index = index,
                onDelete = { onDeleteLogin(entry.id) },
                cardBgColor = cardBgColor,
                cardBorderColor = cardBorderColor,
                badgeBgColor = badgeBgColor,
                accentTint = accentTint,
                primaryTextColor = primaryTextColor,
                secondaryTextColor = secondaryTextColor,
                onRequireAuth = onRequireAuth
            )
        }
    }

    if (neverSaveDomains.isNotEmpty()) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("never_save_domains_card"),
                shape = RoundedCornerShape(14.dp),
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
                    Text(
                        text = "Sites set to Never Save (${neverSaveDomains.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryTextColor
                    )
                    Text(
                        text = neverSaveDomains.joinToString(", "),
                        fontSize = 12.sp,
                        color = secondaryTextColor
                    )
                    BouncyButton(
                        onClick = onClearNeverSaveDomains,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentTint.copy(alpha = 0.14f),
                            contentColor = accentTint
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("reset_never_save_sites_button")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Allow Prompts Again", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                        Text(
                            text = "Encrypted Passwords Backup",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor
                        )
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
                                    if (onRequireAuth != null) onRequireAuth(onExportEncryptedLogins)
                                    else onExportEncryptedLogins()
                                },
                                enabled = savedLogins.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = accentTint, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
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
                                    .height(48.dp)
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

@Composable
private fun LoginToggleItemRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    primaryTextColor: Color,
    accentTint: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .bouncyClickable(pressedScale = 0.96f) { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = primaryTextColor, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentTint
            )
        )
    }
}

@Composable
private fun SavedLoginCardItem(
    entry: SavedLoginEntry,
    index: Int,
    onDelete: () -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onRequireAuth: ((() -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    var showPassword by remember(entry.id) { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_login_card_$index"),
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
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconBadge(
                    icon = Icons.Filled.Key,
                    tint = accentTint,
                    size = 38.dp,
                    iconSize = 19.dp,
                    cornerRadius = 11.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.domain,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = entry.username,
                        fontSize = 12.sp,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BouncyIconButton(
                    onClick = {
                        if (onRequireAuth != null) onRequireAuth(onDelete) else onDelete()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_saved_login_$index")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete saved login for ${entry.domain}",
                        tint = Color(0xFFE53935),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    tint = secondaryTextColor,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = entry.username,
                    fontSize = 12.sp,
                    color = primaryTextColor,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                BouncyIconButton(
                    onClick = {
                        copyTextToClipboard(context, label = "Username", text = entry.username, isSensitive = false)
                        AppNotificationBus.show("Username copied")
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("copy_login_username_$index")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy username",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = secondaryTextColor,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (showPassword) entry.password else "••••••••••••",
                    fontSize = 12.sp,
                    color = primaryTextColor,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("saved_login_password_text_$index"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                BouncyIconButton(
                    onClick = {
                        if (showPassword) {
                            showPassword = false
                        } else if (onRequireAuth != null) {
                            onRequireAuth { showPassword = true }
                        } else {
                            showPassword = true
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("reveal_saved_login_password_$index")
                ) {
                    Icon(
                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (showPassword) "Hide password" else "Show password",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                BouncyIconButton(
                    onClick = {
                        val copyAction = {
                            copyTextToClipboard(context, label = "Password", text = entry.password, isSensitive = true)
                            AppNotificationBus.show("Password copied")
                        }
                        if (onRequireAuth != null) onRequireAuth(copyAction) else copyAction()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("copy_login_password_$index")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy password",
                        tint = secondaryTextColor,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

private fun copyTextToClipboard(
    context: Context,
    label: String,
    text: String,
    isSensitive: Boolean
) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText(label, text).apply {
        if (isSensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
    }
    cm.setPrimaryClip(clip)
}
