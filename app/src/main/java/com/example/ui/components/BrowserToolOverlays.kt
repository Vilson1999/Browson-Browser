package com.example.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalAppTheme
import com.example.webview.OfflinePageItem
import com.example.webview.ReaderArticle
import com.example.webview.ScreenshotResult
import com.example.webview.SystemWebViewEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ReaderPaperStyle(val label: String, val bg: Color, val fg: Color) {
    PAPER("Paper", Color(0xFFFAFAFA), Color(0xFF1E293B)),
    SEPIA("Sepia", Color(0xFFF5EEDB), Color(0xFF3E2E1E)),
    NIGHT("Night", Color(0xFF111827), Color(0xFFE2E8F0))
}

@Composable
fun ReaderModeOverlay(
    article: ReaderArticle,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var paperStyle by remember { mutableStateOf(ReaderPaperStyle.SEPIA) }
    var fontSizeSp by remember { mutableIntStateOf(17) }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("reader_mode_overlay"),
        color = paperStyle.bg
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReaderPaperStyle.entries.forEach { style ->
                        FilterChip(
                            selected = paperStyle == style,
                            onClick = { paperStyle = style },
                            label = { Text(style.label, fontSize = 11.sp) },
                            modifier = Modifier.testTag("reader_style_${style.name.lowercase()}")
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { fontSizeSp = (fontSizeSp - 2).coerceAtLeast(13) },
                        modifier = Modifier.size(48.dp).testTag("reader_font_decrease")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Decrease font size", tint = paperStyle.fg)
                    }
                    Text("${fontSizeSp}sp", fontSize = 12.sp, color = paperStyle.fg)
                    IconButton(
                        onClick = { fontSizeSp = (fontSizeSp + 2).coerceAtMost(26) },
                        modifier = Modifier.size(48.dp).testTag("reader_font_increase")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Increase font size", tint = paperStyle.fg)
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp).testTag("reader_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Exit Reader Mode", tint = paperStyle.fg)
                    }
                }
            }
            HorizontalDivider(color = paperStyle.fg.copy(alpha = 0.14f))
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = article.title,
                    fontSize = (fontSizeSp + 6).sp,
                    lineHeight = (fontSizeSp + 12).sp,
                    fontWeight = FontWeight.Bold,
                    color = paperStyle.fg
                )
                val metaParts = listOfNotNull(
                    article.siteName.takeIf { it.isNotBlank() },
                    article.byline.takeIf { it.isNotBlank() },
                    "${article.readMinutes} min read (${article.wordCount} words)"
                )
                Text(
                    text = metaParts.joinToString(" • "),
                    fontSize = 12.sp,
                    color = paperStyle.fg.copy(alpha = 0.68f)
                )
                HorizontalDivider(color = paperStyle.fg.copy(alpha = 0.14f))
                article.paragraphs.forEach { paragraph ->
                    Text(
                        text = paragraph,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp + 8).sp,
                        color = paperStyle.fg
                    )
                }
            }
        }
    }
}

@Composable
fun TextZoomBar(
    zoomPercent: Int,
    onZoomChange: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("text_zoom_bar"),
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 6.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Text Zoom: $zoomPercent%",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = appTheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onZoomChange(zoomPercent - 10) },
                        modifier = Modifier.size(48.dp).testTag("zoom_decrease_button")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Zoom out")
                    }
                    TextButton(
                        onClick = { onZoomChange(100) },
                        modifier = Modifier.testTag("zoom_reset_button")
                    ) {
                        Text("Reset")
                    }
                    IconButton(
                        onClick = { onZoomChange(zoomPercent + 10) },
                        modifier = Modifier.size(48.dp).testTag("zoom_increase_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Zoom in")
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp).testTag("zoom_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Zoom Bar")
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(75, 100, 125, 150, 175, 200).forEach { preset ->
                    FilterChip(
                        selected = zoomPercent == preset,
                        onClick = { onZoomChange(preset) },
                        label = { Text("$preset%", fontSize = 11.sp) },
                        modifier = Modifier.testTag("zoom_preset_$preset")
                    )
                }
            }
        }
    }
}

