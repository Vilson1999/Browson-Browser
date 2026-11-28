package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalAppTheme
import com.example.webview.WebViewOptimizationProfile

data class WebLongPressTarget(
    val pageUrl: String,
    val pageTitle: String,
    val linkUrl: String? = null,
    val imageUrl: String? = null,
    val selectedText: String? = null,
    val hitType: Int = 0
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WebContextMenuSheet(
    target: WebLongPressTarget,
    desktopMode: Boolean,
    readerModeActive: Boolean,
    webViewProfile: WebViewOptimizationProfile,
    onDismiss: () -> Unit,
    onOpenInNewTab: (url: String, isIncognito: Boolean) -> Unit,
    onCopyText: (label: String, value: String) -> Unit,
    onShareUrl: (title: String?, url: String) -> Unit,
    onDownloadUrl: (url: String, suggestedExt: String) -> Unit,
    onSearchSelectedText: (query: String) -> Unit,
    onReloadPage: () -> Unit,
    onAddBookmark: () -> Unit,
    onAddSpeedDial: () -> Unit,
    onToggleDesktop: () -> Unit,
    onToggleReader: () -> Unit,
    onFindInPage: () -> Unit,
    onOpenProtectionAndProfile: () -> Unit,
    onSaveOfflinePage: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val linkUrl = target.linkUrl?.takeIf { it.isNotBlank() }
    val imageUrl = target.imageUrl?.takeIf { it.isNotBlank() }
    val selectedText = target.selectedText?.trim()?.takeIf { it.isNotEmpty() }
    val primaryHeaderUrl = linkUrl ?: imageUrl ?: target.pageUrl
    val headerTitle = when {
        linkUrl != null -> extractDomain(linkUrl).ifBlank { linkUrl }
        imageUrl != null -> extractDomain(imageUrl).ifBlank { "Image" }
        target.pageTitle.isNotBlank() -> target.pageTitle
        else -> extractDomain(target.pageUrl).ifBlank { stringResource(R.string.webview_context_menu_title) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = appTheme.cardBg,
        modifier = Modifier.testTag("web_long_press_menu")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = appTheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when {
                                    linkUrl != null -> Icons.Filled.Link
                                    imageUrl != null -> Icons.Filled.Image
                                    else -> Icons.Filled.Language
                                },
                                contentDescription = null,
                                tint = appTheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headerTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (primaryHeaderUrl.isNotBlank()) {
                            Text(
                                text = primaryHeaderUrl,
                                fontSize = 11.sp,
                                color = appTheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("context_menu_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.dialog_cancel),
                        tint = appTheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = appTheme.cardBorder)
            Spacer(modifier = Modifier.height(8.dp))

            if (linkUrl != null) {
                SectionLabel("Link Actions", appTheme.primary)
                ContextActionRow(
                    icon = Icons.Filled.OpenInNew,
                    label = stringResource(R.string.context_open_new_tab),
                    testTag = "context_open_new_tab",
                    onClick = { onDismiss(); onOpenInNewTab(linkUrl, false) }
                )
                ContextActionRow(
                    icon = Icons.Filled.VisibilityOff,
                    label = stringResource(R.string.context_open_incognito),
                    testTag = "context_open_incognito_tab",
                    onClick = { onDismiss(); onOpenInNewTab(linkUrl, true) }
                )
                ContextActionRow(
                    icon = Icons.Filled.ContentCopy,
                    label = stringResource(R.string.context_copy_link),
                    testTag = "context_copy_link",
                    onClick = { onDismiss(); onCopyText("Link copied", linkUrl) }
                )
                ContextActionRow(
                    icon = Icons.Filled.Share,
                    label = stringResource(R.string.context_share_link),
                    testTag = "context_share_link",
                    onClick = { onDismiss(); onShareUrl(target.pageTitle, linkUrl) }
                )
                ContextActionRow(
                    icon = Icons.Filled.Download,
                    label = stringResource(R.string.context_download_link),
                    testTag = "context_download_link",
                    onClick = { onDismiss(); onDownloadUrl(linkUrl, "html") }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = appTheme.cardBorder)
            }

            if (imageUrl != null) {
                SectionLabel("Image Actions", appTheme.primary)
                ContextActionRow(
                    icon = Icons.Filled.OpenInNew,
                    label = "Open Image in New Tab",
                    testTag = "context_open_image_new_tab",
                    onClick = { onDismiss(); onOpenInNewTab(imageUrl, false) }
                )
                ContextActionRow(
                    icon = Icons.Filled.Download,
                    label = stringResource(R.string.context_download_image),
                    testTag = "context_download_image",
                    onClick = { onDismiss(); onDownloadUrl(imageUrl, "jpg") }
                )
                ContextActionRow(
                    icon = Icons.Filled.ContentCopy,
                    label = stringResource(R.string.context_copy_image_url),
                    testTag = "context_copy_image_url",
                    onClick = { onDismiss(); onCopyText("Image URL copied", imageUrl) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = appTheme.cardBorder)
            }

            if (selectedText != null) {
                SectionLabel("Selected Text", appTheme.primary)
                ContextActionRow(
                    icon = Icons.Filled.Search,
                    label = "Search \"${selectedText.take(28)}\"",
                    testTag = "context_search_selected",
                    onClick = { onDismiss(); onSearchSelectedText(selectedText) }
                )
                ContextActionRow(
                    icon = Icons.Filled.ContentCopy,
                    label = "Copy Selected Text",
                    testTag = "context_copy_selected",
                    onClick = { onDismiss(); onCopyText("Text copied", selectedText) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = appTheme.cardBorder)
            }

            SectionLabel("Page Actions & WebView", appTheme.primary)

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickContextChip(
                    icon = Icons.Filled.Refresh,
                    label = "Reload",
                    testTag = "context_page_reload",
                    onClick = { onDismiss(); onReloadPage() }
                )
                QuickContextChip(
                    icon = Icons.Filled.OpenInNew,
                    label = "New Tab",
                    testTag = "context_page_new_tab",
                    onClick = { onDismiss(); onOpenInNewTab(target.pageUrl, false) }
                )
                QuickContextChip(
                    icon = Icons.Filled.VisibilityOff,
                    label = "Incognito",
                    testTag = "context_page_incognito",
                    onClick = { onDismiss(); onOpenInNewTab(target.pageUrl, true) }
                )
                QuickContextChip(
                    icon = Icons.Filled.DesktopWindows,
                    label = if (desktopMode) "Mobile Site" else "Desktop Site",
                    active = desktopMode,
                    testTag = "context_page_desktop",
                    onClick = { onDismiss(); onToggleDesktop() }
                )
                QuickContextChip(
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    label = "Reader",
                    active = readerModeActive,
                    testTag = "context_page_reader",
                    onClick = { onDismiss(); onToggleReader() }
                )
                QuickContextChip(
                    icon = Icons.Filled.FindInPage,
                    label = "Find",
                    testTag = "context_page_find",
                    onClick = { onDismiss(); onFindInPage() }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            ContextActionRow(
                icon = Icons.Filled.Shield,
                label = "WebView Engine (${webViewProfile.label}) • AdBlock & DNS",
                testTag = "context_page_protection",
                onClick = { onDismiss(); onOpenProtectionAndProfile() }
            )
            ContextActionRow(
                icon = Icons.Filled.BookmarkAdd,
                label = "Add Page to Bookmarks",
                testTag = "context_page_bookmark",
                onClick = { onDismiss(); onAddBookmark() }
            )
            ContextActionRow(
                icon = Icons.Filled.AddToHomeScreen,
                label = "Add Page to Speed Dial",
                testTag = "context_page_speed_dial",
                onClick = { onDismiss(); onAddSpeedDial() }
            )
            ContextActionRow(
                icon = Icons.Filled.SaveAlt,
                label = stringResource(R.string.context_save_offline),
                testTag = "context_page_save_offline",
                onClick = { onDismiss(); onSaveOfflinePage() }
            )
            ContextActionRow(
                icon = Icons.Filled.ContentCopy,
                label = "Copy Page URL",
                testTag = "context_page_copy_url",
                onClick = { onDismiss(); onCopyText("URL copied", target.pageUrl) }
            )
            ContextActionRow(
                icon = Icons.Filled.Share,
                label = "Share Page",
                testTag = "context_page_share",
                onClick = { onDismiss(); onShareUrl(target.pageTitle, target.pageUrl) }
            )

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String, color: Color) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
    )
}

@Composable
private fun ContextActionRow(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = appTheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = appTheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickContextChip(
    icon: ImageVector,
    label: String,
    testTag: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (active) appTheme.primary.copy(alpha = 0.16f) else appTheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, if (active) appTheme.primary else appTheme.cardBorder),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) appTheme.primary else appTheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (active) appTheme.primary else appTheme.onSurface
            )
        }
    }
}
