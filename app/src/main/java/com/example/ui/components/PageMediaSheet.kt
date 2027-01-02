package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.downloads.DownloadMetadataUtils
import com.example.ui.theme.LocalAppTheme
import com.example.webview.MediaFilterConfig
import com.example.webview.PageMediaSniffer
import com.example.webview.SniffedMediaItem
import com.example.webview.SniffedMediaKind

private enum class PageMediaCategory(val label: String) {
    VIDEO("Video"),
    STREAM("Stream"),
    MUSIC("Music")
}

private fun SniffedMediaItem.toMediaCategory(): PageMediaCategory = when {
    kind == SniffedMediaKind.AUDIO -> PageMediaCategory.MUSIC
    kind == SniffedMediaKind.STREAM || isLiveStream -> PageMediaCategory.STREAM
    else -> PageMediaCategory.VIDEO
}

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
    onCopyUrl: ((label: String, url: String) -> Unit)? = null,
    mediaFilterConfig: MediaFilterConfig = MediaFilterConfig()
) {
    val appTheme = LocalAppTheme.current
    val clipboardManager = LocalClipboardManager.current
    val eligibleItems = remember(items, mediaFilterConfig) {
        val filtered = items
            .filter { PageMediaSniffer.matchesMediaFilter(it, mediaFilterConfig) }
            .map { PageMediaSniffer.applyQualityLimitToItem(it, mediaFilterConfig) }
        PageMediaSniffer.collapseDuplicateStreamCards(filtered)
    }
    val hiddenByFilterCount = remember(items, mediaFilterConfig) {
        if (mediaFilterConfig.enabled) {
            items.count { !PageMediaSniffer.matchesMediaFilter(it, mediaFilterConfig) }
        } else 0
    }
    val videoCount = remember(eligibleItems) {
        eligibleItems.count { it.toMediaCategory() == PageMediaCategory.VIDEO }
    }
    val streamCount = remember(eligibleItems) {
        eligibleItems.count { it.toMediaCategory() == PageMediaCategory.STREAM }
    }
    val musicCount = remember(eligibleItems) {
        eligibleItems.count { it.toMediaCategory() == PageMediaCategory.MUSIC }
    }
    var selectedCategory by remember { mutableStateOf<PageMediaCategory?>(null) }
    val activeCategory = when {
        selectedCategory == PageMediaCategory.VIDEO && videoCount > 0 -> PageMediaCategory.VIDEO
        selectedCategory == PageMediaCategory.STREAM && streamCount > 0 -> PageMediaCategory.STREAM
        selectedCategory == PageMediaCategory.MUSIC && musicCount > 0 -> PageMediaCategory.MUSIC
        videoCount > 0 -> PageMediaCategory.VIDEO
        streamCount > 0 -> PageMediaCategory.STREAM
        musicCount > 0 -> PageMediaCategory.MUSIC
        else -> PageMediaCategory.VIDEO
    }
    val visibleItems = remember(eligibleItems, activeCategory) {
        eligibleItems
            .filter { it.toMediaCategory() == activeCategory }
            .sortedBy { PageMediaSniffer.mediaPriorityRank(it) }
    }
    val mainVideoItems = remember(visibleItems) {
        visibleItems.filter { PageMediaSniffer.isMainVideoItem(it) }
    }
    val otherMediaItems = remember(visibleItems) {
        visibleItems.filterNot { PageMediaSniffer.isMainVideoItem(it) }
    }

    val subtitleText = when {
        isBlacklisted -> "${host.ifBlank { "Current page" }} • Black listed (disabled)"
        isWishlisted -> "${host.ifBlank { "Current page" }} • Wish listed"
        else -> host.ifBlank { "Current page" }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = appTheme.surface,
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 390.dp)
                .testTag("page_media_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 4.dp)
                    ) {
                        Text(
                            text = "Scanned Media",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("page_media_title")
                        )
                        Text(
                            text = subtitleText,
                            fontSize = 11.sp,
                            color = if (isBlacklisted) Color(0xFFDC2626) else appTheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        if (host.isNotBlank() && onToggleWishlist != null) {
                            BouncyIconButton(
                                onClick = onToggleWishlist,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("page_media_wishlist_chip")
                            ) {
                                Icon(
                                    imageVector = if (isWishlisted) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = if (isWishlisted) "Remove from wish list" else "Add to wish list",
                                    tint = if (isWishlisted) appTheme.primary else appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (host.isNotBlank() && onToggleBlacklist != null) {
                            BouncyIconButton(
                                onClick = onToggleBlacklist,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("page_media_blacklist_chip")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Block,
                                    contentDescription = if (isBlacklisted) "Remove from block list" else "Add to block list",
                                    tint = if (isBlacklisted) Color(0xFFDC2626) else appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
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
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
                if (!isBlacklisted && mediaFilterConfig.enabled) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = appTheme.primary.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("page_media_active_filter_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FilterList,
                                contentDescription = "Active media filter",
                                tint = appTheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = buildString {
                                    append(PageMediaSniffer.formatMediaFilterSummary(mediaFilterConfig))
                                    if (hiddenByFilterCount > 0) {
                                        append(" • ")
                                        append(hiddenByFilterCount)
                                        append(" hidden")
                                    }
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = appTheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (!isBlacklisted && eligibleItems.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 4.dp)
                            .testTag("page_media_category_row"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MediaCategoryPill(
                            label = "Video ($videoCount)",
                            selected = activeCategory == PageMediaCategory.VIDEO,
                            enabled = videoCount > 0,
                            onClick = { selectedCategory = PageMediaCategory.VIDEO },
                            testTag = "page_media_filter_video",
                            modifier = Modifier.weight(1f)
                        )
                        MediaCategoryPill(
                            label = "Stream ($streamCount)",
                            selected = activeCategory == PageMediaCategory.STREAM,
                            enabled = streamCount > 0,
                            onClick = { selectedCategory = PageMediaCategory.STREAM },
                            testTag = "page_media_filter_stream",
                            modifier = Modifier.weight(1f)
                        )
                        MediaCategoryPill(
                            label = "Music ($musicCount)",
                            selected = activeCategory == PageMediaCategory.MUSIC,
                            enabled = musicCount > 0,
                            onClick = { selectedCategory = PageMediaCategory.MUSIC },
                            testTag = "page_media_filter_audio",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 510.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                                text = if (hiddenByFilterCount > 0) {
                                    "$hiddenByFilterCount detected media item${if (hiddenByFilterCount == 1) "" else "s"} hidden by your active Media Filter. Adjust limits in Media Grabber settings or tap Scan Page."
                                } else {
                                    "Scan Media does not auto-run. Play a video or audio on the page, then tap Scan to find downloadable streams."
                                },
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
                    if (mainVideoItems.isNotEmpty()) {
                        MediaSectionHeader(
                            title = "Main videos",
                            count = mainVideoItems.size,
                            accent = Color(0xFF16A34A),
                            testTag = "page_media_section_main"
                        )
                        mainVideoItems.forEachIndexed { idx, item ->
                            PageMediaItemCard(
                                idx = idx,
                                item = item,
                                onDownloadItem = onDownloadItem,
                                onOpenInNewTab = onOpenInNewTab,
                                onDismiss = onDismiss,
                                onCopyUrl = onCopyUrl,
                                clipboardManager = clipboardManager
                            )
                        }
                    }
                    if (otherMediaItems.isNotEmpty()) {
                        otherMediaItems.forEachIndexed { offset, item ->
                            PageMediaItemCard(
                                idx = mainVideoItems.size + offset,
                                item = item,
                                onDownloadItem = onDownloadItem,
                                onOpenInNewTab = onOpenInNewTab,
                                onDismiss = onDismiss,
                                onCopyUrl = onCopyUrl,
                                clipboardManager = clipboardManager
                            )
                        }
                    }
                }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Surface(
                        shape = CircleShape,
                        color = appTheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                            .testTag("page_media_close_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        ) {
                            Text(
                                text = "Close",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaCategoryPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val bgColor = if (selected) {
        appTheme.primary.copy(alpha = 0.16f)
    } else {
        appTheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderColor = if (selected) appTheme.primary else appTheme.cardBorder
    val textColor = when {
        !enabled -> appTheme.onSurfaceVariant.copy(alpha = 0.45f)
        selected -> appTheme.primary
        else -> appTheme.onSurface
    }
    Surface(
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .height(32.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun MediaSectionHeader(
    title: String,
    count: Int,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (title == "Main videos") {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (title == "Main videos") appTheme.onSurface else appTheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = accent.copy(alpha = 0.14f)
        ) {
            Text(
                text = count.toString(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PageMediaItemCard(
    idx: Int,
    item: SniffedMediaItem,
    onDownloadItem: (SniffedMediaItem) -> Unit,
    onOpenInNewTab: (SniffedMediaItem) -> Unit,
    onDismiss: () -> Unit,
    onCopyUrl: ((label: String, url: String) -> Unit)?,
    clipboardManager: androidx.compose.ui.platform.ClipboardManager
) {
    val appTheme = LocalAppTheme.current
    val (icon, tint) = when (item.kind) {
        SniffedMediaKind.VIDEO -> Icons.Filled.VideoFile to Color(0xFF2563EB)
        SniffedMediaKind.AUDIO -> Icons.Filled.AudioFile to Color(0xFF059669)
        SniffedMediaKind.STREAM -> Icons.Filled.LiveTv to Color(0xFFD97706)
    }
    val qualityText = when {
        item.availableQualities.size > 1 && item.qualityLabel?.contains('/') != true ->
            item.availableQualities.joinToString(" / ")
        !item.qualityLabel.isNullOrBlank() -> item.qualityLabel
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
    val showLiveBadge = item.hasManifestMetadata && item.isLiveStream
    val techMetaText = listOfNotNull(
        item.formatLabel?.takeIf { it.isNotBlank() },
        item.codecHint?.takeIf { it.isNotBlank() },
        PageMediaSniffer.formatFrameRateLabel(item.frameRate)?.takeIf { it.isNotBlank() }
    ).joinToString(" • ").takeIf { it.isNotBlank() }
    val durationBadgeText = if (!showLiveBadge && item.durationSeconds > 0.0) {
        PageMediaSniffer.formatStreamDurationDisplay(item.durationSeconds)?.takeIf { it.isNotBlank() }
    } else null
    val audioDetailsBadgeText = item.audioDetails?.takeIf { it.isNotBlank() }
    val fallbackTypeLabel = remember(item.url, item.kind, item.mimeHint) {
        val lowerUrl = item.url.lowercase(java.util.Locale.ROOT)
        val lowerMime = item.mimeHint.orEmpty().lowercase(java.util.Locale.ROOT)
        when {
            lowerUrl.contains(".m3u8") || lowerMime.contains("mpegurl") -> "HLS"
            lowerUrl.contains(".mpd") || lowerMime.contains("dash+xml") -> "DASH"
            item.kind == SniffedMediaKind.STREAM -> "Stream"
            lowerUrl.contains(".mp4") || lowerMime.contains("video/mp4") -> "MP4"
            lowerUrl.contains(".webm") || lowerMime.contains("webm") -> "WebM"
            else -> item.kind.label
        }
    }
    val row1FormatLabel = techMetaText ?: fallbackTypeLabel
    val hasRow1 = showLiveBadge || item.isPlaying || row1FormatLabel.isNotBlank() ||
        durationBadgeText != null || item.isDrmProtected || item.isMseBlob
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
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                if (!isBlobUrl) {
                    BouncyIconButton(
                        onClick = {
                            val copyLabel = if (isStreamingMedia) "Stream link" else "Media link"
                            if (onCopyUrl != null) {
                                onCopyUrl(copyLabel, item.url)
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
                            contentDescription = if (isStreamingMedia) "Copy stream link" else "Copy media link",
                            tint = appTheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Row 1: Stream format/type (HLS, DASH, Stream, M3U8, etc.) + duration
                if (hasRow1) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("page_media_type_duration_row_$idx"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (row1FormatLabel.isNotBlank()) {
                            MediaMetadataBadge(
                                label = row1FormatLabel,
                                accent = Color(0xFF4F46E5),
                                modifier = Modifier.testTag("page_media_tech_$idx")
                            )
                        }
                        if (durationBadgeText != null) {
                            MediaMetadataBadge(
                                label = durationBadgeText,
                                accent = Color(0xFF0F766E),
                                modifier = Modifier.testTag("page_media_duration_$idx")
                            )
                        }
                        if (showLiveBadge) {
                            MediaMetadataBadge(
                                label = "LIVE",
                                accent = Color(0xFFDC2626),
                                modifier = Modifier.testTag("page_media_live_$idx")
                            )
                        }
                        if (item.isPlaying) {
                            MediaMetadataBadge(
                                label = "Playing",
                                accent = Color(0xFF16A34A),
                                modifier = Modifier.testTag("page_media_playing_$idx")
                            )
                        }
                        if (item.isDrmProtected) {
                            MediaMetadataBadge(
                                label = "DRM protected",
                                accent = Color(0xFFDC2626),
                                modifier = Modifier.testTag("page_media_drm_$idx")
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

                // Row 2: Quality (e.g., 240p / 360p / 480p / ...)
                if (qualityText != null) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MediaMetadataBadge(
                            label = "Quality: $qualityText",
                            accent = Color(0xFF7C3AED),
                            maxLines = 2,
                            modifier = Modifier.testTag("page_media_quality_$idx")
                        )
                    }
                }

                // Row 3: Audio (e.g., English, Hindi, ...)
                if (audioLangText != null || audioDetailsBadgeText != null) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("page_media_audio_row_$idx"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (audioLangText != null) {
                            MediaMetadataBadge(
                                label = "Audio: $audioLangText",
                                accent = Color(0xFF059669),
                                maxLines = 2,
                                modifier = Modifier.testTag("page_media_audio_lang_$idx")
                            )
                        }
                        if (audioDetailsBadgeText != null) {
                            MediaMetadataBadge(
                                label = audioDetailsBadgeText,
                                accent = Color(0xFF047857),
                                modifier = Modifier.testTag("page_media_audio_details_$idx")
                            )
                        }
                    }
                }

                // Row 4: Size (e.g., 1.5 GB, 500 MB, ...)
                if (sizeBadgeText != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("page_media_size_row_$idx")
                    ) {
                        MediaMetadataBadge(
                            label = sizeBadgeText,
                            accent = Color(0xFF0284C7),
                            modifier = Modifier.testTag("page_media_size_$idx")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isBlobUrl) {
                    val openBounce = rememberBouncyClickAnimation(pressedScale = 0.96f)
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .bouncyScale(openBounce)
                            .minimumInteractiveComponentSize()
                            .height(29.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = openBounce.interactionSource,
                                indication = androidx.compose.foundation.LocalIndication.current,
                                onClick = openBounce.wrap {
                                    onDismiss()
                                    onOpenInNewTab(item)
                                }
                            )
                            .testTag("page_media_open_$idx")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = if (isStreamingMedia) {
                                    "Open streaming video in new tab to play"
                                } else {
                                    "Open media in new tab"
                                },
                                tint = appTheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isStreamingMedia) "Play" else "Open",
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                }

                val downloadBounce = rememberBouncyClickAnimation(pressedScale = 0.96f)
                val downloadContainerColor = if (isDownloadBlocked) appTheme.surfaceVariant else appTheme.primary
                val downloadContentColor = if (isDownloadBlocked) appTheme.onSurfaceVariant else Color.White
                Surface(
                    shape = CircleShape,
                    color = downloadContainerColor,
                    modifier = Modifier
                        .weight(1f)
                        .bouncyScale(downloadBounce)
                        .minimumInteractiveComponentSize()
                        .height(29.dp)
                        .clip(CircleShape)
                        .clickable(
                            enabled = !isDownloadBlocked,
                            interactionSource = downloadBounce.interactionSource,
                            indication = androidx.compose.foundation.LocalIndication.current,
                            onClick = downloadBounce.wrap { onDownloadItem(item) }
                        )
                        .testTag("page_media_download_$idx")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (item.isDrmProtected) Icons.Filled.Lock else Icons.Filled.Download,
                            contentDescription = when {
                                item.isDrmProtected -> "DRM protected media"
                                item.isMseBlob -> "Stream-only blob media"
                                else -> "Download ${item.title}"
                            },
                            tint = downloadContentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = when {
                                item.isDrmProtected -> "Protected"
                                item.isMseBlob -> "Stream Only"
                                else -> "Download"
                            },
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = downloadContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaMetadataBadge(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1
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
            maxLines = maxLines,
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

