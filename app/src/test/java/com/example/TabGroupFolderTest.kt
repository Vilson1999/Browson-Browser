package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.model.BrowserTab
import com.example.model.MAX_TABS_PER_GROUP
import com.example.model.TabMenuEntry
import com.example.model.buildTabMenuEntries
import com.example.ui.BrowserViewModel
import com.example.ui.ThemeMode
import com.example.ui.components.DragHoverZone
import com.example.ui.components.TAB_DRAG_EDGE_ZONE_RATIO
import com.example.ui.components.TabsBottomSheet
import com.example.ui.components.resolveDirectionalDragHoverZone
import com.example.ui.theme.BrowsonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TabGroupFolderTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("browson_app_preferences", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        BrowserPreferencesStore.init(context)
    }

    @Test
    fun `buildTabMenuEntries creates folders for 2 to 4 tabs and treats 1 tab as single`() {
        val tabs = listOf(
            BrowserTab("t1", "One", "https://one.com", isHome = false, groupName = "Study", groupColorHex = 0xFF6366F1),
            BrowserTab("t2", "Two", "https://two.com", isHome = false),
            BrowserTab("t3", "Three", "https://three.com", isHome = false, groupName = "Study", groupColorHex = 0xFF6366F1),
            BrowserTab("t4", "Four", "https://four.com", isHome = false, groupName = "Solo", groupColorHex = 0xFF10B981)
        )
        val entries = buildTabMenuEntries(tabs)
        assertEquals(3, entries.size)
        assertTrue(entries[0] is TabMenuEntry.GroupFolder)
        val folder = entries[0] as TabMenuEntry.GroupFolder
        assertEquals("Study", folder.groupName)
        assertEquals(listOf("t1", "t3"), folder.tabs.map { it.id })
        assertEquals("tab:t2", entries[1].key)
        assertEquals("tab:t4", entries[2].key)
    }

    @Test
    fun `viewmodel enforces max 4 tabs per group and dissolves 1 tab remainder`() {
        val vm = BrowserViewModel()
        val id1 = vm.uiState.value.activeTabId
        vm.navigateToUrl("https://one.example.com", "One")
        vm.openUrlInNewTab("https://two.example.com", isIncognito = false)
        val id2 = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://three.example.com", isIncognito = false)
        val id3 = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://four.example.com", isIncognito = false)
        val id4 = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://five.example.com", isIncognito = false)
        val id5 = vm.uiState.value.activeTabId

        vm.groupTabs(id1, id2)
        val createdGroup = vm.uiState.value.tabs.first { it.id == id2 }.groupName!!
        vm.groupTabs(id3, id2)
        vm.groupTabs(id4, id2)
        assertEquals(MAX_TABS_PER_GROUP, vm.uiState.value.tabs.count { it.groupName == createdGroup })

        // Attempting to add a 5th tab must be rejected
        vm.groupTabs(id5, id2)
        assertEquals(MAX_TABS_PER_GROUP, vm.uiState.value.tabs.count { it.groupName == createdGroup })
        assertNull(vm.uiState.value.tabs.first { it.id == id5 }.groupName)

        // Closing 3 of the 4 grouped tabs leaves 1 remaining tab, which auto-ungroups
        vm.closeTab(id1)
        vm.closeTab(id2)
        vm.closeTab(id3)
        assertNull(vm.uiState.value.tabs.first { it.id == id4 }.groupName)
    }

    @Test
    fun `viewmodel reorders tab entries before and after target cleanly`() {
        val vm = BrowserViewModel()
        val a = vm.uiState.value.activeTabId
        vm.addNewTab(false)
        val b = vm.uiState.value.activeTabId
        vm.addNewTab(false)
        val c = vm.uiState.value.activeTabId

        // Move A after C -> [B, C, A]
        vm.reorderTabMenuEntry(sourceKey = "tab:$a", targetKey = "tab:$c", placeAfter = true)
        assertEquals(listOf(b, c, a), vm.uiState.value.tabs.map { it.id })

        // Move A before B -> [A, B, C]
        vm.reorderTabMenuEntry(sourceKey = "tab:$a", targetKey = "tab:$b", placeAfter = false)
        assertEquals(listOf(a, b, c), vm.uiState.value.tabs.map { it.id })
    }

    @Test
    fun `viewmodel closeAllTabs closes current tabs into history and resets to home tab`() {
        val vm = BrowserViewModel()
        vm.navigateToUrl("https://first.example.com", "First")
        vm.openUrlInNewTab("https://second.example.com", isIncognito = false)
        assertEquals(2, vm.uiState.value.tabs.size)

        vm.closeAllTabs()
        val state = vm.uiState.value
        assertEquals(1, state.tabs.size)
        assertTrue(state.tabs.first().isHome)
        assertFalse(state.isViewingWeb)
        assertFalse(state.showTabsSheet)
        assertEquals(2, state.closedTabsHistory.size)
    }

    @Test
    fun `tab group folder stays in main tab menu and opens inside sheet like main tab menu`() {
        val tabs = listOf(
            BrowserTab("t1", "Alpha", "https://alpha.example.com", isHome = false, groupName = "Research", groupColorHex = 0xFF6366F1),
            BrowserTab("t2", "Beta", "https://beta.example.com", isHome = false, groupName = "Research", groupColorHex = 0xFF6366F1),
            BrowserTab("t3", "Gamma", "https://gamma.example.com", isHome = false)
        )
        var selectedTabId: String? = null

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    TabsBottomSheet(
                        tabs = tabs,
                        incognitoTabs = emptyList(),
                        isIncognitoMode = false,
                        activeTabId = "t3",
                        onSelectTab = { selectedTabId = it },
                        onCloseTab = {},
                        onNewTab = {},
                        onToggleIncognito = {},
                        onUndoCloseTab = {},
                        onDismiss = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Folder and ungrouped tab both appear in main tab menu
        composeTestRule.onNodeWithTag("tab_folder_card_Research").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_poster_t3").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_poster_t1").assertDoesNotExist()

        // Verify per-tab 3-dot menu keeps only Pin, Duplicate, Close Tab (red-circled items deleted)
        composeTestRule.onNodeWithTag("tab_poster_menu_t3", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_poster_menu_pin_t3").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_poster_menu_duplicate_t3").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_poster_menu_close_t3").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tabs Settings").assertDoesNotExist()
        composeTestRule.onNodeWithText("Add to Tab Group").assertDoesNotExist()
        composeTestRule.onNodeWithText("Search Open Tabs").assertDoesNotExist()

        // Dismiss popup menu by clicking back on folder card to open it
        composeTestRule.onNodeWithTag("tab_folder_surface_Research", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()

        // Opened folder view renders tabs inside it just like main tab menu
        composeTestRule.onNodeWithTag("tab_folder_header_Research").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_poster_t1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_poster_t2").assertIsDisplayed()

        // Clicking a tab inside the folder selects it
        composeTestRule.onNodeWithTag("tab_poster_card_t2", useUnmergedTree = true).performClick()
        assertEquals("t2", selectedTabId)

        // Back button returns to main tab menu
        composeTestRule.onNodeWithTag("tab_folder_back_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_folder_card_Research").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_poster_t3").assertIsDisplayed()
    }

    @Test
    fun `tab drag hover uses 30-40-30 zones and turns off facing 30 percent edge by drag direction`() {
        // Grabbed tab moved LEFT onto a tab on its left:
        // left 30% works (LEFT_20), center 40% works (CENTER_60), right 30% is turned off (null).
        assertEquals(
            DragHoverZone.LEFT_20,
            resolveDirectionalDragHoverZone(0.05f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = true)
        )
        assertEquals(
            DragHoverZone.LEFT_20,
            resolveDirectionalDragHoverZone(0.29f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = true)
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(0.30f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = true)
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(0.50f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = true)
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(0.70f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = true)
        )
        assertNull(
            resolveDirectionalDragHoverZone(0.71f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = true)
        )
        assertNull(
            resolveDirectionalDragHoverZone(0.95f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = true)
        )
        assertNull(
            resolveDirectionalDragHoverZone(0.90f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = false)
        )
        assertEquals(
            DragHoverZone.LEFT_20,
            resolveDirectionalDragHoverZone(0.50f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = false)
        )

        // Grabbed tab moved RIGHT onto a tab on its right:
        // left 30% is turned off (null), center 40% works (CENTER_60), right 30% works (RIGHT_20).
        assertNull(
            resolveDirectionalDragHoverZone(0.05f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = true)
        )
        assertNull(
            resolveDirectionalDragHoverZone(0.29f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = true)
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(0.30f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = true)
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(0.50f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = true)
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(0.70f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = true)
        )
        assertEquals(
            DragHoverZone.RIGHT_20,
            resolveDirectionalDragHoverZone(0.71f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = true)
        )
        assertEquals(
            DragHoverZone.RIGHT_20,
            resolveDirectionalDragHoverZone(0.95f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = true)
        )
        assertNull(
            resolveDirectionalDragHoverZone(0.10f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = false)
        )
        assertEquals(
            DragHoverZone.RIGHT_20,
            resolveDirectionalDragHoverZone(0.50f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = false)
        )
    }

    @Test
    fun `tab drag hover uses 35-30-35 zones when using TAB_DRAG_EDGE_ZONE_RATIO`() {
        // Grabbed tab moved LEFT onto a tab on its left:
        // left 35% works (LEFT_20), center 30% works (CENTER_60), right 35% is turned off (null).
        assertEquals(
            DragHoverZone.LEFT_20,
            resolveDirectionalDragHoverZone(0.34f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = true, edgeZoneRatio = TAB_DRAG_EDGE_ZONE_RATIO)
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(0.35f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = true, edgeZoneRatio = TAB_DRAG_EDGE_ZONE_RATIO)
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(0.65f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = true, edgeZoneRatio = TAB_DRAG_EDGE_ZONE_RATIO)
        )
        assertNull(
            resolveDirectionalDragHoverZone(0.66f, isHoveredOnLeft = true, isHoveredOnRight = false, allowCenterGrouping = true, edgeZoneRatio = TAB_DRAG_EDGE_ZONE_RATIO)
        )

        // Grabbed tab moved RIGHT onto a tab on its right:
        // left 35% is turned off (null), center 30% works (CENTER_60), right 35% works (RIGHT_20).
        assertNull(
            resolveDirectionalDragHoverZone(0.34f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = true, edgeZoneRatio = TAB_DRAG_EDGE_ZONE_RATIO)
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(0.35f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = true, edgeZoneRatio = TAB_DRAG_EDGE_ZONE_RATIO)
        )
        assertEquals(
            DragHoverZone.CENTER_60,
            resolveDirectionalDragHoverZone(0.65f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = true, edgeZoneRatio = TAB_DRAG_EDGE_ZONE_RATIO)
        )
        assertEquals(
            DragHoverZone.RIGHT_20,
            resolveDirectionalDragHoverZone(0.66f, isHoveredOnLeft = false, isHoveredOnRight = true, allowCenterGrouping = true, edgeZoneRatio = TAB_DRAG_EDGE_ZONE_RATIO)
        )
    }
}
