package com.example

import android.content.Context
import android.net.Uri
import android.net.http.SslCertificate
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.TestWebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.ContentBlockerEngine
import com.example.network.DnsProvider
import com.example.ui.BrowserScreen
import com.example.ui.BrowserViewModel
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppWebViewBondTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ContentBlockerEngine.resetToDefaults()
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
    fun `switching tabs isolates pooled sessions, errors, and target url without bleeding Tab A into Tab B`() {
        val pool = TabWebViewPool()
        var activeTabId by mutableStateOf("tab-a")
        var currentUrl by mutableStateOf("https://alpha.example/one")
        var navId by mutableLongStateOf(101L)
        var rootView: View? = null

        composeRule.setContent {
            rootView = LocalView.current
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = currentUrl,
                    navigationTriggerId = navId,
                    tabNavId = navId,
                    activeTabId = activeTabId,
                    tabWebViewPool = pool,
                    dnsProvider = DnsProvider.SYSTEM,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        val webViewA = findWebView(rootView)
        assertNotNull(webViewA)
        val clientA = Shadows.shadowOf(webViewA!!).webViewClient
        composeRule.runOnUiThread {
            clientA.onReceivedError(
                webViewA,
                fakeRequest("https://alpha.example/one", isMainFrame = true),
                TestWebResourceError(WebViewClient.ERROR_CONNECT, "net::ERR_CONNECTION_REFUSED")
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("page_error_overlay").assertIsDisplayed()
        assertEquals(View.INVISIBLE, webViewA.visibility)

        // Switch to Tab B on a shared pool: must load Tab B's URL cleanly and hide Tab A's error
        composeRule.runOnUiThread {
            activeTabId = "tab-b"
            currentUrl = "https://beta.example/two"
            navId = 102L
        }
        composeRule.waitForIdle()

        val webViewB = findWebView(rootView)
        assertNotNull(webViewB)
        assertNotSame(webViewA, webViewB)
        assertEquals("https://beta.example/two", Shadows.shadowOf(webViewB!!).lastLoadedUrl)
        assertEquals(View.VISIBLE, webViewB.visibility)
        composeRule.onNodeWithTag("browser_address_display").assertTextEquals("https://beta.example/two")
        composeRule.onNodeWithTag("page_error_overlay").assertDoesNotExist()
        assertNotNull(pool.peek("tab-a"))
        assertNotNull(pool.peek("tab-b"))

        composeRule.runOnUiThread { pool.destroyAll() }
    }

    @Test
    fun `unmounting and remounting BrowserScreen reuses single bound WebView and keeps background updates synced`() {
        val pool = TabWebViewPool()
        var showBrowser by mutableStateOf(true)
        var rootView: View? = null
        val navUpdates = mutableListOf<String>()

        composeRule.setContent {
            rootView = LocalView.current
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                if (showBrowser) {
                    BrowserScreen(
                        url = "https://example.org/start",
                        navigationTriggerId = 201L,
                        tabNavId = 201L,
                        activeTabId = "tab-reuse",
                        tabWebViewPool = pool,
                        dnsProvider = DnsProvider.SYSTEM,
                        onNavigationUpdate = { navUrl, _, _, _, _ -> navUpdates += navUrl },
                        onClose = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val firstWebView = findWebView(rootView)
        assertNotNull(firstWebView)
        val session = pool.peek("tab-reuse")
        assertNotNull(session)
        assertTrue(session!!.isClientBound)
        assertNotNull(session.layoutChangeListener)
        assertNotNull(session.hostBridge?.ui)

        // Detach BrowserScreen (like returning to HomeScreen while tab stays pooled)
        composeRule.runOnUiThread { showBrowser = false }
        composeRule.waitForIdle()

        assertFalse(session.isDestroyed)
        assertNull(session.hostBridge?.ui)
        assertNull(firstWebView!!.parent)

        // Background navigation finish while detached must still deliver to persistent callbacks
        val client = Shadows.shadowOf(firstWebView).webViewClient
        composeRule.runOnUiThread {
            client.onPageFinished(firstWebView, "https://example.org/background-done")
        }
        assertTrue(navUpdates.contains("https://example.org/background-done"))

        // Re-attach BrowserScreen for the same tab and verify exact WebView reuse
        composeRule.runOnUiThread { showBrowser = true }
        composeRule.waitForIdle()

        val secondWebView = findWebView(rootView)
        assertSame(firstWebView, secondWebView)
        assertTrue(session.isClientBound)
        assertNotNull(session.hostBridge?.ui)
        composeRule.onNodeWithTag("browser_address_display").assertTextEquals("https://example.org/background-done")

        composeRule.runOnUiThread { pool.destroyAll() }
    }

    @Test
    fun `offline archives enable file access synchronously and httpsOnly exempts localhost`() {
        val offlineDir = File(context.filesDir, "offline_pages").apply { mkdirs() }
        val offlineFile = File(offlineDir, "sample.mht").apply { writeText("Subject: test\n") }
        val offlineUrl = Uri.fromFile(offlineFile).toString()

        assertTrue(SystemWebViewEngine.isLocalOfflineArchiveUrl(offlineUrl))
        assertFalse(SystemWebViewEngine.isLocalOfflineArchiveUrl("file:///etc/passwd"))
        assertFalse(SystemWebViewEngine.isLocalOfflineArchiveUrl("https://example.com"))

        assertEquals(
            "http://localhost:8080/api",
            SystemWebViewEngine.upgradeToHttpsIfNeeded("http://localhost:8080/api", httpsOnlyMode = true)
        )
        assertEquals(
            "http://127.0.0.1:3000/dashboard",
            SystemWebViewEngine.upgradeToHttpsIfNeeded("http://127.0.0.1:3000/dashboard", httpsOnlyMode = true)
        )
        assertEquals(
            "http://[::1]:5173/",
            SystemWebViewEngine.upgradeToHttpsIfNeeded("http://[::1]:5173/", httpsOnlyMode = true)
        )
        assertEquals(
            "https://example.com/login",
            SystemWebViewEngine.upgradeToHttpsIfNeeded("http://example.com/login", httpsOnlyMode = true)
        )

        var targetUrl by mutableStateOf(offlineUrl)
        var navId by mutableLongStateOf(301L)
        var rootView: View? = null

        composeRule.setContent {
            rootView = LocalView.current
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = targetUrl,
                    navigationTriggerId = navId,
                    tabNavId = navId,
                    activeTabId = "tab-offline",
                    httpsOnlyMode = true,
                    dnsProvider = DnsProvider.SYSTEM,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        val webView = findWebView(rootView)!!
        assertTrue(
            "Expected allowFileAccess=true when opening saved offline archive",
            webView.settings.allowFileAccess
        )

        composeRule.runOnUiThread {
            targetUrl = "https://example.com/"
            navId = 302L
        }
        composeRule.waitForIdle()
        assertFalse(
            "Expected allowFileAccess=false when navigating back to web URL",
            webView.settings.allowFileAccess
        )
    }

    @Test
    fun `ssl error tracking clears on next page load, renderer crash destroys cleanly, and stale webCommand clear is ignored`() {
        val pool = TabWebViewPool()
        var rootView: View? = null

        composeRule.setContent {
            rootView = LocalView.current
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://tls-test.example/",
                    navigationTriggerId = 401L,
                    tabNavId = 401L,
                    activeTabId = "tab-tls",
                    tabWebViewPool = pool,
                    dnsProvider = DnsProvider.SYSTEM,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        val webView = findWebView(rootView)!!
        val session = pool.peek("tab-tls")!!
        val client = Shadows.shadowOf(webView).webViewClient

        val sslError = SslError(SslError.SSL_EXPIRED, SslCertificate("bad", "ca", Date(), Date()), "https://tls-test.example/")
        composeRule.runOnUiThread {
            client.onReceivedSslError(webView, null, sslError)
        }
        composeRule.waitForIdle()
        assertEquals("Certificate expired", session.lastTlsError)

        composeRule.runOnUiThread {
            client.onPageStarted(webView, "https://good-tls.example/", null)
        }
        composeRule.waitForIdle()
        assertNull(session.lastTlsError)

        // Renderer non-crash eviction calls pool.destroySession and cleans up idempotently
        val nonCrashDetail = object : RenderProcessGoneDetail() {
            override fun didCrash(): Boolean = false
            override fun rendererPriorityAtExit(): Int = 1
        }
        composeRule.runOnUiThread {
            client.onRenderProcessGone(webView, nonCrashDetail)
        }
        composeRule.waitForIdle()
        assertTrue(session.isDestroyed)
        assertNull(session.hostBridge)
        val recoveredSession = pool.peek("tab-tls")
        assertNotNull(recoveredSession)
        assertNotSame(session, recoveredSession)
        assertFalse(recoveredSession!!.isDestroyed)

        composeRule.runOnUiThread {
            pool.destroySession("tab-tls", recoveredSession)
        }
        assertTrue(recoveredSession.isDestroyed)
        assertNull(pool.peek("tab-tls"))

        // ViewModel clearWebCommand with a stale timestamp never drops a newer queued command
        val vm = BrowserViewModel()
        vm.navigateToUrl("https://example.com", "Example")
        vm.goBack()
        val firstTs = vm.uiState.value.webCommand!!.first
        vm.goForward()
        val secondCmd = vm.uiState.value.webCommand!!
        assertEquals("forward", secondCmd.second)

        vm.clearWebCommand(handledTimestamp = firstTs)
        assertEquals(secondCmd, vm.uiState.value.webCommand)

        vm.clearWebCommand(handledTimestamp = secondCmd.first)
        assertNull(vm.uiState.value.webCommand)
    }
}
