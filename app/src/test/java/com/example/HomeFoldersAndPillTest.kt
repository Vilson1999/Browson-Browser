package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.center
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.model.BookmarkItem
import com.example.model.HomeFolderSection
import com.example.model.HomeGridEntry
import com.example.model.HomeIconFolder
import com.example.model.SpeedDialItem
import com.example.model.buildHomeGridEntries
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.HomeScreen
import com.example.ui.ThemeMode
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.BrowserTab
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BottomToolbar
import com.example.ui.components.ClosedTabUndoPill
import com.example.ui.components.GlobalStatusNotificationPill
import com.example.ui.components.HomeFolderPopupDialog
import com.example.ui.components.TabsBottomSheet
import com.example.ui.components.toTileVisual
import com.example.ui.theme.BrowsonTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeFoldersAndPillTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `compact tab close undo pill renders only Tab closed and Undo narrower than toolbar`() {
        var undoCalled = false
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(360.dp)) {
                    BottomToolbar(
                        canGoBack = false,
                        canGoForward = false,
                        tabsCount = 2,
                        onBackClick = {},
                        onForwardClick = {},
                        onHomeClick = {},
                        onTabsClick = {},
                        onMenuClick = {},
                        showClosedTabPopup = true,
                        closedTabTitle = "Very Long Website Title",
                        closedTabId = "tab-x",
                        onUndoCloseTab = { undoCalled = true },
                        includeNavigationBarsPadding = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("toolbar_closed_tab_undo_pill").assertIsDisplayed()
        composeRule.onNodeWithText("Tab closed").assertIsDisplayed()
        composeRule.onNodeWithText("Undo").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Very Long Website Title", substring = true).fetchSemanticsNodes().size)

        val pillBounds = composeRule.onNodeWithTag("toolbar_closed_tab_undo_pill").getUnclippedBoundsInRoot()
        val toolbarBounds = composeRule.onNodeWithTag("bottom_toolbar").getUnclippedBoundsInRoot()
        val pillWidth = (pillBounds.right - pillBounds.left).value
        val toolbarWidth = (toolbarBounds.right - toolbarBounds.left).value
        assertTrue(
            "Expected small pill width ($pillWidth) < 240dp on 360dp toolbar ($toolbarWidth)",
            pillWidth < toolbarWidth * 0.7f
        )

        composeRule.onNodeWithTag("toolbar_closed_tab_undo_btn").performClick()
        assertTrue(undoCalled)
    }

    @Test
    fun `viewmodel merges speed dials and bookmarks into folders, renames, ungroups, and persists across restart`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)

        val viewModel = BrowserViewModel()
        val dials = viewModel.uiState.value.speedDials
        assertTrue(dials.size >= 3)
        val sd1 = dials[0]
        val sd2 = dials[1]
        val sd3 = dials[2]

        // Merge two speed dials into a new folder
        val sdFolderId = viewModel.mergeSpeedDialsIntoFolder(sd2.id, sd1.id)
        assertNotNull(sdFolderId)
        assertEquals(1, viewModel.uiState.value.speedDialFolders.size)
        assertEquals(listOf(sd1.id, sd2.id), viewModel.uiState.value.speedDialFolders.first().itemIds)

        // Drop a 3rd speed dial onto the existing folder
        val mergedIntoExisting = viewModel.mergeSpeedDialsIntoFolder(sd3.id, sdFolderId!!)
        assertEquals(sdFolderId, mergedIntoExisting)
        assertEquals(listOf(sd1.id, sd2.id, sd3.id), viewModel.uiState.value.speedDialFolders.first().itemIds)

        // Rename speed dial folder
        viewModel.renameHomeFolder(sdFolderId, HomeFolderSection.SPEED_DIAL, "Daily")
        assertEquals("Daily", viewModel.uiState.value.speedDialFolders.first().name)

        // Merge two home bookmarks into a folder
        val bms = viewModel.uiState.value.bookmarks.filter { it.showOnHomeScreen }
        assertTrue(bms.size >= 2)
        val bmFolderId = viewModel.mergeHomeBookmarksIntoFolder(bms[1].id, bms[0].id)
        assertNotNull(bmFolderId)
        viewModel.renameHomeFolder(bmFolderId!!, HomeFolderSection.BOOKMARK, "Reading")

        // Save all state on exit and restore fresh state
        viewModel.saveAllStateOnExit(sync = true)
        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertEquals(1, restored.speedDialFolders.size)
        assertEquals("Daily", restored.speedDialFolders.first().name)
        assertEquals(listOf(sd1.id, sd2.id, sd3.id), restored.speedDialFolders.first().itemIds)
        assertEquals(1, restored.homeBookmarkFolders.size)
        assertEquals("Reading", restored.homeBookmarkFolders.first().name)
        assertEquals(listOf(bms[0].id, bms[1].id), restored.homeBookmarkFolders.first().itemIds)

        // Remove 1 item from 3-item folder -> leaves 2
        viewModel.removeItemFromHomeFolder(sdFolderId, sd2.id, HomeFolderSection.SPEED_DIAL)
        assertEquals(listOf(sd1.id, sd3.id), viewModel.uiState.value.speedDialFolders.first().itemIds)

        // Removing another item leaving only 1 auto-dissolves folder back to grid
        viewModel.removeItemFromHomeFolder(sdFolderId, sd3.id, HomeFolderSection.SPEED_DIAL)
        assertTrue(viewModel.uiState.value.speedDialFolders.isEmpty())

        // Ungrouping bookmark folder removes it cleanly
        viewModel.ungroupHomeFolder(bmFolderId, HomeFolderSection.BOOKMARK)
        assertTrue(viewModel.uiState.value.homeBookmarkFolders.isEmpty())
    }

    @Test
    fun `buildHomeGridEntries places folder at anchor position and preserves remaining singles`() {
        val items = listOf(
            SpeedDialItem("1", "One", "https://one.test"),
            SpeedDialItem("2", "Two", "https://two.test"),
            SpeedDialItem("3", "Three", "https://three.test"),
            SpeedDialItem("4", "Four", "https://four.test")
        )
        val folder = HomeIconFolder("f1", "Work", listOf("2", "4"), HomeFolderSection.SPEED_DIAL)
        val entries = buildHomeGridEntries(items, listOf(folder)) { it.id }
        assertEquals(3, entries.size)
        assertTrue(entries[0] is HomeGridEntry.Single && (entries[0] as HomeGridEntry.Single).id == "1")
        assertTrue(entries[1] is HomeGridEntry.Folder && (entries[1] as HomeGridEntry.Folder).items.map { it.id } == listOf("2", "4"))
        assertTrue(entries[2] is HomeGridEntry.Single && (entries[2] as HomeGridEntry.Single).id == "3")
    }

    @Test
    fun `folder popup renders rename at top and 4 icons per row`() {
        val sampleDials = (1..5).map { idx ->
            SpeedDialItem("sd-$idx", "Site$idx", "https://site$idx.example")
        }
        val folder = HomeIconFolder(
            id = "folder-1",
            name = "Tools",
            itemIds = sampleDials.map { it.id },
            section = HomeFolderSection.SPEED_DIAL
        )
        var renamedTo: String? = null
        var openedUrl: String? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                HomeFolderPopupDialog(
                    folder = folder,
                    items = sampleDials.map { it.toTileVisual() },
                    onDismiss = {},
                    onRenameFolder = { renamedTo = it },
                    onItemClick = { clicked -> openedUrl = sampleDials.first { it.id == clicked.id }.url },
                    onEditItem = {},
                    onDeleteItem = {},
                    onRemoveFromFolder = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_folder_popup").assertIsDisplayed()
        composeRule.onNodeWithTag("home_folder_title_text").assertIsDisplayed()
        composeRule.onNodeWithText("Tools").assertIsDisplayed()

        // Row 0 contains first 4 items; Row 1 contains the 5th item (4-column rows)
        val row0Bounds = composeRule.onNodeWithTag("home_folder_row_0").getUnclippedBoundsInRoot()
        val row1Bounds = composeRule.onNodeWithTag("home_folder_row_1").getUnclippedBoundsInRoot()
        val item4Bounds = composeRule.onNodeWithTag("folder_item_sd-4").getUnclippedBoundsInRoot()
        val item5Bounds = composeRule.onNodeWithTag("folder_item_sd-5").getUnclippedBoundsInRoot()
        assertTrue(item4Bounds.top.value >= row0Bounds.top.value - 2f && item4Bounds.bottom.value <= row0Bounds.bottom.value + 2f)
        assertTrue(item5Bounds.top.value >= row1Bounds.top.value - 2f && item5Bounds.top.value > item4Bounds.bottom.value)

        // Rename button at top opens inline rename input and saves new name
        composeRule.onNodeWithTag("home_folder_rename_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_folder_rename_input").assertIsDisplayed()
        composeRule.onNodeWithTag("home_folder_rename_input").performTextReplacement("Dev Apps")
        composeRule.onNodeWithTag("home_folder_rename_confirm").performClick()
        assertEquals("Dev Apps", renamedTo)

        // Clicking an icon inside popup invokes click handler
        composeRule.onNodeWithTag("folder_item_sd-2").performClick()
        assertEquals("https://site2.example", openedUrl)
    }

    @Test
    fun `grabbing a home icon on long press and moving over another icon merges them into a folder`() {
        val dials = listOf(
            SpeedDialItem("sd-a", "Alpha", "https://alpha.example"),
            SpeedDialItem("sd-b", "Beta", "https://beta.example")
        )
        var mergedPair: Pair<String, String>? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    HomeScreen(
                        searchQuery = "",
                        speedDials = dials,
                        bookmarks = listOf(
                            BookmarkItem("bm-1", "Docs", "https://docs.example")
                        ),
                        onSearchQueryChange = {},
                        onSearchSubmit = {},
                        onSpeedDialClick = {},
                        onEditSpeedDial = {},
                        onRemoveSpeedDial = {},
                        onBookmarkClick = {},
                        onEditBookmark = {},
                        onDeleteBookmark = {},
                        onRemoveBookmark = {},
                        showSpeedDials = true,
                        showBookmarks = false,
                        showRecent = false,
                        onMergeSpeedDialsToFolder = { sourceId, targetId ->
                            mergedPair = sourceId to targetId
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val alphaNode = composeRule.onNodeWithTag("speed_dial_alpha")
        val betaBounds = composeRule.onNodeWithTag("speed_dial_beta").getUnclippedBoundsInRoot()
        val alphaBounds = alphaNode.getUnclippedBoundsInRoot()

        val alphaCenterX = (alphaBounds.left + alphaBounds.right) / 2f
        val alphaCenterY = (alphaBounds.top + alphaBounds.bottom) / 2f
        val betaCenterX = (betaBounds.left + betaBounds.right) / 2f
        val betaCenterY = (betaBounds.top + betaBounds.bottom) / 2f
        val deltaX = with(composeRule.density) { (betaCenterX - alphaCenterX).toPx() }
        val deltaY = with(composeRule.density) { (betaCenterY - alphaCenterY).toPx() }

        alphaNode.performTouchInput {
            down(center)
            advanceEventTime(650L)
            moveBy(Offset(deltaX / 2f, deltaY / 2f))
            advanceEventTime(32L)
            moveBy(Offset(deltaX / 2f, deltaY / 2f))
            advanceEventTime(32L)
            up()
        }
        composeRule.waitForIdle()

        assertEquals("sd-a" to "sd-b", mergedPair)
    }

    @Test
    fun `overlay notification pill renders 4dp above toolbar without lifting tab menu`() {
        var showClosed by mutableStateOf(false)
        AppNotificationBus.dismiss()

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK, materialDesignUi = false) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    Box(modifier = Modifier.fillMaxSize().padding(bottom = 38.4.dp)) {
                        TabsBottomSheet(
                            tabs = listOf(BrowserTab(id = "tab-1", title = "Tab 1", url = "")),
                            incognitoTabs = emptyList(),
                            isIncognitoMode = false,
                            activeTabId = "tab-1",
                            onSelectTab = {},
                            onCloseTab = {},
                            onNewTab = {},
                            onToggleIncognito = {},
                            onUndoCloseTab = {},
                            onDismiss = {},
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    BottomToolbar(
                        canGoBack = false,
                        canGoForward = false,
                        tabsCount = 1,
                        onBackClick = {},
                        onForwardClick = {},
                        onHomeClick = {},
                        onTabsClick = {},
                        onMenuClick = {},
                        showClosedTabPopup = false,
                        includeNavigationBarsPadding = false,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                    val appNotif by AppNotificationBus.current.collectAsStateWithLifecycle()
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 48.dp + 4.dp)
                            .zIndex(100f)
                    ) {
                        ClosedTabUndoPill(visible = showClosed, onUndo = {})
                        GlobalStatusNotificationPill(pill = appNotif, onDismiss = { AppNotificationBus.dismiss(it) })
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val menuBoundsBefore = composeRule.onNodeWithTag("tabs_menu_panel").getUnclippedBoundsInRoot()

        composeRule.runOnUiThread { showClosed = true }
        composeRule.waitForIdle()

        val menuBoundsAfter = composeRule.onNodeWithTag("tabs_menu_panel").getUnclippedBoundsInRoot()
        assertTrue(
            "Tabs menu must not shift upward when closed-tab pill appears",
            abs(menuBoundsAfter.bottom.value - menuBoundsBefore.bottom.value) < 1f
        )

        val toolbarBounds = composeRule.onNodeWithTag("bottom_toolbar").getUnclippedBoundsInRoot()
        val closedPillBounds = composeRule.onNodeWithTag("toolbar_closed_tab_undo_pill").getUnclippedBoundsInRoot()
        val gapDp = toolbarBounds.top.value - closedPillBounds.bottom.value
        assertTrue("Expected closed-tab pill ~4dp above toolbar, got $gapDp", abs(gapDp - 4f) <= 1.5f)

        composeRule.runOnUiThread {
            showClosed = false
            AppNotificationBus.show("Settings saved")
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_notification_pill").assertIsDisplayed()
        composeRule.onNodeWithText("Settings saved").assertIsDisplayed()
        AppNotificationBus.dismiss()
    }

    @Test
    fun `adding or moving bookmark into folder creates mirrored Home folder that persists even with one item and removes on folder delete`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)

        val vm = BrowserViewModel()
        vm.createBookmarkFolder("Research", 0xFF6366F1)
        val researchFolder = vm.uiState.value.bookmarkFolders.first { it.name == "Research" }

        vm.addBookmark("Kotlin Docs", "https://kotlinlang.org", researchFolder.id, researchFolder.name)
        val addedBm = vm.uiState.value.bookmarks.first { it.url == "https://kotlinlang.org" }

        val mirrored = vm.uiState.value.homeBookmarkFolders.firstOrNull { it.name == "Research" }
        assertNotNull("Expected mirrored Home folder for Research", mirrored)
        assertEquals(listOf(addedBm.id), mirrored!!.itemIds)

        // Single-item mirrored folder must survive save & restore
        vm.saveAllStateOnExit(sync = true)
        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        val restoredFolder = restored.homeBookmarkFolders.firstOrNull { it.id == mirrored.id }
        assertNotNull("Expected 1-item mirrored folder to survive reload", restoredFolder)
        assertEquals(listOf(addedBm.id), restoredFolder!!.itemIds)

        // Moving bookmark out to Mobile Bookmarks removes empty mirrored folder
        vm.moveBookmarkToFolder(addedBm.id, "folder-mobile", "Mobile Bookmarks")
        assertFalse(vm.uiState.value.homeBookmarkFolders.any { it.id == mirrored.id })

        // Moving it back recreates the mirrored folder
        vm.moveBookmarkToFolder(addedBm.id, researchFolder.id, researchFolder.name)
        assertTrue(vm.uiState.value.homeBookmarkFolders.any { it.id == mirrored.id && addedBm.id in it.itemIds })

        // Deleting the bookmark folder removes the mirrored Home folder and keeps bookmark in folder-mobile
        vm.deleteBookmarkFolders(setOf(researchFolder.id))
        assertFalse(vm.uiState.value.homeBookmarkFolders.any { it.id == mirrored.id })
        assertEquals("folder-mobile", vm.uiState.value.bookmarks.first { it.id == addedBm.id }.folderId)
    }

    @Test
    fun `copyHomeBookmarkFolderToSpeedDial and copyHomeSpeedDialFolderToBookmarks copy whole folder without duplicates`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)

        val vm = BrowserViewModel()
        vm.createBookmarkFolder("Design", 0xFFEC4899)
        val designFolder = vm.uiState.value.bookmarkFolders.first { it.name == "Design" }
        vm.addBookmark("Figma", "https://figma.com", designFolder.id, designFolder.name)
        vm.addBookmark("Dribbble", "https://dribbble.com", designFolder.id, designFolder.name)

        val mirroredBmFolder = vm.uiState.value.homeBookmarkFolders.first { it.name == "Design" }
        val copiedToSd = vm.copyHomeBookmarkFolderToSpeedDial(mirroredBmFolder.id)
        assertEquals(2, copiedToSd)
        val sdFolder = vm.uiState.value.speedDialFolders.firstOrNull { it.name == "Design" }
        assertNotNull(sdFolder)
        assertEquals(2, sdFolder!!.itemIds.size)
        assertTrue(vm.uiState.value.speedDials.any { it.url == "https://figma.com" })
        assertTrue(vm.uiState.value.speedDials.any { it.url == "https://dribbble.com" })

        // Repeat copy adds 0 duplicates
        val dialsBeforeRepeat = vm.uiState.value.speedDials.size
        assertEquals(0, vm.copyHomeBookmarkFolderToSpeedDial(mirroredBmFolder.id))
        assertEquals(dialsBeforeRepeat, vm.uiState.value.speedDials.size)

        // Now merge 2 unique speed dials and copy whole Speed Dial folder to Bookmarks
        vm.addSpeedDial("Linear", "https://linear.app")
        vm.addSpeedDial("Notion", "https://notion.so")
        val linear = vm.uiState.value.speedDials.first { it.url == "https://linear.app" }
        val notion = vm.uiState.value.speedDials.first { it.url == "https://notion.so" }
        val workSdId = vm.mergeSpeedDialsIntoFolder(linear.id, notion.id)!!
        vm.renameHomeFolder(workSdId, HomeFolderSection.SPEED_DIAL, "Workspace")

        val copiedToBm = vm.copyHomeSpeedDialFolderToBookmarks(workSdId)
        assertEquals(2, copiedToBm)
        val createdBmFolder = vm.uiState.value.bookmarkFolders.firstOrNull { it.name == "Workspace" }
        assertNotNull(createdBmFolder)
        val mirroredWorkFolder = vm.uiState.value.homeBookmarkFolders.firstOrNull { it.name == "Workspace" }
        assertNotNull(mirroredWorkFolder)
        assertEquals(2, mirroredWorkFolder!!.itemIds.size)

        // Repeat copy adds 0 duplicates
        val bmsBeforeRepeat = vm.uiState.value.bookmarks.size
        assertEquals(0, vm.copyHomeSpeedDialFolderToBookmarks(workSdId))
        assertEquals(bmsBeforeRepeat, vm.uiState.value.bookmarks.size)
    }

    @Test
    fun `long pressing speed dial or bookmark folder shows copy folder option and invokes callback`() {
        val sd1 = SpeedDialItem("sd-1", "One", "https://one.example")
        val sd2 = SpeedDialItem("sd-2", "Two", "https://two.example")
        val sdFolder = HomeIconFolder("sd-folder-1", "Daily", listOf("sd-1", "sd-2"), HomeFolderSection.SPEED_DIAL)

        val bm1 = BookmarkItem("bm-1", "Alpha", "https://alpha.example", folderId = "folder-news", folderName = "News")
        val bmFolder = HomeIconFolder("bm-sync-folder-news", "News", listOf("bm-1"), HomeFolderSection.BOOKMARK)

        var copiedSdFolder: HomeIconFolder? = null
        var copiedBmFolder: HomeIconFolder? = null
        var activePill by mutableStateOf(0)

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    HomeScreen(
                        searchQuery = "",
                        speedDials = listOf(sd1, sd2),
                        speedDialFolders = listOf(sdFolder),
                        bookmarks = listOf(bm1),
                        bookmarkFoldersOnHome = listOf(bmFolder),
                        onSearchQueryChange = {},
                        onSearchSubmit = {},
                        onSpeedDialClick = {},
                        onEditSpeedDial = {},
                        onRemoveSpeedDial = {},
                        onBookmarkClick = {},
                        onEditBookmark = {},
                        onDeleteBookmark = {},
                        onRemoveBookmark = {},
                        showSpeedDials = true,
                        showBookmarks = true,
                        showRecent = false,
                        selectedPillType = activePill,
                        onSelectPillType = { activePill = it },
                        onCopySpeedDialFolderToBookmark = { copiedSdFolder = it },
                        onCopyBookmarkFolderToSpeedDial = { copiedBmFolder = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Long press Speed Dial folder -> Add to Bookmarks
        composeRule.onNodeWithTag("speed_dial_folder_sd-folder-1").performTouchInput {
            down(center)
            advanceEventTime(650L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add to Bookmarks").assertIsDisplayed()
        composeRule.onNodeWithTag("folder_menu_copy").performClick()
        assertEquals(sdFolder.id, copiedSdFolder?.id)

        // Switch to Bookmarks pill -> single-item mirrored folder renders & long press shows Add to Speed Dial
        composeRule.onNodeWithTag("pill_menu_bookmark").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmark_folder_bm-sync-folder-news").assertIsDisplayed().performTouchInput {
            down(center)
            advanceEventTime(650L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add to Speed Dial").assertIsDisplayed()
        composeRule.onNodeWithTag("folder_menu_copy").performClick()
        assertEquals(bmFolder.id, copiedBmFolder?.id)
    }

    @Test
    fun `removeHomeFolderWithItems removes folder and contained websites and persists`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        BrowserPreferencesStore.init(context)
        val viewModel = BrowserViewModel()
        viewModel.addSpeedDial("One", "https://one-rm.example")
        viewModel.addSpeedDial("Two", "https://two-rm.example")
        viewModel.addSpeedDial("Keep", "https://keep-rm.example")

        val sd1 = viewModel.uiState.value.speedDials.first { it.url.contains("one-rm.example") }
        val sd2 = viewModel.uiState.value.speedDials.first { it.url.contains("two-rm.example") }
        val sdKeep = viewModel.uiState.value.speedDials.first { it.url.contains("keep-rm.example") }
        val sdFolderId = viewModel.mergeSpeedDialsIntoFolder(sd2.id, sd1.id)
        assertNotNull(sdFolderId)

        viewModel.removeHomeFolderWithItems(sdFolderId!!, HomeFolderSection.SPEED_DIAL)
        assertTrue(viewModel.uiState.value.speedDialFolders.none { it.id == sdFolderId })
        assertTrue(viewModel.uiState.value.speedDials.none { it.id == sd1.id || it.id == sd2.id })
        assertTrue(viewModel.uiState.value.speedDials.any { it.id == sdKeep.id })

        val bmList = viewModel.uiState.value.bookmarks.filter { it.showOnHomeScreen }
        assertTrue(bmList.size >= 2)
        val bm1 = bmList[0]
        val bm2 = bmList[1]
        val bmFolderId = viewModel.mergeHomeBookmarksIntoFolder(bm2.id, bm1.id)
        assertNotNull(bmFolderId)

        viewModel.removeHomeFolderWithItems(bmFolderId!!, HomeFolderSection.BOOKMARK)
        assertTrue(viewModel.uiState.value.homeBookmarkFolders.none { it.id == bmFolderId })
        assertTrue(viewModel.uiState.value.bookmarks.none { it.id == bm1.id || it.id == bm2.id })

        viewModel.saveAllStateOnExit(sync = true)
        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertTrue(restored.speedDialFolders.none { it.id == sdFolderId })
        assertTrue(restored.speedDials.none { it.id == sd1.id || it.id == sd2.id })
        assertTrue(restored.homeBookmarkFolders.none { it.id == bmFolderId })
    }

    @Test
    fun `long press on speed dial and bookmark folder shows Remove option`() {
        val sd1 = SpeedDialItem("sd-1", "One", "https://one.example")
        val sd2 = SpeedDialItem("sd-2", "Two", "https://two.example")
        val sdFolder = HomeIconFolder("sd-folder-rm", "Daily", listOf("sd-1", "sd-2"), HomeFolderSection.SPEED_DIAL)

        val bm1 = BookmarkItem("bm-1", "Alpha", "https://alpha.example", folderId = "folder-news", folderName = "News")
        val bmFolder = HomeIconFolder("bm-sync-folder-news", "News", listOf("bm-1"), HomeFolderSection.BOOKMARK)

        val removed = mutableListOf<Pair<String, HomeFolderSection>>()
        var activePill by mutableStateOf(0)

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    HomeScreen(
                        searchQuery = "",
                        speedDials = listOf(sd1, sd2),
                        speedDialFolders = listOf(sdFolder),
                        bookmarks = listOf(bm1),
                        bookmarkFoldersOnHome = listOf(bmFolder),
                        onSearchQueryChange = {},
                        onSearchSubmit = {},
                        onSpeedDialClick = {},
                        onEditSpeedDial = {},
                        onRemoveSpeedDial = {},
                        onBookmarkClick = {},
                        onEditBookmark = {},
                        onDeleteBookmark = {},
                        onRemoveBookmark = {},
                        showSpeedDials = true,
                        showBookmarks = true,
                        showRecent = false,
                        selectedPillType = activePill,
                        onSelectPillType = { activePill = it },
                        onRemoveHomeFolder = { folderId, section -> removed += folderId to section }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("speed_dial_folder_sd-folder-rm").performTouchInput {
            down(center)
            advanceEventTime(650L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_menu_remove").assertIsDisplayed().performClick()
        assertEquals(listOf(sdFolder.id to HomeFolderSection.SPEED_DIAL), removed)

        composeRule.onNodeWithTag("pill_menu_bookmark").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmark_folder_bm-sync-folder-news").assertIsDisplayed().performTouchInput {
            down(center)
            advanceEventTime(650L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_menu_remove").assertIsDisplayed().performClick()
        assertEquals(
            listOf(
                sdFolder.id to HomeFolderSection.SPEED_DIAL,
                bmFolder.id to HomeFolderSection.BOOKMARK
            ),
            removed
        )
    }
}
