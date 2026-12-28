package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.downloads.BrowserDownloadManager
import com.example.downloads.DownloadMetadataUtils
import com.example.model.DownloadCategory
import com.example.model.DownloadFolderPreset
import com.example.model.PendingDownloadRequest
import com.example.security.AppSecurityGuard
import com.example.security.DownloadRiskLevel
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskForDownloadSheet(
    request: PendingDownloadRequest,
    selectedLocationLabel: String,
    selectedDirectoryType: String,
    isCustomTreeSelected: Boolean,
    onSelectPresetLocation: (DownloadFolderPreset) -> Unit,
    onChooseCustomFolder: () -> Unit,
    onCancel: () -> Unit,
    onDownload: (editedFileName: String) -> Unit,
    modifier: Modifier = Modifier,
    appSecurityEnabled: Boolean = true,
    onSelectStreamOption: (String?) -> Unit = {},
    onSelectStreamAudio: (String?) -> Unit = {},
    selectedTreeUri: String? = null
) {
    val context = LocalContext.current
    val appTheme = LocalAppTheme.current
    var editedFileName by remember(request.id) { mutableStateOf(request.fileName) }
    var lastAutoName by remember(request.id) { mutableStateOf(request.fileName) }
    var isEditingName by remember(request.id) { mutableStateOf(false) }
    var selectedQualityId by remember(request.id) { mutableStateOf(request.selectedStreamOptionId) }
    var selectedAudioId by remember(request.id) { mutableStateOf(request.selectedAudioOptionId) }

    LaunchedEffect(request.fileName) {
        if (!isEditingName && editedFileName == lastAutoName) {
            editedFileName = request.fileName
            lastAutoName = request.fileName
        }
    }
    LaunchedEffect(request.selectedStreamOptionId) {
        selectedQualityId = request.selectedStreamOptionId
    }
    LaunchedEffect(request.selectedAudioOptionId) {
        selectedAudioId = request.selectedAudioOptionId
    }

    BackHandler { onCancel() }

    val selectedStreamOption = remember(request.streamQualityOptions, selectedQualityId) {
        request.streamQualityOptions.firstOrNull { it.id == selectedQualityId }
    }
    val isAudioOnlySelected = selectedStreamOption?.isAudioOnly == true

    val sanitizedInputName = editedFileName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
    val displayFileName = sanitizedInputName.ifBlank { request.fileName }
    val resolvedExt = BrowserDownloadManager.extractDownloadExtension(displayFileName)
        .ifBlank {
            BrowserDownloadManager.extensionForMimeType(request.mimeType).orEmpty()
        }
    val (fileIcon, fileTint) = resolveAskDownloadFileVisual(resolvedExt, appTheme.primary)
    val isStreamConversion = remember(request.id, request.url, request.mimeType, request.isStreamConversion) {
        request.isStreamConversion || BrowserDownloadManager.isConvertibleStream(request.url, request.mimeType)
    }
    val fileSizeText = when {
        request.contentLength > 0L && !isStreamConversion -> BrowserDownloadManager.formatBytes(request.contentLength)
        isStreamConversion && isAudioOnlySelected -> "Audio Only → M4A"
        isStreamConversion -> "Stream → MP4"
        else -> "Unknown size"
    }
    val availableBytes = remember(selectedDirectoryType, isCustomTreeSelected) {
        val dir = BrowserDownloadManager.getDownloadsDirectoryForType(context, selectedDirectoryType)
        BrowserDownloadManager.availableStorageBytes(dir)
    }
    val initialLocationDisplay = remember(
        selectedDirectoryType,
        selectedTreeUri,
        selectedLocationLabel,
        isCustomTreeSelected
    ) {
        if (isCustomTreeSelected && selectedTreeUri.isNullOrBlank()) {
            val cleaned = selectedLocationLabel.trim('/').lowercase(Locale.US).replace(Regex("/+"), "/")
            when {
                cleaned.startsWith("internal/") || cleaned.startsWith("external/") -> cleaned
                cleaned.isBlank() || cleaned == "custom folder" -> "external"
                else -> "external/$cleaned"
            }
        } else {
            BrowserDownloadManager.formatStorageLocationPreview(
                directoryType = selectedDirectoryType,
                treeUri = selectedTreeUri,
                locationLabel = selectedLocationLabel
            )
        }
    }
    val resolvedLocationDisplay by produceState(
        initialValue = initialLocationDisplay,
        context,
        selectedDirectoryType,
        selectedTreeUri,
        selectedLocationLabel,
        isCustomTreeSelected
    ) {
        if (!isCustomTreeSelected || !selectedTreeUri.isNullOrBlank()) {
            value = withContext(Dispatchers.IO) {
                BrowserDownloadManager.formatStorageLocationDisplay(
                    context = context,
                    directoryType = selectedDirectoryType,
                    treeUri = selectedTreeUri,
                    locationLabel = selectedLocationLabel
                )
            }
        } else {
            value = initialLocationDisplay
        }
    }
    val isLowStorage = !isStreamConversion &&
        request.contentLength > 0L &&
        availableBytes > 0L &&
        request.contentLength > availableBytes
    val securityVerdict = remember(request.id, request.url, displayFileName, request.mimeType, appSecurityEnabled) {
        AppSecurityGuard.inspectDownload(
            url = request.url,
            fileName = displayFileName,
            mimeType = request.mimeType,
            securityEnabled = appSecurityEnabled
        )
    }
    val isDangerousDownload = securityVerdict.riskLevel == DownloadRiskLevel.DANGEROUS
    val showSecurityBanner = securityVerdict.riskLevel != DownloadRiskLevel.SAFE

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onCancel
                )
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .pointerInput(Unit) { detectTapGestures { } }
                .testTag("ask_download_sheet"),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = appTheme.cardBg,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, appTheme.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isStreamConversion) {
                    StreamDownloadSheetContent(
                        request = request,
                        displayFileName = displayFileName,
                        editedFileName = editedFileName,
                        isEditingName = isEditingName,
                        selectedQualityId = selectedQualityId,
                        selectedAudioOptionId = selectedAudioId,
                        isAudioOnlySelected = isAudioOnlySelected,
                        resolvedLocationDisplay = resolvedLocationDisplay,
                        availableBytes = availableBytes,
                        securityVerdict = securityVerdict,
                        isDangerousDownload = isDangerousDownload,
                        showSecurityBanner = showSecurityBanner,
                        onEditedFileNameChange = { editedFileName = it },
                        onStartEditingName = { isEditingName = true },
                        onFinishEditingName = {
                            editedFileName = editedFileName.trim().ifBlank { request.fileName }
                            isEditingName = false
                        },
                        onSelectOption = { option ->
                            val sourceName = editedFileName.ifBlank { request.fileName }
                            if (option?.isAudioOnly == true) {
                                editedFileName = DownloadMetadataUtils.ensureM4aFileName(sourceName)
                                lastAutoName = DownloadMetadataUtils.ensureM4aFileName(lastAutoName)
                            } else {
                                editedFileName = DownloadMetadataUtils.ensureMp4FileName(sourceName)
                                lastAutoName = DownloadMetadataUtils.ensureMp4FileName(lastAutoName)
                            }
                            selectedQualityId = option?.id
                            onSelectStreamOption(option?.id)
                        },
                        onSelectAudio = { audioId ->
                            selectedAudioId = audioId
                            onSelectStreamAudio(audioId)
                        },
                        onChooseCustomFolder = onChooseCustomFolder,
                        onClose = onCancel,
                        onDownload = { onDownload(displayFileName) }
                    )
                    return@Column
                }

                // Drag handle accent
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(appTheme.onSurfaceVariant.copy(alpha = 0.28f))
                )

                // 1. Top row: File name with background layout and edit icon on the LEFT side
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_download_filename_row"),
                    shape = RoundedCornerShape(14.dp),
                    color = appTheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, appTheme.cardBorder)
                ) {
                    if (isEditingName) {
                        OutlinedTextField(
                            value = editedFileName,
                            onValueChange = { editedFileName = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("ask_download_filename_input"),
                            label = { Text("File name") },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                BouncyIconButton(
                                    onClick = {
                                        editedFileName = editedFileName.trim().ifBlank { request.fileName }
                                        isEditingName = false
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("ask_download_filename_done_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Save file name",
                                        tint = Color(0xFF16A34A)
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    editedFileName = editedFileName.trim().ifBlank { request.fileName }
                                    isEditingName = false
                                }
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(pressedScale = 0.97f) { isEditingName = true }
                                .padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BouncyIconButton(
                                onClick = { isEditingName = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("ask_download_edit_name_btn")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(appTheme.primary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Edit file name",
                                        tint = appTheme.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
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
                        }
                    }
                }

                // 2. Below file name: File icon and file size together
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_download_file_info_row"),
                    shape = RoundedCornerShape(14.dp),
                    color = appTheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, appTheme.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(fileTint.copy(alpha = 0.16f))
                                .testTag("ask_download_file_icon"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = fileIcon,
                                contentDescription = resolvedExt.ifBlank { "File" },
                                tint = fileTint,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = fileSizeText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ask_download_file_size")
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = when {
                                isStreamConversion && isAudioOnlySelected -> "Extracts audio track into playable M4A"
                                isStreamConversion -> "Converts stream into playable MP4"
                                else -> formatAskDownloadFileType(resolvedExt)
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = appTheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("ask_download_file_type")
                        )
                    }
                }

                // 3. Below file icon and size: Download location with choose selector
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_download_location_row"),
                    shape = RoundedCornerShape(14.dp),
                    color = appTheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, appTheme.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(appTheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Folder,
                                contentDescription = "Download location",
                                tint = appTheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = resolvedLocationDisplay,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("ask_download_location_text")
                            )
                            if (availableBytes > 0L) {
                                Text(
                                    text = "Free: ${BrowserDownloadManager.formatBytes(availableBytes)}",
                                    fontSize = 11.sp,
                                    color = if (isLowStorage) Color(0xFFDC2626) else appTheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("ask_download_free_space_text")
                                )
                            }
                        }
                        BouncyTextButton(
                            onClick = onChooseCustomFolder,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .height(48.dp)
                                .testTag("ask_download_choose_location_btn")
                        ) {
                            Text(
                                text = "Choose",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.primary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = "Choose download location",
                                tint = appTheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (isStreamConversion && (request.isProbingStreamQualities || request.streamQualityOptions.isNotEmpty())) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ask_download_quality_row"),
                        shape = RoundedCornerShape(14.dp),
                        color = appTheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, appTheme.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.HighQuality,
                                    contentDescription = stringResource(R.string.download_quality_title),
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = stringResource(R.string.download_quality_title),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = appTheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (request.isProbingStreamQualities) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = appTheme.primary
                                    )
                                    Text(
                                        text = stringResource(R.string.download_quality_probing),
                                        fontSize = 11.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedQualityId == null,
                                    onClick = {
                                        editedFileName = DownloadMetadataUtils.ensureMp4FileName(
                                            editedFileName.ifBlank { request.fileName }
                                        )
                                        lastAutoName = DownloadMetadataUtils.ensureMp4FileName(lastAutoName)
                                        selectedQualityId = null
                                        onSelectStreamOption(null)
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.download_quality_auto),
                                            fontSize = 12.sp,
                                            fontWeight = if (selectedQualityId == null) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = appTheme.primary.copy(alpha = 0.16f),
                                        selectedLabelColor = appTheme.primary
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("ask_download_quality_auto")
                                )
                                request.streamQualityOptions.forEach { option ->
                                    val isSelected = selectedQualityId == option.id
                                    val chipLabel = if (option.isAudioOnly) {
                                        stringResource(R.string.download_quality_audio_only)
                                    } else if (option.subtitle.isNotBlank()) {
                                        "${option.label} • ${option.subtitle}"
                                    } else {
                                        option.label
                                    }
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            val sourceName = editedFileName.ifBlank { request.fileName }
                                            if (option.isAudioOnly) {
                                                editedFileName = DownloadMetadataUtils.ensureM4aFileName(sourceName)
                                                lastAutoName = DownloadMetadataUtils.ensureM4aFileName(lastAutoName)
                                            } else {
                                                editedFileName = DownloadMetadataUtils.ensureMp4FileName(sourceName)
                                                lastAutoName = DownloadMetadataUtils.ensureMp4FileName(lastAutoName)
                                            }
                                            selectedQualityId = option.id
                                            onSelectStreamOption(option.id)
                                        },
                                        leadingIcon = if (option.isAudioOnly) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.MusicNote,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        label = {
                                            Text(
                                                text = chipLabel,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = appTheme.primary.copy(alpha = 0.16f),
                                            selectedLabelColor = appTheme.primary
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("ask_download_quality_${option.id}")
                                    )
                                }
                            }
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
                                    .size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = securityVerdict.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = bannerColor
                                )
                                Text(
                                    text = securityVerdict.message,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = appTheme.onSurface
                                )
                            }
                        }
                    }
                }

                if (isLowStorage) {
                    val storageColor = Color(0xFFDC2626)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ask_download_low_storage_banner"),
                        shape = RoundedCornerShape(14.dp),
                        color = storageColor.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, storageColor.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "Low storage space",
                                tint = storageColor,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Not enough storage space",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = storageColor
                                )
                                Text(
                                    text = "Needs ${BrowserDownloadManager.formatBytes(request.contentLength)}, only ${BrowserDownloadManager.formatBytes(availableBytes)} free.",
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = appTheme.onSurface
                                )
                            }
                        }
                    }
                }

                // 4. Bottom row: Red pill Cancel (left) and Green/Amber pill Download (right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BouncyButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFDC2626),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ask_download_cancel_btn")
                    ) {
                        Text(
                            text = "Cancel",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    BouncyButton(
                        onClick = { onDownload(displayFileName) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDangerousDownload) Color(0xFFB45309) else Color(0xFF16A34A),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ask_download_confirm_btn")
                    ) {
                        Text(
                            text = if (isDangerousDownload) "Download Anyway" else "Download",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun resolveAskDownloadFileVisual(extension: String, fallbackTint: Color): Pair<ImageVector, Color> {
    val ext = extension.lowercase()
    return when {
        ext in DownloadCategory.IMAGES.extensions -> Icons.Filled.Image to Color(0xFF00897B)
        ext in DownloadCategory.VIDEO.extensions -> Icons.Filled.VideoFile to Color(0xFFE53935)
        ext in DownloadCategory.AUDIO.extensions -> Icons.Filled.AudioFile to Color(0xFF8E24AA)
        ext in DownloadCategory.PDF.extensions -> Icons.Filled.PictureAsPdf to Color(0xFFD32F2F)
        ext in DownloadCategory.APK.extensions -> Icons.Filled.Android to Color(0xFF2E7D32)
        ext in DownloadCategory.ZIP.extensions ||
            ext in DownloadCategory.RAR.extensions ||
            ext in DownloadCategory.TAR.extensions -> Icons.Filled.FolderZip to Color(0xFFF57C00)
        ext in DownloadCategory.PROGRAMS.extensions -> Icons.Filled.Terminal to Color(0xFF546E7A)
        ext in DownloadCategory.FONTS.extensions -> Icons.Filled.FontDownload to Color(0xFF5E35B1)
        ext in DownloadCategory.XML.extensions -> Icons.Filled.Code to Color(0xFF0288D1)
        ext in DownloadCategory.DOCS.extensions ||
            ext in DownloadCategory.TXT.extensions -> Icons.Filled.Description to Color(0xFF1976D2)
        else -> Icons.AutoMirrored.Filled.InsertDriveFile to fallbackTint
    }
}

internal fun formatAskDownloadFileType(extension: String): String {
    val ext = extension.trim().trimStart('.').lowercase(Locale.US)
    if (ext.isBlank()) return "File"
    val category = when {
        ext in DownloadCategory.VIDEO.extensions -> "Video"
        ext in DownloadCategory.IMAGES.extensions -> "Image"
        ext in DownloadCategory.AUDIO.extensions -> "Audio"
        ext in DownloadCategory.PDF.extensions -> "Document"
        ext in DownloadCategory.DOCS.extensions -> "Document"
        ext in DownloadCategory.TXT.extensions -> "Text"
        ext in DownloadCategory.APK.extensions -> "App"
        ext in DownloadCategory.ZIP.extensions ||
            ext in DownloadCategory.RAR.extensions ||
            ext in DownloadCategory.TAR.extensions -> "Archive"
        ext in DownloadCategory.PROGRAMS.extensions -> "Program"
        ext in DownloadCategory.FONTS.extensions -> "Font"
        ext in setOf("html", "htm", "xhtml", "mht", "mhtml") -> "Web"
        ext in DownloadCategory.XML.extensions -> "Data"
        else -> "File"
    }
    return "$category ($ext)"
}
