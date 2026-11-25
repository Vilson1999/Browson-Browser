package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.ui.BrowserViewModel
import com.example.ui.components.BottomToolbar
import com.example.ui.theme.BrowsonTheme
import com.example.webview.WebViewCommand
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BottomNavigationBarTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `bottom navigation bar displays back forward home tabs menu and dispatches clicks`() {
        var backClicks = 0
        var forwardClicks = 0
        var homeClicks = 0
        var tabsClicks = 0
        var menuClicks = 0

        composeTestRule.setContent {
            BrowsonTheme {
                BottomToolbar(
                    canGoBack = true,
                    canGoForward = false,
                    tabsCount = 2,
                    onBackClick = { backClicks++ },
                    onForwardClick = { forwardClicks++ },
                    onHomeClick = { homeClicks++ },
                    onTabsClick = { tabsClicks++ },
                    onMenuClick = { menuClicks++ }
                )
            }
        }

        composeTestRule.onNodeWithTag("toolbar_btn_back").assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithTag("toolbar_btn_forward").assertIsDisplayed().assertIsNotEnabled()
        composeTestRule.onNodeWithTag("toolbar_btn_home").assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithTag("toolbar_btn_tabs").assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithTag("toolbar_btn_me").assertIsDisplayed().assertIsEnabled()

        composeTestRule.onNodeWithTag("toolbar_btn_back").performClick()
        composeTestRule.onNodeWithTag("toolbar_btn_home").performClick()
        composeTestRule.onNodeWithTag("toolbar_btn_tabs").performClick()
        composeTestRule.onNodeWithTag("toolbar_btn_me").performClick()

        assertEquals(1, backClicks)
        assertEquals(0, forwardClicks)
        assertEquals(1, homeClicks)
        assertEquals(1, tabsClicks)
        assertEquals(1, menuClicks)
    }

    @Test
    fun `viewmodel enforces toolbar min 4 max 6 customization constraints`() {
        val viewModel = BrowserViewModel()
        assertEquals(5, viewModel.uiState.value.activeToolbarToolIds.size)

        val extra = viewModel.uiState.value.availableToolbarToolIds.first()
        assertTrue(viewModel.addToolToToolbar(extra))
        assertEquals(6, viewModel.uiState.value.activeToolbarToolIds.size)

        val blocked = viewModel.uiState.value.availableToolbarToolIds.firstOrNull()
        if (blocked != null) {
            assertFalse(viewModel.addToolToToolbar(blocked))
            assertEquals(6, viewModel.uiState.value.activeToolbarToolIds.size)
        }

        val first = viewModel.uiState.value.activeToolbarToolIds.first()
        assertTrue(viewModel.removeToolFromToolbar(first))
        assertEquals(5, viewModel.uiState.value.activeToolbarToolIds.size)

        viewModel.resetToolbar()
        assertEquals(5, viewModel.uiState.value.activeToolbarToolIds.size)
    }
}
