package com.example

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.model.BrowserTab
import com.example.network.DnsProvider
import com.example.ui.BrowserScreen
import com.example.ui.ThemeMode
import com.example.ui.components.TabBarOverlay
import com.example.ui.components.TabsBottomSheet
import com.example.ui.theme.BrowsonTheme
import com.example.webview.BrowserTabInstanceRegistry
import com.example.webview.LocalBrowserInstanceRegistry
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewHolder
import com.example.webview.WebViewOptimizationProfile
import com.example.webview.WebViewRuntimeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TabManagementAndWebViewTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun findWebView(view: View?): WebView? {
        if (view is WebView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findWebView(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    @Test
    fun `registry maintains independent WebView instances per tab and reconciles closed tabs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val registry = BrowserTabInstanceRegistry()

        val h1 = registry.getOrCreate("tab-a", isIncognito = false) {
            TabWebViewHolder("tab-a", false, WebView(context), "https://github.com")
        }
        val h2 = registry.getOrCreate("tab-b", isIncognito = false) {
            TabWebViewHolder("tab-b", false, WebView(context), "https://kotlinlang.org")
        }

        assertEquals(2, registry.instanceCount)
        assertNotSame(h1.webView, h2.webView)

        registry.setActiveTab("tab-a")
        assertSame(h1, registry.getOrCreate("tab-a", isIncognito = false) { error("Must reuse holder") })

        registry.reconcile(context, keepTabIds = setOf("tab-a"))
        assertEquals(1, registry.instanceCount)
        assertNotNull(registry.get("tab-a"))
        assertNull(registry.get("tab-b"))

        registry.destroyAll(context)
        assertEquals(0, registry.instanceCount)
    }

    @Test
    fun `system webview applies optimization profiles dynamically`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val webView = WebView(context)

        SystemWebViewEngine.applySettings(
            webView,
            WebViewRuntimeConfig(optimizationProfile = WebViewOptimizationProfile.PERFORMANCE)
        )
        assertEquals(WebSettings.LOAD_CACHE_ELSE_NETWORK, webView.settings.cacheMode)

        SystemWebViewEngine.applySettings(
            webView,
            WebViewRuntimeConfig(optimizationProfile = WebViewOptimizationProfile.STRICT_PRIVACY)
        )
        assertEquals(WebSettings.LOAD_NO_CACHE, webView.settings.cacheMode)
        assertFalse(webView.settings.domStorageEnabled)
        assertEquals(WebSettings.MIXED_CONTENT_NEVER_ALLOW, webView.settings.mixedContentMode)

        SystemWebViewEngine.applySettings(
            webView,
            WebViewRuntimeConfig(optimizationProfile = WebViewOptimizationProfile.COMPATIBILITY)
        )
        assertEquals(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW, webView.settings.mixedContentMode)
    }

    @Test
    fun `switching activeTabId preserves separate WebView instances and long press opens context menu`() {
        val registry = BrowserTabInstanceRegistry()
        var currentTabId by mutableStateOf("tab-1")
        var currentUrl by mutableStateOf("https://github.com")
        var currentToken by mutableLongStateOf(1L)
        var rootView: View? = null

        composeRule.setContent {
            rootView = LocalView.current
            CompositionLocalProvider(LocalBrowserInstanceRegistry provides registry) {
                BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                    BrowserScreen(
                        url = currentUrl,
                        activeTabId = currentTabId,
                        tabNavToken = currentToken,
                        dnsProvider = DnsProvider.SYSTEM,
                        onNavigationUpdate = { _, _, _, _, _ -> },
                        onClose = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val webViewTab1 = findWebView(rootView)
        assertNotNull(webViewTab1)

        // Switch to tab 2
        composeRule.runOnUiThread {
            currentTabId = "tab-2"
            currentUrl = "https://kotlinlang.org"
            currentToken = 1L
        }
        composeRule.waitForIdle()

        val webViewTab2 = findWebView(rootView)
        assertNotNull(webViewTab2)
        assertNotSame(webViewTab1, webViewTab2)

        // Switch back to tab 1 -> must re-attach exact same WebView instance
        composeRule.runOnUiThread {
            currentTabId = "tab-1"
            currentUrl = "https://github.com"
            currentToken = 1L
        }
        composeRule.waitForIdle()

        val restoredTab1WebView = findWebView(rootView)
        assertSame(webViewTab1, restoredTab1WebView)

        // Long press on WebView must show web page context menu with important actions
        composeRule.runOnUiThread {
            restoredTab1WebView!!.performLongClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("web_long_press_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("context_page_reload").assertIsDisplayed()
        composeRule.onNodeWithTag("context_page_protection").assertIsDisplayed()
    }

    @Test
    fun `tab bar overlay and tabs bottom sheet handle switching closing and webpage previews`() {
        val tabs = listOf(
            BrowserTab("tab-1", "GitHub", "https://github.com", isHome = false),
            BrowserTab("tab-2", "Kotlin", "https://kotlinlang.org", isHome = false)
        )
        val preview = Bitmap.createBitmap(240, 360, Bitmap.Config.RGB_565)
        var selectedId: String? = null
        var closedId: String? = null
        var sheetOpened = false

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                androidx.compose.foundation.layout.Column {
                    TabBarOverlay(
                        tabs = tabs,
                        incognitoTabs = emptyList(),
                        isIncognitoMode = false,
                        activeTabId = "tab-1",
                        onSelectTab = { selectedId = it },
                        onCloseTab = { closedId = it },
                        onNewTab = {},
                        onToggleIncognito = {},
                        onOpenTabsSheet = { sheetOpened = true },
                        onDismissOverlay = {}
                    )
                    TabsBottomSheet(
                        tabs = tabs,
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
                        tabPreviews = mapOf("tab-1" to preview, "tab-2" to preview)
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_bar_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_bar_item_tab-2").performClick()
        assertEquals("tab-2", selectedId)

        composeRule.onNodeWithTag("tab_bar_close_tab-1").performClick()
        assertEquals("tab-1", closedId)

        composeRule.onNodeWithTag("tab_bar_expand_sheet_btn").performClick()
        assertTrue(sheetOpened)

        composeRule.onNodeWithTag("tab_preview_image_tab-1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("tab_preview_image_tab-2", useUnmergedTree = true).assertIsDisplayed()
    }
}
