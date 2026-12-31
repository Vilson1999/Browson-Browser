package com.example

import android.content.Context
import android.graphics.Bitmap
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.model.BrowserTab
import com.example.model.ClosedTabEntry
import com.example.ui.BrowserViewModel
import com.example.ui.ThemeMode
import com.example.ui.settingsAppearanceSubPage
import com.example.ui.settingsBrowserControlsSubPage
import com.example.ui.components.BottomToolbar
import com.example.ui.components.MenuBottomSheet
import com.example.ui.components.TabsBottomSheet
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewCommand
import com.example.webview.WebViewRuntimeConfig
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
class DesktopAndTabPreviewTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `tool menu omits desktop icon even when passed in activeToolIds`() {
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
        composeTestRule.onNodeWithTag("tool_desktop").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tool_bookmarks").assertIsDisplayed()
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
        assertEquals(WebSettings.LayoutAlgorithm.NORMAL, webView.settings.layoutAlgorithm)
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

    @Test
    fun `closed tabs history keeps recently closed at top and supports selective reopen and clear`() {
        val viewModel = BrowserViewModel()
        val tabAId = viewModel.uiState.value.activeTabId
        viewModel.navigateToUrl("https://a.example.com", "Site A")

        viewModel.addNewTab(isIncognito = false)
        val tabBId = viewModel.uiState.value.activeTabId
        viewModel.navigateToUrl("https://b.example.com", "Site B")

        viewModel.addNewTab(isIncognito = false)
        val tabCId = viewModel.uiState.value.activeTabId
        viewModel.navigateToUrl("https://c.example.com", "Site C")

        viewModel.closeTab(tabAId)
        viewModel.closeTab(tabBId)
        viewModel.closeTab(tabCId)

        val closedOrder = viewModel.uiState.value.closedTabsHistory.map { it.tab.id }
        assertEquals(listOf(tabCId, tabBId, tabAId), closedOrder)

        // Dismissing the 3s pill must keep all closed tabs in history
        viewModel.dismissClosedTabPopup()
        assertFalse(viewModel.uiState.value.showClosedTabPopup)
        assertEquals(listOf(tabCId, tabBId, tabAId), viewModel.uiState.value.closedTabsHistory.map { it.tab.id })

        // Reopen Site B specifically
        viewModel.reopenClosedTab(tabBId)
        assertEquals(tabBId, viewModel.uiState.value.activeTabId)
        assertEquals("https://b.example.com", viewModel.uiState.value.currentUrl)
        assertEquals(listOf(tabCId, tabAId), viewModel.uiState.value.closedTabsHistory.map { it.tab.id })

        // Clear remaining history
        viewModel.clearClosedTabsHistory()
        assertTrue(viewModel.uiState.value.closedTabsHistory.isEmpty())
    }

