package com.example

import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import com.example.ui.BrowserViewModel
import com.example.webview.BackgroundCapableWebView
import com.example.webview.TabWebViewHostBridge
import com.example.webview.TabWebViewHostConfig
import com.example.webview.TabWebViewPersistentCallbacks
import com.example.webview.TabWebViewPool
import com.example.webview.WebViewSessionBinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PopupOAuthWindowTest {

    private lateinit var context: Context
    private lateinit var pool: TabWebViewPool

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        pool = TabWebViewPool()
    }

    @After
    fun tearDown() {
        pool.destroyAll()
        Dispatchers.resetMain()
    }

    private fun createTransport(owner: WebView): WebView.WebViewTransport {
        val ctor = WebView.WebViewTransport::class.java.getDeclaredConstructor(WebView::class.java)
        ctor.isAccessible = true
        return ctor.newInstance(owner)
    }

    private fun recordingCallbacks(
        allocatedId: String = "tab-popup-oauth",
        onOpenPopup: (tabId: String, url: String, isIncognito: Boolean, openerTabId: String) -> Unit = { _, _, _, _ -> },
        onClosePopup: (tabId: String, openerTabId: String?) -> Unit = { _, _ -> },
        onOpenUrl: (url: String, isIncognito: Boolean) -> Unit = { _, _ -> }
    ): TabWebViewPersistentCallbacks = object : TabWebViewPersistentCallbacks {
        override fun dispatchNavigationUpdate(
            sourceTabId: String,
            navUrl: String?,
            navTitle: String?,
            canBack: Boolean,
            canFwd: Boolean,
            recordHistory: Boolean
        ) = Unit

        override fun onAdBlocked() = Unit
        override fun onDnsBlocked() = Unit
        override fun onHostResolved(host: String, ip: String?, latencyMs: Long) = Unit
        override fun onWebpageNativeThemeDetected(tabId: String, isNativeDark: Boolean) = Unit
        override fun onRestoreCachedTabPreview(tabId: String, pageUrl: String): Boolean = false
        override fun onTabPreviewCapturedForPage(tabId: String, pageUrl: String, bitmap: Bitmap) = Unit
        override fun savedLoginsForSite(url: String) = emptyList<com.example.model.SavedLoginEntry>()
        override fun onLoginCredentialsSubmitted(url: String, username: String, password: String) = Unit
        override fun onEnqueueDownload(
            url: String,
            userAgent: String,
            contentDisposition: String?,
            mimeType: String?,
            contentLength: Long
        ): Boolean = false

        override fun onDownloadStarted(fileName: String, url: String, totalBytes: Long, ext: String) = Unit
        override fun onOpenUrlInNewTab(url: String, isIncognito: Boolean) = onOpenUrl(url, isIncognito)
        override fun onOpenPopupTab(tabId: String, url: String, isIncognito: Boolean, openerTabId: String) =
            onOpenPopup(tabId, url, isIncognito, openerTabId)

        override fun onClosePopupTab(tabId: String, openerTabId: String?) = onClosePopup(tabId, openerTabId)
        override fun allocatePopupTabId(isIncognito: Boolean): String = allocatedId
        override fun onVideoPlaybackChanged(playing: Boolean) = Unit
        override fun onCloseTab() = Unit
        override fun onBarsVisibilityChange(visible: Boolean) = Unit
    }

    @Test
    fun `openExistingSessionInNewTab and closePopupTab return cleanly to opener without undo banner`() {
        val vm = BrowserViewModel()
        vm.submitSearch("https://www.pinterest.com/login/")
        val openerTabId = vm.uiState.value.activeTabId

        vm.openExistingSessionInNewTab(tabId = "tab-popup-1", url = "", isIncognito = false)
        val openedState = vm.uiState.value
        assertEquals("tab-popup-1", openedState.activeTabId)
        assertTrue(openedState.isViewingWeb)
        assertEquals("Sign in", openedState.webPageTitle)
        assertEquals("", openedState.currentUrl)
        assertEquals("", openedState.searchInput)
        val popupTab = openedState.tabs.first { it.id == "tab-popup-1" }
        assertFalse(popupTab.isHome)
        assertEquals("about:blank", popupTab.url)

        vm.closePopupTab(tabId = "tab-popup-1", openerTabId = openerTabId)
        val afterClose = vm.uiState.value
        assertEquals(openerTabId, afterClose.activeTabId)
        assertFalse(afterClose.tabs.any { it.id == "tab-popup-1" })
        assertTrue(afterClose.closedTabsHistory.isEmpty())
        assertNull(afterClose.lastClosedTab)
        assertFalse(afterClose.showClosedTabPopup)
    }

    @Test
    fun `dialog popup onCreateWindow attaches pooled WebView directly to WebViewTransport and closes even with history`() {
        var openedTabId: String? = null
        var openedOpenerId: String? = null
        var openedUrl: String? = null
        var openUrlFallbackCalls = 0
        var closedTabId: String? = null
        var closedOpenerId: String? = null

        val openerSession = pool.getOrCreate("tab-pinterest", context, isIncognito = false) {
            BackgroundCapableWebView(MutableContextWrapper(context))
        }
        openerSession.hostBridge = TabWebViewHostBridge(
            config = TabWebViewHostConfig(activeTabId = "tab-pinterest", shouldBlockPopups = true),
            persistent = recordingCallbacks(
                allocatedId = "tab-popup-gsi",
                onOpenPopup = { tabId, url, _, opener ->
                    openedTabId = tabId
                    openedUrl = url
                    openedOpenerId = opener
                },
                onClosePopup = { tabId, opener ->
                    closedTabId = tabId
                    closedOpenerId = opener
                },
                onOpenUrl = { _, _ -> openUrlFallbackCalls++ }
            ),
            ui = null
        )
        WebViewSessionBinder.bindSession(
            session = openerSession,
            tabKey = "tab-pinterest",
            pool = pool,
            fallbackContext = context
        )

        var transportDelivered = false
        val handler = Handler(Looper.getMainLooper()) {
            transportDelivered = true
            true
        }
        val transport = createTransport(openerSession.webView)
        val resultMsg = Message.obtain(handler).apply { obj = transport }

        val chromeClient = Shadows.shadowOf(openerSession.webView).webChromeClient
        assertNotNull(chromeClient)

        val accepted = chromeClient.onCreateWindow(
            openerSession.webView,
            /* isDialog = */ true,
            /* isUserGesture = */ true,
            resultMsg
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertTrue(accepted)
        assertTrue(transportDelivered)
        assertEquals(0, openUrlFallbackCalls)
        assertEquals("tab-popup-gsi", openedTabId)
        assertEquals("tab-pinterest", openedOpenerId)
        assertEquals("", openedUrl)

        val popupSession = pool.peek("tab-popup-gsi")
        assertNotNull(popupSession)
        assertTrue(popupSession!!.isPopupWindow)
        assertEquals("tab-pinterest", popupSession.openerTabId)
        assertTrue(popupSession.initialPopupNavPending)
        assertSame(popupSession.webView, transport.webView)
        assertNotSame(openerSession.webView, popupSession.webView)

        // Simulate Google redirecting /signin/... -> /gsi/transform so canGoBack() is true.
        val shadowPopup = Shadows.shadowOf(popupSession.webView)
        shadowPopup.pushEntryToHistory("https://accounts.google.com/signin/oauth")
        shadowPopup.pushEntryToHistory("https://accounts.google.com/gsi/transform")
        assertTrue(popupSession.webView.canGoBack())

        val popupChrome = shadowPopup.webChromeClient
        assertNotNull(popupChrome)
        popupChrome.onCloseWindow(popupSession.webView)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals("tab-popup-gsi", closedTabId)
        assertEquals("tab-pinterest", closedOpenerId)
    }

    @Test
    fun `opener tab remains protected from freezing and eviction while its popup session is active`() {
        val openerSession = pool.getOrCreate("tab-pinterest", context, isIncognito = false) {
            BackgroundCapableWebView(MutableContextWrapper(context))
        }
        val popupSession = pool.getOrCreate("tab-popup-gsi", context, isIncognito = false) {
            BackgroundCapableWebView(MutableContextWrapper(context))
        }
        popupSession.isPopupWindow = true
        popupSession.openerTabId = "tab-pinterest"

        val frozenIds = pool.applyTabControlPolicy(
            allWebTabIds = listOf("tab-pinterest", "tab-popup-gsi"),
            activeTabId = "tab-popup-gsi",
            orderedMruTabIds = listOf("tab-popup-gsi", "tab-pinterest"),
            smartTabControlEnabled = true,
            runningTabLimitEnabled = true,
            runningTabLimitCount = 1,
            isViewingWeb = true,
            isSecondaryScreenOpen = false,
            forcedFrozenTabIds = setOf("tab-pinterest")
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertFalse("Opener tab must not be frozen while popup is open", "tab-pinterest" in frozenIds)
        assertNotNull("Opener tab must not be evicted while popup is open", pool.peek("tab-pinterest"))
        assertFalse(openerSession.isDestroyed)
        assertFalse(openerSession.isFrozen)
    }
}
