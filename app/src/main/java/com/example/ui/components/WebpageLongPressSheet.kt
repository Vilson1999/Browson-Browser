package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAppTheme
import com.example.webview.WebLongPressTarget
import com.example.webview.WebMediaKind

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebpageLongPressSheet(
    target: WebLongPressTarget,
    onDismiss: () -> Unit,
    onOpenInNewTab: (String) -> Unit,
    onOpenInPrivateTab: (String) -> Unit,
    onCopyUrl: (label: String, url: String) -> Unit,
    onShareUrl: (title: String?, url: String) -> Unit,
    onDownloadUrl: (url: String, suggestedMime: String?) -> Unit,
    onScanStreamingVideo: (() -> Unit)? = null
) {
    val appTheme = LocalAppTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val linkUrl = target.linkUrl
    val mediaUrl = target.mediaUrl
    val isVideoTarget = target.mediaKind == WebMediaKind.VIDEO
    val primaryUrl = linkUrl ?: mediaUrl ?: (if (isVideoTarget) target.pageUrl.takeIf { it.isNotBlank() } else null) ?: return
    val isHttpMedia = mediaUrl != null && (
        mediaUrl.startsWith("http://", ignoreCase = true) ||
            mediaUrl.startsWith("https://", ignoreCase = true)
        )
    val mediaLabel = when (target.mediaKind) {
        WebMediaKind.VIDEO -> "Video"
        WebMediaKind.AUDIO -> "Audio"
        WebMediaKind.IMAGE -> "Image"
        WebMediaKind.NONE -> "Media"
    }
    val suggestedMediaMime = when (target.mediaKind) {
        WebMediaKind.VIDEO -> "video/*"
        WebMediaKind.AUDIO -> "audio/*"
        WebMediaKind.IMAGE -> "image/*"
        WebMediaKind.NONE -> null
    }
    val badgeIcon = when {
        target.mediaKind == WebMediaKind.VIDEO -> Icons.Filled.PlayCircle
        target.mediaKind == WebMediaKind.AUDIO -> Icons.Filled.AudioFile
        target.mediaKind == WebMediaKind.IMAGE -> Icons.Filled.Image
        else -> Icons.Filled.Link
    }
    val badgeText = when {
        linkUrl != null && mediaUrl != null -> "Link & $mediaLabel"
        mediaUrl != null -> mediaLabel
        else -> "Link"
    }
    val headerTitle = target.linkText?.takeIf { it.isNotBlank() }
        ?: extractDomain(primaryUrl).ifBlank { badgeText }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = appTheme.surface,
        contentColor = appTheme.onSurface,
        tonalElevation = 0.dp,
        modifier = Modifier.testTag("webpage_long_press_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = appTheme.cardBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, appTheme.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = appTheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = badgeText,
                            tint = appTheme.primary,
                            modifier = Modifier.padding(9.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headerTitle,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = when {
                                isVideoTarget && !isHttpMedia && onScanStreamingVideo != null ->
                                    "Video stream — tap Download Video to grab the link"
                                primaryUrl.startsWith("data:", ignoreCase = true) ->
                                    "$badgeText (embedded data)"
                                primaryUrl.startsWith("blob:", ignoreCase = true) &&
                                    target.mediaKind == WebMediaKind.AUDIO &&
                                    onScanStreamingVideo != null ->
                                    "Blob stream — grab the .m3u8/.mpd link below"
                                else -> primaryUrl
                            },
                            fontSize = 12.sp,
                            color = appTheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(6.dp))

            if (linkUrl != null) {
                LongPressActionRow(
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    label = if (isVideoTarget && !isHttpMedia) "Open Video in New Tab" else "Open in New Tab",
                    tag = "long_press_open_new_tab",
                    onClick = {
                        onDismiss()
                        onOpenInNewTab(linkUrl)
                    }
                )
                LongPressActionRow(
                    icon = Icons.Filled.VisibilityOff,
                    label = "Open in Private Tab",
                    tag = "long_press_open_private_tab",
                    onClick = {
                        onDismiss()
                        onOpenInPrivateTab(linkUrl)
                    }
                )
                LongPressActionRow(
                    icon = Icons.Filled.ContentCopy,
                    label = "Copy Link",
                    tag = "long_press_copy_link",
                    onClick = {
                        onDismiss()
                        onCopyUrl("Link", linkUrl)
                    }
                )
                LongPressActionRow(
                    icon = Icons.Filled.Share,
                    label = "Share Link",
                    tag = "long_press_share_link",
                    onClick = {
                        onDismiss()
                        onShareUrl(target.linkText, linkUrl)
                    }
                )
                if (mediaUrl == null && !isVideoTarget) {
                    LongPressActionRow(
                        icon = Icons.Filled.Download,
                        label = "Download Link",
                        tag = "long_press_download_link",
                        onClick = {
                            onDismiss()
                            onDownloadUrl(linkUrl, null)
                        }
                    )
                }
            }

            if (isVideoTarget) {
                LongPressActionRow(
                    icon = Icons.Filled.Download,
                    label = "Download Video",
                    tag = "long_press_download_media",
                    onClick = {
                        onDismiss()
                        onDownloadUrl(mediaUrl ?: linkUrl.orEmpty(), suggestedMediaMime)
                    }
                )
                if (isHttpMedia && mediaUrl != null && mediaUrl != linkUrl) {
                    LongPressActionRow(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        label = "Open Video in New Tab",
                        tag = "long_press_open_media_new_tab",
                        onClick = {
                            onDismiss()
                            onOpenInNewTab(mediaUrl)
                        }
                    )
                    if (linkUrl == null) {
                        LongPressActionRow(
                            icon = Icons.Filled.VisibilityOff,
                            label = "Open Video in Private Tab",
                            tag = "long_press_open_media_private_tab",
                            onClick = {
                                onDismiss()
                                onOpenInPrivateTab(mediaUrl)
                            }
                        )
                    }
                    LongPressActionRow(
                        icon = Icons.Filled.ContentCopy,
                        label = "Copy Video Address",
                        tag = "long_press_copy_media_url",
                        onClick = {
                            onDismiss()
                            onCopyUrl("Video address", mediaUrl)
                        }
                    )
                }
                if (linkUrl == null && isHttpMedia && mediaUrl != null) {
                    LongPressActionRow(
                        icon = Icons.Filled.Share,
                        label = "Share Video",
                        tag = "long_press_share_media",
                        onClick = {
                            onDismiss()
                            onShareUrl(target.linkText, mediaUrl)
                        }
                    )
                }
            } else if (mediaUrl != null) {
                val isStreamableKind = target.mediaKind == WebMediaKind.AUDIO
                if (isStreamableKind && onScanStreamingVideo != null) {
                    LongPressActionRow(
                        icon = Icons.Filled.LiveTv,
                        label = if (isHttpMedia) {
                            "Download Audio with Media Grabber"
                        } else {
                            "Grab Streaming Audio Link"
                        },
                        tag = "long_press_scan_streaming_video",
                        onClick = {
                            onDismiss()
                            onScanStreamingVideo()
                        }
                    )
                }
                LongPressActionRow(
                    icon = Icons.Filled.Download,
                    label = "Download $mediaLabel",
                    tag = "long_press_download_media",
                    onClick = {
                        onDismiss()
                        onDownloadUrl(mediaUrl, suggestedMediaMime)
                    }
                )
                if (isHttpMedia && mediaUrl != linkUrl) {
                    LongPressActionRow(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        label = "Open $mediaLabel in New Tab",
                        tag = "long_press_open_media_new_tab",
                        onClick = {
                            onDismiss()
                            onOpenInNewTab(mediaUrl)
                        }
                    )
                    if (linkUrl == null) {
                        LongPressActionRow(
                            icon = Icons.Filled.VisibilityOff,
                            label = "Open $mediaLabel in Private Tab",
                            tag = "long_press_open_media_private_tab",
                            onClick = {
                                onDismiss()
                                onOpenInPrivateTab(mediaUrl)
                            }
                        )
                    }
                    LongPressActionRow(
                        icon = Icons.Filled.ContentCopy,
                        label = "Copy $mediaLabel Address",
                        tag = "long_press_copy_media_url",
                        onClick = {
                            onDismiss()
                            onCopyUrl("$mediaLabel address", mediaUrl)
                        }
                    )
                }
                if (linkUrl == null && isHttpMedia) {
                    LongPressActionRow(
                        icon = Icons.Filled.Share,
                        label = "Share $mediaLabel",
                        tag = "long_press_share_media",
                        onClick = {
                            onDismiss()
                            onShareUrl(target.linkText, mediaUrl)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LongPressActionRow(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .bouncyClickable(pressedScale = 0.96f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = appTheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = appTheme.onSurface
        )
    }
}
