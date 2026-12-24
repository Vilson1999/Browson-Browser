package com.example

import com.example.model.BookmarkItem
import com.example.model.HistoryItem
import com.example.model.HomeFolderSection
import com.example.model.HomeGridEntry
import com.example.model.HomeIconFolder
import com.example.model.SpeedDialItem
import com.example.model.applyCustomItemOrder
import com.example.model.buildHomeGridEntries
import com.example.model.reorderHomeGridItems
import com.example.ui.BrowserViewModel
import com.example.ui.ToolDragSide
import com.example.ui.components.DragHoverZone
import com.example.ui.components.resolveDirectionalDragHoverZone
import com.example.ui.computeToolReorderTargetIndex
import com.example.ui.resolveToolDragHoverSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDragAndDropReorderTest {

    @Test
    fun `resolveDirectionalDragHoverZone splits target into 30 percent edges and 40 percent center`() {
        assertEquals(
            DragHoverZone.LEFT_20,
            resolveDirectionalDragHoverZone(
                relativePos = 0.29f,
                isHoveredOnLeft = false,
                isHoveredOnRight = false,
                allowCenterGrouping = true
            )
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(
                relativePos = 0.30f,
                isHoveredOnLeft = false,
                isHoveredOnRight = false,
                allowCenterGrouping = true
            )
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(
                relativePos = 0.70f,
                isHoveredOnLeft = false,
                isHoveredOnRight = false,
                allowCenterGrouping = true
            )
        )
        assertEquals(
            DragHoverZone.RIGHT_20,
            resolveDirectionalDragHoverZone(
                relativePos = 0.71f,
                isHoveredOnLeft = false,
                isHoveredOnRight = false,
                allowCenterGrouping = true
            )
        )
        // Same-row directional suppression prevents dead-zone jitter when sliding onto a neighbor
        assertNull(
            resolveDirectionalDragHoverZone(
                relativePos = 0.15f,
                isHoveredOnLeft = false,
                isHoveredOnRight = true,
                allowCenterGrouping = true
            )
        )
        assertNull(
            resolveDirectionalDragHoverZone(
                relativePos = 0.85f,
                isHoveredOnLeft = true,
                isHoveredOnRight = false,
                allowCenterGrouping = true
            )
        )
    }

    @Test
    fun `applyCustomItemOrder places new items ahead while preserving stored order`() {
        val items = listOf("a", "b", "c", "d")
        val ordered = applyCustomItemOrder(
            items = items,
            customOrderKeys = listOf("c", "a", "d"),
            keySelector = { it }
        )
        assertEquals(listOf("b", "c", "a", "d"), ordered)
    }

    @Test
    fun `reorderHomeGridItems moves single items and folder blocks cleanly before or after target`() {
        val items = listOf("1", "2", "3", "4", "5")
        val folders = listOf(
            HomeIconFolder(
                id = "f-1",
                name = "Folder 1",
                itemIds = listOf("2", "3"),
                section = HomeFolderSection.SPEED_DIAL
            )
        )

        // Move single item 1 after folder f-1 (which occupies 2,3) -> [2, 3, 1, 4, 5] or anchor-based placement
        val movedAfterFolder = reorderHomeGridItems(
            items = items,
            folders = folders,
            sourceKey = "1",
            targetKey = "f-1",
            placeAfter = true,
            keySelector = { it }
        )
        val entriesAfterFolder = buildHomeGridEntries(movedAfterFolder, folders) { it }
        val entryIdsAfter = entriesAfterFolder.map {
            when (it) {
                is HomeGridEntry.Single -> it.id
                is HomeGridEntry.Folder -> it.folder.id
            }
        }
        assertEquals(listOf("f-1", "1", "4", "5"), entryIdsAfter)

        // Move folder f-1 after single item 4 -> [1, 4, f-1, 5]
        val movedFolderAfter4 = reorderHomeGridItems(
            items = items,
            folders = folders,
            sourceKey = "f-1",
            targetKey = "4",
            placeAfter = true,
            keySelector = { it }
        )
        val folderEntriesAfter4 = buildHomeGridEntries(movedFolderAfter4, folders) { it }.map {
            when (it) {
                is HomeGridEntry.Single -> it.id
                is HomeGridEntry.Folder -> it.folder.id
            }
        }
        assertEquals(listOf("1", "4", "f-1", "5"), folderEntriesAfter4)
    }

    @Test
    fun `BrowserViewModel reorders speed dials bookmarks and recent items and merges folders across all 3 pills`() {
        val vm = BrowserViewModel()

        // 1. Speed Dial reorder + folder-to-icon / folder-to-folder merge
        val initialDials = vm.uiState.value.speedDials
        assertTrue(initialDials.size >= 3)
        val firstId = initialDials[0].id
        val secondId = initialDials[1].id
        val thirdId = initialDials[2].id

        vm.reorderSpeedDialEntry(sourceKey = firstId, targetKey = thirdId, placeAfter = true)
        val reorderedDialIds = vm.uiState.value.speedDials.map { it.id }
        assertTrue(reorderedDialIds.indexOf(firstId) > reorderedDialIds.indexOf(thirdId))

        val sdFolderId = vm.mergeSpeedDialsIntoFolder(firstId, secondId)
        assertNotNull(sdFolderId)
        vm.mergeSpeedDialsIntoFolder(sdFolderId!!, thirdId)
        val mergedSdFolder = vm.uiState.value.speedDialFolders.first { it.id == sdFolderId }
        assertTrue(setOf(firstId, secondId, thirdId).all { it in mergedSdFolder.itemIds })

        // 2. Bookmark reorder + merge
        vm.addBookmark("Alpha", "https://alpha.example.com")
        vm.addBookmark("Beta", "https://beta.example.com")
        vm.addBookmark("Gamma", "https://gamma.example.com")
        val homeBms = vm.uiState.value.bookmarks.filter { it.showOnHomeScreen }.takeLast(3)
        assertEquals(3, homeBms.size)
        val bmA = homeBms[0].id
        val bmB = homeBms[1].id
        val bmC = homeBms[2].id

        vm.reorderHomeBookmarkEntry(sourceKey = bmA, targetKey = bmC, placeAfter = true)
        val bmOrder = vm.uiState.value.homeBookmarkOrder
        assertTrue(bmOrder.indexOf(bmA) > bmOrder.indexOf(bmC))

        val bmFolderId = vm.mergeHomeBookmarksIntoFolder(bmA, bmB)
        assertNotNull(bmFolderId)
        assertEquals(setOf(bmA, bmB), vm.uiState.value.homeBookmarkFolders.first { it.id == bmFolderId }.itemIds.toSet())

        // 3. Recent reorder + merge + deleteHistory cleanup
        val h1 = HistoryItem(id = "h1", title = "One", url = "https://one.example.com", timestamp = 1000L)
        val h2 = HistoryItem(id = "h2", title = "Two", url = "https://two.example.com", timestamp = 2000L)
        val h3 = HistoryItem(id = "h3", title = "Three", url = "https://three.example.com", timestamp = 3000L)
        val h4 = HistoryItem(id = "h4", title = "Four", url = "https://four.example.com", timestamp = 4000L)
        vm.addTestHistoryForDragDrop(listOf(h1, h2, h3, h4))

        vm.reorderHomeRecentEntry(sourceKey = h1.url, targetKey = h3.url, placeAfter = true)
        val recentOrder = vm.uiState.value.homeRecentOrder
        assertTrue(recentOrder.indexOf(h1.url) > recentOrder.indexOf(h3.url))

        val recFolder1 = vm.mergeHomeRecentIntoFolder(h1.url, h2.url)
        val recFolder2 = vm.mergeHomeRecentIntoFolder(h3.url, h4.url)
        assertNotNull(recFolder1)
        assertNotNull(recFolder2)

        // Merge one recent folder into another recent folder
        val mergedFolderId = vm.mergeHomeRecentIntoFolder(recFolder1!!, recFolder2!!)
        assertEquals(recFolder2, mergedFolderId)
        val finalRecentFolder = vm.uiState.value.homeRecentFolders.first { it.id == recFolder2 }
        assertEquals(setOf(h1.url, h2.url, h3.url, h4.url), finalRecentFolder.itemIds.toSet())

        // Deleting one history URL prunes homeRecentOrder and updates the folder
        vm.deleteHistory(setOf("h1"))
        assertTrue(h1.url !in vm.uiState.value.homeRecentOrder)
        assertEquals(
            setOf(h2.url, h3.url, h4.url),
            vm.uiState.value.homeRecentFolders.first { it.id == recFolder2 }.itemIds.toSet()
        )
    }

    @Test
    fun `tool menu and toolbar reorder splits targets 50_50 left and right and inserts cleanly on release`() {
        assertEquals(ToolDragSide.LEFT, resolveToolDragHoverSide(0.0f))
        assertEquals(ToolDragSide.LEFT, resolveToolDragHoverSide(0.49f))
        assertEquals(ToolDragSide.RIGHT, resolveToolDragHoverSide(0.50f))
        assertEquals(ToolDragSide.RIGHT, resolveToolDragHoverSide(1.0f))

        // Dragging item 0 onto neighbor 1's left half is a no-op; right half moves after 1
        assertNull(computeToolReorderTargetIndex(fromIndex = 0, targetIndex = 1, side = ToolDragSide.LEFT, itemCount = 4))
        assertEquals(1, computeToolReorderTargetIndex(fromIndex = 0, targetIndex = 1, side = ToolDragSide.RIGHT, itemCount = 4))

        // Dragging item 0 onto item 2's left half inserts before 2 (index 1); right half inserts after 2 (index 2)
        assertEquals(1, computeToolReorderTargetIndex(fromIndex = 0, targetIndex = 2, side = ToolDragSide.LEFT, itemCount = 4))
        assertEquals(2, computeToolReorderTargetIndex(fromIndex = 0, targetIndex = 2, side = ToolDragSide.RIGHT, itemCount = 4))

        // Dragging item 3 onto item 1's left half inserts before 1 (index 1); right half inserts after 1 (index 2)
        assertEquals(1, computeToolReorderTargetIndex(fromIndex = 3, targetIndex = 1, side = ToolDragSide.LEFT, itemCount = 4))
        assertEquals(2, computeToolReorderTargetIndex(fromIndex = 3, targetIndex = 1, side = ToolDragSide.RIGHT, itemCount = 4))

        val vm = BrowserViewModel()
        val initialTools = vm.uiState.value.activeToolMenuIds
        assertTrue(initialTools.size >= 4)
        val movedTool = initialTools[0]
        val anchorTool = initialTools[2]
        val toolInsertLeft = computeToolReorderTargetIndex(0, 2, ToolDragSide.LEFT, initialTools.size)!!
        vm.moveToolInMenu(0, toolInsertLeft)
        val afterToolMove = vm.uiState.value.activeToolMenuIds
        assertEquals(afterToolMove.indexOf(anchorTool) - 1, afterToolMove.indexOf(movedTool))

        val initialToolbar = vm.uiState.value.activeToolbarToolIds
        assertTrue(initialToolbar.size >= 4)
        val movedBarIcon = initialToolbar[0]
        val anchorBarIcon = initialToolbar[2]
        val barInsertRight = computeToolReorderTargetIndex(0, 2, ToolDragSide.RIGHT, initialToolbar.size)!!
        vm.moveToolInToolbar(0, barInsertRight)
        val afterBarMove = vm.uiState.value.activeToolbarToolIds
        assertEquals(afterBarMove.indexOf(anchorBarIcon) + 1, afterBarMove.indexOf(movedBarIcon))
    }

    @Test
    fun `shutdownAppCompletely clears menu sheet and active media playback flags`() {
        val vm = BrowserViewModel()
        vm.openMenuSheet()
        vm.setPlayingWebVideo(true)
        assertTrue(vm.uiState.value.showMenuSheet)
        assertTrue(vm.uiState.value.isPlayingWebVideo)

        vm.shutdownAppCompletely()
        assertEquals(false, vm.uiState.value.showMenuSheet)
        assertEquals(false, vm.uiState.value.isPlayingWebVideo)
    }

    @Test
    fun `nearby icons move aside by full slot offsets across single and multiple rows to open drop space`() {
        val centers = listOf(
            androidx.compose.ui.geometry.Offset(50f, 50f),
            androidx.compose.ui.geometry.Offset(150f, 50f),
            androidx.compose.ui.geometry.Offset(250f, 50f),
            androidx.compose.ui.geometry.Offset(350f, 50f),
            androidx.compose.ui.geometry.Offset(50f, 170f),
            androidx.compose.ui.geometry.Offset(150f, 170f)
        )

        // Dragging item 0 before item 2 -> insertion slot 1; item 1 shifts left to slot 0, others stay
        val forwardInsert = com.example.ui.components.computeReorderInsertionIndex(
            fromIndex = 0,
            targetIndex = 2,
            placeAfter = false,
            itemCount = centers.size
        )
        assertEquals(1, forwardInsert)
        assertEquals(
            androidx.compose.ui.geometry.Offset(-100f, 0f),
            com.example.ui.components.computeDisplacedSlotOffset(1, 0, 1, centers)
        )
        assertEquals(
            androidx.compose.ui.geometry.Offset.Zero,
            com.example.ui.components.computeDisplacedSlotOffset(2, 0, 1, centers)
        )

        // Dragging item 0 before item 5 on row 2 -> insertion slot 4; items 1..3 shift left, item 4 wraps up to row 1 end
        val crossRowInsert = com.example.ui.components.computeReorderInsertionIndex(
            fromIndex = 0,
            targetIndex = 5,
            placeAfter = false,
            itemCount = centers.size
        )
        assertEquals(4, crossRowInsert)
        assertEquals(
            androidx.compose.ui.geometry.Offset(300f, -120f),
            com.example.ui.components.computeDisplacedSlotOffset(4, 0, 4, centers)
        )
        assertEquals(
            androidx.compose.ui.geometry.Offset.Zero,
            com.example.ui.components.computeDisplacedSlotOffset(5, 0, 4, centers)
        )

        // Dragging item 3 backward before item 1 -> insertion slot 1; items 1 and 2 both shift right to open slot 1
        val backwardInsert = com.example.ui.components.computeReorderInsertionIndex(
            fromIndex = 3,
            targetIndex = 1,
            placeAfter = false,
            itemCount = centers.size
        )
        assertEquals(1, backwardInsert)
        assertEquals(
            androidx.compose.ui.geometry.Offset(100f, 0f),
            com.example.ui.components.computeDisplacedSlotOffset(1, 3, 1, centers)
        )
        assertEquals(
            androidx.compose.ui.geometry.Offset(100f, 0f),
            com.example.ui.components.computeDisplacedSlotOffset(2, 3, 1, centers)
        )
    }

    @Test
    fun `HomeGridDragState keeps open drop space steady across neighbor edges and clears on center group hover`() {
        val state = com.example.ui.components.HomeGridDragState()
        val ids = listOf("a", "b", "c", "d")
        state.orderedIds = ids
        ids.forEachIndexed { idx, id ->
            val left = idx * 100f
            state.tileBoundsMap[id] = androidx.compose.ui.geometry.Rect(left, 0f, left + 100f, 100f)
        }
        val visual = com.example.ui.components.HomeTileVisualData("a", "A", "", "A", 0xFF000000L)
        state.startDrag("a", visual, androidx.compose.ui.geometry.Offset(50f, 50f))

        // Hovering onto C's left edge (non-adjacent right neighbor) keeps slot 1 open without snapping back
        state.updateDrag(androidx.compose.ui.geometry.Offset(215f, 50f), expandMarginPx = 6f)
        assertEquals(1, state.previewInsertIndex)
        assertEquals(androidx.compose.ui.geometry.Offset(-100f, 0f), state.computeSlotShiftOffset("b"))
        assertEquals(androidx.compose.ui.geometry.Offset.Zero, state.computeSlotShiftOffset("c"))

        // Hovering onto C's center switches to folder grouping (no reorder gap)
        state.updateDrag(androidx.compose.ui.geometry.Offset(250f, 50f), expandMarginPx = 6f)
        assertEquals("c", state.hoveredTargetId)
        assertEquals(DragHoverZone.CENTER_60, state.hoverZone)
        assertNull(state.previewInsertIndex)
        assertEquals(androidx.compose.ui.geometry.Offset.Zero, state.computeSlotShiftOffset("b"))
    }

    @Test
    fun `computeHomeDragAutoScrollSpeedPxPerSec scrolls toward top over address bar and pills and toward bottom over toolbar and nav bar`() {
        val topY = 200f
        val bottomY = 800f
        val minSpeed = 260f
        val maxSpeed = 980f
        val ramp = 96f

        // Inside the grid viewport -> no auto-scroll
        assertEquals(0f, com.example.ui.components.computeHomeDragAutoScrollSpeedPxPerSec(201f, topY, bottomY, minSpeed, maxSpeed, ramp))
        assertEquals(0f, com.example.ui.components.computeHomeDragAutoScrollSpeedPxPerSec(500f, topY, bottomY, minSpeed, maxSpeed, ramp))
        assertEquals(0f, com.example.ui.components.computeHomeDragAutoScrollSpeedPxPerSec(799f, topY, bottomY, minSpeed, maxSpeed, ramp))

        // Unmeasured bounds -> no auto-scroll
        assertEquals(0f, com.example.ui.components.computeHomeDragAutoScrollSpeedPxPerSec(50f, 0f, 0f, minSpeed, maxSpeed, ramp))

        // Over Speed Dial / Bookmark / Recent pills (just above topY) -> negative scroll (reveals earlier items)
        val overPillSpeed = com.example.ui.components.computeHomeDragAutoScrollSpeedPxPerSec(176f, topY, bottomY, minSpeed, maxSpeed, ramp)
        assertTrue(overPillSpeed < -minSpeed && overPillSpeed > -maxSpeed)

        // Over address bar (deep above topY) -> clamped at -maxSpeed
        assertEquals(-maxSpeed, com.example.ui.components.computeHomeDragAutoScrollSpeedPxPerSec(60f, topY, bottomY, minSpeed, maxSpeed, ramp))

        // Over bottom toolbar (just below bottomY) -> positive scroll (reveals later items)
        val overToolbarSpeed = com.example.ui.components.computeHomeDragAutoScrollSpeedPxPerSec(824f, topY, bottomY, minSpeed, maxSpeed, ramp)
        assertTrue(overToolbarSpeed > minSpeed && overToolbarSpeed < maxSpeed)

        // Over navigation bar (deep below bottomY) -> clamped at +maxSpeed
        assertEquals(maxSpeed, com.example.ui.components.computeHomeDragAutoScrollSpeedPxPerSec(940f, topY, bottomY, minSpeed, maxSpeed, ramp))
    }

    @Test
    fun `HomeGridDragState uses live scrolled bounds for sameRow detection`() {
        val state = com.example.ui.components.HomeGridDragState()
        state.orderedIds = listOf("a", "b", "c", "d")
        // Initial pre-scroll layout: row 1 (a, b) at y=0..100, row 2 (c, d) at y=120..220
        state.tileBoundsMap["a"] = androidx.compose.ui.geometry.Rect(0f, 0f, 100f, 100f)
        state.tileBoundsMap["b"] = androidx.compose.ui.geometry.Rect(100f, 0f, 200f, 100f)
        state.tileBoundsMap["c"] = androidx.compose.ui.geometry.Rect(0f, 120f, 100f, 220f)
        state.tileBoundsMap["d"] = androidx.compose.ui.geometry.Rect(100f, 120f, 200f, 220f)

        val visual = com.example.ui.components.HomeTileVisualData("a", "A", "", "A", 0xFF000000L)
        state.startDrag("a", visual, androidx.compose.ui.geometry.Offset(50f, 50f))

        // Scroll content up by 120px so row 2 (c, d) now occupies y=0..100 (old row 1 position)
        state.tileBoundsMap["a"] = androidx.compose.ui.geometry.Rect(0f, -120f, 100f, -20f)
        state.tileBoundsMap["b"] = androidx.compose.ui.geometry.Rect(100f, -120f, 200f, -20f)
        state.tileBoundsMap["c"] = androidx.compose.ui.geometry.Rect(0f, 0f, 100f, 100f)
        state.tileBoundsMap["d"] = androidx.compose.ui.geometry.Rect(100f, 0f, 200f, 100f)

        // Hovering onto C's left edge (now at y=50) should NOT treat C as same-row right neighbor of A
        state.updateDrag(androidx.compose.ui.geometry.Offset(15f, 50f), expandMarginPx = 6f)
        assertEquals("c", state.hoveredTargetId)
        assertEquals(DragHoverZone.LEFT_20, state.hoverZone)
        assertEquals(1, state.previewInsertIndex)
    }

    private fun BrowserViewModel.addTestHistoryForDragDrop(items: List<HistoryItem>) {
        val method = this::class.java.methods.firstOrNull { it.name == "updateSearchInput" }
        assertNotNull(method)
        val field = this::class.java.getDeclaredField("_uiState")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlow = field.get(this) as kotlinx.coroutines.flow.MutableStateFlow<com.example.ui.BrowserUiState>
        stateFlow.value = stateFlow.value.copy(historyItems = items)
    }
}