@Composable
fun ViewSourceDialog(
    url: String,
    htmlSource: String,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var filterQuery by remember { mutableStateOf("") }
    val filteredLines = remember(htmlSource, filterQuery) {
        val lines = htmlSource.lines()
        if (filterQuery.isBlank()) lines.take(400)
        else lines.filter { it.contains(filterQuery, ignoreCase = true) }.take(400)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .testTag("view_source_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("HTML Page Source", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            text = url,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(htmlSource))
                            Toast.makeText(context, "HTML source copied", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(48.dp).testTag("view_source_copy_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy HTML source")
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp).testTag("view_source_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Source Viewer")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text("Filter lines (tag, script, meta)...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("view_source_filter_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0F172A)
                ) {
                    LazyColumn(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                        items(filteredLines) { line ->
                            Text(
                                text = line,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = Color(0xFFE2E8F0)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TranslateLanguageDialog(
    currentUrl: String,
    onSelectLanguage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Translate, contentDescription = "Translate Page") },
        title = { Text("Translate Page", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Translate $currentUrl using Google Translate:",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                    items(SystemWebViewEngine.SUPPORTED_TRANSLATE_LANGUAGES) { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectLanguage(lang.code) }
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                                .testTag("translate_lang_${lang.code}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(lang.name, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(lang.code.uppercase(), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun CookiesPermissionsDialog(
    currentUrl: String,
    acceptCookies: Boolean,
    blockThirdPartyCookies: Boolean,
    onToggleAcceptCookies: (Boolean) -> Unit,
    onToggleBlockThirdPartyCookies: (Boolean) -> Unit,
    onClearAllCookies: () -> Unit,
    onDismiss: () -> Unit
) {
    var cookiePreview by remember(currentUrl) {
        mutableStateOf(SystemWebViewEngine.getCookiesForUrl(currentUrl))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Cookie, contentDescription = "Cookies Manager") },
        title = { Text("Cookies & Site Data", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Accept Cookies", fontSize = 14.sp)
                    Switch(
                        checked = acceptCookies,
                        onCheckedChange = onToggleAcceptCookies,
                        modifier = Modifier.testTag("cookie_accept_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Block 3rd-Party Cookies", fontSize = 14.sp)
                    Switch(
                        checked = blockThirdPartyCookies,
                        onCheckedChange = onToggleBlockThirdPartyCookies,
                        modifier = Modifier.testTag("cookie_third_party_switch")
                    )
                }
                HorizontalDivider()
                Text(
                    text = if (currentUrl.isBlank()) "No active site opened"
                    else if (cookiePreview.isBlank()) "No cookies stored for current URL"
                    else cookiePreview.take(350),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onClearAllCookies()
                    cookiePreview = ""
                },
                modifier = Modifier.testTag("cookie_clear_all_button")
            ) {
                Text("Clear All Cookies")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun OfflinePagesDialog(
    offlinePages: List<OfflinePageItem>,
    canSaveCurrentPage: Boolean,
    onSaveCurrentPage: () -> Unit,
    onOpenOfflinePage: (OfflinePageItem) -> Unit,
    onDeleteOfflinePage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Flight, contentDescription = "Offline Pages") },
        title = { Text("Offline Pages", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (canSaveCurrentPage) {
                    Button(
                        onClick = onSaveCurrentPage,
                        modifier = Modifier.fillMaxWidth().testTag("offline_save_current_button")
                    ) {
                        Text("Save Current Page Offline (.mht)")
                    }
                }
                if (offlinePages.isEmpty()) {
                    Text(
                        text = "No offline pages saved yet. Open any webpage and tap Save Current Page Offline.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(offlinePages, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenOfflinePage(item) }
                                    .testTag("offline_item_${item.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${formatter.format(Date(item.savedAt))} • ${(item.sizeBytes / 1024).coerceAtLeast(1)} KB",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteOfflinePage(item.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete offline page")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun QrScannerDialog(
    onLaunchExternalScanner: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var qrInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.QrCodeScanner, contentDescription = "QR Scanner") },
        title = { Text("QR Code & Link Opener", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onLaunchExternalScanner,
                    modifier = Modifier.fillMaxWidth().testTag("qr_launch_camera_scanner_button")
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Launch Device QR Scanner")
                }
                OutlinedTextField(
                    value = qrInput,
                    onValueChange = { qrInput = it },
                    label = { Text("Scanned QR link or search query") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("qr_manual_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (qrInput.isNotBlank()) {
                        onOpenUrl(qrInput)
                        onDismiss()
                    }
                },
                enabled = qrInput.isNotBlank(),
                modifier = Modifier.testTag("qr_open_link_button")
            ) {
                Text("Open")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ClearBrowsingDataDialog(
    onConfirmClear: (clearHistory: Boolean, clearCookies: Boolean, clearCache: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var clearHistory by remember { mutableStateOf(true) }
    var clearCookies by remember { mutableStateOf(true) }
    var clearCache by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear Data") },
        title = { Text("Clear Browsing Data", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { clearHistory = !clearHistory }
                ) {
                    Checkbox(checked = clearHistory, onCheckedChange = { clearHistory = it })
                    Text("Browsing History (Room DB)")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { clearCookies = !clearCookies }
                ) {
                    Checkbox(checked = clearCookies, onCheckedChange = { clearCookies = it })
                    Text("Cookies & Site Storage")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { clearCache = !clearCache }
                ) {
                    Checkbox(checked = clearCache, onCheckedChange = { clearCache = it })
                    Text("WebView Cache & Form Data")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmClear(clearHistory, clearCookies, clearCache) },
                enabled = clearHistory || clearCookies || clearCache,
                modifier = Modifier.testTag("clear_data_confirm_button")
            ) {
                Text("Clear Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ScreenshotPreviewDialog(
    result: ScreenshotResult,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Screenshot Captured", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(
                    bitmap = result.bitmap.asImageBitmap(),
                    contentDescription = "Captured webpage screenshot",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Text(
                    text = "Saved to: ${result.displayLocation}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            if (result.shareUri != null) {
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, result.shareUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Screenshot"))
                        onDismiss()
                    },
                    modifier = Modifier.testTag("screenshot_share_button")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun VoiceSearchFallbackDialog(
    onSearch: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Mic, contentDescription = "Voice Search") },
        title = { Text("Quick Web Search", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Speech recognizer service unavailable on this device. Enter your query below:",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search or type URL...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("voice_search_fallback_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (query.isNotBlank()) {
                        onSearch(query)
                        onDismiss()
                    }
                },
                enabled = query.isNotBlank()
            ) {
                Text("Search")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