    @Test
    fun `tabs sheet enforces 9_16 posters centered for 1 or 2 tabs and 2_5 across for 3 tabs`() {
        val tab1 = BrowserTab(id = "t1", title = "One", url = "https://one.com", isHome = false)
        val tab2 = BrowserTab(id = "t2", title = "Two", url = "https://two.com", isHome = false)
        val tab3 = BrowserTab(id = "t3", title = "Three", url = "https://three.com", isHome = false)

        // Case 1: Single tab centered and 9:16 ratio
        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    TabsBottomSheet(
                        tabs = listOf(tab1),
                        incognitoTabs = emptyList(),
                        isIncognitoMode = false,
                        activeTabId = tab1.id,
                        onSelectTab = {},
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
        val panelBounds = composeTestRule.onNodeWithTag("tabs_menu_panel").getUnclippedBoundsInRoot()
        val panelCenterX = (panelBounds.left.value + panelBounds.right.value) / 2f
        val singleBounds = composeTestRule.onNodeWithTag("tab_poster_t1").getUnclippedBoundsInRoot()
        val singleWidth = singleBounds.right.value - singleBounds.left.value
        val singleHeight = singleBounds.bottom.value - singleBounds.top.value
        val ratio = singleWidth / singleHeight
        assertTrue("Expected 9:16 ratio (~0.5625), got $ratio", abs(ratio - (9f / 16f)) < 0.02f)
        val singleCenterX = (singleBounds.left.value + singleBounds.right.value) / 2f
        assertTrue(
            "Expected single poster centered near $panelCenterX, got $singleCenterX",
            abs(singleCenterX - panelCenterX) < 4f
        )

        val cardBounds = composeTestRule.onNodeWithTag("tab_poster_card_t1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val topInset = cardBounds.top.value - singleBounds.top.value
        val bottomInset = singleBounds.bottom.value - cardBounds.bottom.value
        val cardHeightActual = cardBounds.bottom.value - cardBounds.top.value
        val expectedPanelHeight = singleHeight + 80f
        val actualPanelHeight = panelBounds.bottom.value - panelBounds.top.value
        assertTrue(
            "Expected 4% top inset (~${singleHeight * 0.04f}), got $topInset",
            abs(topInset - singleHeight * 0.04f) < 2f
        )
        assertTrue(
            "Expected 4% bottom inset (~${singleHeight * 0.04f}), got $bottomInset",
            abs(bottomInset - singleHeight * 0.04f) < 2f
        )
        assertTrue(
            "Expected poster card height ~92% of slot (${singleHeight * 0.92f}), got $cardHeightActual",
            abs(cardHeightActual - singleHeight * 0.92f) < 2f
        )
        assertTrue(
            "Expected panel background height unchanged (~$expectedPanelHeight), got $actualPanelHeight",
            abs(actualPanelHeight - expectedPanelHeight) < 2f
        )
    }

    @Test
    fun `tabs sheet centers 2 tabs symmetrically`() {
        val tab1 = BrowserTab(id = "t1", title = "One", url = "https://one.com", isHome = false)
        val tab2 = BrowserTab(id = "t2", title = "Two", url = "https://two.com", isHome = false)

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    TabsBottomSheet(
                        tabs = listOf(tab1, tab2),
                        incognitoTabs = emptyList(),
                        isIncognitoMode = false,
                        activeTabId = tab1.id,
                        onSelectTab = {},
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
        val panelBounds = composeTestRule.onNodeWithTag("tabs_menu_panel").getUnclippedBoundsInRoot()
        val panelCenterX = (panelBounds.left.value + panelBounds.right.value) / 2f
        val b1 = composeTestRule.onNodeWithTag("tab_poster_t1").getUnclippedBoundsInRoot()
        val b2 = composeTestRule.onNodeWithTag("tab_poster_t2").getUnclippedBoundsInRoot()
        val selectedCenterX = (b1.left.value + b1.right.value) / 2f
        assertTrue(
            "Expected selected tab t1 centered near $panelCenterX, got $selectedCenterX",
            abs(selectedCenterX - panelCenterX) < 4f
        )
        assertTrue(
            "Expected tab t2 placed to the right of selected tab t1",
            b2.left.value > b1.right.value
        )
    }

    @Test
    fun `tabs sheet fits 2 posters plus half 3rd when 3 tabs exist`() {
        val tab1 = BrowserTab(id = "t1", title = "One", url = "https://one.com", isHome = false)
        val tab2 = BrowserTab(id = "t2", title = "Two", url = "https://two.com", isHome = false)
        val tab3 = BrowserTab(id = "t3", title = "Three", url = "https://three.com", isHome = false)

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    TabsBottomSheet(
                        tabs = listOf(tab1, tab2, tab3),
                        incognitoTabs = emptyList(),
                        isIncognitoMode = false,
                        activeTabId = tab2.id,
                        onSelectTab = {},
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
        val panelBounds = composeTestRule.onNodeWithTag("tabs_menu_panel").getUnclippedBoundsInRoot()
        val panelCenterX = (panelBounds.left.value + panelBounds.right.value) / 2f
        val firstBounds = composeTestRule.onNodeWithTag("tab_poster_t1").getUnclippedBoundsInRoot()
        val secondBounds = composeTestRule.onNodeWithTag("tab_poster_t2").getUnclippedBoundsInRoot()
        val thirdBounds = composeTestRule.onNodeWithTag("tab_poster_t3").getUnclippedBoundsInRoot()
        val secondCenterX = (secondBounds.left.value + secondBounds.right.value) / 2f
        assertTrue(
            "Expected selected tab t2 centered near $panelCenterX, got $secondCenterX",
            abs(secondCenterX - panelCenterX) < 4f
        )
        assertTrue(
            "Expected 1st poster peeking on the left of centered tab t2",
            firstBounds.right.value > panelBounds.left.value
        )
        val thirdWidth = thirdBounds.right.value - thirdBounds.left.value
        val visibleThird = panelBounds.right.value - thirdBounds.left.value
        val visibleFraction = visibleThird / thirdWidth
        assertTrue(
            "Expected 3rd poster peeking on the right of centered tab t2, got $visibleFraction",
            visibleFraction in 0.05f..0.75f
        )
    }

    @Test
    fun `reopen button opens closed tabs list sorted newest first and restores selection`() {
        val older = ClosedTabEntry(
            tab = BrowserTab(id = "old-1", title = "Older Site", url = "https://older.example.com", isHome = false),
            closedAtMillis = 1000L
        )
        val newest = ClosedTabEntry(
            tab = BrowserTab(id = "new-2", title = "Newest Site", url = "https://newest.example.com", isHome = false),
            closedAtMillis = 5000L
        )
        var reopenedId: String? = null
        var cleared = false

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    TabsBottomSheet(
                        tabs = listOf(BrowserTab(id = "home", title = "Home", url = "", isHome = true)),
                        incognitoTabs = emptyList(),
                        isIncognitoMode = false,
                        activeTabId = "home",
                        onSelectTab = {},
                        onCloseTab = {},
                        onNewTab = {},
                        onToggleIncognito = {},
                        onUndoCloseTab = {},
                        onDismiss = {},
                        closedTabs = listOf(older, newest),
                        onReopenClosedTab = { reopenedId = it },
                        onClearClosedTabs = { cleared = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_menu_undo_btn").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("closed_tabs_list_panel").assertIsDisplayed()
        val newestBounds = composeTestRule.onNodeWithTag("closed_tab_item_new-2").getUnclippedBoundsInRoot()
        val olderBounds = composeTestRule.onNodeWithTag("closed_tab_item_old-1").getUnclippedBoundsInRoot()
        assertTrue("Newest closed tab must appear above older tab", newestBounds.top < olderBounds.top)

        composeTestRule.onNodeWithTag("closed_tab_item_new-2").performClick()
        assertEquals("new-2", reopenedId)

        // Reopen panel and test Clear button
        composeTestRule.onNodeWithTag("tab_menu_undo_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("closed_tabs_clear_btn").performClick()
        assertTrue(cleared)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun `closed tabs list panel height is reduced by 30 percent from above`() {
        val manyClosed = (1..25).map { idx ->
            ClosedTabEntry(
                tab = BrowserTab(
                    id = "closed-$idx",
                    title = "Site $idx",
                    url = "https://site$idx.example.com",
                    isHome = false
                ),
                closedAtMillis = 1000L + idx
            )
        }

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                Box(modifier = Modifier.width(360.dp).height(800.dp)) {
                    TabsBottomSheet(
                        tabs = listOf(BrowserTab(id = "home", title = "Home", url = "", isHome = true)),
                        incognitoTabs = emptyList(),
                        isIncognitoMode = false,
                        activeTabId = "home",
                        onSelectTab = {},
                        onCloseTab = {},
                        onNewTab = {},
                        onToggleIncognito = {},
                        onUndoCloseTab = {},
                        onDismiss = {},
                        closedTabs = manyClosed
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_menu_undo_btn").performClick()
        composeTestRule.waitForIdle()

        val panelBounds = composeTestRule.onNodeWithTag("closed_tabs_list_panel").getUnclippedBoundsInRoot()
        val panelHeight = (panelBounds.bottom - panelBounds.top).value
        val expectedMaxHeight = (800f - 88f) * 0.7f
        assertTrue(
            "Expected closed tabs panel height ($panelHeight dp) to match ~${expectedMaxHeight} dp (30% shorter from above)",
            panelHeight in (expectedMaxHeight - 4f)..(expectedMaxHeight + 2f)
        )
        assertTrue(
            "Expected closed tabs panel bottom anchored near toolbar (got ${panelBounds.bottom.value} dp)",
            panelBounds.bottom.value in 730f..740f
        )
    }


    @Test
    fun `bottom toolbar shows closed tab undo pill for 3 seconds only and handles undo click`() {
        var undoClicked = false
        var dismissed = false

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                BottomToolbar(
                    canGoBack = false,
                    canGoForward = false,
                    tabsCount = 1,
                    onBackClick = {},
                    onForwardClick = {},
                    onHomeClick = {},
                    onTabsClick = {},
                    onMenuClick = {},
                    showClosedTabPopup = true,
                    closedTabTitle = "Kotlin Docs",
                    closedTabId = "closed-1",
                    onUndoCloseTab = { undoClicked = true },
                    onDismissClosedTabPopup = { dismissed = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("toolbar_closed_tab_undo_pill").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tab closed").assertIsDisplayed()
        composeTestRule.onNodeWithText("Closed: Kotlin Docs").assertDoesNotExist()
        val pillBounds = composeTestRule.onNodeWithTag("toolbar_closed_tab_undo_pill").getUnclippedBoundsInRoot()
        val toolbarBounds = composeTestRule.onNodeWithTag("bottom_toolbar").getUnclippedBoundsInRoot()
        val pillWidth = (pillBounds.right - pillBounds.left).value
        val toolbarWidth = (toolbarBounds.right - toolbarBounds.left).value
        assertTrue(
            "Expected undo pill width ($pillWidth) smaller than toolbar width ($toolbarWidth)",
            pillWidth < toolbarWidth * 0.85f
        )

        // Before 3s elapses, pill must not auto-dismiss yet
        composeTestRule.mainClock.advanceTimeBy(2500L)
        assertFalse(dismissed)

        // Clicking Undo triggers callback
        composeTestRule.onNodeWithTag("toolbar_closed_tab_undo_btn").performClick()
        assertTrue(undoClicked)

        // Crossing 3s threshold triggers dismissal
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun `closing middle tab and adding new tab produces strictly unique tab ids`() {
        val viewModel = BrowserViewModel()
        val id1 = viewModel.uiState.value.activeTabId
        viewModel.addNewTab(isIncognito = false)
        val id2 = viewModel.uiState.value.activeTabId
        viewModel.addNewTab(isIncognito = false)
        val id3 = viewModel.uiState.value.activeTabId

        viewModel.closeTab(id2)
        viewModel.addNewTab(isIncognito = false)

        val ids = viewModel.uiState.value.tabs.map { it.id }
        assertEquals(3, ids.size)
        assertEquals(ids.size, ids.distinct().size)
        assertTrue(id1 in ids)
        assertTrue(id3 in ids)
    }

    @Test
    fun `blank bitmap detector rejects uniform solid frames and accepts rendered content`() {
        val solidWhite = Bitmap.createBitmap(200, 320, Bitmap.Config.RGB_565).apply {
            eraseColor(android.graphics.Color.WHITE)
        }
        val solidDark = Bitmap.createBitmap(200, 320, Bitmap.Config.RGB_565).apply {
            eraseColor(android.graphics.Color.BLACK)
        }
        assertTrue(SystemWebViewEngine.isBitmapVisuallyBlank(solidWhite))
        assertTrue(SystemWebViewEngine.isBitmapVisuallyBlank(solidDark))

        val rendered = Bitmap.createBitmap(200, 320, Bitmap.Config.RGB_565).apply {
            eraseColor(android.graphics.Color.WHITE)
            for (y in 30 until 120) {
                for (x in 20 until 180) {
                    setPixel(x, y, android.graphics.Color.BLUE)
                }
            }
        }
        assertFalse(SystemWebViewEngine.isBitmapVisuallyBlank(rendered))
    }

    @Test
    fun `captureTabPreviewBitmap returns null when webview is scrolled past top`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val webView = WebView(context)
        webView.layout(0, 0, 400, 700)
        webView.scrollTo(0, 120)

        val result = SystemWebViewEngine.captureTabPreviewBitmap(
            webView = webView,
            maxWidthPx = 200,
            requireAtTop = true
        )
        assertNull(result)
    }

    @Test
    fun `captureTabPreviewBitmap returns RGB_565 bitmap directly at top`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var drawCalled = false
        val webView = object : WebView(context) {
            override fun draw(canvas: android.graphics.Canvas) {
                drawCalled = true
                canvas.drawColor(android.graphics.Color.BLUE)
            }
        }
        webView.left = 0
        webView.top = 0
        webView.right = 720
        webView.bottom = 1280
        webView.scrollTo(0, 0)

        val result = SystemWebViewEngine.captureTabPreviewBitmap(
            webView = webView,
            maxWidthPx = 360,
            requireAtTop = true
        )
        assertNotNull(
            "Expected bitmap but got null (w=${webView.width}, h=${webView.height}, scrollY=${webView.scrollY}, drawCalled=$drawCalled)",
            result
        )
        assertTrue("Expected webView.draw to be called", drawCalled)
        assertEquals(Bitmap.Config.RGB_565, result!!.config)
        assertEquals(360, result.width)
        assertEquals(640, result.height)
    }

    @Test
    fun `viewmodel caches top page previews per url and restores them cleanly on back or forward`() {
        val viewModel = BrowserViewModel()
        val tabId = viewModel.uiState.value.activeTabId
        val bmpA = Bitmap.createBitmap(120, 200, Bitmap.Config.RGB_565).apply {
            eraseColor(android.graphics.Color.RED)
        }
        val bmpB = Bitmap.createBitmap(120, 200, Bitmap.Config.RGB_565).apply {
            eraseColor(android.graphics.Color.GREEN)
        }

        // Visit Page A and store its top preview
        viewModel.updateTabPreview(tabId, bmpA, "https://site-a.com/home#top")
        assertEquals(bmpA, viewModel.tabPreviews.value[tabId])

        // Visit Page B and store its top preview
        viewModel.updateTabPreview(tabId, bmpB, "https://site-b.com/article")
        assertEquals(bmpB, viewModel.tabPreviews.value[tabId])

        // Navigate back to Page A (with different #hash fragment): cached top preview must restore
        val restoredA = viewModel.restoreTabPreviewIfCached(tabId, "https://site-a.com/home#footer")
        assertTrue(restoredA)
        assertEquals(bmpA, viewModel.tabPreviews.value[tabId])

        // Navigate forward to Page B: cached top preview must restore
        val restoredB = viewModel.restoreTabPreviewIfCached(tabId, "https://site-b.com/article")
        assertTrue(restoredB)
        assertEquals(bmpB, viewModel.tabPreviews.value[tabId])

        // Replacing preview for the same URL deletes the first snapshot while keeping other URLs cached
        val bmpB2 = Bitmap.createBitmap(120, 200, Bitmap.Config.RGB_565).apply {
            eraseColor(android.graphics.Color.BLUE)
        }
        viewModel.updateTabPreview(tabId, bmpB2, "https://site-b.com/article")
        assertEquals(bmpB2, viewModel.tabPreviews.value[tabId])
        assertTrue(viewModel.restoreTabPreviewIfCached(tabId, "https://site-a.com/home"))
        assertEquals(bmpA, viewModel.tabPreviews.value[tabId])
        assertTrue(viewModel.restoreTabPreviewIfCached(tabId, "https://site-b.com/article"))
        assertEquals(bmpB2, viewModel.tabPreviews.value[tabId])

        // Uncached page returns false and preserves existing preview
        assertFalse(viewModel.restoreTabPreviewIfCached(tabId, "https://site-c.com"))
        assertEquals(bmpB2, viewModel.tabPreviews.value[tabId])
    }

    @Test
    fun `shouldCapturePreviewAtProgress triggers only at 100 percent with 1s static and 3s dynamic snapshot rule`() {
        assertEquals(100, SystemWebViewEngine.PREVIEW_CAPTURE_MIN_PROGRESS)
        assertEquals(1_000L, SystemWebViewEngine.PREVIEW_CAPTURE_FIRST_DELAY_MS)
        assertEquals(3_000L, SystemWebViewEngine.PREVIEW_CAPTURE_SECOND_DELAY_MS)
        assertEquals(500L, SystemWebViewEngine.PREVIEW_CAPTURE_SCROLL_IDLE_MS)
        assertEquals(1_000L, SystemWebViewEngine.PREVIEW_CAPTURE_STATIC_DELAY_MS)
        assertEquals(3_000L, SystemWebViewEngine.PREVIEW_CAPTURE_DELAY_MS)
        assertEquals(360, SystemWebViewEngine.PREVIEW_MAX_WIDTH_PX)
        assertEquals(72, SystemWebViewEngine.PREVIEW_JPEG_QUALITY)

        assertFalse(SystemWebViewEngine.shouldCapturePreviewAtProgress(0, 0))
        assertFalse(SystemWebViewEngine.shouldCapturePreviewAtProgress(50, 0))
        assertFalse(SystemWebViewEngine.shouldCapturePreviewAtProgress(98, 0))
        assertFalse(SystemWebViewEngine.shouldCapturePreviewAtProgress(99, 0))
        assertTrue(SystemWebViewEngine.shouldCapturePreviewAtProgress(100, 0))
        assertTrue(SystemWebViewEngine.shouldCapturePreviewAtProgress(100, 99))
        assertFalse(SystemWebViewEngine.shouldCapturePreviewAtProgress(100, 100))

        assertEquals(1_000L, SystemWebViewEngine.resolvePreviewCaptureDelayMs(isDynamicOrStillLoading = false))
        assertEquals(3_000L, SystemWebViewEngine.resolvePreviewCaptureDelayMs(isDynamicOrStillLoading = true))
        assertTrue(SystemWebViewEngine.buildPreviewDynamicPageProbeJs().contains("readyState"))

        // 1st snapshot defers only while actively scrolling
        assertFalse(SystemWebViewEngine.shouldDeferFirstPreviewSnapshot(isCurrentlyScrolling = false))
        assertTrue(SystemWebViewEngine.shouldDeferFirstPreviewSnapshot(isCurrentlyScrolling = true))

        // 2nd snapshot is skipped if user scrolled before it runs
        assertFalse(
            SystemWebViewEngine.shouldSkipSecondPreviewSnapshot(
                scrolledSinceLoad100 = false,
                isCurrentlyScrolling = false,
                secondSnapshotCancelledByScroll = false
            )
        )
        assertTrue(
            SystemWebViewEngine.shouldSkipSecondPreviewSnapshot(
                scrolledSinceLoad100 = true,
                isCurrentlyScrolling = false,
                secondSnapshotCancelledByScroll = false
            )
        )
        assertTrue(
            SystemWebViewEngine.shouldSkipSecondPreviewSnapshot(
                scrolledSinceLoad100 = false,
                isCurrentlyScrolling = true,
                secondSnapshotCancelledByScroll = false
            )
        )
        assertTrue(
            SystemWebViewEngine.shouldSkipSecondPreviewSnapshot(
                scrolledSinceLoad100 = false,
                isCurrentlyScrolling = false,
                secondSnapshotCancelledByScroll = true
            )
        )

        // Popup burst suppression blocks rapid consecutive popups even across different URLs
        assertFalse(SystemWebViewEngine.shouldSuppressBurstPopup(lastOpenedAtMs = 0L, nowMs = 500L))
        assertTrue(SystemWebViewEngine.shouldSuppressBurstPopup(lastOpenedAtMs = 1_000L, nowMs = 1_800L))
        assertFalse(SystemWebViewEngine.shouldSuppressBurstPopup(lastOpenedAtMs = 1_000L, nowMs = 2_500L))
    }

    @Test
    fun `preview matching tolerates regional subdomain and query hydration but rejects different sites`() {
        assertTrue(
            SystemWebViewEngine.areSamePreviewHost(
                "https://pinterest.com/",
                "https://in.pinterest.com/homefeed/"
            )
        )
        assertTrue(
            SystemWebViewEngine.areSamePreviewPageIgnoreQuery(
                "https://www.pinterest.com/?show_error=false",
                "https://in.pinterest.com"
            )
        )
        assertFalse(
            SystemWebViewEngine.areSamePreviewPageIgnoreQuery(
                "https://www.pinterest.com/pin/123/",
                "https://www.pinterest.com/"
            )
        )
        assertFalse(
            SystemWebViewEngine.areSamePreviewHost(
                "https://pinterest.com/",
                "https://example.com/"
            )
        )

        val viewModel = BrowserViewModel()
        val tabId = viewModel.uiState.value.activeTabId
        viewModel.navigateToUrl("https://pinterest.com", "Pinterest")
        val bmp = Bitmap.createBitmap(120, 200, Bitmap.Config.RGB_565).apply {
            eraseColor(android.graphics.Color.RED)
        }
        viewModel.updateTabPreview(tabId, bmp, "https://in.pinterest.com/?utm=1")
        assertEquals(bmp, viewModel.tabPreviews.value[tabId])
    }

    @Test
    fun `blank bitmap detector rejects dark frame with only a thin top progress strip`() {
        val hairlineFrame = Bitmap.createBitmap(200, 320, Bitmap.Config.RGB_565).apply {
            eraseColor(android.graphics.Color.rgb(18, 22, 26))
            val stripColor = android.graphics.Color.rgb(0, 168, 120)
            for (y in 0 until 4) {
                for (x in 0 until 200) {
                    setPixel(x, y, stripColor)
                }
            }
        }
        assertTrue(SystemWebViewEngine.isBitmapVisuallyBlank(hairlineFrame))
    }

    @Test
    fun `shouldKeepWebViewScreenOn keeps screen on for video and allows auto-off for audio-only`() {
        // Inline video playing -> keep screen on
        assertTrue(
            SystemWebViewEngine.shouldKeepWebViewScreenOn(
                isScreenActive = true,
                isVideoPlaying = true,
                isAudioOnlyPlaying = false,
                isFullscreen = false,
                pageUrl = "https://www.youtube.com/watch?v=abc123"
            )
        )
        // Fullscreen video playing -> keep screen on
        assertTrue(
            SystemWebViewEngine.shouldKeepWebViewScreenOn(
                isScreenActive = true,
                isVideoPlaying = true,
                isAudioOnlyPlaying = false,
                isFullscreen = true,
                pageUrl = "https://stream.example.com/movie"
            )
        )
        // Audio-only (or YouTube Audio Mode) -> allow screen auto-off, even if fullscreen
        assertFalse(
            SystemWebViewEngine.shouldKeepWebViewScreenOn(
                isScreenActive = true,
                isVideoPlaying = false,
                isAudioOnlyPlaying = true,
                isFullscreen = false,
                pageUrl = "https://www.youtube.com/watch?v=abc123"
            )
        )
        assertFalse(
            SystemWebViewEngine.shouldKeepWebViewScreenOn(
                isScreenActive = true,
                isVideoPlaying = false,
                isAudioOnlyPlaying = true,
                isFullscreen = true,
                pageUrl = "https://www.youtube.com/watch?v=abc123"
            )
        )
        // Idle / paused non-fullscreen page -> allow screen auto-off
        assertFalse(
            SystemWebViewEngine.shouldKeepWebViewScreenOn(
                isScreenActive = true,
                isVideoPlaying = false,
                isAudioOnlyPlaying = false,
                isFullscreen = false,
                pageUrl = "https://example.com/article"
            )
        )
        // Screen inactive (background / home) -> always allow screen off
        assertFalse(
            SystemWebViewEngine.shouldKeepWebViewScreenOn(
                isScreenActive = false,
                isVideoPlaying = true,
                isAudioOnlyPlaying = false,
                isFullscreen = true,
                pageUrl = "https://www.youtube.com/watch?v=abc123"
            )
        )
        // GPU benchmark -> always keep screen on when active
        assertTrue(
            SystemWebViewEngine.shouldKeepWebViewScreenOn(
                isScreenActive = true,
                isVideoPlaying = false,
                isAudioOnlyPlaying = false,
                isFullscreen = false,
                pageUrl = "https://web.gpuscore.com/"
            )
        )

        val observerJs = com.example.webview.WebViewBinderHelpers.VIDEO_PLAYBACK_OBSERVER_JS
        assertTrue(observerJs.contains("var hasActiveVideoPlaying = function()"))
        assertTrue(observerJs.contains("window.__browsonAudioModeEnabled === true"))
        assertTrue(observerJs.contains("isVideo: !!nextIsVideo"))
        assertTrue(observerJs.contains("window.__browsonRefreshVideoWakeLock = function()"))

        val ytAudioJs = com.example.webview.YouTubeAudioModeScript.buildAudioModeJs("https://m.youtube.com/watch?v=abc123").orEmpty()
        assertTrue(ytAudioJs.contains("window.__browsonRefreshVideoWakeLock()"))
    }

    @Test
    fun `tablet mode configures tablet user agent metadata and keeps desktopMode false`() {
        val sampleMobileUa =
            "Mozilla/5.0 (Linux; Android 15; Pixel 8; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/136.0.0.0 Mobile Safari/537.36"
        val tabletUa = SystemWebViewEngine.buildTabletUserAgent(sampleMobileUa)
        assertTrue(tabletUa.contains("Android"))
        assertFalse(tabletUa.contains("; wv"))
        assertFalse(tabletUa.contains("Version/4.0"))
        assertFalse(tabletUa.contains(" Mobile Safari/"))

        val tabletMeta = SystemWebViewEngine.buildCompatibleUserAgentMetadata(
            tabletUa,
            com.example.model.BrowserViewMode.TABLET
        )
        assertEquals("Android", tabletMeta.platform)
        assertFalse(tabletMeta.isMobile)

        val mobileMeta = SystemWebViewEngine.buildCompatibleUserAgentMetadata(
            sampleMobileUa,
            com.example.model.BrowserViewMode.MOBILE
        )
        assertEquals("Android", mobileMeta.platform)
        assertTrue(mobileMeta.isMobile)

        val desktopMeta = SystemWebViewEngine.buildCompatibleUserAgentMetadata(
            sampleMobileUa,
            com.example.model.BrowserViewMode.DESKTOP
        )
        assertEquals("Linux", desktopMeta.platform)
        assertFalse(desktopMeta.isMobile)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val webView = WebView(context)
        SystemWebViewEngine.applySettings(
            webView,
            WebViewRuntimeConfig(viewMode = com.example.model.BrowserViewMode.TABLET)
        )
        assertFalse(webView.settings.userAgentString.contains("X11; Linux x86_64"))
        assertFalse(webView.settings.userAgentString.contains(" Mobile Safari/"))
        assertTrue(webView.settings.useWideViewPort)
        assertTrue(webView.settings.loadWithOverviewMode)
    }

    @Test
    fun `viewmodel switches between mobile tablet desktop and persists view mode`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.data.BrowserPreferencesStore.init(context)
        val vm = BrowserViewModel()

        assertEquals(com.example.model.BrowserViewMode.MOBILE, vm.uiState.value.viewMode)
        assertFalse(vm.uiState.value.desktopMode)

        vm.setViewMode(com.example.model.BrowserViewMode.TABLET)
        assertEquals(com.example.model.BrowserViewMode.TABLET, vm.uiState.value.viewMode)
        assertFalse(vm.uiState.value.desktopMode)

        vm.setViewMode(com.example.model.BrowserViewMode.DESKTOP)
        assertEquals(com.example.model.BrowserViewMode.DESKTOP, vm.uiState.value.viewMode)
        assertTrue(vm.uiState.value.desktopMode)

        assertTrue(
            com.example.ui.components.shouldShowTabletTabStrip(
                com.example.ui.components.BrowserWindowWidthClass.COMPACT,
                com.example.model.BrowserViewMode.TABLET
            )
        )
        assertTrue(
            com.example.ui.components.shouldShowTabletTabStrip(
                com.example.ui.components.BrowserWindowWidthClass.COMPACT,
                com.example.model.BrowserViewMode.DESKTOP
            )
        )
        assertFalse(
            com.example.ui.components.shouldShowTabletTabStrip(
                com.example.ui.components.BrowserWindowWidthClass.COMPACT,
                com.example.model.BrowserViewMode.MOBILE
            )
        )

        assertEquals(
            com.example.model.BrowserViewMode.DESKTOP,
            com.example.model.BrowserViewMode.fromStorageName(null, fallbackDesktop = true)
        )
        assertEquals(
            com.example.model.BrowserViewMode.TABLET,
            com.example.model.BrowserViewMode.fromStorageName("TABLET", fallbackDesktop = true)
        )
        assertEquals(
            com.example.model.BrowserViewMode.MOBILE,
            com.example.model.BrowserViewMode.fromStorageName("UNKNOWN", fallbackDesktop = false)
        )

        com.example.data.BrowserPreferencesStore.saveSettings(
            vm.uiState.value.copy(
                viewMode = com.example.model.BrowserViewMode.TABLET,
                desktopMode = false
            ),
            sync = true
        )
        val restored = com.example.data.BrowserPreferencesStore.applyToState(
            com.example.ui.BrowserUiState()
        )
        assertEquals(com.example.model.BrowserViewMode.TABLET, restored.viewMode)
        assertFalse(restored.desktopMode)
    }

    @Test
    fun `browser controls renders one row mobile tablet desktop view mode pills`() {
        var selectedMode = com.example.model.BrowserViewMode.MOBILE
        composeTestRule.setContent {
            BrowsonTheme {
                androidx.compose.foundation.lazy.LazyColumn {
                    settingsBrowserControlsSubPage(
                        uiState = com.example.ui.BrowserUiState(viewMode = selectedMode),
                        onToggleDesktopMode = {},
                        onViewModeChange = { selectedMode = it },
                        onToggleFullscreen = {},
                        onTogglePullToRefresh = {},
                        onToggleSwipeToolbarTabs = {},
                        onExternalAppLinkModeChange = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        val mobileBounds = composeTestRule.onNodeWithTag("view_mode_mobile").assertIsDisplayed().getUnclippedBoundsInRoot()
        val tabletBounds = composeTestRule.onNodeWithTag("view_mode_tablet").assertIsDisplayed().getUnclippedBoundsInRoot()
        val desktopBounds = composeTestRule.onNodeWithTag("view_mode_desktop").assertIsDisplayed().getUnclippedBoundsInRoot()

        // All 3 pills must sit on the same horizontal row
        assertTrue(abs(mobileBounds.top.value - tabletBounds.top.value) < 4f)
        assertTrue(abs(tabletBounds.top.value - desktopBounds.top.value) < 4f)

        composeTestRule.onNodeWithTag("view_mode_tablet").performClick()
        assertEquals(com.example.model.BrowserViewMode.TABLET, selectedMode)

        composeTestRule.onNodeWithTag("view_mode_desktop").performClick()
        assertEquals(com.example.model.BrowserViewMode.DESKTOP, selectedMode)

        composeTestRule.onNodeWithTag("view_mode_mobile").performClick()
        assertEquals(com.example.model.BrowserViewMode.MOBILE, selectedMode)
    }

    @Test
    fun `appearance settings subpage does not contain duplicate desktop mode menu`() {
        composeTestRule.setContent {
            BrowsonTheme {
                androidx.compose.foundation.lazy.LazyColumn {
                    settingsAppearanceSubPage(
                        uiState = com.example.ui.BrowserUiState(),
                        badgeBgColor = androidx.compose.ui.graphics.Color.LightGray,
                        onThemeModeChange = {},
                        onToggleAmoledMode = {},
                        onSelectNormalColor = {},
                        onResetColor = {},
                        onToggleSiteThemeColorBar = {},
                        onToggleForceDarkWeb = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Desktop Site Mode").assertDoesNotExist()
        composeTestRule.onNodeWithTag("view_mode_pill_row").assertDoesNotExist()
    }
}
