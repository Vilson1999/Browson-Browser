package com.example.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.HomeWallpaperItem
import com.example.data.HomeWallpaperStore
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.SettingsIconToggleRow
import com.example.ui.components.SettingsOptionCard
import com.example.ui.components.bouncyClickable
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun WallpaperSettingsFolderRow(
    uiState: BrowserUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val activeItem = uiState.activeHomeWallpaper
    val count = uiState.homeWallpapers.size
    val statusText = when {
        activeItem != null -> "Active: ${activeItem.displayName}"
        count > 0 -> "$count saved • ${stringResource(R.string.wallpaper_status_off)}"
        else -> stringResource(R.string.settings_wallpaper_desc)
    }

    val iconBg = if (activeItem != null) {
        Color(activeItem.dominantColorHex)
    } else {
        Color(0xFF0EA5E9).copy(alpha = 0.16f)
    }
    val iconTint = if (activeItem != null) {
        if (HomeWallpaperStore.isLightColor(activeItem.dominantColorHex)) Color(0xFF111827) else Color.White
    } else {
        Color(0xFF0EA5E9)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = appTheme.cardBg,
        border = BorderStroke(1.dp, appTheme.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .bouncyClickable(onClick = onClick)
            .testTag("appearance_wallpaper_folder_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Wallpaper,
                    contentDescription = stringResource(R.string.settings_wallpaper),
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_wallpaper),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = appTheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

internal fun LazyListScope.settingsWallpaperSubPage(
    uiState: BrowserUiState,
    onToggleWallpaperEnabled: (Boolean) -> Unit,
    onSelectWallpaper: (String?) -> Unit,
    onImportWallpaper: (Uri, (Result<HomeWallpaperItem>) -> Unit) -> Unit,
    onTogglePinWallpaper: (String) -> Unit,
    onDeleteWallpaper: (String) -> Unit
) {
    item(key = "wallpaper_controls_card") {
        WallpaperControlsCard(
            uiState = uiState,
            onToggleWallpaperEnabled = onToggleWallpaperEnabled,
            onImportWallpaper = onImportWallpaper
        )
    }

    item(key = "wallpaper_library_header") {
        val appTheme = LocalAppTheme.current
        val totalCount = uiState.homeWallpapers.size + HomeWallpaperStore.BUILT_IN_WALLPAPERS.size
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.wallpaper_saved_title),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = appTheme.onSurface
            )
            Text(
                text = "$totalCount",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = appTheme.onSurfaceVariant
            )
        }
    }

    // Combined 2-column grid: Default (None) + user saved photos (with 3-dot menu) + 10 prebuilt wallpapers (no 3-dot menu)
    val sortedWallpapers = HomeWallpaperStore.sortWallpapersWithPinnedFirst(uiState.homeWallpapers)
    val builtInWallpapers = HomeWallpaperStore.BUILT_IN_WALLPAPERS
    val gridEntries: List<HomeWallpaperItem?> = listOf(null) + sortedWallpapers + builtInWallpapers
    val rows = gridEntries.chunked(2)
    items(
        count = rows.size,
        key = { rowIndex -> "wp_row_" + rows[rowIndex].joinToString("_") { it?.id ?: "none" } }
    ) { rowIndex ->
        val row = rows[rowIndex]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            row.forEach { item ->
                if (item == null) {
                    val isNoneSelected = !uiState.homeWallpaperEnabled || uiState.selectedHomeWallpaperId == null
                    WallpaperNoneTile(
                        selected = isNoneSelected,
                        onClick = { onSelectWallpaper(null) },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    val isSelected = uiState.homeWallpaperEnabled && uiState.selectedHomeWallpaperId == item.id
                    val isBuiltIn = HomeWallpaperStore.isBuiltIn(item)
                    val pinnedMsg = stringResource(R.string.wallpaper_pinned_msg)
                    val unpinnedMsg = stringResource(R.string.wallpaper_unpinned_msg)
                    val removedMsg = stringResource(R.string.wallpaper_removed_msg)
                    WallpaperSavedTile(
                        item = item,
                        selected = isSelected,
                        showOptionsMenu = !isBuiltIn,
                        onSelect = { onSelectWallpaper(item.id) },
                        onTogglePin = {
                            val nextPinned = !item.isPinned
                            onTogglePinWallpaper(item.id)
                            AppNotificationBus.show(if (nextPinned) pinnedMsg else unpinnedMsg)
                        },
                        onDelete = {
                            onDeleteWallpaper(item.id)
                            AppNotificationBus.show(removedMsg)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (row.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WallpaperControlsCard(
    uiState: BrowserUiState,
    onToggleWallpaperEnabled: (Boolean) -> Unit,
    onImportWallpaper: (Uri, (Result<HomeWallpaperItem>) -> Unit) -> Unit
) {
    val appTheme = LocalAppTheme.current
    var isImporting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val addedMsg = stringResource(R.string.wallpaper_added_msg)
    val unsupportedMsg = stringResource(R.string.wallpaper_error_unsupported)

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImporting = true
        errorMessage = null
        onImportWallpaper(uri) { result ->
            isImporting = false
            result.onSuccess {
                AppNotificationBus.show(addedMsg)
            }.onFailure { err ->
                val message = err.message?.takeIf { it.isNotBlank() } ?: unsupportedMsg
                errorMessage = message
                AppNotificationBus.show(message, isError = true)
            }
        }
    }

    SettingsOptionCard {
        SettingsIconToggleRow(
            title = stringResource(R.string.wallpaper_enable_title),
            subtitle = null,
            checked = uiState.homeWallpaperEnabled && uiState.activeHomeWallpaper != null,
            onCheckedChange = { enabled ->
                onToggleWallpaperEnabled(enabled)
            },
            icon = Icons.Filled.Wallpaper,
            iconTint = Color(0xFF0EA5E9),
            modifier = Modifier.testTag("toggle_home_wallpaper_enabled")
        )
        HorizontalDivider(
            color = appTheme.cardBorder,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        BouncyButton(
            onClick = {
                errorMessage = null
                documentPickerLauncher.launch(HomeWallpaperStore.SUPPORTED_MIME_TYPES)
            },
            enabled = !isImporting,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = appTheme.primary,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("wallpaper_add_photo_btn")
        ) {
            if (isImporting) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.AddPhotoAlternate,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.wallpaper_add_photo),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        errorMessage?.let { msg ->
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFEF4444).copy(alpha = 0.12f),
                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wallpaper_import_error")
            ) {
                Text(
                    text = msg,
                    fontSize = 12.sp,
                    color = Color(0xFFDC2626),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun WallpaperEmptyStateCard() {
    val appTheme = LocalAppTheme.current
    SettingsOptionCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp, horizontal = 12.dp)
                .testTag("wallpaper_empty_state"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(appTheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Wallpaper,
                    contentDescription = null,
                    tint = appTheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.wallpaper_empty_title),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = appTheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.wallpaper_empty_desc),
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun WallpaperNoneTile(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = appTheme.cardBg,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) appTheme.primary else appTheme.cardBorder
        ),
        modifier = modifier
            .aspectRatio(0.76f)
            .clip(RoundedCornerShape(16.dp))
            .bouncyClickable(onClick = onClick)
            .testTag("wallpaper_tile_none")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(appTheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.HideImage,
                        contentDescription = stringResource(R.string.wallpaper_none_label),
                        tint = appTheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.wallpaper_none_label),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface
                )
                Text(
                    text = stringResource(R.string.wallpaper_none_desc),
                    fontSize = 11.sp,
                    color = appTheme.onSurfaceVariant
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(appTheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(R.string.wallpaper_selected_desc),
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WallpaperSavedTile(
    item: HomeWallpaperItem,
    selected: Boolean,
    showOptionsMenu: Boolean = true,
    onSelect: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appTheme = LocalAppTheme.current
    var showMenu by remember { mutableStateOf(false) }
    val initialThumbnail = remember(item.id, item.fileName) {
        HomeWallpaperStore.getCachedThumbnail(item, maxDimension = 420)
    }
    val thumbnail by produceState<Bitmap?>(initialValue = initialThumbnail, key1 = item.id, key2 = item.fileName) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                HomeWallpaperStore.loadWallpaperThumbnail(context, item, maxDimension = 420)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(item.dominantColorHex),
        border = BorderStroke(
            width = if (selected) 2.5.dp else 1.dp,
            color = if (selected) appTheme.primary else appTheme.cardBorder
        ),
        modifier = modifier
            .aspectRatio(0.76f)
            .clip(RoundedCornerShape(16.dp))
            .bouncyClickable(onClick = onSelect)
            .testTag("wallpaper_tile_${item.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            thumbnail?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Top-start pinned & selected status badges
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.isPinned) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.60f))
                            .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                            .testTag("wallpaper_pin_badge_${item.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = stringResource(R.string.wallpaper_pinned_desc),
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(appTheme.primary)
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = stringResource(R.string.wallpaper_selected_desc),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Top-end 3-dot overflow menu for user-added wallpapers only
            if (showOptionsMenu) {
                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    BouncyIconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("wallpaper_menu_${item.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.wallpaper_options_desc),
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.testTag("wallpaper_menu_popup_${item.id}")
                    ) {
                        BouncyDropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(
                                        if (item.isPinned) R.string.wallpaper_unpin else R.string.wallpaper_pin
                                    ),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.PushPin,
                                    contentDescription = null,
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                onTogglePin()
                            },
                            modifier = Modifier.testTag("wallpaper_menu_pin_${item.id}")
                        )
                        BouncyDropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_delete),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFFDC2626)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = Color(0xFFDC2626),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                onDelete()
                            },
                            modifier = Modifier.testTag("wallpaper_menu_delete_${item.id}")
                        )
                    }
                }
            }

            // Bottom label strip with dominant color dot
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(item.dominantColorHex))
                        .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = item.displayName,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
