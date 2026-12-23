package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.net.http.SslCertificate
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.TestWebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerCategory
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.FilterListParser
import com.example.network.DnsProvider
import com.example.ui.BrowserScreen
import com.example.ui.BrowserViewModel
import com.example.ui.ThemeMode
import com.example.ui.components.extractDomain
import com.example.ui.components.normalizeUrl
import com.example.ui.components.resolveSearchOrUrl
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewRuntimeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FullBrowserCapabilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    private fun findWebView(view: View?): WebView? {
        if (view is WebView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findWebView(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun fakeRequest(url: String, isMainFrame: Boolean): WebResourceRequest {
        val uri = Uri.parse(url)
        return object : WebResourceRequest {
            override fun getUrl(): Uri = uri
            override fun isForMainFrame(): Boolean = isMainFrame
            override fun isRedirect(): Boolean = false
            override fun hasGesture(): Boolean = false
            override fun getMethod(): String = "GET"
            override fun getRequestHeaders(): MutableMap<String, String> = mutableMapOf()
        }
    }

    @Test
    fun `url and search routing handles url ru youtube sarkariresult github google and queries`() {
        // Explicit & bare domains including .ru
        assertEquals("https://url.ru", resolveSearchOrUrl("url.ru", "Google"))
        assertEquals("https://yandex.ru/search/?text=test", normalizeUrl("yandex.ru/search/?text=test"))
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", resolveSearchOrUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ", "Google"))
        assertEquals("https://sarkariresult.com", resolveSearchOrUrl("sarkariresult.com", "Google"))
        assertEquals("https://github.com/trending", resolveSearchOrUrl("github.com/trending", "Google"))
        assertEquals("https://google.com", resolveSearchOrUrl("google.com", "Google"))
        assertEquals("https://GitHub.com/owner/repo?q=a|b", normalizeUrl("HTTPS://GitHub.com/owner/repo?q=a|b"))
        assertEquals("http://localhost:8080/app", SystemWebViewEngine.formatAddressOrSearch("localhost:8080/app", "Google", httpsOnly = true))
        assertEquals("view-source:https://github.com", SystemWebViewEngine.formatAddressOrSearch("view-source:https://github.com", "Google", httpsOnly = true))
        assertEquals("about:blank", SystemWebViewEngine.formatAddressOrSearch("about:blank", "Google", httpsOnly = true))

        // Search queries route to selected search engine
        assertEquals("https://www.google.com/search?q=youtube", resolveSearchOrUrl("youtube", "Google"))
        assertEquals("https://www.google.com/search?q=sarkari+reasult", resolveSearchOrUrl("sarkari reasult", "Google"))
        assertEquals("https://www.google.com/search?q=github", resolveSearchOrUrl("github", "Google"))
        assertEquals("https://www.google.com/search?q=google", resolveSearchOrUrl("google", "Google"))
        assertEquals("https://duckduckgo.com/?q=sarkari+result", resolveSearchOrUrl("sarkari result", "DuckDuckGo"))

        // Domain extraction handles uppercase schemes, www., query strings
        assertEquals("github.com", extractDomain("HTTPS://WWW.github.com/user/repo?tab=1"))
        assertEquals("url.ru", extractDomain("https://url.ru/path#section"))
        assertEquals("sarkariresult.com", extractDomain("http://www.sarkariresult.com/"))
    }

    @Test
    fun `filter parser rejects global scheme wildcards and non blocking modifiers on real sites`() {
        val adversarialRules = """
            https://*${'$'}popup,domain=badpopup.example
            http://*/*${'$'}script,domain=badscript.example
            ||youtube.com^${'$'}generichide
            ||google.com^${'$'}header=via
            ||github.com^${'$'}csp=script-src 'self'
            ||sarkariresult.com^${'$'}removeparam=utm_source
            ||gov.in^
            ||co.in^
            ||ads.youtube.com^
            ||bad.ru^
        """.trimIndent()

        val bucket = FilterListParser.parseText(adversarialRules)

        val realSites = listOf(
            "https://www.youtube.com/watch?v=123" to "www.youtube.com",
            "https://m.youtube.com/" to "m.youtube.com",
            "https://www.sarkariresult.com/" to "www.sarkariresult.com",
            "https://github.com/Vilson1999/Browson" to "github.com",
            "https://www.google.com/search?q=test" to "www.google.com",
            "https://url.ru/" to "url.ru",
            "https://service.gov.in/" to "service.gov.in"
        )

        for ((siteUrl, host) in realSites) {
            assertNull("Expected allowed: $siteUrl", bucket.matches(host, siteUrl.lowercase(), isThirdParty = false, isPopupContext = false))
            assertNull("Expected popup allowed: $siteUrl", bucket.matches(host, siteUrl.lowercase(), isThirdParty = false, isPopupContext = true))
        }

        // Actual ad & bad hosts must still block
        assertNotNull(bucket.matches("ads.youtube.com", "https://ads.youtube.com/api.js", isThirdParty = true))
        assertNotNull(bucket.matches("bad.ru", "https://bad.ru/login", isThirdParty = false))
    }

    @Test
    fun `all major sites pass main frame security and interception across all blocker modes`() {
        val targetMainFrames = listOf(
            "https://www.youtube.com/",
            "https://m.youtube.com/watch?v=abc",
            "https://www.sarkariresult.com/",
            "https://github.com/",
            "https://www.google.com/",
            "https://url.ru/"
        )

        AdBlockerMode.entries.forEach { mode ->
            ContentBlockerEngine.setAdBlockerMode(mode)
            targetMainFrames.forEach { siteUrl ->
                assertNull("Main frame security blocked $siteUrl under $mode", ContentBlockerEngine.shouldBlockMainFrameSecurity(siteUrl))
                assertNull("Main frame resource blocked $siteUrl under $mode", ContentBlockerEngine.shouldBlockResource(siteUrl, siteUrl))
                assertNull("Navigation blocked $siteUrl under $mode", ContentBlockerEngine.shouldBlockNavigation(siteUrl, siteUrl))
            }
        }
    }

    @Test
    fun `viewmodel keeps active url searchInput and navigation trigger synced across tabs incognito and undo`() {
        val viewModel = BrowserViewModel()
        viewModel.submitSearch("url.ru")
        assertEquals("https://url.ru", viewModel.uiState.value.currentUrl)
        assertTrue(viewModel.uiState.value.isViewingWeb)

        viewModel.addNewTab(isIncognito = false)
        viewModel.submitSearch("github.com")
        assertEquals("https://github.com", viewModel.uiState.value.currentUrl)
        val tab2Id = viewModel.uiState.value.activeTabId

        viewModel.addNewTab(isIncognito = true)
        viewModel.submitSearch("youtube.com")
        assertTrue(viewModel.uiState.value.isIncognitoMode)
        assertEquals("https://youtube.com", viewModel.uiState.value.currentUrl)
        val incogTabId = viewModel.uiState.value.activeTabId

        // Closing last incognito tab stays in incognito mode on a fresh home tab
        viewModel.closeTab(incogTabId)
        assertTrue(viewModel.uiState.value.isIncognitoMode)
        assertEquals(1, viewModel.uiState.value.incognitoTabs.size)
        assertTrue(viewModel.uiState.value.incognitoTabs.first().isHome)
        assertEquals("", viewModel.uiState.value.currentUrl)
        assertFalse(viewModel.uiState.value.isViewingWeb)

        // Manually switching back to normal mode restores tab2's URL and viewing state
        viewModel.setIncognitoMode(false)
        assertFalse(viewModel.uiState.value.isIncognitoMode)
        assertEquals(tab2Id, viewModel.uiState.value.activeTabId)
        assertEquals("https://github.com", viewModel.uiState.value.currentUrl)
        assertEquals("https://github.com", viewModel.uiState.value.searchInput)
        assertTrue(viewModel.uiState.value.isViewingWeb)

        // Closing tab2 falls back to tab1 (url.ru), undo restores github.com
        val triggerBeforeClose = viewModel.uiState.value.navigationTriggerId
        viewModel.closeTab(tab2Id)
        assertEquals("https://url.ru", viewModel.uiState.value.currentUrl)
        assertEquals("https://url.ru", viewModel.uiState.value.searchInput)
        assertTrue(viewModel.uiState.value.navigationTriggerId > triggerBeforeClose)

        viewModel.undoCloseTab()
        assertEquals(tab2Id, viewModel.uiState.value.activeTabId)
        assertEquals("https://github.com", viewModel.uiState.value.currentUrl)
        assertEquals("https://github.com", viewModel.uiState.value.searchInput)
    }

    @Test
    fun `fileprovider authority is declared with file_paths metadata in manifest`() {
        val authority = "${context.packageName}.fileprovider"
        val pm = context.packageManager
        val providerInfo = pm.resolveContentProvider(authority, PackageManager.GET_META_DATA)
        assertNotNull("Expected FileProvider registered for $authority", providerInfo)
        providerInfo!!
        assertEquals(FileProvider::class.java.name, providerInfo.name)
        assertFalse(providerInfo.exported)
        assertTrue(providerInfo.grantUriPermissions)
        val xmlParser = providerInfo.loadXmlMetaData(pm, "android.support.FILE_PROVIDER_PATHS")
        assertNotNull("Expected FILE_PROVIDER_PATHS XML metadata", xmlParser)
        xmlParser?.close()
    }

    @Test
    fun `browser screen edits url bar submits go and ime actions cleanly`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://github.com",
                    navigationTriggerId = 1L,
                    dnsProvider = DnsProvider.SYSTEM,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("system_webview_engine").assertIsDisplayed()

        // Edit URL bar to url.ru and click Go button
        composeRule.onNodeWithTag("browser_address_display").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_address_input").performTextReplacement("url.ru")
        composeRule.onNodeWithTag("browser_address_go_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_address_display").assertTextEquals("https://url.ru")

        // Re-edit via IME action to sarkariresult.com
        composeRule.onNodeWithTag("browser_address_display").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_address_input").performTextReplacement("sarkariresult.com")
        composeRule.onNodeWithTag("browser_address_input").performImeAction()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_address_display").assertTextEquals("https://sarkariresult.com")
    }

    @Test
    fun `real browser screen webview and webviewclient load target sites block ads and handle ssl errors`() {
        var rootView: View? = null

        composeRule.setContent {
            rootView = LocalView.current
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://github.com",
                    navigationTriggerId = 1L,
                    dnsProvider = DnsProvider.SYSTEM,
                    adBlockEnabled = true,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        val webView = findWebView(rootView)
        assertNotNull("Expected real WebView inside BrowserScreen", webView)
        webView!!

        // Verify WebView settings configured immediately in factory
        assertTrue(webView.settings.javaScriptEnabled)
        assertTrue(webView.settings.domStorageEnabled)
        assertTrue(webView.settings.useWideViewPort)
        assertTrue(webView.settings.loadWithOverviewMode)
        assertFalse(webView.settings.allowFileAccess)
        assertFalse(webView.settings.allowContentAccess)
        assertEquals(WebSettings.MIXED_CONTENT_NEVER_ALLOW, webView.settings.mixedContentMode)

        val shadowWebView = Shadows.shadowOf(webView)
        val client = shadowWebView.webViewClient
        assertNotNull(client)

        // Verify main-frame loads & navigation work for YouTube, SarkariResult, GitHub, Google, url.ru
        val sites = listOf(
            "https://www.youtube.com/",
            "https://www.sarkariresult.com/",
            "https://github.com/",
            "https://www.google.com/",
            "https://url.ru/"
        )
        sites.forEach { target ->
            assertFalse(
                "shouldOverrideUrlLoading must let WebView load $target",
                client.shouldOverrideUrlLoading(webView, fakeRequest(target, isMainFrame = true))
            )
            assertNull(
                "shouldInterceptRequest must not block main frame $target",
                client.shouldInterceptRequest(webView, fakeRequest(target, isMainFrame = true))
            )
        }

        // Verify special WebView schemes & intent:// fallback URL
        assertFalse(client.shouldOverrideUrlLoading(webView, fakeRequest("about:blank", isMainFrame = true)))
        assertFalse(client.shouldOverrideUrlLoading(webView, fakeRequest("blob:https://github.com/abc-123", isMainFrame = false)))
        assertFalse(client.shouldOverrideUrlLoading(webView, fakeRequest("javascript:void(0)", isMainFrame = false)))

        val intentUri = "intent://open#Intent;scheme=customapp;package=com.missing.app;S.browser_fallback_url=https://github.com/fallback;end"
        assertTrue(client.shouldOverrideUrlLoading(webView, fakeRequest(intentUri, isMainFrame = true)))
        assertEquals("https://github.com/fallback", shadowWebView.lastLoadedUrl)

        // Verify ads are still intercepted & blocked cleanly
        val adResponse = client.shouldInterceptRequest(
            webView,
            fakeRequest("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", isMainFrame = false)
        )
        assertNotNull(adResponse)
        assertTrue(adResponse!!.statusCode in setOf(200, 204))

        // Verify SSL error updates pageError state safely and renders retry UI
        val sslError = SslError(SslError.SSL_EXPIRED, SslCertificate("bad", "ca", java.util.Date(), java.util.Date()), "https://url.ru")
        composeRule.runOnUiThread {
            client.onReceivedSslError(webView, null, sslError)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Page could not be loaded").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").assertIsDisplayed()
        assertEquals(View.INVISIBLE, webView.visibility)
    }

    @Test
    fun `offline or unreachable page hides raw webview error and shows clean error screen`() {
        var rootView: View? = null

        composeRule.setContent {
            rootView = LocalView.current
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://unreachable.example.test/",
                    navigationTriggerId = 10L,
                    dnsProvider = DnsProvider.SYSTEM,
                    adBlockEnabled = true,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        val webView = findWebView(rootView)!!
        val client = Shadows.shadowOf(webView).webViewClient
        assertEquals(View.VISIBLE, webView.visibility)

        val offlineError = TestWebResourceError(
            WebViewClient.ERROR_CONNECT,
            "net::ERR_INTERNET_DISCONNECTED"
        )
        composeRule.runOnUiThread {
            client.onReceivedError(webView, fakeRequest("https://unreachable.example.test/", isMainFrame = true), offlineError)
        }
        composeRule.waitForIdle()

        assertEquals(View.INVISIBLE, webView.visibility)
        composeRule.onNodeWithTag("page_error_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("Page could not be loaded").assertIsDisplayed()
        composeRule.onNodeWithText("No internet connection. Turn on mobile data or Wi-Fi and try again.").assertIsDisplayed()

        // Ensure Retry clears error and makes WebView visible again
        composeRule.onNodeWithTag("page_error_retry_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(View.VISIBLE, webView.visibility)
    }
}
