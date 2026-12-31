package com.example

import android.content.Intent
import com.example.blocker.ContentBlockerEngine
import com.example.data.SiteRule
import com.example.model.WebpageThemeOverride
import com.example.webview.WebViewScriptBuilders
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserWebViewImprovementsUnitTest {

    @After
    fun tearDown() {
        ContentBlockerEngine.clearSessionSslHosts()
    }

    @Test
    fun `ssl session bypass normalizes host and clears cleanly`() {
        assertFalse(ContentBlockerEngine.isSslHostAllowedForSession("self-signed.example.com"))

        ContentBlockerEngine.allowSslHostForSession("https://www.self-signed.example.com/login")
        assertTrue(ContentBlockerEngine.isSslHostAllowedForSession("self-signed.example.com"))
        assertTrue(ContentBlockerEngine.isSslHostAllowedForSession("WWW.SELF-SIGNED.EXAMPLE.COM"))
        assertFalse(ContentBlockerEngine.isSslHostAllowedForSession("other.example.com"))

        ContentBlockerEngine.clearSessionSslHosts()
        assertFalse(ContentBlockerEngine.isSslHostAllowedForSession("self-signed.example.com"))
    }

    @Test
    fun `ssl bypass scoped to tab and certificate fingerprint rejects other tabs and certs`() {
        val fpA = "aa11bb22"
        val fpB = "cc33dd44"
        ContentBlockerEngine.allowSslForTab("tab-1", "https://www.internal.example.com/app", fpA)

        assertTrue(ContentBlockerEngine.isSslAllowedForTab("tab-1", "internal.example.com", fpA))
        assertTrue(ContentBlockerEngine.isSslAllowedForTab("tab-1", "WWW.INTERNAL.EXAMPLE.COM", fpA))
        assertFalse(ContentBlockerEngine.isSslAllowedForTab("tab-1", "internal.example.com", fpB))
        assertFalse(ContentBlockerEngine.isSslAllowedForTab("tab-2", "internal.example.com", fpA))

        ContentBlockerEngine.clearSslForTab("tab-1")
        assertFalse(ContentBlockerEngine.isSslAllowedForTab("tab-1", "internal.example.com", fpA))
    }

    @Test
    fun `runtime config defaults allowContentAccess to false`() {
        val cfg = com.example.webview.WebViewRuntimeConfig()
        assertFalse(cfg.allowContentAccess)
        assertFalse(cfg.allowFileAccess)
    }

    @Test
    fun `site rule tracks per-site webpage theme override in hasAnyOverride`() {
        val defaultRule = SiteRule(domain = "example.com")
        assertFalse(defaultRule.hasAnyOverride())

        val darkRule = defaultRule.copy(webpageThemeOverride = WebpageThemeOverride.FORCE_DARK)
        assertTrue(darkRule.hasAnyOverride())

        val lightRule = defaultRule.copy(webpageThemeOverride = WebpageThemeOverride.FORCE_LIGHT)
        assertTrue(lightRule.hasAnyOverride())
    }

    @Test
    fun `script builders prefer secure bridge and preserve fallback tokens`() {
        val nestedJs = WebViewScriptBuilders.buildNestedScrollDetectorJs()
        assertTrue(nestedJs.contains("BrowsonSecureBridge"))
        assertTrue(nestedJs.contains("BrowsonTouchBridge"))

        val fullscreenJs = WebViewScriptBuilders.buildFullscreenObserverJs()
        assertTrue(fullscreenJs.contains("BrowsonSecureBridge"))
        assertTrue(fullscreenJs.contains("BrowsonFsBridge"))

        val exitFsJs = WebViewScriptBuilders.buildExitFullscreenJs()
        assertTrue(exitFsJs.contains("BrowsonSecureBridge"))
        assertTrue(exitFsJs.contains("BrowsonFsBridge"))
    }

    @Test
    fun `fingerprint guard and runtime flag sync scripts reflect strict tracking and login flags`() {
        val guardJs = WebViewScriptBuilders.buildAntiTrackingFingerprintGuardJs()
        assertTrue(guardJs.contains("__browsonAntiTrackingStrict"))
        assertTrue(guardJs.contains("doNotTrack"))
        assertTrue(guardJs.contains("globalPrivacyControl"))
        assertTrue(guardJs.contains("toDataURL"))

        val strictHeaders = WebViewScriptBuilders.buildPrivacyHeaders(antiTrackingStrict = true)
        assertEquals("1", strictHeaders["Sec-GPC"])
        assertEquals("1", strictHeaders["DNT"])
        assertTrue(WebViewScriptBuilders.buildPrivacyHeaders(antiTrackingStrict = false).isEmpty())

        val syncOn = WebViewScriptBuilders.buildRuntimeFlagsSyncJs(
            antiTrackingStrict = true,
            loginCaptureEnabled = false
        )
        assertTrue(syncOn.contains("window.__browsonAntiTrackingStrict = true"))
        assertTrue(syncOn.contains("window.__browsonLoginCaptureEnabled = false"))
    }

    @Test
    fun `extractIncomingBrowseTarget handles ACTION_VIEW and ACTION_SEND shared urls and search text`() {
        val viewUrl = extractIncomingBrowseTarget(
            action = Intent.ACTION_VIEW,
            dataString = "https://kotlinlang.org/docs/home.html",
            sharedText = null,
            defaultSearchEngine = "Google",
            httpsOnlyMode = false,
            customSearchEngines = emptyList()
        )
        assertEquals("https://kotlinlang.org/docs/home.html", viewUrl)

        val sharedWithTrailingPunctuation = extractIncomingBrowseTarget(
            action = Intent.ACTION_SEND,
            dataString = null,
            sharedText = "Take a look at https://example.org/docs?a=1.",
            defaultSearchEngine = "Google",
            httpsOnlyMode = false,
            customSearchEngines = emptyList()
        )
        assertEquals("https://example.org/docs?a=1", sharedWithTrailingPunctuation)

        val sharedKeywords = extractIncomingBrowseTarget(
            action = Intent.ACTION_SEND,
            dataString = null,
            sharedText = "android webview back forward cache",
            defaultSearchEngine = "Google",
            httpsOnlyMode = true,
            customSearchEngines = emptyList()
        )
        assertEquals(
            "https://www.google.com/search?q=android+webview+back+forward+cache",
            sharedKeywords
        )

        val ignoredEmpty = extractIncomingBrowseTarget(
            action = Intent.ACTION_SEND,
            dataString = null,
            sharedText = "   ",
            defaultSearchEngine = "Google",
            httpsOnlyMode = false,
            customSearchEngines = emptyList()
        )
        assertNull(ignoredEmpty)
    }

    @Test
    fun `runtime config and engine info expose rendering and renderer control defaults`() {
        val cfg = com.example.webview.WebViewRuntimeConfig()
        assertTrue(cfg.isForegroundTab)
        assertTrue(cfg.pullToRefreshEnabled)

        val info = com.example.webview.WebViewEngineInfo()
        assertFalse(info.isMultiProcessEnabled)
        assertFalse(info.supportsRendererTerminate)
    }

    @Test
    fun `webview command supports hard reload scroll and zoom controls`() {
        val cmds: List<com.example.webview.WebViewCommand> = listOf(
            com.example.webview.WebViewCommand.HardReload,
            com.example.webview.WebViewCommand.ScrollToTop,
            com.example.webview.WebViewCommand.ScrollToBottom,
            com.example.webview.WebViewCommand.PageUp,
            com.example.webview.WebViewCommand.PageDown,
            com.example.webview.WebViewCommand.ResetZoom
        )
        assertEquals(6, cmds.distinct().size)
    }
}
