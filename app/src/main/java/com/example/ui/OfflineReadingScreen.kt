package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.downloads.BrowserDownloadManager
import com.example.ui.theme.LocalAppTheme
import com.example.webview.OfflinePageItem
import com.example.webview.SystemWebViewEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineReadingScreen(
    pages: List<OfflinePageItem>,
    canSaveCurrentPage: Boolean,
    onSaveCurrentPage: () -> Unit,
    onOpenOfflinePage: (OfflinePageItem) -> Unit,
    onDeleteOfflinePage: (String) -> Unit,
    onClose: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    BackHandler { onClose() }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("offline_reading_screen"),
        containerColor = appTheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = appTheme.surface,
                    titleContentColor = appTheme.onSurface
                ),
                navigationIcon = {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("offline_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = appTheme.onSurface
                        )
                    }
                },
                title = {
                    Column {
                        Text("Reading List", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            text = "${pages.size} saved offline ${if (pages.size == 1) "page" else "pages"}",
                            fontSize = 12.sp,
                            color = appTheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (canSaveCurrentPage) {
                        IconButton(
                            onClick = onSaveCurrentPage,
                            modifier = Modifier.testTag("offline_save_current_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdd,
                                contentDescription = "Save current page offline",
                                tint = appTheme.primary
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (pages.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Flight,
                        contentDescription = null,
                        tint = appTheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "No Offline Pages Yet",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface
                    )
                    Text(
                        text = "Save articles or web pages to read them without an internet connection.",
                        fontSize = 13.sp,
                        color = appTheme.onSurfaceVariant
                    )
                    if (canSaveCurrentPage) {
                        Spacer(Modifier.height(4.dp))
                        Button(onClick = onSaveCurrentPage) {
                            Text("Save Current Page Offline")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(pages, key = { it.id }) { item ->
                    val domain = SystemWebViewEngine.extractCleanDomain(item.url)
                    val dateLabel = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                        .format(Date(item.savedAt))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = appTheme.surface,
                        border = BorderStroke(1.dp, appTheme.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenOfflinePage(item) }
                            .testTag("offline_item_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OpenInBrowser,
                                contentDescription = null,
                                tint = appTheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title.ifBlank { domain },
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = appTheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$domain • ${BrowserDownloadManager.formatBytes(item.sizeBytes)} • $dateLabel",
                                    fontSize = 12.sp,
                                    color = appTheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onDeleteOfflinePage(item.id) },
                                modifier = Modifier.testTag("offline_delete_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete offline page",
                                    tint = appTheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
