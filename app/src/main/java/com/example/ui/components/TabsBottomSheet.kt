package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BrowserTab
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TabsBottomSheet(
    tabs: List<BrowserTab>,
    incognitoTabs: List<BrowserTab>,
    isIncognitoMode: Boolean,
    activeTabId: String,
    showClosedTabPopup: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onToggleIncognito: (Boolean) -> Unit,
    onUndoCloseTab: () -> Unit,
    onDismissClosedTabPopup: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    tabPreviews: Map<String, Bitmap> = emptyMap()
) {
    val appTheme = LocalAppTheme.current
    val activeList = if (isIncognitoMode) incognitoTabs else tabs
    val listState = rememberLazyListState()
    var showTabMenu by remember { mutableStateOf(false) }

    val panelBgColor = appTheme.surface
    val panelBorderColor = appTheme.cardBorder
    val dragHandleColor = appTheme.onSurfaceVariant.copy(alpha = 0.35f)
    val pillContainerBg = appTheme.surfaceVariant
    val pillContainerBorder = appTheme.cardBorder
    val pillActiveBg = appTheme.primary.copy(alpha = 0.14f)
    val iconTintActive = appTheme.primary
    val iconTintInactive = appTheme.onSurfaceVariant
    val actionBtnTint = appTheme.onSurface

    LaunchedEffect(activeTabId, isIncognitoMode, activeList.size) {
        val selectedIndex = activeList.indexOfFirst { it.id == activeTabId }
        if (selectedIndex >= 0) listState.scrollToItem(selectedIndex)
    }

    LaunchedEffect(showClosedTabPopup) {
        if (showClosedTabPopup) {
            delay(3500)
            onDismissClosedTabPopup()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val panelHeight = (maxHeight * 0.42f).coerceAtLeast(280.dp)
        val cardWidth = if (maxWidth > 100.dp) (maxWidth - 36.dp) / 2.25f else 140.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
        )

        val panelShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(panelHeight)
                .align(Alignment.BottomCenter)
                .clip(panelShape)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount -> if (dragAmount > 20) onDismiss() }
                }
                .testTag("tabs_menu_panel"),
            color = panelBgColor,
            shape = panelShape,
            border = BorderStroke(1.dp, panelBorderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(top = 8.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp), contentAlignment = Alignment.Center) {
                        Box(modifier = Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(dragHandleColor))
                    }

                    val isSingleTab = activeList.size <= 1
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = if (isSingleTab) Alignment.Center else Alignment.CenterStart
                    ) {
                        LazyRow(
                            state = listState,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isSingleTab) Arrangement.Center else Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            items(activeList, key = { it.id }) { tab ->
                                TabPosterView(
                                    tab = tab,
                                    isSelected = tab.id == activeTabId,
                                    cardWidth = cardWidth,
                                    previewBitmap = tabPreviews[tab.id],
                                    onClick = { onSelectTab(tab.id) },
                                    onClose = { onCloseTab(tab.id) },
                                    modifier = Modifier.testTag("tab_poster_${tab.id}")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = panelBorderColor)

                    Row(
                        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(pillContainerBg)
                                .border(1.dp, pillContainerBorder, RoundedCornerShape(20.dp))
                                .padding(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (!isIncognitoMode) pillActiveBg else Color.Transparent)
                                    .clickable { onToggleIncognito(false) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Tab, contentDescription = "Normal Tabs", tint = if (!isIncognitoMode) iconTintActive else iconTintInactive, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(2.dp))
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (isIncognitoMode) pillActiveBg else Color.Transparent)
                                    .clickable { onToggleIncognito(true) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.VisibilityOff, contentDescription = "Incognito Tabs", tint = if (isIncognitoMode) Color(0xFF9333EA) else iconTintInactive, modifier = Modifier.size(18.dp))
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(appTheme.primary)
                                .clickable { onNewTab(isIncognitoMode) }
                                .testTag("tab_menu_add_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "New Tab", tint = Color.White, modifier = Modifier.size(26.dp))
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(pillContainerBg)
                                    .border(1.dp, pillContainerBorder, CircleShape)
                                    .clickable { onUndoCloseTab() }
                                    .testTag("tab_menu_undo_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo Closed Tab", tint = actionBtnTint, modifier = Modifier.size(19.dp))
                            }

                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(pillContainerBg)
                                        .border(1.dp, pillContainerBorder, CircleShape)
                                        .clickable { showTabMenu = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "Options", tint = actionBtnTint, modifier = Modifier.size(19.dp))
                                }
                                DropdownMenu(expanded = showTabMenu, onDismissRequest = { showTabMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("New Normal Tab") },
                                        onClick = { showTabMenu = false; onNewTab(false) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("New Incognito Tab") },
                                        onClick = { showTabMenu = false; onNewTab(true) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Close Current Tab") },
                                        onClick = { showTabMenu = false; onCloseTab(activeTabId) }
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showClosedTabPopup,
                    enter = fadeIn(tween(90)),
                    exit = fadeOut(tween(70)),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 66.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.inverseSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, panelBorderColor),
                        shadowElevation = 0.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Tab closed", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.inverseOnSurface)
                            Button(
                                onClick = onUndoCloseTab,
                                colors = ButtonDefaults.buttonColors(containerColor = appTheme.primary, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("Undo", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabPosterView(
    tab: BrowserTab,
    isSelected: Boolean,
    cardWidth: Dp,
    previewBitmap: Bitmap?,
    onClick: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val coroutineScope = rememberCoroutineScope()
    val offsetY = remember { Animatable(0f) }
    var isDismissed by remember { mutableStateOf(false) }
    if (isDismissed) return

    val faviconUrl = faviconForUrl(tab.url)
    val cardShape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .width(cardWidth)
            .fillMaxHeight()
            .graphicsLayer { translationY = offsetY.value }
            .pointerInput(tab.id) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        coroutineScope.launch {
                            if (offsetY.value < -80f) {
                                offsetY.animateTo(-400f, tween(130))
                                isDismissed = true
                                onClose()
                            } else {
                                offsetY.animateTo(0f, tween(90))
                            }
                        }
                    },
                    onDragCancel = { coroutineScope.launch { offsetY.animateTo(0f) } },
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount < 0 || offsetY.value < 0) coroutineScope.launch { offsetY.snapTo(offsetY.value + dragAmount) }
                    }
                )
            }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .clip(cardShape)
                .clickable(onClick = onClick),
            color = appTheme.surfaceVariant,
            shape = cardShape,
            border = BorderStroke(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) appTheme.primary else appTheme.cardBorder
            ),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        FaviconImage(
                            url = faviconUrl,
                            contentDescription = "${tab.title} Icon",
                            fallbackText = tab.title,
                            fallbackColor = Color.Transparent,
                            iconSize = 16.dp,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp)),
                            fallback = {
                                Icon(Icons.Filled.Language, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(15.dp))
                            }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val displayName = if (tab.isHome || tab.url.isBlank()) "New Tab" else extractDomain(tab.url).ifBlank { tab.title }
                        Text(displayName, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(appTheme.surface)
                            .clickable {
                                coroutineScope.launch {
                                    offsetY.animateTo(-400f, tween(130))
                                    isDismissed = true
                                    onClose()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Tab", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    if (tab.isHome || tab.url.isBlank()) {
                        HomeScreenPreview()
                    } else {
                        WebsitePreview(tab = tab, previewBitmap = previewBitmap)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeScreenPreview() {
    val appTheme = LocalAppTheme.current
    Column(
        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(appTheme.surface).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(appTheme.surfaceVariant)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(9.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Box(modifier = Modifier.fillMaxWidth(0.55f).height(3.dp).background(appTheme.onSurfaceVariant.copy(alpha = 0.35f), RoundedCornerShape(2.dp)))
        }
        listOf(
            listOf(0xFF4285F4, 0xFFFF0000, 0xFF2D3748, 0xFF181717, 0xFFFF4500),
            listOf(0xFF3DDC84, 0xFF0A9928, 0xFFFF6600, 0xFF6366F1, 0xFF06B6D4)
        ).forEach { palette ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                palette.forEach { Box(modifier = Modifier.size(13.dp).clip(RoundedCornerShape(4.dp)).background(Color(it))) }
            }
        }
    }
}

@Composable
private fun WebsitePreview(
    tab: BrowserTab,
    previewBitmap: Bitmap? = null
) {
    val appTheme = LocalAppTheme.current
    val domain = extractDomain(tab.url).ifBlank { tab.title }
    if (previewBitmap != null) {
        val imageBitmap = remember(previewBitmap) { previewBitmap.asImageBitmap() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(appTheme.surface)
                .testTag("tab_preview_page_${tab.id}")
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "${tab.title.ifBlank { domain }} page preview",
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                filterQuality = FilterQuality.Low,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("tab_preview_image_${tab.id}")
            )
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(appTheme.surface)
                .padding(8.dp)
                .testTag("tab_preview_page_${tab.id}"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                FaviconImage(
                    url = faviconForUrl(tab.url),
                    contentDescription = null,
                    fallbackText = tab.title,
                    fallbackColor = Color.Transparent,
                    iconSize = 24.dp,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)),
                    fallback = {
                        Icon(
                            Icons.Filled.Language,
                            contentDescription = null,
                            tint = appTheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = tab.title.ifEmpty { domain },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
