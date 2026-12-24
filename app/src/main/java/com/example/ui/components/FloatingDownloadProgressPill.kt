package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.downloads.BrowserDownloadManager
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.ui.theme.LocalAppTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val DOWNLOAD_PREVIEW_AUTO_HIDE_MS = 2000L

@Composable
fun FloatingDownloadProgressPill(
    downloadItems: List<DownloadItem>,
    onPauseOrResume: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    visible: Boolean = true,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val activeDownloads = remember(downloadItems) {
        downloadItems.filter {
            !it.isCompleted && (
                it.status == DownloadStatus.RUNNING ||
                    it.status == DownloadStatus.QUEUED ||
                    (it.status == DownloadStatus.PAUSED && it.errorReason == BrowserDownloadManager.CONNECTION_WAIT_REASON)
                )
        }
    }
    val activeIds = remember(activeDownloads) {
        activeDownloads.map { it.id }.toSet()
    }
    var dismissedForIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var autoHideStartedForIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val latestActiveIds by rememberUpdatedState(activeIds)

    LaunchedEffect(activeIds) {
        if (activeIds.isEmpty()) {
            dismissedForIds = emptySet()
            autoHideStartedForIds = emptySet()
        } else {
            dismissedForIds = dismissedForIds.intersect(activeIds)
        }
    }

    val isSuppressed = activeIds.isNotEmpty() && activeIds.all { it in dismissedForIds }
    val primary = activeDownloads.firstOrNull { it.status == DownloadStatus.RUNNING } ?: activeDownloads.firstOrNull()
    val shouldShow = visible && primary != null && !isSuppressed
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 36.dp.toPx() } }
    var verticalDragOffsetPx by remember(activeIds) { mutableFloatStateOf(0f) }

    LaunchedEffect(shouldShow, activeIds) {
        if (shouldShow) {
            verticalDragOffsetPx = 0f
            if (activeIds.isNotEmpty() && !activeIds.all { it in autoHideStartedForIds }) {
                autoHideStartedForIds = activeIds
            }
        }
    }

    LaunchedEffect(autoHideStartedForIds) {
        val targetIds = autoHideStartedForIds
        if (targetIds.isNotEmpty()) {
            delay(DOWNLOAD_PREVIEW_AUTO_HIDE_MS)
            dismissedForIds = dismissedForIds + targetIds.intersect(latestActiveIds)
        }
    }

    AnimatedVisibility(
        visible = shouldShow,
        enter = appTheme.popupEnterTransition(160),
        exit = appTheme.popupExitTransition(120),
        modifier = modifier
    ) {
        primary?.let { item ->
            val waitingForConnection = item.status == DownloadStatus.PAUSED &&
                item.errorReason == BrowserDownloadManager.CONNECTION_WAIT_REASON
            val waitingForWifi = item.status == DownloadStatus.QUEUED &&
                item.errorReason?.contains("Wi-Fi", ignoreCase = true) == true
            val isWaiting = waitingForConnection || waitingForWifi
            val hasTotal = item.totalBytes > 0L
            val fraction = if (hasTotal) {
                (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val pct = (fraction * 100f).toInt().coerceIn(0, 100)
            val statusLine = when {
                waitingForConnection && item.downloadedBytes > 0L ->
                    "${BrowserDownloadManager.CONNECTION_WAIT_REASON} · ${BrowserDownloadManager.formatBytes(item.downloadedBytes)}"
                waitingForConnection -> BrowserDownloadManager.CONNECTION_WAIT_REASON
                waitingForWifi -> "Waiting for Wi-Fi · ${BrowserDownloadManager.formatBytes(item.downloadedBytes)}"
                item.status == DownloadStatus.QUEUED -> "Queued · ${BrowserDownloadManager.formatBytes(item.downloadedBytes)}"
                hasTotal -> buildString {
                    append("$pct% · ")
                    append(BrowserDownloadManager.formatBytes(item.downloadedBytes))
                    append(" / ")
                    append(BrowserDownloadManager.formatBytes(item.totalBytes))
                    if (item.speedBytesPerSec > 0L) {
                        append(" · ")
                        append(BrowserDownloadManager.formatSpeed(item.speedBytesPerSec))
                    }
                }
                else -> buildString {
                    append(BrowserDownloadManager.formatBytes(item.downloadedBytes))
                    if (item.speedBytesPerSec > 0L) {
                        append(" · ")
                        append(BrowserDownloadManager.formatSpeed(item.speedBytesPerSec))
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = appTheme.surfaceVariant.copy(alpha = 0.97f),
                border = BorderStroke(1.dp, appTheme.cardBorder),
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .offset { IntOffset(0, verticalDragOffsetPx.roundToInt()) }
                    .pointerInput(activeIds) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (abs(verticalDragOffsetPx) >= dismissThresholdPx) {
                                    dismissedForIds = activeIds
                                }
                                verticalDragOffsetPx = 0f
                            },
                            onDragCancel = {
                                verticalDragOffsetPx = 0f
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                verticalDragOffsetPx += dragAmount
                                if (abs(verticalDragOffsetPx) >= dismissThresholdPx) {
                                    dismissedForIds = activeIds
                                }
                            }
                        )
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .clickable {
                        if (activeIds.isNotEmpty() && !activeIds.all { it in autoHideStartedForIds }) {
                            autoHideStartedForIds = activeIds
                        }
                        onOpenDownloads()
                    }
                    .testTag("inline_download_progress_pill")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(appTheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                waitingForConnection -> Icons.Filled.WifiOff
                                waitingForWifi -> Icons.Filled.Wifi
                                else -> Icons.Filled.Downloading
                            },
                            contentDescription = when {
                                waitingForConnection -> BrowserDownloadManager.CONNECTION_WAIT_REASON
                                waitingForWifi -> "Waiting for Wi-Fi"
                                else -> "Downloading"
                            },
                            tint = appTheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.fileName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (activeDownloads.size > 1) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = appTheme.primary.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "+${activeDownloads.size - 1}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = appTheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = statusLine,
                            fontSize = 11.sp,
                            color = appTheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("inline_download_status_text")
                        )

                        Spacer(modifier = Modifier.height(5.dp))

                        if (isWaiting || !hasTotal) {
                            if (isWaiting) {
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    color = appTheme.primary.copy(alpha = 0.55f),
                                    trackColor = appTheme.cardBorder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = appTheme.primary,
                                    trackColor = appTheme.cardBorder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                        } else {
                            LinearProgressIndicator(
                                progress = { fraction },
                                color = appTheme.primary,
                                trackColor = appTheme.cardBorder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }

                    BouncyIconButton(
                        onClick = { onPauseOrResume(item.id) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("inline_download_pause_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Pause,
                            contentDescription = "Pause download",
                            tint = appTheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    BouncyIconButton(
                        onClick = { dismissedForIds = activeIds },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("inline_download_dismiss_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss download progress",
                            tint = appTheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
