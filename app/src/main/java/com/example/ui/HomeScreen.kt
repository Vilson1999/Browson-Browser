package com.example.ui

import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.model.AnimationType
import com.example.model.BookmarkItem
import com.example.model.HistoryItem
import com.example.model.HomeFolderSection
import com.example.model.HomeGridEntry
import com.example.model.HomeIconFolder
import com.example.model.SpeedDialItem
import com.example.model.applyCustomItemOrder
import com.example.model.buildHomeGridEntries
import com.example.model.buildUniqueRecentSiteItems
import com.example.ui.components.BookmarkSection
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BrowsonDropdownMenu
import com.example.ui.components.BrowsonDropdownMenu
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.DragHoverZone
import com.example.ui.components.FaviconImage
import com.example.ui.components.FloatingHomeDragOverlay
import com.example.ui.components.HomeContextMenuItemPadding
import com.example.ui.components.HomeContextMenuModifier
import com.example.ui.components.HomeFolderPopupDialog
import com.example.ui.components.HomeFolderTile
import com.example.ui.components.HomeGridDragState
import com.example.ui.components.HomeGridSlotDropWrapper
import com.example.ui.components.HomeUrlIconSuggestionsRow
import com.example.ui.components.IncognitoHomeWallpaper
import com.example.ui.components.incognitoHomeDominantColorArgb
import com.example.ui.components.RecentSearchesDropdown
import com.example.ui.components.SearchSuggestionsDropdown
import com.example.ui.components.SpeedDialSection
import com.example.ui.components.buildHomeUrlIconSuggestions
import com.example.ui.components.TopAddressBar
import com.example.ui.components.HomeGridRowMetrics
import com.example.ui.components.adaptiveHomeGridColumns
import com.example.ui.components.adaptiveMaxContentWidth
import com.example.ui.components.bouncyClickable
import com.example.ui.components.computeHomeGridRowMetrics
import com.example.ui.components.computeWindowWidthClass
import com.example.ui.components.extractClipboardNavigableUrl
import com.example.ui.components.extractDomain
import com.example.ui.components.faviconForUrl
import com.example.ui.components.homeIconGrabDropGesture
import com.example.ui.components.rememberBouncyClickAnimation
import com.example.ui.components.rememberHomeGridDragState
import com.example.ui.components.toTileVisual
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.frostedSurface
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import com.example.ui.components.computeHomeDragAutoScrollSpeedPxPerSec
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    searchQuery: String,
    speedDials: List<SpeedDialItem>,
    bookmarks: List<BookmarkItem>,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onSpeedDialClick: (SpeedDialItem) -> Unit,
    onEditSpeedDial: (SpeedDialItem) -> Unit,
    onRemoveSpeedDial: (String) -> Unit,
    onBookmarkClick: (BookmarkItem) -> Unit,
    onEditBookmark: (BookmarkItem) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    recentHistory: List<HistoryItem> = emptyList(),
    onHistoryItemClick: (HistoryItem) -> Unit = {},
    onOpenHistory: () -> Unit = {},
    showSpeedDials: Boolean = true,
    showBookmarks: Boolean = true,
    showRecent: Boolean = true,
    searchSuggestions: List<String> = emptyList(),
    searchSuggestionsEnabled: Boolean = true,
    onClearSuggestions: () -> Unit = {},
    recentSearches: List<String> = emptyList(),
    onRemoveRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    speedDialFolders: List<HomeIconFolder> = emptyList(),
    bookmarkFoldersOnHome: List<HomeIconFolder> = emptyList(),
    recentFolders: List<HomeIconFolder> = emptyList(),
    homeBookmarkOrder: List<String> = emptyList(),
    homeRecentOrder: List<String> = emptyList(),
    onMergeSpeedDialsToFolder: (sourceId: String, targetId: String) -> Unit = { _, _ -> },
    onMergeBookmarksToFolder: (sourceId: String, targetId: String) -> Unit = { _, _ -> },
    onMergeRecentToFolder: (sourceUrl: String, targetUrl: String) -> Unit = { _, _ -> },
    onReorderSpeedDial: (sourceKey: String, targetKey: String, placeAfter: Boolean) -> Unit = { _, _, _ -> },
    onReorderHomeBookmark: (sourceKey: String, targetKey: String, placeAfter: Boolean) -> Unit = { _, _, _ -> },
    onReorderRecent: (sourceKey: String, targetKey: String, placeAfter: Boolean) -> Unit = { _, _, _ -> },
    onRenameHomeFolder: (folderId: String, section: HomeFolderSection, newName: String) -> Unit = { _, _, _ -> },
    onRemoveFromHomeFolder: (folderId: String, itemId: String, section: HomeFolderSection) -> Unit = { _, _, _ -> },
    onUngroupHomeFolder: (folderId: String, section: HomeFolderSection) -> Unit = { _, _ -> },
    onRemoveHomeFolder: ((folderId: String, section: HomeFolderSection) -> Unit)? = null,
    onQrScanClick: (() -> Unit)? = null,
    onVoiceSearchClick: (() -> Unit)? = null,
    showStatusBarSpacer: Boolean = true,
    onAddSpeedDialToBookmark: ((SpeedDialItem) -> Unit)? = null,
    onAddBookmarkToSpeedDial: ((BookmarkItem) -> Unit)? = null,
    onCopySpeedDialFolderToBookmark: ((HomeIconFolder) -> Unit)? = null,
    onCopyBookmarkFolderToSpeedDial: ((HomeIconFolder) -> Unit)? = null,
    onAddRecentToSpeedDial: ((HistoryItem) -> Unit)? = null,
    onAddRecentToBookmark: ((HistoryItem) -> Unit)? = null,
    onDeleteRecentItem: ((HistoryItem) -> Unit)? = null,
    selectedPillType: Int = 0,
    onSelectPillType: (Int) -> Unit = {},
    isActive: Boolean = true,
    wallpaperBitmap: Bitmap? = null,
    wallpaperDominantColorArgb: Int? = null,
    hasFullscreenWallpaper: Boolean = false,
    isIncognito: Boolean = false,
    addressBarMorphOutProgress: Float = 0f,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val isMaterialUi = appTheme.isMaterialDesignUi
    val effectiveIsIncognito = isIncognito || appTheme.isIncognito
    val hasAnyWallpaper = hasFullscreenWallpaper || wallpaperBitmap != null || effectiveIsIncognito
    val wallpaperOverlayAlpha = HOME_ICON_TILE_BG_ALPHA
    val homeBgModifier = if (hasAnyWallpaper) {
        Modifier.background(Color.Transparent)
    } else {
        appTheme.uiGradientBrush?.let { Modifier.background(it) } ?: Modifier.background(appTheme.background)
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val clipboardManager = LocalClipboardManager.current
    var isAddressBarFocused by remember { mutableStateOf(false) }
    var clipboardUrlHint by remember { mutableStateOf<String?>(null) }
    val density = LocalDensity.current
    var isDraggingHomeIcon by remember { mutableStateOf(false) }
    var activeDragState by remember { mutableStateOf<HomeGridDragState?>(null) }
    var openedFolderRef by remember { mutableStateOf<Pair<HomeFolderSection, String>?>(null) }
    var homeRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var homeOverlayRootOrigin by remember { mutableStateOf(Offset.Zero) }
    var homeAddressBarBounds by remember { mutableStateOf<Rect?>(null) }
    var homeAddressBarBottomRootY by remember { mutableStateOf<Float?>(null) }
    var homePillBarBounds by remember { mutableStateOf<Rect?>(null) }
    var homePagerBounds by remember { mutableStateOf<Rect?>(null) }
    var homePasteHintBounds by remember { mutableStateOf<Rect?>(null) }
    var homeRecentSearchesBounds by remember { mutableStateOf<Rect?>(null) }
    var homeSuggestionsBounds by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(isActive) {
        if (!isActive) {
            isAddressBarFocused = false
            openedFolderRef = null
            activeDragState = null
            isDraggingHomeIcon = false
            focusManager.clearFocus(force = true)
        }
    }

    LaunchedEffect(isAddressBarFocused) {
        clipboardUrlHint = if (isAddressBarFocused) {
            extractClipboardNavigableUrl(clipboardManager.getText()?.text)
        } else {
            homePasteHintBounds = null
            homeRecentSearchesBounds = null
            homeSuggestionsBounds = null
            keyboardController?.hide()
            null
        }
    }

    val pages = remember(showSpeedDials, showBookmarks, showRecent) {
        buildList {
            if (showSpeedDials) add(0)
            if (showBookmarks) add(1)
            if (showRecent) add(2)
        }
    }
    val coroutineScope = rememberCoroutineScope()

    val isDarkForSuggestions = appTheme.isDark || appTheme.isAmoled
    val urlIconSuggestions = remember(searchQuery, speedDials, bookmarks, recentHistory, isDarkForSuggestions) {
        buildHomeUrlIconSuggestions(
            query = searchQuery,
            speedDials = speedDials,
            bookmarks = bookmarks,
            recentHistory = recentHistory,
            isDark = isDarkForSuggestions
        )
    }
    val visibleSuggestions = if (searchSuggestionsEnabled && searchQuery.isNotBlank()) searchSuggestions else emptyList()
    val showRecentSearchesList = isAddressBarFocused && searchQuery.isBlank() && recentSearches.isNotEmpty()
    BackHandler(enabled = isActive && (visibleSuggestions.isNotEmpty() || urlIconSuggestions.isNotEmpty() || showRecentSearchesList || isAddressBarFocused)) {
        if (visibleSuggestions.isNotEmpty()) {
            onClearSuggestions()
        }
        if (isAddressBarFocused) {
            isAddressBarFocused = false
            focusManager.clearFocus()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { homeOverlayRootOrigin = it.positionInRoot() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(homeBgModifier)
                .onGloballyPositioned { homeRootCoords = it }
            .pointerInput(isAddressBarFocused) {
                if (isAddressBarFocused) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (down != null) {
                                val touchInWindow = homeRootCoords?.localToWindow(down.position)
                                val insideAddress = homeAddressBarBounds != null && touchInWindow != null && homeAddressBarBounds!!.contains(touchInWindow)
                                val insidePaste = homePasteHintBounds != null && touchInWindow != null && homePasteHintBounds!!.contains(touchInWindow)
                                val insideRecent = homeRecentSearchesBounds != null && touchInWindow != null && homeRecentSearchesBounds!!.contains(touchInWindow)
                                val insideSuggestions = homeSuggestionsBounds != null && touchInWindow != null && homeSuggestionsBounds!!.contains(touchInWindow)
                                if (!insideAddress && !insidePaste && !insideRecent && !insideSuggestions) {
                                    isAddressBarFocused = false
                                    onClearSuggestions()
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                }
                            }
                        }
                    }
                }
            }
    ) {
        if (showStatusBarSpacer) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(
                        when {
                            effectiveIsIncognito -> appTheme.topBarBg
                            wallpaperDominantColorArgb != null -> Color(wallpaperDominantColorArgb).copy(alpha = 0.10f)
                            hasFullscreenWallpaper -> appTheme.topBarBg.copy(alpha = 0.10f)
                            appTheme.uiGradientBrush != null -> Color.Transparent
                            else -> appTheme.background
                        }
                    )
            )
        }

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
            if (!hasFullscreenWallpaper && effectiveIsIncognito) {
                IncognitoHomeWallpaper(
                    isDark = appTheme.isDark || appTheme.isAmoled,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (!hasFullscreenWallpaper && wallpaperBitmap != null) {
                Image(
                    bitmap = wallpaperBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("home_screen_wallpaper_image")
                )
            }
            val widthClass = computeWindowWidthClass(maxWidth)
            val contentMaxWidth = adaptiveMaxContentWidth(widthClass, compactFallback = maxWidth)
            val gridColumns = adaptiveHomeGridColumns(widthClass)

            Column(
                modifier = Modifier
                    .widthIn(max = contentMaxWidth)
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                val addressBarShape = RoundedCornerShape(999.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val p = addressBarMorphOutProgress.coerceIn(0f, 1f)
                            alpha = (1f - p * 2.4f).coerceIn(0f, 1f)
                        }
                ) {
                    HomePillBlurBackdrop(
                        color = appTheme.searchBarBg.copy(alpha = 1f),
                        shape = addressBarShape,
                        modifier = Modifier.matchParentSize()
                    )
                    TopAddressBar(
                        query = searchQuery,
                        onQueryChange = {
                            onSearchQueryChange(it)
                            if (it.isBlank()) onClearSuggestions()
                        },
                        onSubmit = {
                            isAddressBarFocused = false
                            focusManager.clearFocus()
                            onClearSuggestions()
                            onSearchSubmit(it)
                        },
                        onFocusChange = { focused ->
                            isAddressBarFocused = focused
                            clipboardUrlHint = if (focused) {
                                extractClipboardNavigableUrl(clipboardManager.getText()?.text)
                            } else {
                                null
                            }
                        },
                        onQrScanClick = onQrScanClick,
                        onVoiceSearchClick = onVoiceSearchClick,
                        backgroundAlpha = 1f,
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                homeAddressBarBounds = coords.boundsInWindow()
                                homeAddressBarBottomRootY = coords.boundsInRoot().bottom
                            }
                            .testTag("home_top_address_bar")
                    )
                }

                val clipHint = clipboardUrlHint
                if (isAddressBarFocused && !clipHint.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = appTheme.searchBarBg,
                        border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .bouncyClickable(pressedScale = 0.96f) {
                                isAddressBarFocused = false
                                focusManager.clearFocus()
                                onClearSuggestions()
                                onSearchSubmit(clipHint)
                            }
                            .onGloballyPositioned { coords ->
                                homePasteHintBounds = coords.boundsInWindow()
                            }
                            .testTag("home_paste_and_go_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = "Copied link",
                                tint = appTheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = clipHint,
                                fontSize = 12.sp,
                                color = appTheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            BouncyIconButton(
                                onClick = { onSearchQueryChange(clipHint) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("home_paste_insert_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NorthWest,
                                    contentDescription = stringResource(R.string.action_paste_into_address_bar),
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    if (pages.isNotEmpty()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Spacer(modifier = Modifier.height(8.dp))

                            key(pages) {
                                val initialPageIndex = remember(pages) {
                                    pages.indexOf(selectedPillType).coerceAtLeast(0)
                                }
                                val pagerState = rememberPagerState(initialPage = initialPageIndex, pageCount = { pages.size })

                                LaunchedEffect(pagerState.settledPage, pages) {
                                    pages.getOrNull(pagerState.settledPage)?.let { settledType ->
                                        if (settledType != selectedPillType) {
                                            onSelectPillType(settledType)
                                        }
                                    }
                                }

                                LaunchedEffect(pages) {
                                    activeDragState = null
                                    isDraggingHomeIcon = false
                                    if (pages.size <= 1) {
                                        homePillBarBounds = null
                                    }
                                }

                                if (pages.size > 1) {
                                    HomeThreePillMenuBar(
                                        pages = pages,
                                        selectedIndex = pagerState.currentPage,
                                        onSelectIndex = { idx ->
                                            pages.getOrNull(idx)?.let { onSelectPillType(it) }
                                            coroutineScope.launch {
                                                if (!appTheme.isAnimationEnabled) {
                                                    pagerState.scrollToPage(idx)
                                                } else {
                                                    pagerState.animateScrollToPage(
                                                        page = idx,
                                                        animationSpec = appTheme.motionSpec(
                                                            baseMs = 260,
                                                            dampingRatio = 0.72f,
                                                            baseStiffness = 400f
                                                        )
                                                    )
                                                }
                                            }
                                        },
                                        isDark = appTheme.isDark || appTheme.isAmoled,
                                        modifier = Modifier.onGloballyPositioned { coords ->
                                            homePillBarBounds = coords.boundsInRoot()
                                        }
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))
                                }

                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                ) {
                                    val gridTopPadding = if (isMaterialUi) 12.dp else 2.dp
                                    val gridContainerWidth = if (isMaterialUi) {
                                        (maxWidth - 20.dp).coerceAtLeast(0.dp)
                                    } else {
                                        (maxWidth - 4.dp).coerceAtLeast(0.dp)
                                    }
                                    val rowMetrics = computeHomeGridRowMetrics(
                                        viewportHeight = maxHeight,
                                        topPadding = gridTopPadding,
                                        columns = gridColumns,
                                        containerWidth = gridContainerWidth,
                                        fontScale = density.fontScale
                                    )

                                    HorizontalPager(
                                        state = pagerState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .onGloballyPositioned { coords ->
                                                homePagerBounds = coords.boundsInRoot()
                                            },
                                        userScrollEnabled = pages.size > 1 && !isDraggingHomeIcon,
                                        beyondViewportPageCount = 1
                                    ) { pageIdx ->
                                    val pageType = pages.getOrNull(pageIdx) ?: return@HorizontalPager
                                    val pageScrollState = rememberScrollState()
                                    val pageDragState = remember(pageType) { HomeGridDragState() }
                                    val onPageDragActiveChange: (Boolean) -> Unit = { active ->
                                        isDraggingHomeIcon = active
                                        if (active) {
                                            activeDragState = pageDragState
                                        } else if (activeDragState === pageDragState) {
                                            activeDragState = null
                                        }
                                    }

                                    DisposableEffect(pageDragState) {
                                        onDispose {
                                            if (activeDragState === pageDragState) {
                                                activeDragState = null
                                                isDraggingHomeIcon = false
                                            }
                                        }
                                    }

                                    LaunchedEffect(pageDragState.isDragging, pageType) {
                                        if (!pageDragState.isDragging) return@LaunchedEffect
                                        val minSpeedPxPerSec = with(density) { 260.dp.toPx() }
                                        val maxSpeedPxPerSec = with(density) { 980.dp.toPx() }
                                        val rampDistancePx = with(density) { 96.dp.toPx() }
                                        val expandMarginPx = with(density) { 6.dp.toPx() }
                                        var lastFrameNanos = 0L
                                        var pendingRehitTest = false
                                        while (pageDragState.isDragging) {
                                            val frameNanos = withFrameNanos { it }
                                            if (pendingRehitTest) {
                                                pendingRehitTest = false
                                                pageDragState.updateDrag(
                                                    rootPos = pageDragState.pointerRootPos,
                                                    expandMarginPx = expandMarginPx
                                                )
                                            }
                                            val dtSec = if (lastFrameNanos == 0L) {
                                                1f / 60f
                                            } else {
                                                ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                                            }
                                            lastFrameNanos = frameNanos

                                            val topTriggerY = when {
                                                pages.size > 1 && homePillBarBounds != null -> homePillBarBounds!!.bottom
                                                homeAddressBarBottomRootY != null -> homeAddressBarBottomRootY!!
                                                else -> homePagerBounds?.top ?: 0f
                                            }
                                            val bottomTriggerY = homePagerBounds?.bottom ?: 0f
                                            val speedPxPerSec = computeHomeDragAutoScrollSpeedPxPerSec(
                                                pointerRootY = pageDragState.pointerRootPos.y,
                                                viewportTopRootY = topTriggerY,
                                                viewportBottomRootY = bottomTriggerY,
                                                minSpeedPxPerSec = minSpeedPxPerSec,
                                                maxSpeedPxPerSec = maxSpeedPxPerSec,
                                                rampDistancePx = rampDistancePx
                                            )
                                            if (speedPxPerSec != 0f) {
                                                val canScroll = if (speedPxPerSec < 0f) {
                                                    pageScrollState.canScrollBackward
                                                } else {
                                                    pageScrollState.canScrollForward
                                                }
                                                if (canScroll) {
                                                    val scrolled = pageScrollState.scrollBy(speedPxPerSec * dtSec)
                                                    if (scrolled != 0f) {
                                                        pendingRehitTest = true
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(pageScrollState, enabled = !isDraggingHomeIcon)
                                    ) {
                                        val pageTag = when (pageType) {
                                            0 -> "speed_dial_container"
                                            1 -> "bookmark_container"
                                            else -> "recent_websites_container"
                                        }
                                        val sectionContent: @Composable () -> Unit = {
                                            when (pageType) {
                                                0 -> SpeedDialSection(
                                                    items = speedDials,
                                                    onItemClick = onSpeedDialClick,
                                                    onEditClick = onEditSpeedDial,
                                                    onRemoveClick = onRemoveSpeedDial,
                                                    folders = speedDialFolders,
                                                    onMergeToFolder = onMergeSpeedDialsToFolder,
                                                    onReorderItem = onReorderSpeedDial,
                                                    onOpenFolder = { folder ->
                                                        openedFolderRef = HomeFolderSection.SPEED_DIAL to folder.id
                                                    },
                                                    onUngroupFolder = { folderId ->
                                                        onUngroupHomeFolder(folderId, HomeFolderSection.SPEED_DIAL)
                                                    },
                                                    onRemoveFolder = onRemoveHomeFolder?.let { handler ->
                                                        { folderId -> handler(folderId, HomeFolderSection.SPEED_DIAL) }
                                                    },
                                                    onDragActiveChange = onPageDragActiveChange,
                                                    columns = gridColumns,
                                                    onAddToBookmarkClick = onAddSpeedDialToBookmark,
                                                    onCopyFolderToBookmark = onCopySpeedDialFolderToBookmark,
                                                    tileBackgroundAlpha = wallpaperOverlayAlpha,
                                                    dragState = pageDragState,
                                                    showFloatingOverlay = false,
                                                    rowMetrics = rowMetrics
                                                )
                                                1 -> BookmarkSection(
                                                    items = bookmarks,
                                                    onItemClick = onBookmarkClick,
                                                    onEditClick = onEditBookmark,
                                                    onDeleteClick = onDeleteBookmark,
                                                    onRemoveClick = onRemoveBookmark,
                                                    folders = bookmarkFoldersOnHome,
                                                    customOrder = homeBookmarkOrder,
                                                    onMergeToFolder = onMergeBookmarksToFolder,
                                                    onReorderItem = onReorderHomeBookmark,
                                                    onOpenFolder = { folder ->
                                                        openedFolderRef = HomeFolderSection.BOOKMARK to folder.id
                                                    },
                                                    onUngroupFolder = { folderId ->
                                                        onUngroupHomeFolder(folderId, HomeFolderSection.BOOKMARK)
                                                    },
                                                    onRemoveFolder = onRemoveHomeFolder?.let { handler ->
                                                        { folderId -> handler(folderId, HomeFolderSection.BOOKMARK) }
                                                    },
                                                    onDragActiveChange = onPageDragActiveChange,
                                                    columns = gridColumns,
                                                    onAddToSpeedDialClick = onAddBookmarkToSpeedDial,
                                                    onCopyFolderToSpeedDial = onCopyBookmarkFolderToSpeedDial,
                                                    tileBackgroundAlpha = wallpaperOverlayAlpha,
                                                    dragState = pageDragState,
                                                    showFloatingOverlay = false,
                                                    rowMetrics = rowMetrics
                                                )
                                                else -> RecentVisitedIconsSection(
                                                    recentHistory = recentHistory,
                                                    recentOrder = homeRecentOrder,
                                                    folders = recentFolders,
                                                    onItemClick = onHistoryItemClick,
                                                    onMergeToFolder = onMergeRecentToFolder,
                                                    onReorderItem = onReorderRecent,
                                                    onOpenFolder = { folder ->
                                                        openedFolderRef = HomeFolderSection.RECENT to folder.id
                                                    },
                                                    onUngroupFolder = { folderId ->
                                                        onUngroupHomeFolder(folderId, HomeFolderSection.RECENT)
                                                    },
                                                    onDragActiveChange = onPageDragActiveChange,
                                                    onAddToSpeedDialClick = onAddRecentToSpeedDial,
                                                    onAddToBookmarkClick = onAddRecentToBookmark,
                                                    onDeleteClick = onDeleteRecentItem,
                                                    columns = gridColumns,
                                                    tileBackgroundAlpha = wallpaperOverlayAlpha,
                                                    dragState = pageDragState,
                                                    showFloatingOverlay = false,
                                                    rowMetrics = rowMetrics
                                                )
                                            }
                                        }
                                        if (isMaterialUi) {
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 2.dp)
                                                    .testTag(pageTag),
                                                shape = RoundedCornerShape(16.dp),
                                                color = if (hasAnyWallpaper) Color.Transparent else appTheme.cardBg,
                                                border = if (hasAnyWallpaper) null else BorderStroke(1.dp, appTheme.cardBorder),
                                                tonalElevation = 0.dp,
                                                shadowElevation = 0.dp
                                            ) {
                                                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp)) {
                                                    sectionContent()
                                                }
                                            }
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                                                    .testTag(pageTag)
                                            ) {
                                                sectionContent()
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                }
                                }
                            }
                        }
                    }

                    RecentSearchesDropdown(
                        visible = showRecentSearchesList,
                        recentSearches = recentSearches,
                        onSearchClick = { query ->
                            isAddressBarFocused = false
                            focusManager.clearFocus()
                            onClearSuggestions()
                            onSearchSubmit(query)
                        },
                        onInsertSearch = { query ->
                            onSearchQueryChange(query)
                        },
                        onRemoveSearch = onRemoveRecentSearch,
                        onClearAll = onClearRecentSearches,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 6.dp)
                            .zIndex(10f)
                            .onGloballyPositioned { coords ->
                                homeRecentSearchesBounds = if (showRecentSearchesList) {
                                    coords.boundsInWindow()
                                } else {
                                    null
                                }
                            }
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .zIndex(10f)
                            .onGloballyPositioned { coords ->
                                homeSuggestionsBounds = if (visibleSuggestions.isNotEmpty() || urlIconSuggestions.isNotEmpty()) {
                                    coords.boundsInWindow()
                                } else {
                                    null
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HomeUrlIconSuggestionsRow(
                            items = urlIconSuggestions,
                            onItemClick = { item ->
                                isAddressBarFocused = false
                                focusManager.clearFocus()
                                onClearSuggestions()
                                when {
                                    item.speedDial != null -> onSpeedDialClick(item.speedDial)
                                    item.bookmark != null -> onBookmarkClick(item.bookmark)
                                    item.historyItem != null -> onHistoryItemClick(item.historyItem)
                                    else -> onSearchSubmit(item.url)
                                }
                            }
                        )

                        SearchSuggestionsDropdown(
                            suggestions = visibleSuggestions,
                            onSuggestionClick = { suggestion ->
                                isAddressBarFocused = false
                                focusManager.clearFocus()
                                onClearSuggestions()
                                onSearchSubmit(suggestion)
                            },
                            onInsertSuggestion = { suggestion ->
                                onSearchQueryChange(suggestion)
                            }
                        )
                    }
                }
            }
        }
        }
        activeDragState?.let { dragState ->
            if (dragState.isDragging) {
                FloatingHomeDragOverlay(
                    dragState = dragState,
                    containerRootOrigin = homeOverlayRootOrigin
                )
            }
        }
    }

    if (isActive) {
        openedFolderRef?.let { (section, folderId) ->
        val folder = when (section) {
            HomeFolderSection.SPEED_DIAL -> speedDialFolders.firstOrNull { it.id == folderId }
            HomeFolderSection.BOOKMARK -> bookmarkFoldersOnHome.firstOrNull { it.id == folderId }
            HomeFolderSection.RECENT -> recentFolders.firstOrNull { it.id == folderId }
        }
        val recentMap = remember(recentHistory) { buildUniqueRecentSiteItems(recentHistory).associateBy { it.url } }
        val isDarkTheme = appTheme.isDark || appTheme.isAmoled
        if (folder != null) {
            val visualItems = when (section) {
                HomeFolderSection.SPEED_DIAL -> {
                    val map = speedDials.associateBy { it.id }
                    folder.itemIds.mapNotNull { map[it]?.toTileVisual() }
                }
                HomeFolderSection.BOOKMARK -> {
                    val map = bookmarks.associateBy { it.id }
                    folder.itemIds.mapNotNull { map[it]?.toTileVisual() }
                }
                HomeFolderSection.RECENT -> {
                    folder.itemIds.mapNotNull { recentMap[it]?.toTileVisual(isDarkTheme) }
                }
            }
            if (visualItems.size >= folder.minDisplayItemCount()) {
                HomeFolderPopupDialog(
                    folder = folder,
                    items = visualItems,
                    onDismiss = { openedFolderRef = null },
                    onRenameFolder = { newName -> onRenameHomeFolder(folder.id, section, newName) },
                    onItemClick = { visual ->
                        when (section) {
                            HomeFolderSection.SPEED_DIAL -> speedDials.firstOrNull { it.id == visual.id }?.let(onSpeedDialClick)
                            HomeFolderSection.BOOKMARK -> bookmarks.firstOrNull { it.id == visual.id }?.let(onBookmarkClick)
                            HomeFolderSection.RECENT -> recentMap[visual.id]?.let(onHistoryItemClick)
                        }
                    },
                    onEditItem = if (section == HomeFolderSection.RECENT) null else {
                        { visual ->
                            when (section) {
                                HomeFolderSection.SPEED_DIAL -> speedDials.firstOrNull { it.id == visual.id }?.let(onEditSpeedDial)
                                HomeFolderSection.BOOKMARK -> bookmarks.firstOrNull { it.id == visual.id }?.let(onEditBookmark)
                                HomeFolderSection.RECENT -> Unit
                            }
                        }
                    },
                    onDeleteItem = { visual ->
                        when (section) {
                            HomeFolderSection.SPEED_DIAL -> onRemoveSpeedDial(visual.id)
                            HomeFolderSection.BOOKMARK -> onDeleteBookmark(visual.id)
                            HomeFolderSection.RECENT -> recentMap[visual.id]?.let { onDeleteRecentItem?.invoke(it) }
                        }
                    },
                    onRemoveFromFolder = { visual ->
                        onRemoveFromHomeFolder(folder.id, visual.id, section)
                    },
                    onSecondaryAction = when (section) {
                        HomeFolderSection.SPEED_DIAL -> onAddSpeedDialToBookmark?.let { handler ->
                            { visual -> speedDials.firstOrNull { it.id == visual.id }?.let(handler) }
                        }
                        HomeFolderSection.BOOKMARK -> onAddBookmarkToSpeedDial?.let { handler ->
                            { visual -> bookmarks.firstOrNull { it.id == visual.id }?.let(handler) }
                        }
                        HomeFolderSection.RECENT -> onAddRecentToSpeedDial?.let { handler ->
                            { visual -> recentMap[visual.id]?.let(handler) }
                        }
                    },
                    secondaryActionLabel = when (section) {
                        HomeFolderSection.SPEED_DIAL -> if (onAddSpeedDialToBookmark != null) "Add to Bookmark" else null
                        HomeFolderSection.BOOKMARK -> if (onAddBookmarkToSpeedDial != null) "Add to Speed Dial" else null
                        HomeFolderSection.RECENT -> if (onAddRecentToSpeedDial != null) "Add to Speed Dial" else null
                    },
                    onTertiaryAction = if (section == HomeFolderSection.RECENT) {
                        onAddRecentToBookmark?.let { handler ->
                            { visual -> recentMap[visual.id]?.let(handler) }
                        }
                    } else null,
                    tertiaryActionLabel = if (section == HomeFolderSection.RECENT && onAddRecentToBookmark != null) {
                        "Add to Bookmark"
                    } else null
                )
            } else {
                LaunchedEffect(folderId, visualItems.size) {
                    openedFolderRef = null
                }
            }
            } else {
                LaunchedEffect(folderId) {
                    openedFolderRef = null
                }
            }
        }
    }
}

