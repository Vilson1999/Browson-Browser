package com.example

import android.content.Context
import android.net.Uri
import android.view.View
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerResourceType
import com.example.blocker.ContentBlockerEngine
import com.example.network.DnsProvider
import com.example.ui.BrowserScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BenchmarkAndGpuSiteTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    private fun findWebView(root: View?): WebView? {
        if (root is WebView) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                findWebView(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun fakeRequest(
        url: String,
        isMainFrame: Boolean = false,
        headers: Map<String, String> = emptyMap()
    ): WebResourceRequest {
        return object : WebResourceRequest {
            override fun getUrl(): Uri = Uri.parse(url)
            override fun isForMainFrame(): Boolean = isMainFrame
            override fun isRedirect(): Boolean = false
            override fun hasGesture(): Boolean = false
            override fun getMethod(): String = "GET"
            override fun getRequestHeaders(): Map<String, String> = headers
        }
    }

    @Test
    fun `web gpuscore com runs cleanly in Extreme blocker mode with WebGL WebGPU WASM pass through and keepScreenOn`() {
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.EXTREME)
        ContentBlockerEngine.resetBlockedCounters()

        var rootView: View? = null
        val gpuUrl = "https://web.gpuscore.com/"
        var fullscreenChanged = false

        composeRule.setContent {
            rootView = androidx.compose.ui.platform.LocalView.current
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                BrowserScreen(
                    url = gpuUrl,
                    navigationTriggerId = 1L,
                    dnsProvider = DnsProvider.SYSTEM,
                    adBlockEnabled = true,
                    forceDarkWeb = true,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {},
                    onVideoFullscreenChange = { fullscreenChanged = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("system_webview_engine").assertIsDisplayed()
        val webView = findWebView(rootView)
        assertNotNull("WebView must mount for web.gpuscore.com", webView)
        webView!!

        // Verify heavy 3D GPU / WASM capabilities
        assertTrue(webView.settings.javaScriptEnabled)
        assertTrue(webView.settings.domStorageEnabled)
        assertTrue(webView.settings.useWideViewPort)
        assertTrue(webView.settings.loadWithOverviewMode)
        assertEquals(WebSettings.LayoutAlgorithm.NORMAL, webView.settings.layoutAlgorithm)
        assertEquals(View.LAYER_TYPE_NONE, webView.layerType)
        assertFalse("UA must not contain WebView ; wv token", webView.settings.userAgentString.contains("; wv"))
        assertTrue("keepScreenOn must be enabled for long GPU benchmark runs", webView.keepScreenOn)
        assertTrue(SystemWebViewEngine.isPureBenchmarkHost(gpuUrl))

        val shadowWebView = Shadows.shadowOf(webView)
        val client = shadowWebView.webViewClient
        val chromeClient = shadowWebView.webChromeClient
        assertNotNull(client)
        assertNotNull(chromeClient)

        // All GPUScore WebGPU/WebGL shaders, WASM, glTF models, textures, workers must pass cleanly
        val gpuAssets = listOf(
            "https://web.gpuscore.com/assets/gpuscore-engine.wasm" to mapOf("Sec-Fetch-Dest" to "empty", "Referer" to gpuUrl),
            "https://web.gpuscore.com/shaders/pbr_lighting.wgsl" to mapOf("Sec-Fetch-Dest" to "empty", "Referer" to gpuUrl),
            "https://web.gpuscore.com/shaders/sacred_path.glsl" to mapOf("Sec-Fetch-Dest" to "empty", "Referer" to gpuUrl),
            "https://web.gpuscore.com/scenes/breaking_limit.glb" to mapOf("Sec-Fetch-Dest" to "empty", "Referer" to gpuUrl),
            "https://web.gpuscore.com/textures/env_hdr.ktx2" to mapOf("Sec-Fetch-Dest" to "empty", "Referer" to gpuUrl),
            "https://web.gpuscore.com/worker/benchmark_worker.js" to mapOf("Sec-Fetch-Dest" to "script", "Referer" to gpuUrl),
            "https://cdn.gpuscore.com/static/banner_ads_preview_check.js" to mapOf("Sec-Fetch-Dest" to "script", "Referer" to gpuUrl),
            "https://web.gpuscore.com/api/score-submit" to mapOf("Sec-Fetch-Dest" to "empty", "Referer" to gpuUrl)
        )
        gpuAssets.forEach { (assetUrl, headers) ->
            assertNull(
                "GPUScore asset must never be blocked: $assetUrl",
                client.shouldInterceptRequest(webView, fakeRequest(assetUrl, isMainFrame = false, headers = headers))
            )
        }

        // Third-party trackers embedded externally still get blocked
        val blockedTracker = client.shouldInterceptRequest(
            webView,
            fakeRequest("https://www.google-analytics.com/analytics.js", headers = mapOf("Sec-Fetch-Dest" to "script", "Referer" to gpuUrl))
        )
        assertNotNull(blockedTracker)
        assertEquals(200, blockedTracker!!.statusCode)

        // Cosmetic CSS injection and Force Dark CSS invert must NOT run on GPUScore WebGL/WebGPU canvases
        assertNull(ContentBlockerEngine.buildCosmeticFilterJs(gpuUrl))
        val darkJs = SystemWebViewEngine.buildForceDarkFallbackJs(true)
        assertTrue("Force dark JS must skip gpuscore.com canvas rendering", darkJs.contains("gpuscore.com"))

        // EME protected media permission request on HTTPS succeeds safely
        var grantedResources: Array<String>? = null
        var denied = false
        val permReq = object : PermissionRequest() {
            override fun getOrigin(): Uri = Uri.parse(gpuUrl)
            override fun getResources(): Array<String> = arrayOf(RESOURCE_PROTECTED_MEDIA_ID)
            override fun grant(resources: Array<String>?) { grantedResources = resources }
            override fun deny() { denied = true }
        }
        chromeClient.onPermissionRequest(permReq)
        assertFalse(denied)
        assertEquals(listOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID), grantedResources?.toList())

        // Fullscreen canvas benchmark mode hides chrome cleanly
        val fsCanvas = FrameLayout(context)
        composeRule.runOnUiThread { chromeClient.onShowCustomView(fsCanvas) {} }
        composeRule.waitForIdle()
        assertTrue(fullscreenChanged)
        composeRule.onNodeWithTag("classic_top_address_bar").assertDoesNotExist()
        composeRule.runOnUiThread { chromeClient.onHideCustomView() }
        composeRule.waitForIdle()
        assertFalse(fullscreenChanged)
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    @Test
    fun `browserbench org Speedometer JetStream MotionMark run with zero cosmetic bloat and throttled SPA fragment updates`() {
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.EXTREME)
        ContentBlockerEngine.resetBlockedCounters()

        var rootView: View? = null
        val navUpdates = mutableListOf<String>()
        val benchUrl = "https://browserbench.org/Speedometer3.0/"

        composeRule.setContent {
            rootView = androidx.compose.ui.platform.LocalView.current
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = benchUrl,
                    navigationTriggerId = 1L,
                    dnsProvider = DnsProvider.CLOUDFLARE,
                    adBlockEnabled = true,
                    forceDarkWeb = true,
                    hideAddressBarOnScroll = true,
                    hideToolbarOnScroll = true,
                    onNavigationUpdate = { navUrl, _, _, _, _ -> navUpdates.add(navUrl) },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        val webView = findWebView(rootView)
        assertNotNull("WebView must mount for browserbench.org", webView)
        webView!!

        assertTrue(webView.keepScreenOn)
        assertTrue(SystemWebViewEngine.isPureBenchmarkHost(benchUrl))

        val shadowWebView = Shadows.shadowOf(webView)
        val client = shadowWebView.webViewClient!!

        // Speedometer 3.0, JetStream 2, MotionMark 1.3 assets & subdocuments must pass unobstructed
        val benchAssets = listOf(
            "https://browserbench.org/Speedometer3.0/resources/todomvc/architecture-examples/react/dist/bundle.js" to mapOf("Sec-Fetch-Dest" to "script", "Referer" to benchUrl),
            "https://browserbench.org/Speedometer3.0/resources/newssite/news-next/dist/index.html" to mapOf("Sec-Fetch-Dest" to "iframe", "Referer" to benchUrl),
            "https://browserbench.org/Speedometer3.0/resources/newssite/news-nuxt/dist/banner_ads_style.css" to mapOf("Sec-Fetch-Dest" to "style", "Referer" to benchUrl),
            "https://browserbench.org/Speedometer3.0/resources/charts/chartjs/dist/chart.js" to mapOf("Sec-Fetch-Dest" to "script", "Referer" to benchUrl),
            "https://browserbench.org/JetStream2.0/wasm/HashSet.wasm" to mapOf("Sec-Fetch-Dest" to "empty", "Referer" to "https://browserbench.org/JetStream2.0/"),
            "https://browserbench.org/MotionMark1.3/resources/runner/motionmark.js" to mapOf("Sec-Fetch-Dest" to "script", "Referer" to "https://browserbench.org/MotionMark1.3/")
        )
        benchAssets.forEach { (url, headers) ->
            assertNull(
                "Benchmark resource must not be intercepted: $url",
                client.shouldInterceptRequest(webView, fakeRequest(url, isMainFrame = false, headers = headers))
            )
            assertNull(
                "ContentBlockerEngine shouldBlockResource must allow $url",
                ContentBlockerEngine.shouldBlockResource(url, benchUrl, ContentBlockerEngine.inferResourceType(url, headers))
            )
        }

        // Cosmetic CSS injection & Force Dark CSS filter must NOT pollute Blink style matching on browserbench.org
        assertNull(ContentBlockerEngine.buildCosmeticFilterJs(benchUrl))
        val darkJs = SystemWebViewEngine.buildForceDarkFallbackJs(true)
        assertTrue("Force dark JS must skip browserbench.org", darkJs.contains("browserbench.org"))

        // Rapid TodoMVC SPA #fragment changes within Speedometer 3.0 must be throttled cleanly so Compose UI isn't churned
        navUpdates.clear()
        val routes = listOf("#/", "#/active", "#/completed", "#/", "#/active", "#/completed", "#/", "#/active", "#/completed", "#/all")
        composeRule.runOnUiThread {
            routes.forEach { hash ->
                client.doUpdateVisitedHistory(webView, "$benchUrl$hash", false)
            }
        }
        composeRule.waitForIdle()
        assertTrue(
            "Expected rapid TodoMVC fragment updates to be coalesced (got ${navUpdates.size} updates)",
            navUpdates.size <= 3
        )
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }
}
