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
            UiDesignTier.LITE to (1 to 1),          // Smooth: 1 current + 1 bg, 1 frozen, stop > 3
            UiDesignTier.LITE_BALANCE to (1 to 2),  // Lite: 1 current + 1 bg, 2 frozen, stop > 4
            UiDesignTier.NORMAL to (2 to 3),        // Normal: 1 current + 2 bg, 3 frozen, stop > 6
            UiDesignTier.HIGH_BALANCE to (3 to 3),  // Balance: 1 current + 3 bg, 3 frozen, stop > 7
            UiDesignTier.HIGH to (4 to 4)           // High: 1 current + 4 bg, 4 frozen, stop > 9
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
        assertEquals(9, pool.lastPolicyStoppedTabIds.size)
        assertEquals(3, pool.runningSessionCount)
        assertEquals(6, pool.activeSessionCount)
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

    @Test
    fun `smart tab control prioritizes actively reused and long-used tabs over brief glances`() {
        val nowMs = 10_000_000L
        val ids = listOf("active", "brief-recent", "reused-important", "old-unused", "mid-ok")
        val usage = mapOf(
            "active" to TabWebViewPool.TabUsageMetrics(
                tabId = "active",
                openedAtMs = nowMs - 20 * 60_000L,
                lastActiveAtMs = nowMs,
                totalActiveMs = 10 * 60_000L,
                activationCount = 4
            ),
            // More recent in MRU order, but only briefly glanced once.
            "brief-recent" to TabWebViewPool.TabUsageMetrics(
                tabId = "brief-recent",
                openedAtMs = nowMs - 6 * 60_000L,
                lastActiveAtMs = nowMs - 6 * 60_000L,
                totalActiveMs = 10_000L,
                activationCount = 1
            ),
            // Slightly older than brief-recent, but heavily reused & read for 12 minutes.
            "reused-important" to TabWebViewPool.TabUsageMetrics(
                tabId = "reused-important",
                openedAtMs = nowMs - 40 * 60_000L,
                lastActiveAtMs = nowMs - 7 * 60_000L,
                totalActiveMs = 12 * 60_000L,
                activationCount = 6
            ),
            "mid-ok" to TabWebViewPool.TabUsageMetrics(
                tabId = "mid-ok",
                openedAtMs = nowMs - 15 * 60_000L,
                lastActiveAtMs = nowMs - 2 * 60_000L,
                totalActiveMs = 2 * 60_000L,
                activationCount = 2
            ),
            "old-unused" to TabWebViewPool.TabUsageMetrics(
                tabId = "old-unused",
                openedAtMs = nowMs - 30 * 60_000L,
                lastActiveAtMs = nowMs - 20 * 60_000L,
                totalActiveMs = 15_000L,
                activationCount = 1
            )
        )

        // Smooth tier at 4 GiB RAM: 1 active + 1 bg running, 1 frozen, rest stopped.
        val plan = TabWebViewPool.computeTabControlPolicy(
            allWebTabIds = ids,
            activeTabId = "active",
            orderedMruTabIds = listOf("active", "mid-ok", "brief-recent", "reused-important", "old-unused"),
            smartTabControlEnabled = true,
            runningTabLimitEnabled = false,
            runningTabLimitCount = 3,
            deviceRamGib = 4.0f,
            uiDesignTier = UiDesignTier.LITE,
            tabUsageById = usage,
            nowMs = nowMs
        )

        val reusedScore = TabWebViewPool.computeTabEngagementScore(usage.getValue("reused-important"), mruIndex = 3, nowMs = nowMs)
        val briefScore = TabWebViewPool.computeTabEngagementScore(usage.getValue("brief-recent"), mruIndex = 2, nowMs = nowMs)
        assertTrue("Reused tab should outrank brief glance tab", reusedScore > briefScore)

        assertTrue("active" in plan.activeTabIds)
        assertTrue("reused-important" in plan.frozenTabIds || "reused-important" in plan.activeTabIds)
        assertTrue("old-unused" in plan.stoppedTabIds)
    }

    @Test
    fun `smart tab control auto-freezes and auto-stops forgotten tabs using ram-scaled thresholds with grace`() {
        val nowMs = 100_000_000L
        val ids = listOf("active", "forgotten-freeze", "reused-grace", "forgotten-stop", "reused-still-frozen")
        val usage = mapOf(
            "active" to TabWebViewPool.TabUsageMetrics("active", nowMs - 60 * 60_000L, nowMs, 5 * 60_000L, 2),
            // 4 GiB RAM thresholds: freeze=8m, stop=25m (1.5x grace for reused => freeze=12m, stop=37.5m)
            "forgotten-freeze" to TabWebViewPool.TabUsageMetrics("forgotten-freeze", nowMs - 20 * 60_000L, nowMs - 9 * 60_000L, 20_000L, 1),
            "reused-grace" to TabWebViewPool.TabUsageMetrics("reused-grace", nowMs - 20 * 60_000L, nowMs - 9 * 60_000L, 6 * 60_000L, 3),
            "forgotten-stop" to TabWebViewPool.TabUsageMetrics("forgotten-stop", nowMs - 40 * 60_000L, nowMs - 26 * 60_000L, 10_000L, 1),
            "reused-still-frozen" to TabWebViewPool.TabUsageMetrics("reused-still-frozen", nowMs - 40 * 60_000L, nowMs - 26 * 60_000L, 8 * 60_000L, 4)
        )

        // High tier allows 5 running + 4 frozen, so all freeze/stop below comes from forget thresholds.
        val plan = TabWebViewPool.computeTabControlPolicy(
            allWebTabIds = ids,
            activeTabId = "active",
            orderedMruTabIds = ids,
            smartTabControlEnabled = true,
            runningTabLimitEnabled = false,
            runningTabLimitCount = 3,
            deviceRamGib = 4.0f,
            uiDesignTier = UiDesignTier.HIGH,
            tabUsageById = usage,
            nowMs = nowMs
        )

        assertTrue("reused-grace should stay running via 1.5x grace", "reused-grace" in plan.activeTabIds)
        assertTrue("forgotten-freeze should auto-freeze after 8m", "forgotten-freeze" in plan.frozenTabIds)
        assertTrue("reused-still-frozen should only freeze (not stop) at 26m", "reused-still-frozen" in plan.frozenTabIds)
        assertTrue("forgotten-stop should auto-stop after 25m", "forgotten-stop" in plan.stoppedTabIds)
    }

    @Test
    fun `low device ram tightens smart tab limits and shortens forget thresholds while high ram relaxes them`() {
        val lowThresholds = TabWebViewPool.smartTabThresholdsForRam(2.0f)
        val midThresholds = TabWebViewPool.smartTabThresholdsForRam(4.0f)
        val highThresholds = TabWebViewPool.smartTabThresholdsForRam(8.0f)

        assertEquals(3L * 60_000L, lowThresholds.forgetFreezeIdleMs)
        assertEquals(10L * 60_000L, lowThresholds.forgetStopIdleMs)
        assertEquals(8L * 60_000L, midThresholds.forgetFreezeIdleMs)
        assertEquals(25L * 60_000L, midThresholds.forgetStopIdleMs)
        assertEquals(15L * 60_000L, highThresholds.forgetFreezeIdleMs)
        assertEquals(45L * 60_000L, highThresholds.forgetStopIdleMs)

        val ultraLowNormal = TabWebViewPool.smartTabLimitsForTier(UiDesignTier.NORMAL, deviceRamGib = 1.5f)
        assertEquals(0, ultraLowNormal.maxBackgroundRunningTabs)
        assertEquals(1, ultraLowNormal.maxFrozenTabs)

        val lowNormal = TabWebViewPool.smartTabLimitsForTier(UiDesignTier.NORMAL, deviceRamGib = 2.5f)
        assertEquals(1, lowNormal.maxBackgroundRunningTabs)
        assertEquals(2, lowNormal.maxFrozenTabs)

        val standardNormal = TabWebViewPool.smartTabLimitsForTier(UiDesignTier.NORMAL, deviceRamGib = 4.0f)
        assertEquals(2, standardNormal.maxBackgroundRunningTabs)
        assertEquals(3, standardNormal.maxFrozenTabs)

        val highNormal = TabWebViewPool.smartTabLimitsForTier(UiDesignTier.NORMAL, deviceRamGib = 8.0f)
        assertEquals(2, highNormal.maxBackgroundRunningTabs)
        assertEquals(3, highNormal.maxFrozenTabs)
    }

    @Test
    fun `viewModel tracks dwell time revisits and auto-freezes and stops forgotten tabs with manual freeze off`() {
        val originalRam = TabWebViewPool.detectedDeviceRamGib
        TabWebViewPool.detectedDeviceRamGib = 4.0f
        try {
            var fakeNow = 1_000_000L
            val vm = BrowserViewModel()
            vm.clockMsProvider = { fakeNow }
            vm.setTabFreezeEnabled(false)
            vm.setUiDesignTier(UiDesignTier.HIGH)

            // Open tab A and spend 6 minutes on it.
            vm.navigateToUrl("https://alpha.example.com", "Alpha")
            val tabA = vm.uiState.value.activeTabId
            fakeNow += 6L * 60_000L
            vm.evaluateTimedTabFreeze(fakeNow)

            // Open tab B briefly and revisit tab A, then switch to tab C.
            vm.openUrlInNewTab("https://beta.example.com", isIncognito = false)
            val tabB = vm.uiState.value.activeTabId
            fakeNow += 10_000L
            vm.selectTab(tabA)
            fakeNow += 10_000L
            vm.openUrlInNewTab("https://gamma.example.com", isIncognito = false)
            val tabC = vm.uiState.value.activeTabId

            val statsA = vm.uiState.value.tabUsageStats[tabA]
            val statsB = vm.uiState.value.tabUsageStats[tabB]
            assertNotNull(statsA)
            assertNotNull(statsB)
            assertTrue("Tab A should record >= 6m active time", (statsA?.totalActiveMs ?: 0L) >= 6L * 60_000L)
            assertTrue("Tab A should count revisits", (statsA?.activationCount ?: 0) >= 2)
            assertTrue("Tab B should be a brief glance", statsB?.isBriefGlance == true)

            // Advance 9 minutes with manual freeze OFF: tab B freezes (8m), tab A stays active (12m grace).
            fakeNow += 9L * 60_000L
            vm.evaluateTimedTabFreeze(fakeNow)
            val after9m = vm.uiState.value
            assertFalse(tabC in after9m.frozenTabIds)
            assertTrue("Forgotten brief tab B should auto-freeze at 9m", tabB in after9m.frozenTabIds)
            assertFalse("Actively used tab A should stay active at 9m via grace", tabA in after9m.frozenTabIds)

            // Advance another 17 minutes (total ~26m idle): tab B stops (25m), tab A freezes (not stopped yet, 37.5m grace).
            fakeNow += 17L * 60_000L
            vm.evaluateTimedTabFreeze(fakeNow)
            val after26m = vm.uiState.value
            assertTrue("Forgotten brief tab B should auto-stop after 25m", tabB in after26m.stoppedTabIds)
            assertTrue("Actively used tab A should freeze after grace period", tabA in after26m.frozenTabIds)
            assertFalse("Actively used tab A should not stop before 37.5m grace", tabA in after26m.stoppedTabIds)
        } finally {
            TabWebViewPool.detectedDeviceRamGib = originalRam
        }
    }
}
