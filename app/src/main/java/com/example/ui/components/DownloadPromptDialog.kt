package com.example.ui.components

import android.widget.Toast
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.downloads.BrowserDownloadManager
import com.example.model.PendingDownloadRequest
import com.example.ui.theme.LocalAppTheme
import java.util.Locale

private data class DownloadFileTypeVisual(
    val categoryLabel: String,
    val icon: ImageVector,
    val tintColor: Color,
    val badgeBgColor: Color
)

private fun resolveFileTypeVisual(
    fileName: String,
    mimeType: String?
): DownloadFileTypeVisual {
    val ext = fileName.substringAfterLast('.', "").trim().lowercase(Locale.US)
    val mime = mimeType?.lowercase(Locale.US).orEmpty()
    val upperExt = ext.takeIf { it.isNotBlank() }?.uppercase(Locale.US)

    return when {
        ext in listOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "flv", "m4v") ||
            mime.startsWith("video/") -> DownloadFileTypeVisual(
            categoryLabel = if (upperExt != null) "Video ($upperExt)" else "Video",
            icon = Icons.Filled.VideoFile,
            tintColor = Color(0xFFE53935),
            badgeBgColor = Color(0xFFE53935).copy(alpha = 0.14f)
        )
        ext in listOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "opus") ||
            mime.startsWith("audio/") -> DownloadFileTypeVisual(
            categoryLabel = if (upperExt != null) "Audio ($upperExt)" else "Audio",
            icon = Icons.Filled.AudioFile,
            tintColor = Color(0xFF8E24AA),
            badgeBgColor = Color(0xFF8E24AA).copy(alpha = 0.14f)
        )
        ext in listOf("zip", "rar", "tar", "gz", "7z", "bz2", "xz") ||
            mime.contains("zip") || mime.contains("rar") || mime.contains("tar") || mime.contains("compressed") ->
            DownloadFileTypeVisual(
                categoryLabel = if (upperExt != null) "Archive ($upperExt)" else "Archive",
                icon = Icons.Filled.FolderZip,
                tintColor = Color(0xFFF57C00),
                badgeBgColor = Color(0xFFF57C00).copy(alpha = 0.14f)
            )
        ext == "pdf" || mime == "application/pdf" -> DownloadFileTypeVisual(
            categoryLabel = "PDF Document",
            icon = Icons.Filled.PictureAsPdf,
            tintColor = Color(0xFFD32F2F),
            badgeBgColor = Color(0xFFD32F2F).copy(alpha = 0.14f)
        )
        ext in listOf("apk", "xapk", "apks") || mime == "application/vnd.android.package-archive" ->
            DownloadFileTypeVisual(
                categoryLabel = if (upperExt != null) "Android Package ($upperExt)" else "APK App",
                icon = Icons.Filled.Android,
                tintColor = Color(0xFF2E7D32),
                badgeBgColor = Color(0xFF2E7D32).copy(alpha = 0.14f)
            )
        ext in listOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "svg") ||
            mime.startsWith("image/") -> DownloadFileTypeVisual(
            categoryLabel = if (upperExt != null) "Image ($upperExt)" else "Image",
            icon = Icons.Filled.Image,
            tintColor = Color(0xFF00897B),
            badgeBgColor = Color(0xFF00897B).copy(alpha = 0.14f)
        )
        ext in listOf("txt", "xml", "json", "csv", "md", "log", "html", "doc", "docx") ||
            mime.startsWith("text/") -> DownloadFileTypeVisual(
            categoryLabel = if (upperExt != null) "Document ($upperExt)" else "Document",
            icon = Icons.Filled.Description,
            tintColor = Color(0xFF1976D2),
            badgeBgColor = Color(0xFF1976D2).copy(alpha = 0.14f)
        )
        else -> DownloadFileTypeVisual(
            categoryLabel = if (upperExt != null) "File ($upperExt)" else "Other File",
            icon = Icons.AutoMirrored.Filled.InsertDriveFile,
            tintColor = Color(0xFF546E7A),
            badgeBgColor = Color(0xFF546E7A).copy(alpha = 0.14f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadPromptDialog(
    request: PendingDownloadRequest,
    defaultWaitForWifi: Boolean,
    isWifiConnected: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (fileName: String, waitForWifi: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val appTheme = LocalAppTheme.current
    val sheetContainerColor = when {
        appTheme.isAmoled -> Color(0xFF08080A)
        appTheme.isDark -> Color(0xFF111827)
        else -> MaterialTheme.colorScheme.surface
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetContainerColor,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        DownloadPopupSheetContent(
            request = request,
            defaultWaitForWifi = defaultWaitForWifi,
            isWifiConnected = isWifiConnected,
            onDismiss = onDismiss,
            onConfirm = onConfirm
        )
    }
}

@Composable
fun DownloadPopupSheetContent(
    request: PendingDownloadRequest,
    defaultWaitForWifi: Boolean,
    isWifiConnected: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (fileName: String, waitForWifi: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var fileName by remember(request) { mutableStateOf(request.suggestedFileName) }
    var waitForWifi by remember(request, defaultWaitForWifi) { mutableStateOf(defaultWaitForWifi) }
    var urlCopied by remember(request) { mutableStateOf(false) }

    val typeVisual = remember(fileName, request.mimeType) {
        resolveFileTypeVisual(fileName, request.mimeType)
    }
    val sizeLabel = if (request.contentLength > 0L) {
        BrowserDownloadManager.formatBytes(request.contentLength)
    } else {
        "Unknown size"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp)
            .testTag("download_popup_dialog"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Top: Editable File Name
        OutlinedTextField(
            value = fileName,
            onValueChange = { fileName = it },
            label = { Text("File name") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.InsertDriveFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("download_popup_filename_input")
        )

        // 2. Below File Name: File Type with Icon (video, audio, zip, etc.) + File Size
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("download_popup_file_type_row"),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(typeVisual.badgeBgColor)
                            .testTag("download_popup_file_type_icon"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = typeVisual.icon,
                            contentDescription = typeVisual.categoryLabel,
                            tint = typeVisual.tintColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = typeVisual.categoryLabel,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("download_popup_file_type_text")
                        )
                        Text(
                            text = request.mimeType?.takeIf { it.isNotBlank() } ?: "Download file",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
                ) {
                    Text(
                        text = sizeLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("download_popup_file_size")
                    )
                }
            }
        }

        // 3. Below File Type: Download File URL (in one line) with Copy Icon
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("download_popup_url_row"),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = request.url,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("download_popup_url_text")
                )
                IconButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(request.url))
                        urlCopied = true
                        Toast.makeText(context, "Download link copied", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("download_popup_copy_url_btn")
                ) {
                    Icon(
                        imageVector = if (urlCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = "Copy download URL",
                        tint = if (urlCopied) Color(0xFF15803D) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Wait for Wi-Fi option
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { waitForWifi = !waitForWifi }
                .testTag("download_popup_wait_for_wifi_row"),
            shape = RoundedCornerShape(14.dp),
            color = if (waitForWifi) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (waitForWifi) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                }
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isWifiConnected || !waitForWifi) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                        contentDescription = "Wait for Wi-Fi",
                        tint = if (waitForWifi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Wait for Wi-Fi",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (waitForWifi) {
                                if (isWifiConnected) {
                                    "Wi-Fi connected • Will start on Wi-Fi only"
                                } else {
                                    "No Wi-Fi • Queued until Wi-Fi connects"
                                }
                            } else {
                                "Download now on any connection"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = waitForWifi,
                    onCheckedChange = { waitForWifi = it },
                    modifier = Modifier.testTag("download_popup_wait_for_wifi_switch")
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // 4. Bottom: Light Red Cancel Pill & Light Green Download Pill Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Light Red Cancel Pill
            Button(
                onClick = onDismiss,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFFDCDC),
                    contentColor = Color(0xFFB91C1C)
                ),
                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("download_popup_cancel_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Cancel download",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Cancel",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Light Green Download Pill
            Button(
                onClick = { onConfirm(fileName.trim(), waitForWifi) },
                enabled = fileName.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFDCFCE7),
                    contentColor = Color(0xFF15803D),
                    disabledContainerColor = Color(0xFFDCFCE7).copy(alpha = 0.5f),
                    disabledContentColor = Color(0xFF15803D).copy(alpha = 0.5f)
                ),
                border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("download_popup_confirm_btn")
            ) {
                Icon(
                    imageVector = if (waitForWifi && !isWifiConnected) Icons.Filled.Wifi else Icons.Filled.Download,
                    contentDescription = "Start download",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (waitForWifi && !isWifiConnected) "Queue for Wi-Fi" else "Download",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
