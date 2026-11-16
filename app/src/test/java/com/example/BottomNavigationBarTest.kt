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
    fun `bottom navigation bar displays back forward refresh home and controls webview actions`() {
        var backClicks = 0
        var forwardClicks = 0
        var refreshClicks = 0
        var homeClicks = 0

        composeTestRule.setContent {
            BrowsonTheme {
                BottomToolbar(
                    canGoBack = true,
                    canGoForward = false,
                    tabsCount = 2,
                    isViewingWeb = true,
                    isPageLoading = false,
                    onBackClick = { backClicks++ },
                    onForwardClick = { forwardClicks++ },
                    onRefreshClick = { refreshClicks++ },
                    onHomeClick = { homeClicks++ },
                    onTabsClick = {},
                    onMenuClick = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("toolbar_btn_back").assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithTag("toolbar_btn_forward").assertIsDisplayed().assertIsNotEnabled()
        composeTestRule.onNodeWithTag("toolbar_btn_refresh").assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithTag("toolbar_btn_home").assertIsDisplayed().assertIsEnabled()

        composeTestRule.onNodeWithTag("toolbar_btn_back").performClick()
        composeTestRule.onNodeWithTag("toolbar_btn_refresh").performClick()
        composeTestRule.onNodeWithTag("toolbar_btn_home").performClick()

        assertEquals(1, backClicks)
        assertEquals(0, forwardClicks)
        assertEquals(1, refreshClicks)
        assertEquals(1, homeClicks)
    }

    @Test
    fun `bottom navigation bar hides forward when alwaysShowForward is false and canGoForward is false`() {
        composeTestRule.setContent {
            BrowsonTheme {
                BottomToolbar(
                    canGoBack = true,
                    canGoForward = false,
                    tabsCount = 1,
                    isViewingWeb = true,
                    alwaysShowForwardButton = false,
                    showContextualRefresh = true,
                    onBackClick = {},
                    onForwardClick = {},
                    onRefreshClick = {},
                    onHomeClick = {},
                    onTabsClick = {},
                    onMenuClick = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("toolbar_btn_back").assertIsDisplayed()
        composeTestRule.onNodeWithTag("toolbar_btn_forward").assertDoesNotExist()
        composeTestRule.onNodeWithTag("toolbar_btn_refresh").assertIsDisplayed()
        composeTestRule.onNodeWithTag("toolbar_btn_home").assertIsDisplayed()
    }

    @Test
    fun `viewmodel emits reload and stop loading commands and persists customization flags`() = runBlocking {
        val viewModel = BrowserViewModel()
        viewModel.navigateToUrl("https://example.com", "Example")
        assertTrue(viewModel.uiState.value.isViewingWeb)

        // When idle, reloadOrStopCurrentPage emits Reload
        viewModel.setPageLoading(false)
        val reloadFuture = async { viewModel.webViewCommands.first() }
        viewModel.reloadOrStopCurrentPage()
        assertEquals(WebViewCommand.Reload, reloadFuture.await())

        // When loading, reloadOrStopCurrentPage emits StopLoading and clears isPageLoading
        viewModel.setPageLoading(true)
        val stopFuture = async { viewModel.webViewCommands.first() }
        viewModel.reloadOrStopCurrentPage()
        assertEquals(WebViewCommand.StopLoading, stopFuture.await())
        assertFalse(viewModel.uiState.value.isPageLoading)

        // Customization toggles and nav_refresh tool addition
        assertTrue("nav_refresh" in viewModel.uiState.value.availableToolbarToolIds)
        assertTrue(viewModel.addToolToToolbar("nav_refresh"))
        assertTrue("nav_refresh" in viewModel.uiState.value.activeToolbarToolIds)

        viewModel.setShowNavBarLabels(false)
        viewModel.setToolbarPosition("Top")
        viewModel.setAlwaysShowForwardButton(false)
        viewModel.setShowTabCounterBadge(false)
        viewModel.setShowContextualRefresh(false)

        assertFalse(viewModel.uiState.value.showNavBarLabels)
        assertEquals("Top", viewModel.uiState.value.toolbarPosition)
        assertFalse(viewModel.uiState.value.alwaysShowForwardButton)
        assertFalse(viewModel.uiState.value.showTabCounterBadge)
        assertFalse(viewModel.uiState.value.showContextualRefresh)

        viewModel.resetToolbar()
        assertTrue(viewModel.uiState.value.showNavBarLabels)
        assertEquals("Bottom", viewModel.uiState.value.toolbarPosition)
        assertTrue(viewModel.uiState.value.alwaysShowForwardButton)
    }
}
