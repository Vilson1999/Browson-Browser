package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
                    .heightIn(max = 420.dp)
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
                                        Text(
                                            text = if (item.isLiveStream) "Save Playlist" else "Download",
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
                                                imageVector = Icons.Filled.OpenInNew,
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
