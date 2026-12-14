package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.bouncyClickable
import com.example.ui.theme.LocalAppTheme
import kotlin.math.roundToInt

@Composable
internal fun BrowserHeaderBar(
    currentDisplayUrl: String,
    isEditingUrl: Boolean,
    editedUrlText: String,
    isLoading: Boolean,
    showMenu: Boolean,
    showFindInPage: Boolean,
    findQuery: String,
    showZoomBar: Boolean,
    webZoomPercent: Int,
    clipboardPasteUrl: String?,
    adBlockEnabled: Boolean,
    dnsBlocksAds: Boolean,
    hasSiteBarColor: Boolean,
    isLightSiteBar: Boolean,
    barBg: Color,
    barPrimaryContentColor: Color,
    barSecondaryContentColor: Color,
    barAccentColor: Color,
    barBorder: Color,
    addressFocusRequester: FocusRequester,
    onShowProtectionDialog: () -> Unit,
    onEditedUrlChange: (String) -> Unit,
    onStartEditingUrl: () -> Unit,
    onClearEditingUrl: () -> Unit,
    onSubmitAddress: (String) -> Unit,
    onReloadOrStop: () -> Unit,
    onMenuExpandedChange: (Boolean) -> Unit,
    onSharePage: () -> Unit,
    onAddToBookmarks: () -> Unit,
    onAddToSpeedDial: () -> Unit,
    onOpenFindInPage: () -> Unit,
    onToggleZoomBar: () -> Unit,
    onSaveOffline: () -> Unit,
    onCopyLink: () -> Unit,
    onPasteAndGo: (String) -> Unit,
    onInsertClipPaste: (String) -> Unit,
    onFindQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onCloseFind: () -> Unit,
    onWebZoomChange: (Int) -> Unit,
    onOpenZoomSettings: () -> Unit,
    onCloseZoomBar: () -> Unit,
    modifier: Modifier = Modifier,
    onStartElementZapper: (() -> Unit)? = null,
    onOpenPageMedia: (() -> Unit)? = null
) {
    val appTheme = LocalAppTheme.current
    Column(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("classic_top_address_bar"),
            color = barBg,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isHttps = currentDisplayUrl.startsWith("https://")
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                hasSiteBarColor -> barPrimaryContentColor.copy(alpha = if (isLightSiteBar) 0.10f else 0.20f)
                                isHttps && (adBlockEnabled || dnsBlocksAds) -> Color(0xFF10B981).copy(alpha = 0.14f)
                                isHttps -> appTheme.primary.copy(alpha = 0.12f)
                                else -> Color(0xFFF59E0B).copy(alpha = 0.16f)
                            }
                        )
                        .clickable { onShowProtectionDialog() }
                        .testTag("webview_protection_shield")
                ) {
                    Icon(
                        imageVector = if (isHttps) Icons.Filled.Lock else Icons.Filled.LockOpen,
                        contentDescription = "Site Security, AdBlocker & DNS",
                        tint = when {
                            hasSiteBarColor && isHttps -> barPrimaryContentColor
                            hasSiteBarColor -> if (isLightSiteBar) Color(0xFFB45309) else Color(0xFFFDE68A)
                            isHttps -> Color(0xFF10B981)
                            else -> Color(0xFFD97706)
                        },
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (isEditingUrl) {
                    BasicTextField(
                        value = editedUrlText,
                        onValueChange = onEditedUrlChange,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(addressFocusRequester)
                            .testTag("browser_address_input"),
                        singleLine = true,
                        textStyle = TextStyle(color = barPrimaryContentColor, fontSize = 14.sp),
                        cursorBrush = SolidColor(barAccentColor),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = { onSubmitAddress(editedUrlText) },
                            onSearch = { onSubmitAddress(editedUrlText) },
                            onDone = { onSubmitAddress(editedUrlText) }
                        ),
                        decorationBox = { innerTextField ->
                            if (editedUrlText.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_hint),
                                    color = barSecondaryContentColor,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            innerTextField()
                        }
                    )
                    if (editedUrlText.isNotEmpty()) {
                        BouncyIconButton(
                            onClick = onClearEditingUrl,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("browser_address_clear_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear URL",
                                tint = barSecondaryContentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        BouncyIconButton(
                            onClick = { onSubmitAddress(editedUrlText) },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("browser_address_go_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Go to URL",
                                tint = barAccentColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onStartEditingUrl() }
                            .testTag("browser_address_display"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = currentDisplayUrl,
                            fontSize = 14.sp,
                            color = barPrimaryContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!isEditingUrl) {
                    BouncyIconButton(
                        onClick = onReloadOrStop,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                            contentDescription = if (isLoading) "Stop Loading" else "Reload Page",
                            tint = barSecondaryContentColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Box {
                    BouncyIconButton(
                        onClick = { onMenuExpandedChange(true) },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("browser_more_options_button")
                    ) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = "More Options",
                            tint = barSecondaryContentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { onMenuExpandedChange(false) },
                        modifier = Modifier.testTag("browser_options_dropdown")
                    ) {
                        BouncyDropdownMenuItem(
                            text = { Text("Share", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Share,
                                    contentDescription = "Share",
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onSharePage()
                            },
                            modifier = Modifier.testTag("menu_option_share")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text("Add to Bookmark", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Bookmark,
                                    contentDescription = "Bookmark",
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onAddToBookmarks()
                            },
                            modifier = Modifier.testTag("menu_option_add_bookmark")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text("Add to Speed Dial", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Speed,
                                    contentDescription = "Speed Dial",
                                    tint = Color(0xFFDC2626),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onAddToSpeedDial()
                            },
                            modifier = Modifier.testTag("menu_option_add_speed_dial")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text("Find in Page", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.FindInPage,
                                    contentDescription = "Find",
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onOpenFindInPage()
                            },
                            modifier = Modifier.testTag("menu_option_find_in_page")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text("Page Zoom", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.ZoomIn,
                                    contentDescription = "Webpage Zoom",
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onToggleZoomBar()
                            },
                            modifier = Modifier.testTag("menu_option_zoom")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text("Save Page Offline", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Download,
                                    contentDescription = "Save Page Offline",
                                    tint = Color(0xFF0D9488),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onSaveOffline()
                            },
                            modifier = Modifier.testTag("menu_option_save_offline")
                        )
                        if (onStartElementZapper != null) {
                            BouncyDropdownMenuItem(
                                text = { Text("Hide Page Element", fontSize = 14.sp) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.TouchApp,
                                        contentDescription = "Hide Page Element",
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    onMenuExpandedChange(false)
                                    onStartElementZapper()
                                },
                                modifier = Modifier.testTag("menu_option_element_zapper")
                            )
                        }
                        if (onOpenPageMedia != null) {
                            BouncyDropdownMenuItem(
                                text = { Text("Page Media & Videos", fontSize = 14.sp) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.VideoLibrary,
                                        contentDescription = "Page Media & Videos",
                                        tint = Color(0xFF7C3AED),
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    onMenuExpandedChange(false)
                                    onOpenPageMedia()
                                },
                                modifier = Modifier.testTag("menu_option_page_media")
                            )
                        }
                        BouncyDropdownMenuItem(
                            text = { Text("Copy Link", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onCopyLink()
                            },
                            modifier = Modifier.testTag("menu_option_copy_link")
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = barBorder)

        val clipPasteTarget = clipboardPasteUrl
        if (isEditingUrl && !clipPasteTarget.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("browser_paste_and_go_bar")
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = appTheme.searchBarBg,
                    border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .bouncyClickable(pressedScale = 0.96f) { onPasteAndGo(clipPasteTarget) }
                        .testTag("browser_paste_and_go_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentPaste,
                            contentDescription = "Paste and Go",
                            tint = barAccentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Paste & Go",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = barAccentColor
                        )
                        Text(
                            text = clipPasteTarget,
                            fontSize = 12.sp,
                            color = barSecondaryContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        BouncyIconButton(
                            onClick = { onInsertClipPaste(clipPasteTarget) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("browser_paste_insert_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NorthWest,
                                contentDescription = stringResource(R.string.action_paste_into_address_bar),
                                tint = barSecondaryContentColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = barBorder)
        }

        AnimatedVisibility(
            visible = showFindInPage,
            enter = appTheme.panelEnterTransition(160),
            exit = appTheme.panelExitTransition(120)
        ) {
            Column(modifier = Modifier.fillMaxWidth().background(barBg)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.FindInPage,
                        contentDescription = null,
                        tint = barAccentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    BasicTextField(
                        value = findQuery,
                        onValueChange = onFindQueryChange,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(color = barPrimaryContentColor, fontSize = 13.sp),
                        cursorBrush = SolidColor(barAccentColor),
                        decorationBox = { innerTextField ->
                            if (findQuery.isEmpty()) {
                                Text("Find in page...", fontSize = 13.sp, color = barSecondaryContentColor)
                            }
                            innerTextField()
                        }
                    )
                    BouncyIconButton(onClick = { onFindNext(false) }, modifier = Modifier.size(36.dp)) {
                        Text("▲", fontSize = 12.sp, color = barPrimaryContentColor)
                    }
                    BouncyIconButton(onClick = { onFindNext(true) }, modifier = Modifier.size(36.dp)) {
                        Text("▼", fontSize = 12.sp, color = barPrimaryContentColor)
                    }
                    BouncyIconButton(onClick = onCloseFind, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close Find",
                            tint = barSecondaryContentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = barBorder)
            }
        }

        AnimatedVisibility(
            visible = showZoomBar,
            enter = appTheme.panelEnterTransition(160),
            exit = appTheme.panelExitTransition(120)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barBg)
                    .testTag("browser_zoom_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.ZoomIn,
                        contentDescription = null,
                        tint = barAccentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        "Page Zoom",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = barPrimaryContentColor
                    )
                    Slider(
                        value = ((webZoomPercent / 5f).roundToInt() * 5).coerceIn(70, 150).toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(70, 150)
                            onWebZoomChange(snapped)
                        },
                        valueRange = 70f..150f,
                        steps = 15,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_zoom_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = barAccentColor,
                            activeTrackColor = barAccentColor,
                            inactiveTrackColor = barAccentColor.copy(alpha = 0.25f),
                            activeTickColor = Color.White.copy(alpha = 0.85f),
                            inactiveTickColor = barAccentColor.copy(alpha = 0.6f)
                        )
                    )
                    BouncyIconButton(
                        onClick = { onWebZoomChange(100) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("browser_zoom_reset_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Reset Page Zoom",
                            tint = if (webZoomPercent != 100) barAccentColor else barSecondaryContentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    BouncyIconButton(
                        onClick = onOpenZoomSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("browser_zoom_settings_btn")
                    ) {
                        Icon(
                            Icons.Filled.Tune,
                            contentDescription = "Zoom Settings",
                            tint = barSecondaryContentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    BouncyIconButton(
                        onClick = onCloseZoomBar,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("browser_zoom_close_btn")
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close Zoom Controls",
                            tint = barSecondaryContentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = barBorder)
            }
        }
    }
}
