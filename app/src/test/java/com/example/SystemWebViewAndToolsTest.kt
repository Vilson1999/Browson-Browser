package com.example

import android.content.Context
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import com.example.model.BrowserToolCatalog
import com.example.ui.BrowserViewModel
import com.example.ui.ThemeMode
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewCommand
import com.example.webview.WebViewRuntimeConfig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SystemWebViewAndToolsTest {

    @Test
    fun `search engine formatting and https upgrade work across all providers`() {
        assertEquals(
            "https://duckduckgo.com/?q=jetpack+compose",
            SystemWebViewEngine.formatAddressOrSearch("jetpack compose", "DuckDuckGo", httpsOnly = true)
        )
        assertEquals(
            "https://www.bing.com/search?q=android+webview",
            SystemWebViewEngine.formatAddressOrSearch("android webview", "Bing", httpsOnly = true)
        )
        assertEquals(
            "https://search.brave.com/search?q=kotlin",
            SystemWebViewEngine.formatAddressOrSearch("kotlin", "Brave Search", httpsOnly = true)
        )
        assertEquals(
            "https://example.org/docs",
            SystemWebViewEngine.formatAddressOrSearch("http://example.org/docs", "Google", httpsOnly = true)
        )
        assertEquals(
            "http://localhost:8080/test",
            SystemWebViewEngine.formatAddressOrSearch("http://localhost:8080/test", "Google", httpsOnly = true)
        )
    }

    @Test
    fun `translate url and reader article json parsing work accurately`() {
        val translated = SystemWebViewEngine.buildTranslateUrl("https://developer.android.com", "es")
        assertTrue(translated.startsWith("https://translate.google.com/translate?"))
        assertTrue(translated.contains("tl=es"))

        val rawJs = "\"{\\\"title\\\":\\\"WebView Guide\\\",\\\"byline\\\":\\\"Android Team\\\",\\\"siteName\\\":\\\"Android Developers\\\",\\\"paragraphs\\\":[\\\"System WebView lets you display web pages cleanly inside your app with Chromium rendering.\\\",\\\"Enable Safe Browsing and algorithmic darkening for modern UX.\\\"]}\""
        val decoded = SystemWebViewEngine.decodeJsStringResult(rawJs)
        val article = SystemWebViewEngine.parseReaderJson(decoded, "https://developer.android.com")
        assertNotNull(article)
        assertEquals("WebView Guide", article!!.title)
        assertEquals(2, article.paragraphs.size)
        assertTrue(article.wordCount > 10)
        assertEquals(1, article.readMinutes)
    }

    @Test
    fun `system webview settings apply desktop ua text zoom js and incognito cache mode`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val webView = WebView(context)

        SystemWebViewEngine.applySettings(
            webView,
            WebViewRuntimeConfig(
                isDesktopSite = true,
                textZoomPercent = 150,
                javaScriptEnabled = true,
                isIncognito = true,
                forceEnableZoom = true
            )
        )

        assertTrue(webView.settings.userAgentString.contains("X11; Linux x86_64"))
        assertEquals(150, webView.settings.textZoom)
        assertTrue(webView.settings.javaScriptEnabled)
        assertEquals(WebSettings.LOAD_NO_CACHE, webView.settings.cacheMode)
        assertTrue(webView.settings.useWideViewPort)
        assertTrue(webView.settings.builtInZoomControls)
        assertFalse(webView.settings.displayZoomControls)

        SystemWebViewEngine.applySettings(
            webView,
            WebViewRuntimeConfig(
                isDesktopSite = false,
                textZoomPercent = 100,
                isIncognito = false
            )
        )
        assertFalse(webView.settings.userAgentString.contains("X11; Linux x86_64"))
        assertEquals(100, webView.settings.textZoom)
        assertEquals(WebSettings.LOAD_DEFAULT, webView.settings.cacheMode)
    }

    @Test
    fun `tool actions update viewModel screens modes and web state cleanly`() {
        val viewModel = BrowserViewModel()
        viewModel.setDefaultSearchEngine("DuckDuckGo")
        viewModel.submitSearch("android webkit")
        assertEquals("https://duckduckgo.com/?q=android+webkit", viewModel.uiState.value.currentUrl)
        assertTrue(viewModel.uiState.value.isViewingWeb)

        val activeTab = viewModel.uiState.value.tabs.first { it.id == viewModel.uiState.value.activeTabId }
        assertEquals("https://duckduckgo.com/?q=android+webkit", activeTab.url)
        assertFalse(activeTab.isHome)

        viewModel.openHistoryScreen()
        assertTrue(viewModel.uiState.value.showHistoryScreen)
        viewModel.closeHistoryScreen()

        viewModel.openDownloadScreen()
        assertTrue(viewModel.uiState.value.showDownloadScreen)
        viewModel.closeDownloadScreen()

        viewModel.openBookmarkScreen()
        assertTrue(viewModel.uiState.value.showBookmarkScreen)
        viewModel.closeBookmarkScreen()

        viewModel.requestFindInPage(true)
        assertTrue(viewModel.uiState.value.findInPageRequested)
        viewModel.requestFindInPage(false)

        viewModel.setTextZoomPercent(125)
        assertEquals(125, viewModel.uiState.value.textZoomPercent)

        viewModel.toggleFullscreen()
        assertTrue(viewModel.uiState.value.isFullscreen)
        viewModel.toggleFullscreen()
        assertFalse(viewModel.uiState.value.isFullscreen)

        viewModel.toggleDesktopMode()
        assertTrue(viewModel.uiState.value.desktopMode)

        viewModel.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, viewModel.uiState.value.themeMode)

        assertTrue(BrowserToolCatalog.ALL_TOOLS.size >= 15)
    }
}
