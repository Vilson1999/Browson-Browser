package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SniffedMediaItem
import com.example.webview.SniffedMediaKind

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageMediaSheet(
    host: String,
    items: List<SniffedMediaItem>,
    onRescan: () -> Unit,
    onDownloadItem: (SniffedMediaItem) -> Unit,
    onCopyUrl: (SniffedMediaItem) -> Unit,
    onOpenInNewTab: (SniffedMediaItem) -> Unit,
    onDismiss: () -> Unit,
    isWishlisted: Boolean = false,
    isBlacklisted: Boolean = false,
    onToggleWishlist: (() -> Unit)? = null,
    onToggleBlacklist: (() -> Unit)? = null
) {
    val appTheme = LocalAppTheme.current
    val subtitleText = when {
        isBlacklisted -> "${host.ifBlank { "Current page" }} • Black listed (disabled)"
        isWishlisted -> "${host.ifBlank { "Current page" }} • Wish listed • ${items.size} detected"
        else -> "${host.ifBlank { "Current page" }} • ${items.size} detected"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = appTheme.surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Media Grabber",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface
                    )
                    Text(
                        text = subtitleText,
                        fontSize = 11.sp,
                        color = if (isBlacklisted) Color(0xFFDC2626) else appTheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!isBlacklisted) {
                    BouncyIconButton(
                        onClick = onRescan,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("page_media_rescan_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Rescan page media",
                            tint = appTheme.primary
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (host.isNotBlank() && (onToggleWishlist != null || onToggleBlacklist != null)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (onToggleWishlist != null) {
                            FilterChip(
                                selected = isWishlisted,
                                onClick = onToggleWishlist,
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isWishlisted) Icons.Filled.Star else Icons.Filled.StarBorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (isWishlisted) "In Wish list" else "Add to Wish list", fontSize = 11.sp) },
                                modifier = Modifier.testTag("page_media_wishlist_chip")
                            )
                        }
                        if (onToggleBlacklist != null) {
                            FilterChip(
                                selected = isBlacklisted,
                                onClick = onToggleBlacklist,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Block,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (isBlacklisted) "Black listed" else "Add to Black list", fontSize = 11.sp) },
                                modifier = Modifier.testTag("page_media_blacklist_chip")
                            )
                        }
                    }
                }
                if (isBlacklisted) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFDC2626).copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color(0xFFDC2626).copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Media Grabber does not run on $host because it is in your Black list.",
                                fontSize = 13.sp,
                                color = appTheme.onSurface,
                                modifier = Modifier.testTag("page_media_blacklisted_text")
                            )
                            if (onToggleBlacklist != null) {
                                BouncyOutlinedButton(
                                    onClick = onToggleBlacklist,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Remove from Black list", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                } else if (items.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = appTheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, appTheme.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No downloadable video, audio, or stream URLs detected yet. Start playback on the page and tap Rescan.",
                            fontSize = 13.sp,
                            color = appTheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(14.dp)
                                .testTag("page_media_empty_text")
                        )
                    }
                } else {
                    items.forEachIndexed { idx, item ->
                        val (icon, tint) = when (item.kind) {
                            SniffedMediaKind.VIDEO -> Icons.Filled.VideoFile to Color(0xFF2563EB)
                            SniffedMediaKind.AUDIO -> Icons.Filled.AudioFile to Color(0xFF059669)
                            SniffedMediaKind.STREAM -> Icons.Filled.LiveTv to Color(0xFFD97706)
                        }
                        val sizeText = com.example.webview.PageMediaSniffer.formatMediaSize(item.sizeBytes)
                            ?: when {
                                item.isMetadataLoading -> "Checking..."
                                item.isLiveStream -> "Stream"
                                else -> "Unknown"
                            }
                        val qualityText = item.qualityLabel?.takeIf { it.isNotBlank() }
                            ?: when {
                                item.isMetadataLoading -> "Checking..."
                                item.isLiveStream -> "Auto"
                                else -> "Unknown"
                            }
                        val audioLangText = item.audioLanguage?.takeIf { it.isNotBlank() }
                            ?: if (item.isMetadataLoading) "Checking..." else "Unknown"

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = appTheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, appTheme.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("page_media_item_$idx")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = tint.copy(alpha = 0.14f),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = item.kind.label,
                                            tint = tint,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = appTheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.kind.label}${item.mimeHint?.let { " • $it" } ?: ""} • ${item.url}",
                                            fontSize = 11.sp,
                                            color = appTheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MediaMetadataBadge(
                                        label = "Size: $sizeText",
                                        accent = Color(0xFF0284C7),
                                        modifier = Modifier.testTag("page_media_size_$idx")
                                    )
                                    MediaMetadataBadge(
                                        label = "Quality: $qualityText",
                                        accent = Color(0xFF7C3AED),
                                        modifier = Modifier.testTag("page_media_quality_$idx")
                                    )
                                    MediaMetadataBadge(
                                        label = "Audio: $audioLangText",
                                        accent = Color(0xFF059669),
                                        modifier = Modifier.testTag("page_media_audio_lang_$idx")
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    BouncyButton(
                                        onClick = { onDownloadItem(item) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = appTheme.primary,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("page_media_download_$idx")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Download,
                                            contentDescription = "Download ${item.title}",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        val isConvertibleStreamMedia = item.isLiveStream ||
                                            item.kind == SniffedMediaKind.STREAM ||
                                            com.example.downloads.BrowserDownloadManager.isConvertibleStream(item.url, item.mimeHint)
                                        Text(
                                            text = if (isConvertibleStreamMedia) "Download MP4" else "Download",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    BouncyOutlinedButton(
                                        onClick = { onCopyUrl(item) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("page_media_copy_$idx")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "Copy media URL",
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy", fontSize = 12.sp)
                                    }

                                    if (!item.url.startsWith("blob:", ignoreCase = true)) {
                                        BouncyOutlinedButton(
                                            onClick = {
                                                onDismiss()
                                                onOpenInNewTab(item)
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("page_media_open_$idx")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = "Open media in new tab",
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("Open", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            BouncyTextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("page_media_close_btn")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun MediaMetadataBadge(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.24f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun MediaGrabberSiteFolderRow(
    folderTitle: String,
    folderSubtitle: String,
    siteCount: Int,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val bounce = rememberBouncyClickAnimation(pressedScale = 0.96f)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = appTheme.cardBg,
        border = BorderStroke(1.dp, appTheme.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .bouncyScale(bounce)
            .clickable(
                interactionSource = bounce.interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = bounce.wrap(onClick)
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accentColor.copy(alpha = 0.14f),
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = "$folderTitle folder",
                    tint = accentColor,
                    modifier = Modifier.padding(9.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folderTitle,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = folderSubtitle,
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accentColor.copy(alpha = 0.12f)
            ) {
                Text(
                    text = "$siteCount site${if (siteCount == 1) "" else "s"}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open $folderTitle folder",
                tint = appTheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun MediaGrabberAddSiteDialog(
    folderTitle: String,
    inputPlaceholder: String,
    accentColor: Color,
    testTagPrefix: String,
    onAddSite: (String) -> Result<String>,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    var siteInput by remember { mutableStateOf("") }
    var manualInputError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = appTheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Language,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Add Website to $folderTitle",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter a website domain or URL to add to your $folderTitle folder.",
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = siteInput,
                    onValueChange = {
                        siteInput = it
                        manualInputError = null
                    },
                    label = { Text(inputPlaceholder, fontSize = 12.sp) },
                    singleLine = true,
                    isError = manualInputError != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${testTagPrefix}_manual_input")
                )
                manualInputError?.let { errText ->
                    Text(
                        text = errText,
                        fontSize = 11.sp,
                        color = Color(0xFFDC2626),
                        modifier = Modifier.testTag("${testTagPrefix}_manual_error")
                    )
                }
            }
        },
        confirmButton = {
            BouncyButton(
                onClick = {
                    val result = onAddSite(siteInput)
                    if (result.isSuccess) {
                        onDismiss()
                    } else {
                        manualInputError = result.exceptionOrNull()?.message ?: "Enter a valid website domain"
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("${testTagPrefix}_manual_confirm_btn")
            ) {
                Text("Add Website")
            }
        },
        dismissButton = {
            BouncyTextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("${testTagPrefix}_manual_cancel_btn")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun MediaGrabberSiteFolderCard(
    folderTitle: String,
    folderSubtitle: String,
    emptyText: String,
    inputPlaceholder: String,
    addButtonLabel: String,
    clearButtonLabel: String,
    sites: List<String>,
    currentSiteHost: String,
    accentColor: Color,
    badgeIcon: ImageVector,
    testTagPrefix: String,
    onAddSite: (String) -> Result<String>,
    onRemoveSite: (String) -> Unit,
    onClearAll: () -> Unit,
    onOpenSite: ((String) -> Unit)? = null
) {
    val appTheme = LocalAppTheme.current
    var expanded by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }
    var showManualAddDialog by remember { mutableStateOf(false) }
    var siteInput by remember { mutableStateOf("") }
    var manualInputError by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = appTheme.cardBg,
        border = BorderStroke(1.dp, appTheme.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_folder_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("${testTagPrefix}_folder_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.FolderOpen else Icons.Filled.Folder,
                        contentDescription = folderTitle,
                        tint = accentColor,
                        modifier = Modifier.padding(9.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = folderTitle,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accentColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "${sites.size} site${if (sites.size == 1) "" else "s"}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = folderSubtitle,
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse $folderTitle" else "Expand $folderTitle",
                    tint = appTheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = appTheme.cardBorder, thickness = 1.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "All Websites (${sites.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.onSurfaceVariant
                        )

                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BouncyOutlinedButton(
                                    onClick = { showAddMenu = true },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("${testTagPrefix}_add_menu_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(addButtonLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }

                                BouncyIconButton(
                                    onClick = { showAddMenu = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("${testTagPrefix}_more_menu_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MoreVert,
                                        contentDescription = "$folderTitle folder menu",
                                        tint = appTheme.onSurfaceVariant
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showAddMenu,
                                onDismissRequest = { showAddMenu = false },
                                modifier = Modifier.testTag("${testTagPrefix}_dropdown_menu")
                            ) {
                                BouncyDropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Manual add website",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        showAddMenu = false
                                        siteInput = ""
                                        manualInputError = null
                                        showManualAddDialog = true
                                    },
                                    modifier = Modifier.testTag("${testTagPrefix}_manual_add_menu_item")
                                )

                                if (currentSiteHost.isNotBlank() && currentSiteHost !in sites) {
                                    BouncyDropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Add current site ($currentSiteHost)",
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = badgeIcon,
                                                contentDescription = null,
                                                tint = accentColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showAddMenu = false
                                            onAddSite(currentSiteHost)
                                        },
                                        modifier = Modifier.testTag("${testTagPrefix}_add_current_menu_item")
                                    )
                                }

                                if (sites.isNotEmpty()) {
                                    BouncyDropdownMenuItem(
                                        text = {
                                            Text(
                                                text = clearButtonLabel,
                                                fontSize = 13.sp,
                                                color = Color(0xFFDC2626)
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteSweep,
                                                contentDescription = null,
                                                tint = Color(0xFFDC2626),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showAddMenu = false
                                            onClearAll()
                                        },
                                        modifier = Modifier.testTag("${testTagPrefix}_clear_menu_item")
                                    )
                                }
                            }
                        }
                    }

                    if (sites.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = appTheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, appTheme.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = emptyText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = appTheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("${testTagPrefix}_empty_text")
                                )
                                Text(
                                    text = "Tap $addButtonLabel -> Manual add website to enter any website domain.",
                                    fontSize = 11.sp,
                                    color = appTheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        sites.forEachIndexed { idx, domain ->
                            if (idx > 0) {
                                HorizontalDivider(color = appTheme.cardBorder, thickness = 1.dp)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .let { mod ->
                                        if (onOpenSite != null) {
                                            mod.clickable { onOpenSite(domain) }
                                        } else {
                                            mod
                                        }
                                    }
                                    .padding(vertical = 2.dp)
                                    .testTag("${testTagPrefix}_item_$domain"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Public,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = domain,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = appTheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BouncyIconButton(
                                    onClick = { onRemoveSite(domain) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("${testTagPrefix}_remove_$domain")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Remove $domain",
                                        tint = Color(0xFFDC2626),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showManualAddDialog) {
        AlertDialog(
            onDismissRequest = { showManualAddDialog = false },
            containerColor = appTheme.surface,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Language,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Add Website to $folderTitle",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter a website domain or URL to add to your $folderTitle folder.",
                        fontSize = 12.sp,
                        color = appTheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = siteInput,
                        onValueChange = {
                            siteInput = it
                            manualInputError = null
                        },
                        label = { Text(inputPlaceholder, fontSize = 12.sp) },
                        singleLine = true,
                        isError = manualInputError != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${testTagPrefix}_manual_input")
                    )
                    manualInputError?.let { errText ->
                        Text(
                            text = errText,
                            fontSize = 11.sp,
                            color = Color(0xFFDC2626),
                            modifier = Modifier.testTag("${testTagPrefix}_manual_error")
                        )
                    }
                }
            },
            confirmButton = {
                BouncyButton(
                    onClick = {
                        val result = onAddSite(siteInput)
                        if (result.isSuccess) {
                            siteInput = ""
                            manualInputError = null
                            showManualAddDialog = false
                        } else {
                            manualInputError = result.exceptionOrNull()?.message ?: "Enter a valid website domain"
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_manual_confirm_btn")
                ) {
                    Text("Add Website")
                }
            },
            dismissButton = {
                BouncyTextButton(
                    onClick = { showManualAddDialog = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_manual_cancel_btn")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