internal const val HOME_PILL_UNSELECTED_ALPHA = 0.50f
internal const val HOME_PILL_SELECTED_ALPHA = 0.80f
internal const val HOME_PILL_ICON_ALPHA = 1f
internal const val HOME_ICON_TILE_BG_ALPHA = 0.30f
internal const val HOME_ELEMENT_BLUR_ALPHA = 0.50f
internal const val HOME_ELEMENT_BLUR_RADIUS_DP = 12f

@Composable
private fun HomePillBlurBackdrop(
    color: Color,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier
) {
    val allowBlur = LocalAppTheme.current.allowBlur
    Box(
        modifier = modifier
            .graphicsLayer { alpha = HOME_ELEMENT_BLUR_ALPHA }
            .then(
                if (allowBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.blur(
                        radius = HOME_ELEMENT_BLUR_RADIUS_DP.dp,
                        edgeTreatment = BlurredEdgeTreatment.Unbounded
                    )
                } else {
                    Modifier
                }
            )
            .background(color, shape)
    )
}

@Composable
private fun HomeThreePillMenuBar(
    pages: List<Int>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val unselectedText = if (isDark) Color.White else Color.Black
    val unselectedBaseBg = if (isDark) Color(0xFF141416) else Color.White
    val unselectedPillColor = unselectedBaseBg.copy(alpha = HOME_PILL_UNSELECTED_ALPHA)
    val speedDialBaseBg = if (isDark) Color(0xFF3B1518) else Color(0xFFFFE4E6)
    val bookmarkBaseBg = if (isDark) Color(0xFF0E301C) else Color(0xFFDCFCE7)
    val recentBaseBg = if (isDark) Color(0xFF112640) else Color(0xFFDBEAFE)

    Row(
        modifier = modifier.fillMaxWidth().testTag("home_three_pill_menu_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        pages.forEachIndexed { idx, pageType ->
            when (pageType) {
                0 -> NarrowPillItem(
                    title = "Speed Dial",
                    icon = Icons.Filled.Speed,
                    isSelected = selectedIndex == idx,
                    selectedTextColor = if (isDark) Color(0xFFFCA5A5) else Color(0xFF991B1B),
                    selectedPillColor = speedDialBaseBg.copy(alpha = HOME_PILL_SELECTED_ALPHA),
                    unselectedBg = unselectedPillColor,
                    unselectedTextColor = unselectedText,
                    onClick = { onSelectIndex(idx) },
                    testTag = "pill_menu_speed_dial",
                    modifier = Modifier.weight(1f)
                )
                1 -> NarrowPillItem(
                    title = "Bookmark",
                    icon = Icons.Filled.Bookmark,
                    isSelected = selectedIndex == idx,
                    selectedTextColor = if (isDark) Color(0xFF86EFAC) else Color(0xFF166534),
                    selectedPillColor = bookmarkBaseBg.copy(alpha = HOME_PILL_SELECTED_ALPHA),
                    unselectedBg = unselectedPillColor,
                    unselectedTextColor = unselectedText,
                    onClick = { onSelectIndex(idx) },
                    testTag = "pill_menu_bookmark",
                    modifier = Modifier.weight(1f)
                )
                2 -> NarrowPillItem(
                    title = "Recent",
                    icon = Icons.Filled.History,
                    isSelected = selectedIndex == idx,
                    selectedTextColor = if (isDark) Color(0xFF93C5FD) else Color(0xFF1E40AF),
                    selectedPillColor = recentBaseBg.copy(alpha = HOME_PILL_SELECTED_ALPHA),
                    unselectedBg = unselectedPillColor,
                    unselectedTextColor = unselectedText,
                    onClick = { onSelectIndex(idx) },
                    testTag = "pill_menu_recent",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun NarrowPillItem(
    title: String,
    icon: ImageVector,
    isSelected: Boolean,
    selectedTextColor: Color,
    selectedPillColor: Color,
    unselectedBg: Color,
    unselectedTextColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val bounce = rememberBouncyClickAnimation(pressedScale = 0.90f)
    val pillScale by animateFloatAsState(
        targetValue = if (isSelected && appTheme.effectiveAnimationType == AnimationType.NORMAL) 1.02f else 1f,
        animationSpec = appTheme.motionSpec(baseMs = 160, dampingRatio = 0.76f, baseStiffness = 520f),
        label = "home_pill_scale"
    )
    val bgColor = if (isSelected) selectedPillColor else unselectedBg
    val textColor = if (isSelected) selectedTextColor else unselectedTextColor
    val pillShape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .graphicsLayer {
                val combinedScale = pillScale * bounce.scale
                scaleX = combinedScale
                scaleY = combinedScale
            }
            .height(34.dp)
    ) {
        HomePillBlurBackdrop(
            color = bgColor,
            shape = pillShape,
            modifier = Modifier.matchParentSize()
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(pillShape)
                .background(bgColor)
                .clickable(
                    interactionSource = bounce.interactionSource,
                    indication = LocalIndication.current,
                    onClick = bounce.wrap(onClick)
                )
                .padding(horizontal = 8.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = title,
                tint = textColor.copy(alpha = HOME_PILL_ICON_ALPHA),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RecentVisitedIconsSection(
    recentHistory: List<HistoryItem>,
    recentOrder: List<String> = emptyList(),
    folders: List<HomeIconFolder> = emptyList(),
    onItemClick: (HistoryItem) -> Unit,
    onMergeToFolder: (sourceUrl: String, targetUrl: String) -> Unit = { _, _ -> },
    onReorderItem: (sourceKey: String, targetKey: String, placeAfter: Boolean) -> Unit = { _, _, _ -> },
    onOpenFolder: (HomeIconFolder) -> Unit = {},
    onUngroupFolder: (String) -> Unit = {},
    onDragActiveChange: (Boolean) -> Unit = {},
    onAddToSpeedDialClick: ((HistoryItem) -> Unit)? = null,
    onAddToBookmarkClick: ((HistoryItem) -> Unit)? = null,
    onDeleteClick: ((HistoryItem) -> Unit)? = null,
    columns: Int = 5,
    tileBackgroundAlpha: Float = 1f,
    dragState: HomeGridDragState = rememberHomeGridDragState(),
    showFloatingOverlay: Boolean = true,
    rowMetrics: HomeGridRowMetrics = HomeGridRowMetrics()
) {
    val appTheme = LocalAppTheme.current
    val isDark = appTheme.isDark || appTheme.isAmoled
    val resolvedColumns = columns.coerceAtLeast(1)
    val orderedUnique = remember(recentHistory, recentOrder) {
        applyCustomItemOrder(
            items = buildUniqueRecentSiteItems(recentHistory),
            customOrderKeys = recentOrder,
            keySelector = { it.url }
        )
    }
    val gridEntries = remember(orderedUnique, folders, resolvedColumns) {
        buildHomeGridEntries(
            items = orderedUnique,
            folders = folders,
            idSelector = { it.url }
        ).take((resolvedColumns * 7).coerceAtLeast(35))
    }
    val orderedEntryIds = remember(gridEntries) {
        gridEntries.map { entry ->
            when (entry) {
                is HomeGridEntry.Single -> entry.item.url
                is HomeGridEntry.Folder -> entry.folder.id
            }
        }
    }
    androidx.compose.runtime.SideEffect { dragState.orderedIds = orderedEntryIds }
    val handleDrop: (String, String, DragHoverZone) -> Unit = { sourceId, targetId, zone ->
        when (zone) {
            DragHoverZone.LEFT_20 -> onReorderItem(sourceId, targetId, false)
            DragHoverZone.RIGHT_20 -> onReorderItem(sourceId, targetId, true)
            DragHoverZone.CENTER_60 -> onMergeToFolder(sourceId, targetId)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                dragState.containerRootOrigin = coords.positionInRoot()
            }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (gridEntries.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(appTheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.OpenInBrowser, contentDescription = null, tint = appTheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No recent websites visited yet", style = MaterialTheme.typography.bodyMedium, color = appTheme.onSurfaceVariant)
                        Text("Browse pages or search to see icons here", style = MaterialTheme.typography.labelSmall, color = appTheme.onSurfaceVariant.copy(alpha = 0.7f))
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(rowMetrics.rowSpacing)) {
                    gridEntries.chunked(resolvedColumns).forEach { rowEntries ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            rowEntries.forEach { entry ->
                                when (entry) {
                                    is HomeGridEntry.Single -> {
                                        val item = entry.item
                                        RecentWebsiteIconItem(
                                            item = item,
                                            dragState = dragState,
                                            onClick = { onItemClick(item) },
                                            onDrop = handleDrop,
                                            onDragActiveChange = onDragActiveChange,
                                            onAddToSpeedDial = onAddToSpeedDialClick?.let { handler -> { handler(item) } },
                                            onAddToBookmark = onAddToBookmarkClick?.let { handler -> { handler(item) } },
                                            onDelete = onDeleteClick?.let { handler -> { handler(item) } },
                                            tileBackgroundAlpha = tileBackgroundAlpha,
                                            rowMetrics = rowMetrics,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    is HomeGridEntry.Folder -> {
                                        HomeFolderTile(
                                            folder = entry.folder,
                                            items = remember(entry.items, isDark) { entry.items.map { it.toTileVisual(isDark) } },
                                            dragState = dragState,
                                            onOpenFolder = { onOpenFolder(entry.folder) },
                                            onUngroupFolder = { onUngroupFolder(entry.folder.id) },
                                            onDropAction = handleDrop,
                                            onDragActiveChange = onDragActiveChange,
                                            tileTagPrefix = "recent",
                                            tileBackgroundAlpha = tileBackgroundAlpha,
                                            rowMetrics = rowMetrics,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                            repeat(resolvedColumns - rowEntries.size) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        if (showFloatingOverlay) {
            FloatingHomeDragOverlay(dragState = dragState)
        }
    }
}

@Composable
private fun RecentWebsiteIconItem(
    item: HistoryItem,
    dragState: HomeGridDragState,
    onClick: () -> Unit,
    onDrop: (sourceId: String, targetId: String, zone: DragHoverZone) -> Unit,
    onDragActiveChange: (Boolean) -> Unit,
    onAddToSpeedDial: (() -> Unit)? = null,
    onAddToBookmark: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    tileBackgroundAlpha: Float = 1f,
    rowMetrics: HomeGridRowMetrics = HomeGridRowMetrics(),
    modifier: Modifier = Modifier
) {
    var showContextMenu by remember { mutableStateOf(false) }
    val hasContextMenu = onAddToSpeedDial != null || onAddToBookmark != null || onDelete != null
    val appTheme = LocalAppTheme.current
    val host = extractDomain(item.url)
    val isDark = appTheme.isDark || appTheme.isAmoled
    val tileShape = RoundedCornerShape(rowMetrics.cornerRadius)
    val tapBounce = rememberBouncyClickAnimation(pressedScale = 0.88f)
    val visual = remember(item.url, item.title, isDark) { item.toTileVisual(isDark) }
    val resolvedTileAlpha = tileBackgroundAlpha.coerceIn(0f, 1f)

    HomeGridSlotDropWrapper(
        targetId = item.url,
        dragState = dragState,
        modifier = modifier
    ) { _, isDropTarget ->
        val tileBg = if (isDropTarget) {
            appTheme.primary.copy(alpha = if (appTheme.isDark) 0.26f else 0.16f)
        } else {
            appTheme.surfaceVariant.copy(alpha = appTheme.surfaceVariant.alpha * resolvedTileAlpha)
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.size(rowMetrics.tileSize), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(rowMetrics.tileSize)
                        .graphicsLayer {
                            val s = (if (isDropTarget) 1.08f else 1f) * tapBounce.scale
                            scaleX = s
                            scaleY = s
                        }
                        .clip(tileShape)
                        .background(tileBg)
                        .then(
                            if (isDropTarget) Modifier.border(2.dp, appTheme.primary, tileShape)
                            else Modifier
                        )
                        .homeIconGrabDropGesture(
                            itemId = item.url,
                            visual = visual,
                            dragState = dragState,
                            onTap = tapBounce.wrap(onClick),
                            onStationaryLongPress = {
                                if (hasContextMenu) {
                                    showContextMenu = true
                                }
                            },
                            onDismissMenu = { showContextMenu = false },
                            onDrop = onDrop,
                            onDragActiveChange = onDragActiveChange
                        )
                        .padding(3.dp)
                        .testTag("recent_icon_${host.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    FaviconImage(
                        url = faviconForUrl(item.url, sizePx = 64),
                        contentDescription = "${item.title} Logo",
                        fallbackText = item.title.ifBlank { host }.take(1),
                        fallbackColor = if (isDark) Color(0xFF0F766E) else Color(0xFF14B8A6),
                        iconSize = rowMetrics.iconSize
                    )
                }

                if (hasContextMenu) {
                    BrowsonDropdownMenu(
                        expanded = showContextMenu,
                        onDismissRequest = { showContextMenu = false },
                        modifier = HomeContextMenuModifier.testTag("recent_context_menu")
                    ) {
                        if (onAddToSpeedDial != null) {
                            BouncyDropdownMenuItem(
                                text = { Text("Add to Speed Dial", fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Speed,
                                        contentDescription = "Add to Speed Dial",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                contentPadding = HomeContextMenuItemPadding,
                                onClick = { showContextMenu = false; onAddToSpeedDial() },
                                modifier = Modifier.testTag("menu_action_recent_add_speed_dial")
                            )
                        }
                        if (onAddToBookmark != null) {
                            BouncyDropdownMenuItem(
                                text = { Text("Add to Bookmark", fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.BookmarkAdd,
                                        contentDescription = "Add to Bookmark",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                contentPadding = HomeContextMenuItemPadding,
                                onClick = { showContextMenu = false; onAddToBookmark() },
                                modifier = Modifier.testTag("menu_action_recent_add_bookmark")
                            )
                        }
                        if (onDelete != null) {
                            BouncyDropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(R.string.action_delete),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                contentPadding = HomeContextMenuItemPadding,
                                onClick = { showContextMenu = false; onDelete() },
                                modifier = Modifier.testTag("menu_action_recent_delete")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(rowMetrics.labelGap))

            Box(
                modifier = Modifier.height(rowMetrics.labelHeight),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.title.ifBlank { host },
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
