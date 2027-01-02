package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.downloads.BrowserDownloadManager
import com.example.downloads.DownloadMetadataUtils
import com.example.downloads.MediaRemuxPreflight
import com.example.downloads.TrackMuxSupport
import com.example.model.DownloadStreamHint
import com.example.model.PendingDownloadRequest
import com.example.model.StreamAudioOption
import com.example.model.StreamQualityOption
import com.example.security.DownloadSecurityVerdict
import com.example.ui.theme.LocalAppTheme
import com.example.webview.PageMediaSniffer
import java.util.Locale

@Composable
internal fun StreamDownloadSheetContent(
    request: PendingDownloadRequest,
    displayFileName: String,
    editedFileName: String,
    isEditingName: Boolean,
    selectedQualityId: String?,
    isAudioOnlySelected: Boolean,
    resolvedLocationDisplay: String,
    availableBytes: Long,
    securityVerdict: DownloadSecurityVerdict,
    isDangerousDownload: Boolean,
    showSecurityBanner: Boolean,
    onEditedFileNameChange: (String) -> Unit,
    onStartEditingName: () -> Unit,
    onFinishEditingName: () -> Unit,
    onSelectOption: (StreamQualityOption?) -> Unit,
    onChooseCustomFolder: () -> Unit,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    selectedAudioOptionId: String? = null,
    onSelectAudio: (String?) -> Unit = {}
) {
    val appTheme = LocalAppTheme.current
    val context = LocalContext.current

    val orderedOptions = remember(request.streamQualityOptions) {
        val videos = request.streamQualityOptions
            .filterNot { it.isAudioOnly }
            .sortedWith(compareBy<StreamQualityOption>({ it.height.takeIf { h -> h > 0 } ?: Int.MAX_VALUE }, { it.bandwidth }))
        val audios = request.streamQualityOptions.filter { it.isAudioOnly }
        videos + audios
    }
    val activeQualityOption = remember(orderedOptions, selectedQualityId) {
        orderedOptions.firstOrNull { it.id == selectedQualityId }
            ?: orderedOptions.lastOrNull { !it.isAudioOnly }
            ?: orderedOptions.firstOrNull()
    }
    val availableAudioOptions = remember(activeQualityOption, orderedOptions) {
        val fromActive = activeQualityOption?.audioOptions.orEmpty()
        if (fromActive.isNotEmpty()) {
            fromActive
        } else {
            val dedup = linkedMapOf<String, StreamAudioOption>()
            orderedOptions.forEach { opt ->
                opt.audioOptions.forEach { aud ->
                    dedup.putIfAbsent(aud.label.lowercase(Locale.US), aud)
                }
            }
            dedup.values.toList()
        }
    }
    val effectiveSelectedAudio = remember(availableAudioOptions, selectedAudioOptionId, activeQualityOption) {
        availableAudioOptions.firstOrNull { it.id == selectedAudioOptionId }
            ?: activeQualityOption?.selectedAudioOption
            ?: availableAudioOptions.firstOrNull { it.isDefault }
            ?: availableAudioOptions.firstOrNull()
    }
    val preflightReport = remember(
        request.url,
        activeQualityOption,
        effectiveSelectedAudio,
        isAudioOnlySelected
    ) {
        MediaRemuxPreflight.inspect(
            url = request.url,
            quality = activeQualityOption,
            audioOption = effectiveSelectedAudio,
            isAudioOnly = isAudioOnlySelected,
            isLive = activeQualityOption?.isLive == true
        )
    }
    var showFormatMatrix by remember { mutableStateOf(false) }

    // Drag handle
    Box(
        modifier = Modifier
            .fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(appTheme.onSurfaceVariant.copy(alpha = 0.28f))
        )
    }

    // 1. Top header: Poster/thumbnail LEFT, Title RIGHT
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ask_download_stream_header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val thumbUrl = request.thumbnailUrl?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = appTheme.surfaceVariant,
            border = BorderStroke(1.dp, appTheme.cardBorder),
            modifier = Modifier
                .width(104.dp)
                .height(74.dp)
                .testTag("ask_download_stream_thumbnail")
        ) {
            if (thumbUrl != null) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(thumbUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = displayFileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = { StreamThumbnailFallback(appTheme.primary) },
                    error = { StreamThumbnailFallback(appTheme.primary) }
                )
            } else {
                StreamThumbnailFallback(appTheme.primary)
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isEditingName) {
                OutlinedTextField(
                    value = editedFileName,
                    onValueChange = onEditedFileNameChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_download_filename_input"),
                    label = { Text("Title", fontSize = 11.sp) },
                    singleLine = true,
                    trailingIcon = {
                        BouncyIconButton(
                            onClick = onFinishEditingName,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ask_download_filename_done_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Save title",
                                tint = Color(0xFF16A34A)
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onFinishEditingName() }),
                    shape = RoundedCornerShape(12.dp)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_download_filename_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExtensionPreservingFileNameText(
                        fileName = displayFileName,
                        maxLines = 2,
                        style = TextStyle(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.onSurface
                        ),
                        modifier = Modifier.weight(1f),
                        textModifier = Modifier
                            .fillMaxWidth()
                            .testTag("ask_download_filename_text")
                    )
                    BouncyIconButton(
                        onClick = onStartEditingName,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ask_download_edit_name_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit title",
                            tint = appTheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                val isLiveStream = activeQualityOption?.isLive == true
                val formatPillLabel = when {
                    isAudioOnlySelected -> "M4A AUDIO"
                    request.streamHint == DownloadStreamHint.MEDIA_GRABBER_HLS ||
                        DownloadMetadataUtils.isHlsMimeType(request.mimeType) ||
                        request.url.contains(".m3u8", ignoreCase = true) -> "HLS MP4"
                    request.streamHint == DownloadStreamHint.MEDIA_GRABBER_DASH ||
                        DownloadMetadataUtils.isDashMimeType(request.mimeType) ||
                        request.url.contains(".mpd", ignoreCase = true) -> "DASH MP4"
                    else -> "MP4 STREAM"
                }
                val displayDurationSec = request.streamDurationSeconds.takeIf { it > 0.0 }
                    ?: activeQualityOption?.durationSeconds?.takeIf { it > 0.0 }
                    ?: 0.0
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isLiveStream) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFFDC2626).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "LIVE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp,
                                color = Color(0xFFDC2626),
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                    .testTag("ask_download_live_badge")
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = appTheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = formatPillLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                            color = appTheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (!isLiveStream && displayDurationSec > 0.0) {
                        Text(
                            text = formatStreamDuration(displayDurationSec),
                            fontSize = 11.sp,
                            color = appTheme.onSurfaceVariant,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }
    }

    // 2. Audio language selector (shown when stream exposes multiple languages)
    if (availableAudioOptions.size > 1) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ask_download_audio_row"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Audiotrack,
                    contentDescription = "Audio language",
                    tint = appTheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "AUDIO LANGUAGE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = appTheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                availableAudioOptions.forEach { audioOpt ->
                    val isAudioSelected = effectiveSelectedAudio?.id == audioOpt.id
                    FilterChip(
                        selected = isAudioSelected,
                        onClick = { onSelectAudio(audioOpt.id) },
                        leadingIcon = if (isAudioSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected audio language",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else {
                            null
                        },
                        label = {
                            Text(
                                text = audioOpt.label,
                                fontSize = 12.5.sp,
                                fontWeight = if (isAudioSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = appTheme.primary.copy(alpha = 0.16f),
                            selectedLabelColor = appTheme.primary,
                            selectedLeadingIconColor = appTheme.primary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isAudioSelected,
                            borderColor = appTheme.cardBorder,
                            selectedBorderColor = appTheme.primary.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("ask_download_audio_${audioOpt.id}")
                    )
                }
            }
            val selectedAudioMeta = effectiveSelectedAudio?.let { aud ->
                listOfNotNull(
                    aud.roleLabel.takeIf { it.isNotBlank() },
                    aud.codecLabel.takeIf { it.isNotBlank() },
                    aud.channelsLabel.takeIf { it.isNotBlank() },
                    if (aud.bitrateBps > 0L) PageMediaSniffer.formatBitrateDisplay(aud.bitrateBps) else null
                ).joinToString(" • ")
            }.orEmpty()
            if (selectedAudioMeta.isNotBlank()) {
                Text(
                    text = "Track: $selectedAudioMeta",
                    fontSize = 11.sp,
                    color = appTheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .testTag("ask_download_audio_meta")
                )
            }
        }
    }

    // 3. Quality / Audio / Size list table
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ask_download_quality_row"),
        shape = RoundedCornerShape(16.dp),
        color = appTheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, appTheme.cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Table header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(appTheme.surfaceVariant.copy(alpha = 0.65f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "QUALITY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = appTheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.05f)
                )
                Text(
                    text = "AUDIO",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = appTheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.05f)
                )
                Text(
                    text = "SIZE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = appTheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.9f)
                )
            }

            HorizontalDivider(color = appTheme.cardBorder, thickness = 1.dp)

            if (request.isProbingStreamQualities) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = appTheme.primary
                    )
                    Text(
                        text = stringResource(R.string.download_quality_probing),
                        fontSize = 12.5.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
            }

            if (orderedOptions.isEmpty() && !request.isProbingStreamQualities) {
                StreamOptionListRow(
                    qualityLabel = "Auto",
                    audioLabel = "Default",
                    sizeLabel = if (request.contentLength > 0L) BrowserDownloadManager.formatBytes(request.contentLength) else "Stream",
                    isAudioOnly = false,
                    isSelected = selectedQualityId == null,
                    onClick = { onSelectOption(null) },
                    testTag = "ask_download_quality_auto"
                )
            } else {
                orderedOptions.forEachIndexed { idx, option ->
                    val isSelected = selectedQualityId == option.id ||
                        (selectedQualityId == null && idx == orderedOptions.indexOfLast { !it.isAudioOnly }.coerceAtLeast(0))
                    val sizeText = when {
                        option.estimatedBytes > 0L -> formatCompactSize(option.estimatedBytes)
                        option.isLive -> "Live"
                        option.subtitle.isNotBlank() && !option.isAudioOnly -> option.subtitle
                        option.isAudioOnly -> "M4A"
                        else -> "—"
                    }
                    val matchedAudio = effectiveSelectedAudio?.takeIf { sel ->
                        option.audioOptions.any {
                            it.id == sel.id || it.label.equals(sel.label, ignoreCase = true)
                        }
                    } ?: option.selectedAudioOption
                    val rowAudioLabel = matchedAudio?.label ?: option.audioLabel
                    val audioText = rowAudioLabel.ifBlank { if (option.isAudioOnly) "M4A" else "Default" }
                    val audioSubLabel = matchedAudio?.let { aud ->
                        listOfNotNull(
                            aud.codecLabel.takeIf { it.isNotBlank() },
                            aud.channelsLabel.takeIf { it.isNotBlank() },
                            if (aud.bitrateBps > 0L && option.isAudioOnly) {
                                PageMediaSniffer.formatBitrateDisplay(aud.bitrateBps)
                            } else null
                        ).joinToString(" • ")
                    }.orEmpty()
                    val qualityText = if (option.isAudioOnly) "Audio" else option.label
                    val qualitySubLabel = if (option.isAudioOnly) {
                        option.subtitle.takeIf { it.isNotBlank() && !it.equals(".m4a", ignoreCase = true) }.orEmpty()
                    } else {
                        listOfNotNull(
                            option.codecLabel.takeIf { it.isNotBlank() },
                            PageMediaSniffer.formatFrameRateLabel(option.frameRate)?.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                    }

                    StreamOptionListRow(
                        qualityLabel = qualityText,
                        qualitySubLabel = qualitySubLabel,
                        audioLabel = audioText,
                        audioSubLabel = audioSubLabel,
                        sizeLabel = sizeText,
                        isAudioOnly = option.isAudioOnly,
                        isSelected = isSelected,
                        onClick = { onSelectOption(option) },
                        testTag = "ask_download_quality_${option.id}"
                    )
                    if (idx < orderedOptions.lastIndex) {
                        HorizontalDivider(
                            color = appTheme.cardBorder.copy(alpha = 0.65f),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }
        }
    }

    // 3. Compact Save Location row
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ask_download_location_row"),
        shape = RoundedCornerShape(14.dp),
        color = appTheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, appTheme.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Folder,
                contentDescription = "Download location",
                tint = appTheme.primary,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = resolvedLocationDisplay,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("ask_download_location_text")
                )
                if (availableBytes > 0L) {
                    Text(
                        text = "Free: ${BrowserDownloadManager.formatBytes(availableBytes)}",
                        fontSize = 10.5.sp,
                        color = appTheme.onSurfaceVariant,
                        modifier = Modifier.testTag("ask_download_free_space_text")
                    )
                }
            }
            BouncyTextButton(
                onClick = onChooseCustomFolder,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .padding(start = 4.dp)
                    .heightIn(min = 48.dp)
                    .testTag("ask_download_choose_location_btn")
            ) {
                Text(
                    text = "Choose",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.primary
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = "Choose folder",
                    tint = appTheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }

    if (showSecurityBanner) {
        val bannerColor = if (isDangerousDownload) Color(0xFFDC2626) else Color(0xFFD97706)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ask_download_security_banner"),
            shape = RoundedCornerShape(14.dp),
            color = bannerColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = if (isDangerousDownload) Icons.Filled.Warning else Icons.Filled.Security,
                    contentDescription = securityVerdict.title,
                    tint = bannerColor,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = securityVerdict.title,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = bannerColor
                    )
                    Text(
                        text = securityVerdict.message,
                        fontSize = 11.sp,
                        color = appTheme.onSurface
                    )
                }
            }
        }
    }

    // Remuxer preflight output summary & supported-format matrix
    val preflightAccent = when {
        !preflightReport.canMuxToMp4 -> Color(0xFFDC2626)
        preflightReport.warnings.isNotEmpty() -> Color(0xFFD97706)
        else -> Color(0xFF16A34A)
    }
    val preflightStatusLabel = when {
        !preflightReport.canMuxToMp4 -> "Unsupported"
        preflightReport.videoCodecSupport == TrackMuxSupport.CONDITIONAL ||
            preflightReport.audioCodecSupport == TrackMuxSupport.CONDITIONAL -> "Device-dependent"
        else -> "Supported"
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stream_preflight_card"),
        shape = RoundedCornerShape(14.dp),
        color = preflightAccent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, preflightAccent.copy(alpha = 0.32f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = preflightReport.outputSummary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = preflightAccent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = preflightStatusLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = preflightAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (preflightReport.blockingReason != null) {
                Text(
                    text = preflightReport.blockingReason,
                    fontSize = 11.sp,
                    color = Color(0xFFDC2626),
                    modifier = Modifier.testTag("stream_preflight_blocking_reason")
                )
            } else {
                preflightReport.warnings.forEach { warning ->
                    Text(
                        text = "• $warning",
                        fontSize = 10.5.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { showFormatMatrix = !showFormatMatrix }
                    .testTag("stream_format_matrix_toggle")
            ) {
                Text(
                    text = if (showFormatMatrix) "Hide supported formats" else "View supported formats",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.primary,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
            if (showFormatMatrix) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stream_format_matrix_panel"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HorizontalDivider(color = appTheme.cardBorder)
                    preflightReport.formatMatrix.forEach { entry ->
                        val entryColor = when (entry.mp4Support) {
                            TrackMuxSupport.SUPPORTED -> Color(0xFF16A34A)
                            TrackMuxSupport.CONDITIONAL -> Color(0xFFD97706)
                            TrackMuxSupport.UNSUPPORTED -> Color(0xFFDC2626)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${entry.category}: ${entry.format}",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = appTheme.onSurface
                                )
                                Text(
                                    text = entry.notes,
                                    fontSize = 9.5.sp,
                                    color = appTheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = entry.mp4Support.label,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = entryColor
                            )
                        }
                    }
                }
            }
        }
    }

    // 4. Bottom pill buttons: Close (left) and Download (right)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BouncyButton(
            onClick = onClose,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFDC2626),
                contentColor = Color.White
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("ask_download_cancel_btn")
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Close",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        BouncyButton(
            onClick = onDownload,
            enabled = preflightReport.canMuxToMp4,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isDangerousDownload) Color(0xFFB45309) else Color(0xFF16A34A),
                contentColor = Color.White,
                disabledContainerColor = appTheme.onSurfaceVariant.copy(alpha = 0.25f),
                disabledContentColor = appTheme.onSurfaceVariant
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("ask_download_confirm_btn")
        ) {
            Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = when {
                    !preflightReport.canMuxToMp4 -> "Unsupported Format"
                    isDangerousDownload -> "Download Anyway"
                    else -> "Download"
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StreamOptionListRow(
    qualityLabel: String,
    audioLabel: String,
    sizeLabel: String,
    isAudioOnly: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    qualitySubLabel: String = "",
    audioSubLabel: String = ""
) {
    val appTheme = LocalAppTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .background(if (isSelected) appTheme.primary.copy(alpha = 0.13f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1.08f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Selected",
                    tint = appTheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            } else if (isAudioOnly) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = appTheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            } else {
                Spacer(modifier = Modifier.size(16.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = qualityLabel,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isSelected) appTheme.primary else appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (qualitySubLabel.isNotBlank()) {
                    Text(
                        text = qualitySubLabel,
                        fontSize = 10.5.sp,
                        color = appTheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .weight(1.02f)
                .padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = audioLabel,
                fontSize = 13.5.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) appTheme.onSurface else appTheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (audioSubLabel.isNotBlank()) {
                Text(
                    text = audioSubLabel,
                    fontSize = 10.5.sp,
                    color = appTheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = sizeLabel,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isSelected) appTheme.primary else appTheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(0.9f)
        )
    }
}

@Composable
private fun StreamThumbnailFallback(accent: Color) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.28f),
                        Color(0xFF1E293B).copy(alpha = 0.88f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Stream video thumbnail",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun formatCompactSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val mb = bytes / (1024.0 * 1024.0)
    return when {
        mb >= 1024.0 -> String.format(Locale.US, "%.1f GB", mb / 1024.0)
        mb >= 1.0 -> String.format(Locale.US, "%.0f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", (bytes / 1024.0).coerceAtLeast(1.0))
    }
}

private fun formatStreamDuration(seconds: Double): String {
    val total = seconds.toLong().coerceAtLeast(0L)
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}
