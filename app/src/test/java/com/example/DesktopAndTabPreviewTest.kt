package com.example

import android.content.Context
import android.graphics.Bitmap
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.model.BrowserTab
import com.example.ui.BrowserViewModel
import com.example.ui.ThemeMode
import com.example.ui.components.MenuBottomSheet
import com.example.ui.components.TabsBottomSheet
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewCommand
import com.example.webview.WebViewRuntimeConfig
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
class DesktopAndTabPreviewTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `tool menu displays desktop shortcut icon and executes desktop toggle`() {
        val executedTools = mutableListOf<String>()

        composeTestRule.setContent {
            BrowsonTheme {
                MenuBottomSheet(
                    themeMode = ThemeMode.LIGHT,
                    onThemeModeChange = {},
                    onAddBookmark = {},
                    onAddSpeedDial = {},
                    onCloseApp = {},
                    onOpenSettings = {},
                    onExecuteTool = { executedTools.add(it) },
                    isDesktopSite = true,
                    currentUrl = "https://example.com",
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tool_menu_desktop_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tool_menu_bottom_desktop").assertIsDisplayed().performClick()
        assertTrue("desktop" in executedTools)
    }

    @Test
    fun `tabs menu displays open website preview image and desktop badge in tab card`() {
        val preview = Bitmap.createBitmap(120, 180, Bitmap.Config.RGB_565)
        val tabWithPreview = BrowserTab(
            id = "tab-web-1",
            title = "Example Site",
            url = "https://example.com/article",
            isHome = false,
            isIncognito = false,
            previewBitmap = preview,
            isDesktopSite = true
        )
        val tabWithoutPreview = BrowserTab(
            id = "tab-web-2",
            title = "Fallback Site",
            url = "https://kotlinlang.org",
            isHome = false,
            isIncognito = false,
            previewBitmap = null,
            isDesktopSite = false
        )

        composeTestRule.setContent {
            BrowsonTheme {
                TabsBottomSheet(
                    tabs = listOf(tabWithPreview, tabWithoutPreview),
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = tabWithPreview.id,
                    showClosedTabPopup = false,
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onDismissClosedTabPopup = {},
                    onDismiss = {},
                    isDesktopSite = true
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_poster_tab-web-1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_preview_image_tab-web-1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_desktop_badge_tab-web-1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_preview_fallback_tab-web-2").assertIsDisplayed()
    }

    @Test
    fun `tabs menu overflow menu exposes desktop mode and close all options`() {
        var desktopToggled = false
        var closedAll = false

        composeTestRule.setContent {
            BrowsonTheme {
                TabsBottomSheet(
                    tabs = listOf(
                        BrowserTab("tab-1", "Example", "https://example.com", isHome = false),
                        BrowserTab("tab-2", "Home", "", isHome = true)
                    ),
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = "tab-1",
                    showClosedTabPopup = false,
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onDismissClosedTabPopup = {},
                    onDismiss = {},
                    onToggleDesktopSite = { desktopToggled = true },
                    onCloseAllTabs = { closedAll = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tabs_menu_more_btn").performClick()
        composeTestRule.onNodeWithText("Desktop Mode").assertIsDisplayed().performClick()
        assertTrue(desktopToggled)

        composeTestRule.onNodeWithTag("tabs_menu_more_btn").performClick()
        composeTestRule.onNodeWithText("Close All Tabs").assertIsDisplayed().performClick()
        assertTrue(closedAll)
    }

    @Test
    fun `viewmodel captures tab preview on opening tabs and syncs desktop mode to active tab`() = runBlocking {
        val viewModel = BrowserViewModel()
        viewModel.navigateToUrl("https://developer.android.com", "Android Developers")

        val activeId = viewModel.uiState.value.activeTabId
        val captureFuture = async { viewModel.webViewCommands.first() }
        viewModel.openTabsSheet()
        assertEquals(WebViewCommand.CaptureTabPreview, captureFuture.await())
        assertTrue(viewModel.uiState.value.showTabsSheet)

        val preview = Bitmap.createBitmap(100, 140, Bitmap.Config.RGB_565)
        viewModel.updateTabPreview(activeId, preview)
        val updatedTab = viewModel.uiState.value.tabs.first { it.id == activeId }
        assertNotNull(updatedTab.previewBitmap)

        val reloadFuture = async { viewModel.webViewCommands.first() }
        viewModel.toggleDesktopSite()
        assertEquals(WebViewCommand.Reload, reloadFuture.await())
        assertTrue(viewModel.uiState.value.isDesktopSite)
        assertTrue(viewModel.uiState.value.tabs.first { it.id == activeId }.isDesktopSite)

        viewModel.goHome()
        val homeTab = viewModel.uiState.value.tabs.first { it.id == activeId }
        assertTrue(homeTab.isHome)
        assertNull(homeTab.previewBitmap)
    }

    @Test
    fun `system webview applies desktop layout algorithm and mobile subdomain rewrite`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val webView = WebView(context)

        SystemWebViewEngine.applySettings(webView, WebViewRuntimeConfig(isDesktopSite = true))
        assertEquals(WebSettings.LayoutAlgorithm.NORMAL, webView.settings.layoutAlgorithm)
        assertTrue(webView.settings.userAgentString.contains("X11; Linux x86_64"))

        SystemWebViewEngine.applySettings(webView, WebViewRuntimeConfig(isDesktopSite = false))
        assertEquals(WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING, webView.settings.layoutAlgorithm)
        assertFalse(webView.settings.userAgentString.contains("X11; Linux x86_64"))

        assertEquals(
            "https://www.youtube.com/watch?v=123",
            SystemWebViewEngine.resolveDesktopUrlIfMobileSubdomain("https://m.youtube.com/watch?v=123")
        )
        assertEquals(
            "https://en.wikipedia.org/wiki/Android",
            SystemWebViewEngine.resolveDesktopUrlIfMobileSubdomain("https://en.m.wikipedia.org/wiki/Android")
        )
        assertNull(SystemWebViewEngine.resolveDesktopUrlIfMobileSubdomain("https://example.com"))
    }

    @Test
    fun `closing last web tab and undoing restores web url without duplicate tab ids`() {
        val viewModel = BrowserViewModel()
        viewModel.navigateToUrl("https://kotlinlang.org", "Kotlin")
        val originalId = viewModel.uiState.value.activeTabId

        viewModel.closeTab(originalId)
        val afterClose = viewModel.uiState.value
        assertFalse(afterClose.isViewingWeb)
        assertEquals(1, afterClose.tabs.size)
        assertTrue(afterClose.tabs.first().id != originalId)
        assertTrue(afterClose.showClosedTabPopup)

        viewModel.undoCloseTab()
        val afterUndo = viewModel.uiState.value
        assertTrue(afterUndo.isViewingWeb)
        assertEquals(originalId, afterUndo.activeTabId)
        assertEquals("https://kotlinlang.org", afterUndo.currentUrl)
        assertEquals("Kotlin", afterUndo.webPageTitle)
        assertFalse(afterUndo.showClosedTabPopup)
        assertEquals(afterUndo.tabs.size, afterUndo.tabs.map { it.id }.distinct().size)
    }
}
