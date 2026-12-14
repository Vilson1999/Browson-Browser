package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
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
import com.example.model.HomeIconFolder
import com.example.model.SpeedDialItem
import com.example.ui.components.BookmarkSection
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.FaviconImage
import com.example.ui.components.HomeFolderPopupDialog
import com.example.ui.components.RecentSearchesDropdown
import com.example.ui.components.SearchSuggestionsDropdown
import com.example.ui.components.SpeedDialSection
import com.example.ui.components.TopAddressBar
import com.example.ui.components.adaptiveHomeGridColumns
import com.example.ui.components.adaptiveMaxContentWidth
import com.example.ui.components.bouncyClickable
import com.example.ui.components.bouncyCombinedClickable
import com.example.ui.components.bouncyScale
import com.example.ui.components.computeWindowWidthClass
import com.example.ui.components.extractClipboardNavigableUrl
import com.example.ui.components.extractDomain
import com.example.ui.components.faviconForUrl
import com.example.ui.components.rememberBouncyClickAnimation
import com.example.ui.components.toTileVisual
import com.example.ui.theme.LocalAppTheme
import androidx.compose.foundation.LocalIndication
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
    onMergeSpeedDialsToFolder: (sourceId: String, targetId: String) -> Unit = { _, _ -> },
    onMergeBookmarksToFolder: (sourceId: String, targetId: String) -> Unit = { _, _ -> },
    onRenameHomeFolder: (folderId: String, section: HomeFolderSection, newName: String) -> Unit = { _, _, _ -> },
    onRemoveFromHomeFolder: (folderId: String, itemId: String, section: HomeFolderSection) -> Unit = { _, _, _ -> },
    onUngroupHomeFolder: (folderId: String, section: HomeFolderSection) -> Unit = { _, _ -> },
    onQrScanClick: (() -> Unit)? = null,
    onVoiceSearchClick: (() -> Unit)? = null,
    showStatusBarSpacer: Boolean = true,
    onAddSpeedDialToBookmark: ((SpeedDialItem) -> Unit)? = null,
    onAddBookmarkToSpeedDial: ((BookmarkItem) -> Unit)? = null,
    onAddRecentToSpeedDial: ((HistoryItem) -> Unit)? = null,
    onAddRecentToBookmark: ((HistoryItem) -> Unit)? = null,
    onDeleteRecentItem: ((HistoryItem) -> Unit)? = null,
    selectedPillType: Int = 0,
    onSelectPillType: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val isMaterialUi = appTheme.isMaterialDesignUi
    val homeBgModifier = appTheme.uiGradientBrush?.let { Modifier.background(it) } ?: Modifier.background(appTheme.background)
    val focusManager = LocalFocusManager.current
    val clipboardManager = LocalClipboardManager.current
    var isAddressBarFocused by remember { mutableStateOf(false) }
    var clipboardUrlHint by remember { mutableStateOf<String?>(null) }
    var isDraggingHomeIcon by remember { mutableStateOf(false) }
    var openedFolderRef by remember { mutableStateOf<Pair<HomeFolderSection, String>?>(null) }

    LaunchedEffect(isAddressBarFocused) {
        clipboardUrlHint = if (isAddressBarFocused) {
            extractClipboardNavigableUrl(clipboardManager.getText()?.text)
        } else {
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

    val visibleSuggestions = if (searchSuggestionsEnabled && searchQuery.isNotBlank()) searchSuggestions else emptyList()
    val showRecentSearchesList = isAddressBarFocused && searchQuery.isBlank() && recentSearches.isNotEmpty()
    BackHandler(enabled = visibleSuggestions.isNotEmpty() || showRecentSearchesList || isAddressBarFocused) {
        if (visibleSuggestions.isNotEmpty()) {
            onClearSuggestions()
        }
        if (isAddressBarFocused) {
            isAddressBarFocused = false
            focusManager.clearFocus()
        }
    }

    Column(modifier = modifier.fillMaxSize().then(homeBgModifier)) {
        if (showStatusBarSpacer) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(if (appTheme.uiGradientBrush != null) Color.Transparent else appTheme.background)
            )
        }

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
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
                Spacer(modifier = Modifier.height(12.dp))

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
                    modifier = Modifier.testTag("home_top_address_bar")
                )

                val clipHint = clipboardUrlHint
                if (isAddressBarFocused && searchQuery.isEmpty() && !clipHint.isNullOrBlank()) {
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
                            .testTag("home_paste_and_go_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = "Paste and Go",
                                tint = appTheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "Paste & Go",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.primary
                            )
                            Text(
                                text = clipHint,
                                fontSize = 12.sp,
                                color = appTheme.onSurfaceVariant,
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
                            Spacer(modifier = Modifier.height(12.dp))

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
                                        isDark = appTheme.isDark || appTheme.isAmoled
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))
                                }

                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    userScrollEnabled = pages.size > 1 && !isDraggingHomeIcon,
                                    beyondViewportPageCount = 1
                                ) { pageIdx ->
                                    val pageType = pages.getOrNull(pageIdx) ?: return@HorizontalPager
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState(), enabled = !isDraggingHomeIcon)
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
                                                    onOpenFolder = { folder ->
                                                        openedFolderRef = HomeFolderSection.SPEED_DIAL to folder.id
                                                    },
                                                    onUngroupFolder = { folderId ->
                                                        onUngroupHomeFolder(folderId, HomeFolderSection.SPEED_DIAL)
                                                    },
                                                    onDragActiveChange = { isDraggingHomeIcon = it },
                                                    columns = gridColumns,
                                                    onAddToBookmarkClick = onAddSpeedDialToBookmark
                                                )
                                                1 -> BookmarkSection(
                                                    items = bookmarks,
                                                    onItemClick = onBookmarkClick,
                                                    onEditClick = onEditBookmark,
                                                    onDeleteClick = onDeleteBookmark,
                                                    onRemoveClick = onRemoveBookmark,
                                                    folders = bookmarkFoldersOnHome,
                                                    onMergeToFolder = onMergeBookmarksToFolder,
                                                    onOpenFolder = { folder ->
                                                        openedFolderRef = HomeFolderSection.BOOKMARK to folder.id
                                                    },
                                                    onUngroupFolder = { folderId ->
                                                        onUngroupHomeFolder(folderId, HomeFolderSection.BOOKMARK)
                                                    },
                                                    onDragActiveChange = { isDraggingHomeIcon = it },
                                                    columns = gridColumns,
                                                    onAddToSpeedDialClick = onAddBookmarkToSpeedDial
                                                )
                                                else -> RecentVisitedIconsSection(
                                                    recentHistory = recentHistory,
                                                    onItemClick = onHistoryItemClick,
                                                    onAddToSpeedDialClick = onAddRecentToSpeedDial,
                                                    onAddToBookmarkClick = onAddRecentToBookmark,
                                                    onDeleteClick = onDeleteRecentItem,
                                                    columns = gridColumns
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
                                                color = appTheme.cardBg,
                                                border = BorderStroke(1.dp, appTheme.cardBorder),
                                                tonalElevation = 0.dp,
                                                shadowElevation = 0.dp
                                            ) {
                                                Box(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                                    sectionContent()
                                                }
                                            }
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 2.dp, vertical = 4.dp)
                                                    .testTag(pageTag)
                                            ) {
                                                sectionContent()
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(18.dp))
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
                        },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 6.dp)
                            .zIndex(10f)
                    )
                }
            }
        }
    }

    openedFolderRef?.let { (section, folderId) ->
        val folder = when (section) {
            HomeFolderSection.SPEED_DIAL -> speedDialFolders.firstOrNull { it.id == folderId }
            HomeFolderSection.BOOKMARK -> bookmarkFoldersOnHome.firstOrNull { it.id == folderId }
        }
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
            }
            if (visualItems.size >= 2) {
                HomeFolderPopupDialog(
                    folder = folder,
                    items = visualItems,
                    onDismiss = { openedFolderRef = null },
                    onRenameFolder = { newName -> onRenameHomeFolder(folder.id, section, newName) },
                    onItemClick = { visual ->
                        when (section) {
                            HomeFolderSection.SPEED_DIAL -> speedDials.firstOrNull { it.id == visual.id }?.let(onSpeedDialClick)
                            HomeFolderSection.BOOKMARK -> bookmarks.firstOrNull { it.id == visual.id }?.let(onBookmarkClick)
                        }
                    },
                    onEditItem = { visual ->
                        when (section) {
                            HomeFolderSection.SPEED_DIAL -> speedDials.firstOrNull { it.id == visual.id }?.let(onEditSpeedDial)
                            HomeFolderSection.BOOKMARK -> bookmarks.firstOrNull { it.id == visual.id }?.let(onEditBookmark)
                        }
                    },
                    onDeleteItem = { visual ->
                        when (section) {
                            HomeFolderSection.SPEED_DIAL -> onRemoveSpeedDial(visual.id)
                            HomeFolderSection.BOOKMARK -> onDeleteBookmark(visual.id)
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
                    },
                    secondaryActionLabel = when (section) {
                        HomeFolderSection.SPEED_DIAL -> if (onAddSpeedDialToBookmark != null) "Add to Bookmark" else null
                        HomeFolderSection.BOOKMARK -> if (onAddBookmarkToSpeedDial != null) "Add to Speed Dial" else null
                    }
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

@Composable
private fun HomeThreePillMenuBar(
    pages: List<Int>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    isDark: Boolean
) {
    val appTheme = LocalAppTheme.current
    val unselectedBg = appTheme.surfaceVariant
    val unselectedText = appTheme.onSurfaceVariant
    val unselectedBorder = appTheme.cardBorder

    Row(
        modifier = Modifier.fillMaxWidth().testTag("home_three_pill_menu_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        pages.forEachIndexed { idx, pageType ->
            when (pageType) {
                0 -> NarrowPillItem(
                    title = "Speed Dial",
                    icon = Icons.Filled.Speed,
                    isSelected = selectedIndex == idx,
                    selectedTextColor = if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626),
                    selectedPillColor = if (isDark) Color(0xFF3B1518) else Color(0xFFFFE4E6),
                    selectedBorderColor = if (isDark) Color(0xFFEF4444).copy(alpha = 0.45f) else Color(0xFFFDA4AF),
                    unselectedBg = unselectedBg,
                    unselectedTextColor = unselectedText,
                    unselectedBorder = unselectedBorder,
                    onClick = { onSelectIndex(idx) },
                    testTag = "pill_menu_speed_dial",
                    modifier = Modifier.weight(1f)
                )
                1 -> NarrowPillItem(
                    title = "Bookmark",
                    icon = Icons.Filled.Bookmark,
                    isSelected = selectedIndex == idx,
                    selectedTextColor = if (isDark) Color(0xFF86EFAC) else Color(0xFF15803D),
                    selectedPillColor = if (isDark) Color(0xFF0E301C) else Color(0xFFDCFCE7),
                    selectedBorderColor = if (isDark) Color(0xFF22C55E).copy(alpha = 0.45f) else Color(0xFF86EFAC),
                    unselectedBg = unselectedBg,
                    unselectedTextColor = unselectedText,
                    unselectedBorder = unselectedBorder,
                    onClick = { onSelectIndex(idx) },
                    testTag = "pill_menu_bookmark",
                    modifier = Modifier.weight(1f)
                )
                2 -> NarrowPillItem(
                    title = "Recent",
                    icon = Icons.Filled.History,
                    isSelected = selectedIndex == idx,
                    selectedTextColor = if (isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8),
                    selectedPillColor = if (isDark) Color(0xFF112640) else Color(0xFFDBEAFE),
                    selectedBorderColor = if (isDark) Color(0xFF3B82F6).copy(alpha = 0.45f) else Color(0xFF93C5FD),
                    unselectedBg = unselectedBg,
                    unselectedTextColor = unselectedText,
                    unselectedBorder = unselectedBorder,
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
    selectedBorderColor: Color,
    unselectedBg: Color,
    unselectedTextColor: Color,
    unselectedBorder: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val bounce = rememberBouncyClickAnimation(pressedScale = 0.90f)
    val pillScale by animateFloatAsState(
        targetValue = if (isSelected && appTheme.effectiveAnimationType == AnimationType.NORMAL) 1.03f else 1f,
        animationSpec = appTheme.motionSpec(baseMs = 180, dampingRatio = 0.58f, baseStiffness = 500f),
        label = "home_pill_scale"
    )
    val bgColor = if (isSelected) selectedPillColor else unselectedBg
    val textColor = if (isSelected) selectedTextColor else unselectedTextColor
    val borderColor = if (isSelected) selectedBorderColor else unselectedBorder
    val pillShape = RoundedCornerShape(18.dp)

    Row(
        modifier = modifier
            .graphicsLayer {
                val combinedScale = pillScale * bounce.scale
                scaleX = combinedScale
                scaleY = combinedScale
            }
            .height(38.dp)
            .clip(pillShape)
            .background(bgColor)
            .border(1.dp, borderColor, pillShape)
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
        Icon(icon, contentDescription = title, tint = textColor, modifier = Modifier.size(16.dp))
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

@Composable
private fun RecentVisitedIconsSection(
    recentHistory: List<HistoryItem>,
    onItemClick: (HistoryItem) -> Unit,
    onAddToSpeedDialClick: ((HistoryItem) -> Unit)? = null,
    onAddToBookmarkClick: ((HistoryItem) -> Unit)? = null,
    onDeleteClick: ((HistoryItem) -> Unit)? = null,
    columns: Int = 5
) {
    val appTheme = LocalAppTheme.current
    val resolvedColumns = columns.coerceAtLeast(1)

    Column(modifier = Modifier.fillMaxWidth()) {
        if (recentHistory.isEmpty()) {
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
            val uniqueHistory = recentHistory.distinctBy { it.url }.take((resolvedColumns * 3).coerceAtLeast(15))
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                uniqueHistory.chunked(resolvedColumns).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        rowItems.forEach { item ->
                            RecentWebsiteIconItem(
                                item = item,
                                onClick = { onItemClick(item) },
                                onAddToSpeedDial = onAddToSpeedDialClick?.let { handler -> { handler(item) } },
                                onAddToBookmark = onAddToBookmarkClick?.let { handler -> { handler(item) } },
                                onDelete = onDeleteClick?.let { handler -> { handler(item) } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(resolvedColumns - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentWebsiteIconItem(
    item: HistoryItem,
    onClick: () -> Unit,
    onAddToSpeedDial: (() -> Unit)? = null,
    onAddToBookmark: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showContextMenu by remember { mutableStateOf(false) }
    val hasContextMenu = onAddToSpeedDial != null || onAddToBookmark != null || onDelete != null
    val appTheme = LocalAppTheme.current
    val host = extractDomain(item.url)
    val isDark = appTheme.isDark || appTheme.isAmoled
    val tileShape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(tileShape)
                    .background(appTheme.surfaceVariant)
                    .border(1.dp, appTheme.cardBorder, tileShape)
                    .bouncyCombinedClickable(
                        pressedScale = 0.88f,
                        onLongClick = if (hasContextMenu) {
                            { showContextMenu = true }
                        } else {
                            null
                        },
                        onClick = onClick
                    )
                    .padding(8.dp)
                    .testTag("recent_icon_${host.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                FaviconImage(
                    url = faviconForUrl(item.url, sizePx = 64),
                    contentDescription = "${item.title} Logo",
                    fallbackText = item.title.ifBlank { host }.take(1),
                    fallbackColor = if (isDark) Color(0xFF0F766E) else Color(0xFF14B8A6),
                    iconSize = 28.dp
                )
            }

            if (hasContextMenu) {
                DropdownMenu(
                    expanded = showContextMenu,
                    onDismissRequest = { showContextMenu = false },
                    modifier = Modifier.testTag("recent_context_menu")
                ) {
                    if (onAddToSpeedDial != null) {
                        BouncyDropdownMenuItem(
                            text = { Text("Add to Speed Dial", fontSize = 14.sp, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Filled.Speed, contentDescription = "Add to Speed Dial", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
                            onClick = { showContextMenu = false; onAddToSpeedDial() },
                            modifier = Modifier.testTag("menu_action_recent_add_speed_dial")
                        )
                    }
                    if (onAddToBookmark != null) {
                        BouncyDropdownMenuItem(
                            text = { Text("Add to Bookmark", fontSize = 14.sp, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Filled.BookmarkAdd, contentDescription = "Add to Bookmark", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
                            onClick = { showContextMenu = false; onAddToBookmark() },
                            modifier = Modifier.testTag("menu_action_recent_add_bookmark")
                        )
                    }
                    if (onDelete != null) {
                        BouncyDropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                            onClick = { showContextMenu = false; onDelete() },
                            modifier = Modifier.testTag("menu_action_recent_delete")
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = item.title.ifBlank { host },
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = appTheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
