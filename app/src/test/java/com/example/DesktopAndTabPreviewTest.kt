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
    fun `tool menu executes desktop toggle when clicked`() {
        val executedTools = mutableListOf<String>()

        composeTestRule.setContent {
            BrowsonTheme {
                MenuBottomSheet(
                    themeMode = ThemeMode.LIGHT,
                    onThemeModeChange = {},
                    onAddSpeedDial = {},
                    onOpenSettings = {},
                    onOpenBookmarks = {},
                    onToolSelected = { executedTools.add(it) },
                    activeToolIds = listOf("desktop", "bookmarks", "history", "downloads"),
                    desktopMode = true,
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tool_desktop").assertIsDisplayed().performClick()
        assertTrue("desktop" in executedTools)
    }

    @Test
    fun `viewmodel toggles desktop mode cleanly`() {
        val viewModel = BrowserViewModel()
        assertFalse(viewModel.uiState.value.desktopMode)

        viewModel.toggleDesktopMode()
        assertTrue(viewModel.uiState.value.desktopMode)

        viewModel.setDesktopMode(false)
        assertFalse(viewModel.uiState.value.desktopMode)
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

    @Test
    fun `tabs bottom sheet shows low quality open page preview without address bar`() {
        val previewBitmap = Bitmap.createBitmap(200, 320, Bitmap.Config.RGB_565)
        val openTab = BrowserTab(
            id = "tab-web-1",
            title = "Kotlin Docs",
            url = "https://kotlinlang.org/docs/home.html",
            isHome = false
        )
        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                TabsBottomSheet(
                    tabs = listOf(openTab),
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = openTab.id,
                    showClosedTabPopup = false,
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onDismissClosedTabPopup = {},
                    onDismiss = {},
                    tabPreviews = mapOf(openTab.id to previewBitmap)
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_poster_tab-web-1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_preview_image_tab-web-1", useUnmergedTree = true).assertIsDisplayed()
    }
}
