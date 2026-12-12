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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.model.BrowserTab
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
    fun `smart tab control freezes older tabs and caps live webviews across 15 and 50 open tabs`() {
        val vm = BrowserViewModel()
        vm.navigateToUrl("https://site0.example.com", "Site 0")
        for (i in 1..49) {
            vm.openUrlInNewTab("https://site$i.example.com", isIncognito = false)
        }

        val state = vm.uiState.value
        assertEquals(50, state.tabs.size)
        assertTrue(state.smartTabControlEnabled)
        // Active newest tab is never frozen; 49 older tabs freeze under heavy load (50 tabs)
        assertFalse(state.activeTabId in state.frozenTabIds)
        assertEquals(49, state.frozenTabIds.size)

        // Verify TabWebViewPool freezes and evicts older sessions when 15+ tabs are created
        val pool = TabWebViewPool()
        val first15Ids = state.tabs.take(15).map { it.id }
        first15Ids.forEach { id -> pool.getOrCreate(id) { WebView(context) } }
        val newestOf15 = first15Ids.last()
        val frozen15 = pool.applyTabControlPolicy(
            allWebTabIds = first15Ids,
            activeTabId = newestOf15,
            orderedMruTabIds = first15Ids.asReversed(),
            smartTabControlEnabled = true,
            runningTabLimitEnabled = false,
            runningTabLimitCount = 3,
            isViewingWeb = true,
            isSecondaryScreenOpen = false
        )
        assertFalse(newestOf15 in frozen15)
        assertEquals(13, frozen15.size)
        assertTrue(pool.activeSessionCount <= 3)
        assertNotNull(pool.get(newestOf15))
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
    fun `tabs menu settings displays smart control default on, running tab default off, and 1 to 20 picker`() {
        var smartEnabled by mutableStateOf(true)
        var runningEnabled by mutableStateOf(false)
        var runningCount by mutableIntStateOf(3)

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
                    frozenTabIds = setOf("tab-1"),
                    smartTabControlEnabled = smartEnabled,
                    onToggleSmartTabControl = { smartEnabled = it },
                    runningTabLimitEnabled = runningEnabled,
                    onToggleRunningTabLimit = { runningEnabled = it },
                    runningTabLimitCount = runningCount,
                    onRunningTabLimitCountChange = { runningCount = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        // Frozen badge renders on frozen tab card
        composeTestRule.onNodeWithTag("tab_frozen_badge_tab-1", useUnmergedTree = true).assertIsDisplayed()

        // Open Tabs options menu -> Tabs Settings
        composeTestRule.onNodeWithTag("tab_menu_options_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_menu_settings").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tab_settings_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_smart_tab_control").assertIsOn()
        composeTestRule.onNodeWithTag("toggle_running_tab").assertIsOff()

        // Toggle Running Tab ON and choose 1 (with 1..20 visible)
        composeTestRule.onNodeWithTag("toggle_running_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("toggle_running_tab").assertIsOn()

        composeTestRule.onNodeWithTag("running_tab_count_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("running_tab_count_20").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("running_tab_count_1").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, runningCount)
        assertTrue(runningEnabled)

        // Toggle Smart Tab Control OFF
        composeTestRule.onNodeWithTag("toggle_smart_tab_control").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertFalse(smartEnabled)
    }
}
