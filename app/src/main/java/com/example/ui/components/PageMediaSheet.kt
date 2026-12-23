package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.downloads.DownloadMetadataUtils
import com.example.ui.theme.LocalAppTheme
import com.example.webview.PageMediaSniffer
import com.example.webview.SniffedMediaItem
import com.example.webview.SniffedMediaKind

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageMediaSheet(
    host: String,
    items: List<SniffedMediaItem>,
    onRescan: () -> Unit,
    onDownloadItem: (SniffedMediaItem) -> Unit,
    onOpenInNewTab: (SniffedMediaItem) -> Unit,
    onDismiss: () -> Unit,
    onClearItems: (() -> Unit)? = null,
    isWishlisted: Boolean = false,
    isBlacklisted: Boolean = false,
    onToggleWishlist: (() -> Unit)? = null,
    onToggleBlacklist: (() -> Unit)? = null,
    onCopyUrl: ((label: String, url: String) -> Unit)? = null
) {
    val appTheme = LocalAppTheme.current
    val clipboardManager = LocalClipboardManager.current
    var selectedKindFilter by remember { mutableStateOf<SniffedMediaKind?>(null) }
    val availableKinds = remember(items) {
        items.map { it.kind }.distinct()
    }
    val activeFilter = selectedKindFilter?.takeIf { it in availableKinds }
    val visibleItems = remember(items, activeFilter) {
        if (activeFilter == null) items else items.filter { it.kind == activeFilter }
    }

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
                        text = "Scan Media",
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
                    if (items.isNotEmpty() && onClearItems != null) {
                        BouncyIconButton(
                            onClick = {
                                selectedKindFilter = null
                                onClearItems()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("page_media_clear_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Clear detected media list",
                                tint = appTheme.onSurfaceVariant
                            )
                        }
                    }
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
                if (!isBlacklisted && availableKinds.size > 1) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = activeFilter == null,
                            onClick = { selectedKindFilter = null },
                            label = { Text("All (${items.size})", fontSize = 11.sp) },
                            modifier = Modifier.testTag("page_media_filter_all")
                        )
                        availableKinds.forEach { kind ->
                            val count = items.count { it.kind == kind }
                            FilterChip(
                                selected = activeFilter == kind,
                                onClick = {
                                    selectedKindFilter = if (activeFilter == kind) null else kind
                                },
                                label = { Text("${kind.label} ($count)", fontSize = 11.sp) },
                                modifier = Modifier.testTag("page_media_filter_${kind.name.lowercase()}")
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
                                text = "Scan Media does not run on $host because it is in your Black list.",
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
                } else if (visibleItems.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = appTheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, appTheme.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Scan Media does not auto-run. Play a video or audio on the page, then tap Scan to find downloadable streams.",
                                fontSize = 13.sp,
                                color = appTheme.onSurfaceVariant,
                                modifier = Modifier.testTag("page_media_empty_text")
                            )
                            BouncyButton(
                                onClick = onRescan,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = appTheme.primary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("page_media_manual_scan_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Scan page for media",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Scan Page",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                } else {
                    visibleItems.forEachIndexed { idx, item ->
                        val (icon, tint) = when (item.kind) {
                            SniffedMediaKind.VIDEO -> Icons.Filled.VideoFile to Color(0xFF2563EB)
                            SniffedMediaKind.AUDIO -> Icons.Filled.AudioFile to Color(0xFF059669)
                            SniffedMediaKind.STREAM -> Icons.Filled.LiveTv to Color(0xFFD97706)
                        }
                        val qualityText = item.qualityLabel?.takeIf { it.isNotBlank() }
                            ?: when {
                                item.isMetadataLoading -> "Checking..."
                                item.isLiveStream -> "Auto"
                                else -> null
                            }
                        val audioLangText = item.audioLanguage?.takeIf { it.isNotBlank() }
                            ?: if (item.isMetadataLoading) "Checking..." else null
                        val sizeBadgeText = when {
                            item.sizeBytes != null && item.sizeBytes > 0L ->
                                PageMediaSniffer.formatMediaSize(item.sizeBytes)?.let { "Size: $it" }
                            item.estimatedSizeBytes != null && item.estimatedSizeBytes > 0L ->
                                PageMediaSniffer.formatMediaSize(item.estimatedSizeBytes)?.let { "Est. size: ~$it" }
                            else -> null
                        }
                        val hasStatusBadges = item.isDrmProtected ||
                            (item.isLiveStream && !item.isMetadataLoading) ||
                            item.isMseBlob
                        val isBlobUrl = item.url.startsWith("blob:", ignoreCase = true)
                        val isStreamingMedia = !isBlobUrl && (
                            item.kind == SniffedMediaKind.STREAM ||
                                item.isLiveStream ||
                                DownloadMetadataUtils.isConvertibleStream(item.url, item.mimeHint)
                            )
                        val isDownloadBlocked = item.isDrmProtected || item.isMseBlob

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
                                    val context = LocalContext.current
                                    val thumbUrl = item.thumbnailUrl?.takeIf {
                                        it.startsWith("http://", true) || it.startsWith("https://", true)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = tint.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .width(if (thumbUrl != null) 56.dp else 36.dp)
                                            .height(if (thumbUrl != null) 42.dp else 36.dp)
                                            .testTag("page_media_thumb_$idx")
                                    ) {
                                        if (thumbUrl != null) {
                                            SubcomposeAsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(thumbUrl)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = item.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                                loading = {
                                                    Icon(
                                                        imageVector = icon,
                                                        contentDescription = item.kind.label,
                                                        tint = tint,
                                                        modifier = Modifier.padding(10.dp)
                                                    )
                                                },
                                                error = {
                                                    Icon(
                                                        imageVector = icon,
                                                        contentDescription = item.kind.label,
                                                        tint = tint,
                                                        modifier = Modifier.padding(10.dp)
                                                    )
                                                }
                                            )
                                        } else {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = item.kind.label,
                                                tint = tint,
                                                modifier = Modifier.padding(8.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = item.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = appTheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                if (hasStatusBadges) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (item.isDrmProtected) {
                                            MediaMetadataBadge(
                                                label = "DRM protected",
                                                accent = Color(0xFFDC2626),
                                                modifier = Modifier.testTag("page_media_drm_$idx")
                                            )
                                        }
                                        if (item.isLiveStream && !item.isMetadataLoading) {
                                            MediaMetadataBadge(
                                                label = "Live stream",
                                                accent = Color(0xFFEA580C),
                                                modifier = Modifier.testTag("page_media_live_$idx")
                                            )
                                        }
                                        if (item.isMseBlob) {
                                            MediaMetadataBadge(
                                                label = "Blob stream",
                                                accent = Color(0xFF475569),
                                                modifier = Modifier.testTag("page_media_blob_$idx")
                                            )
                                        }
                                    }
                                }

                                if (qualityText != null || audioLangText != null || sizeBadgeText != null) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (qualityText != null) {
                                            MediaMetadataBadge(
                                                label = "Quality: $qualityText",
                                                accent = Color(0xFF7C3AED),
                                                modifier = Modifier.testTag("page_media_quality_$idx")
                                            )
                                        }
                                        if (audioLangText != null) {
                                            MediaMetadataBadge(
                                                label = "Audio: $audioLangText",
                                                accent = Color(0xFF059669),
                                                modifier = Modifier.testTag("page_media_audio_lang_$idx")
                                            )
                                        }
                                        if (sizeBadgeText != null) {
                                            MediaMetadataBadge(
                                                label = sizeBadgeText,
                                                accent = Color(0xFF0284C7),
                                                modifier = Modifier.testTag("page_media_size_$idx")
                                            )
                                        }
                                    }
                                }

                                if (item.availableQualities.size > 1) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        item.availableQualities.take(5).forEach { qLabel ->
                                            MediaMetadataBadge(
                                                label = qLabel,
                                                accent = appTheme.primary
                                            )
                                        }
                                    }
                                }

                                if (isStreamingMedia) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = appTheme.cardBg,
                                        border = BorderStroke(1.dp, appTheme.cardBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("page_media_stream_link_$idx")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Link,
                                                        contentDescription = null,
                                                        tint = appTheme.primary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Text(
                                                        text = "Stream link",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = appTheme.primary,
                                                        maxLines = 1
                                                    )
                                                }
                                                Text(
                                                    text = item.url,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = appTheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            BouncyIconButton(
                                                onClick = {
                                                    if (onCopyUrl != null) {
                                                        onCopyUrl("Stream link", item.url)
                                                    } else {
                                                        clipboardManager.setText(AnnotatedString(item.url))
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("page_media_stream_copy_$idx")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.ContentCopy,
                                                    contentDescription = "Copy stream link",
                                                    tint = appTheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!isBlobUrl) {
                                        BouncyOutlinedButton(
                                            onClick = {
                                                onDismiss()
                                                onOpenInNewTab(item)
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("page_media_open_$idx")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = if (isStreamingMedia) {
                                                    "Open streaming video in new tab to play"
                                                } else {
                                                    "Open media in new tab"
                                                },
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = if (isStreamingMedia) "Play" else "Open",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    BouncyButton(
                                        onClick = { onDownloadItem(item) },
                                        enabled = !isDownloadBlocked,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = appTheme.primary,
                                            contentColor = Color.White,
                                            disabledContainerColor = appTheme.surfaceVariant,
                                            disabledContentColor = appTheme.onSurfaceVariant
                                        ),
                                        shape = RoundedCornerShape(999.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("page_media_download_$idx")
                                    ) {
                                        Icon(
                                            imageVector = if (item.isDrmProtected) Icons.Filled.Lock else Icons.Filled.Download,
                                            contentDescription = when {
                                                item.isDrmProtected -> "DRM protected media"
                                                item.isMseBlob -> "Stream-only blob media"
                                                else -> "Download ${item.title}"
                                            },
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = when {
                                                item.isDrmProtected -> "Protected"
                                                item.isMseBlob -> "Stream Only"
                                                else -> "Download"
                                            },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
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

