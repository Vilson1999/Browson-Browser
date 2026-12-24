package com.example

import android.content.Context
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.model.BrowserTab
import com.example.model.UiDesignTier
import com.example.ui.BrowserViewModel
import com.example.ui.ThemeMode
import com.example.ui.components.TabsBottomSheet
import com.example.ui.theme.BrowsonTheme
import com.example.webview.TabWebViewPool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TabControlSettingsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("browson_app_preferences", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        BrowserPreferencesStore.init(context)
    }

    @Test
    fun `defaults set smart tab control ON and running tab OFF`() {
        val vm = BrowserViewModel()
        val state = vm.uiState.value
        assertTrue(state.smartTabControlEnabled)
        assertFalse(state.runningTabLimitEnabled)
        assertTrue(state.runningTabLimitCount in 1..20)
    }

    @Test
    fun `smart tab control applies exact ui tier rules across smooth lite normal balance and high`() {
        val vm = BrowserViewModel()
        vm.navigateToUrl("https://site0.example.com", "Site 0")
        for (i in 1..14) {
            vm.openUrlInNewTab("https://site$i.example.com", isIncognito = false)
        }
        assertEquals(15, vm.uiState.value.tabs.size)
        assertTrue(vm.uiState.value.smartTabControlEnabled)

        val expectedByTier = listOf(
            UiDesignTier.LITE to (1 to 1),          // Smooth: 1 current + 1 bg, 1 frozen, stop 4th+
            UiDesignTier.LITE_BALANCE to (2 to 2),  // Lite: 1 current + 2 bg, 2 frozen, stop 6th+
            UiDesignTier.NORMAL to (3 to 3),        // Normal: 1 current + 3 bg, 3 frozen, stop 8th+
            UiDesignTier.HIGH_BALANCE to (4 to 4),  // Balance: 1 current + 4 bg, 4 frozen, stop 10th+
            UiDesignTier.HIGH to (5 to 5)           // High: 1 current + 5 bg, 5 frozen, stop 12th+
        )

        expectedByTier.forEach { (tier, counts) ->
            val (bgRunning, frozenCount) = counts
            val keptCount = 1 + bgRunning + frozenCount
            vm.setUiDesignTier(tier)
            val state = vm.uiState.value
            assertFalse(state.activeTabId in state.frozenTabIds)
            assertFalse(state.activeTabId in state.stoppedTabIds)
            assertEquals("Frozen count for ${tier.label}", frozenCount, state.frozenTabIds.size)
            assertEquals("Stopped count for ${tier.label}", 15 - keptCount, state.stoppedTabIds.size)
        }

        // Verify TabWebViewPool keeps running + frozen and stops/evicts overflow sessions
        val pool = TabWebViewPool()
        val first15Ids = vm.uiState.value.tabs.map { it.id }
        first15Ids.forEach { id -> pool.getOrCreate(id) { WebView(context) } }
        val newestOf15 = first15Ids.last()

        val frozenNormal = pool.applyTabControlPolicy(
            allWebTabIds = first15Ids,
            activeTabId = newestOf15,
            orderedMruTabIds = first15Ids.asReversed(),
            smartTabControlEnabled = true,
            runningTabLimitEnabled = false,
            runningTabLimitCount = 3,
            isViewingWeb = true,
            isSecondaryScreenOpen = false,
            uiDesignTier = UiDesignTier.NORMAL
        )
        assertFalse(newestOf15 in frozenNormal)
        assertEquals(3, frozenNormal.size)
        assertEquals(8, pool.lastPolicyStoppedTabIds.size)
        assertEquals(4, pool.runningSessionCount)
        assertEquals(7, pool.activeSessionCount)
        assertNotNull(pool.get(newestOf15))
        pool.lastPolicyStoppedTabIds.forEach { stoppedId ->
            assertEquals(null, pool.peek(stoppedId))
        }
        pool.destroyAll()
    }

    @Test
    fun `running tab limit 1 keeps only 1 tab active and freezes all other tabs`() {
        val vm = BrowserViewModel()
        vm.navigateToUrl("https://first.example.com", "First")
        val firstId = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://second.example.com", isIncognito = false)
        val secondId = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://third.example.com", isIncognito = false)
        val thirdId = vm.uiState.value.activeTabId

        vm.setRunningTabLimitEnabled(true)
        vm.setRunningTabLimitCount(1)

        val state = vm.uiState.value
        assertEquals(thirdId, state.activeTabId)
        assertFalse(thirdId in state.frozenTabIds)
        assertTrue(firstId in state.frozenTabIds)
        assertTrue(secondId in state.frozenTabIds)
        assertEquals(2, state.frozenTabIds.size)

        val pool = TabWebViewPool()
        pool.getOrCreate(firstId) { WebView(context) }
        pool.getOrCreate(secondId) { WebView(context) }
        pool.getOrCreate(thirdId) { WebView(context) }

        val frozen = pool.applyTabControlPolicy(
            allWebTabIds = listOf(firstId, secondId, thirdId),
            activeTabId = thirdId,
            orderedMruTabIds = listOf(thirdId, secondId, firstId),
            smartTabControlEnabled = true,
            runningTabLimitEnabled = true,
            runningTabLimitCount = 1,
            isViewingWeb = true,
            isSecondaryScreenOpen = false
        )
        assertEquals(setOf(firstId, secondId), frozen)
        assertEquals(1, pool.runningSessionCount)
        assertEquals(1, pool.activeSessionCount)
        assertNotNull(pool.get(thirdId))
        pool.destroyAll()
    }

    @Test
    fun `running tab limit persists across restart and resets cleanly`() {
        val vm = BrowserViewModel()
        vm.attachPersistence(context)
        vm.setSmartTabControlEnabled(false)
        vm.setRunningTabLimitEnabled(true)
        vm.setRunningTabLimitCount(12)

        val restarted = BrowserViewModel()
        restarted.attachPersistence(context)
        assertFalse(restarted.uiState.value.smartTabControlEnabled)
        assertTrue(restarted.uiState.value.runningTabLimitEnabled)
        assertEquals(12, restarted.uiState.value.runningTabLimitCount)

        restarted.resetAllSettings()
        assertTrue(restarted.uiState.value.smartTabControlEnabled)
        assertFalse(restarted.uiState.value.runningTabLimitEnabled)
    }

    @Test
    fun `tabs menu displays frozen badge and cleaned options menu with close all tabs`() {
        var closeAllClicked = false

        val tabs = listOf(
            BrowserTab("tab-1", "One", "https://one.example.com", isHome = false),
            BrowserTab("tab-2", "Two", "https://two.example.com", isHome = false)
        )

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                TabsBottomSheet(
                    tabs = tabs,
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = "tab-2",
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onDismiss = {},
                    onCloseAllTabs = { closeAllClicked = true },
                    frozenTabIds = setOf("tab-1")
                )
            }
        }

        composeTestRule.waitForIdle()
        // Selected tab-2 opens centered; scroll to left neighbor tab-1 to verify its frozen badge
        composeTestRule.onNodeWithTag("tabs_main_row").performScrollToNode(hasTestTag("tab_poster_tab-1"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_frozen_badge_tab-1", useUnmergedTree = true).assertIsDisplayed()

        // Open Tabs options menu -> removed items must not exist, Close All Tabs triggers callback
        composeTestRule.onNodeWithTag("tab_menu_options_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_menu_settings").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tab_menu_new_normal_tab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_menu_new_incognito_tab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_menu_close_all_tabs").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(closeAllClicked)
    }
}
