package com.example

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.view.View
import android.view.ViewGroup
import android.webkit.SafeBrowsingResponse
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.BlockerCategory
import com.example.blocker.ContentBlockerEngine
import com.example.data.BrowserPreferencesStore
import com.example.model.PendingDownloadRequest
import com.example.network.DnsProvider
import com.example.security.AppSecurityGuard
import com.example.security.DownloadRiskLevel
import com.example.ui.BrowserScreen
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.AskForDownloadSheet
import com.example.ui.theme.BrowsonTheme
import org.junit.After
import org.robolectric.Shadows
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppSecurityGuardTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        AppSecurityGuard.isEnabled = true
        ContentBlockerEngine.clearSessionUnsafeHosts()
    }

    @After
    fun tearDown() {
        AppSecurityGuard.isEnabled = true
        ContentBlockerEngine.clearSessionUnsafeHosts()
    }

    @Test
    fun `website threat guard blocks phishing, virus executables, scareware, and unsafe ip payloads while allowing normal sites`() {
        // 1. Credential spoofing with @ userInfo
        val spoofHit = ContentBlockerEngine.shouldBlockMainFrameSecurity("https://google.com@evil-login.example/signin")
        assertNotNull(spoofHit)
        assertEquals(BlockerCategory.MALWARE, spoofHit!!.category)

        // 2. Punycode homograph on login
        val punyHit = AppSecurityGuard.inspectWebsite("https://xn--gogle-1qa.com/login")
        assertNotNull(punyHit)
        assertEquals("app-security:punycode-homograph", punyHit!!.ruleId)

        // 3. Direct executable & double-extension virus links
        assertNotNull(AppSecurityGuard.inspectWebsite("https://files.example.net/patch/setup.exe"))
        assertNotNull(AppSecurityGuard.inspectWebsite("https://files.example.net/doc/invoice.pdf.apk"))

        // 4. Scareware virus alert lure
        assertNotNull(AppSecurityGuard.inspectWebsite("https://alert.bad-example.net/your-phone-has-virus"))

        // 5. Public IPv4 HTTP APK vs safe local LAN IP
        assertNotNull(AppSecurityGuard.inspectWebsite("http://203.0.113.45/app.apk"))
        assertNull(AppSecurityGuard.inspectWebsite("http://192.168.1.25:8080/app.apk"))

        // 6. Major normal websites are never falsely blocked
        val safeSites = listOf(
            "https://www.google.com/search?q=android+security",
            "https://github.com/user/repo/releases",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://en.wikipedia.org/wiki/Computer_virus",
            "https://www.sarkariresult.com/"
        )
        safeSites.forEach { site ->
            assertNull("Expected safe website not to be blocked: $site", AppSecurityGuard.inspectWebsite(site))
        }

        // 7. Disabling guard or allowing host for session bypasses block
        ContentBlockerEngine.allowUnsafeHostForSession("https://files.example.net/patch/setup.exe")
        assertNull(ContentBlockerEngine.shouldBlockMainFrameSecurity("https://files.example.net/patch/setup.exe"))

        AppSecurityGuard.isEnabled = false
        assertNull(AppSecurityGuard.inspectWebsite("https://google.com@evil-login.example/signin"))
    }

    @Test
    fun `download guard classifies safe, warning, and dangerous virus downloads accurately`() {
        val safePdf = AppSecurityGuard.inspectDownload(
            url = "https://example.com/manual.pdf",
            fileName = "manual.pdf",
            mimeType = "application/pdf"
        )
        assertEquals(DownloadRiskLevel.SAFE, safePdf.riskLevel)

        val safeTarGz = AppSecurityGuard.inspectDownload(
            url = "https://github.com/org/repo/archive.tar.gz",
            fileName = "archive.tar.gz",
            mimeType = "application/gzip"
        )
        assertEquals(DownloadRiskLevel.SAFE, safeTarGz.riskLevel)

        val dangerousExe = AppSecurityGuard.inspectDownload(
            url = "https://example.com/dropper.exe",
            fileName = "dropper.exe",
            mimeType = "application/x-msdownload"
        )
        assertEquals(DownloadRiskLevel.DANGEROUS, dangerousExe.riskLevel)

        val doubleExtVirus = AppSecurityGuard.inspectDownload(
            url = "https://example.com/photo.jpg.apk",
            fileName = "photo.jpg.apk",
            mimeType = "application/vnd.android.package-archive"
        )
        assertEquals(DownloadRiskLevel.DANGEROUS, doubleExtVirus.riskLevel)

        val spoofedMime = AppSecurityGuard.inspectDownload(
            url = "https://example.com/statement.pdf",
            fileName = "statement.pdf",
            mimeType = "application/x-msdownload"
        )
        assertEquals(DownloadRiskLevel.DANGEROUS, spoofedMime.riskLevel)

        val httpApk = AppSecurityGuard.inspectDownload(
            url = "http://example.org/app-release.apk",
            fileName = "app-release.apk",
            mimeType = "application/vnd.android.package-archive"
        )
        assertEquals(DownloadRiskLevel.WARNING, httpApk.riskLevel)
    }

    @Test
    fun `ask for download sheet renders security warning banner for dangerous executable files`() {
        val dangerousReq = PendingDownloadRequest(
            id = "req-virus",
            url = "https://untrusted.example.net/invoice.pdf.exe",
            fileName = "invoice.pdf.exe",
            mimeType = "application/octet-stream",
            contentLength = 1024L * 512L
        )
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                AskForDownloadSheet(
                    request = dangerousReq,
                    selectedLocationLabel = "Downloads",
                    selectedDirectoryType = Environment.DIRECTORY_DOWNLOADS,
                    isCustomTreeSelected = false,
                    onSelectPresetLocation = {},
                    onChooseCustomFolder = {},
                    onCancel = {},
                    onDownload = {},
                    appSecurityEnabled = true
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ask_download_security_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Disguised Virus Risk").assertIsDisplayed()
        composeRule.onNodeWithText("Download Anyway").assertIsDisplayed()
    }

    @Test
    fun `app security toggle renders in settings and persists across restart`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)

        val viewModel = BrowserViewModel()
        assertTrue(viewModel.uiState.value.appSecurityEnabled)

        var toggledValue: Boolean? = null
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(appSecurityEnabled = true),
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onToggleReduceAnimations = {},
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
                    onToggleSpeedDialsOnHome = {},
                    onToggleBookmarksOnHome = {},
                    onToggleRecentOnHome = {},
                    onRemoveTool = {},
                    onAddTool = {},
                    onMoveTool = { _, _ -> },
                    onResetTools = {},
                    onRemoveToolbarTool = { false },
                    onAddToolbarTool = { false },
                    onMoveToolbarTool = { _, _ -> },
                    onResetToolbar = {},
                    onOpenBookmarks = {},
                    onOpenDownloads = {},
                    onClearCompletedDownloads = {},
                    onClearAllDownloads = {},
                    onSelectNormalColor = {},
                    onResetColor = {},
                    onToggleDesktopMode = {},
                    onToggleJavaScript = {},
                    onToggleBlockThirdPartyCookies = {},
                    onToggleAdBlock = {},
                    onDnsProviderChange = {},
                    onToggleSafeBrowsing = {},
                    onToggleHttpsOnly = {},
                    onToggleForceDarkWeb = {},
                    onTextZoomChange = {},
                    onToggleFullscreen = {},
                    onClearBrowsingData = {},
                    onResetAllSettings = {},
                    onToggleAppSecurity = { toggledValue = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_security"))
        composeRule.onNodeWithTag("settings_menu_security").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_app_security_card").assertIsDisplayed()
        composeRule.onNodeWithText("App Security").assertIsDisplayed()
        composeRule.onNodeWithText("App Security (Lite)").assertDoesNotExist()
        composeRule.onNode(
            hasText("normal", substring = true, ignoreCase = true) and
                hasAnyAncestor(hasTestTag("settings_app_security_card"))
        ).assertDoesNotExist()
        composeRule.onNodeWithTag("toggle_app_security").assertIsDisplayed().performClick()
        assertEquals(false, toggledValue)

        viewModel.setAppSecurityEnabled(false)
        assertFalse(AppSecurityGuard.isEnabled)
        viewModel.saveAllStateOnExit(sync = true)

        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertFalse(restored.appSecurityEnabled)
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

    private fun fakeMainRequest(url: String): WebResourceRequest {
        val uri = Uri.parse(url)
        return object : WebResourceRequest {
            override fun getUrl(): Uri = uri
            override fun isForMainFrame(): Boolean = true
            override fun isRedirect(): Boolean = false
            override fun hasGesture(): Boolean = false
            override fun getMethod(): String = "GET"
            override fun getRequestHeaders(): MutableMap<String, String> = mutableMapOf()
        }
    }

    @Test
    fun `blocked privacy website shows warning on webpage with Close and Open Anyway buttons and closes tab`() {
        var closeTabCalled = false
        var closeHomeCalled = false

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://phishing.example.invalid/login",
                    navigationTriggerId = 1L,
                    dnsProvider = DnsProvider.SYSTEM,
                    adBlockEnabled = true,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = { closeHomeCalled = true },
                    onCloseTab = { closeTabCalled = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("security_blocked_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("Privacy & Security Warning").assertIsDisplayed()
        composeRule.onNodeWithTag("security_close_tab_btn").assertIsDisplayed()
        composeRule.onNodeWithText("Close").assertIsDisplayed()
        composeRule.onNodeWithTag("security_proceed_anyway_btn").assertIsDisplayed()
        composeRule.onNodeWithText("Open Anyway").assertIsDisplayed()

        composeRule.onNodeWithTag("security_close_tab_btn").performClick()
        composeRule.waitForIdle()

        assertTrue(closeTabCalled)
        assertFalse(closeHomeCalled)
        composeRule.onNodeWithTag("security_blocked_overlay").assertDoesNotExist()
    }

    @Test
    fun `tapping Open Anyway allows blocked privacy host for session and opens website`() {
        ContentBlockerEngine.resetToDefaults()
        var rootView: View? = null

        composeRule.setContent {
            rootView = LocalView.current
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://phishing.example.invalid/login",
                    navigationTriggerId = 2L,
                    dnsProvider = DnsProvider.SYSTEM,
                    adBlockEnabled = true,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        val webView = findWebView(rootView)
        assertNotNull(webView)
        val shadowWebView = Shadows.shadowOf(webView!!)
        assertNull("Blocked website should not load before user clicks Open Anyway", shadowWebView.lastLoadedUrl)

        composeRule.onNodeWithTag("security_blocked_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("security_proceed_anyway_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("security_blocked_overlay").assertDoesNotExist()
        assertTrue(ContentBlockerEngine.isUnsafeHostAllowedForSession("phishing.example.invalid"))
        assertNull(
            ContentBlockerEngine.shouldBlockNavigation(
                "https://phishing.example.invalid/login",
                "https://news.example.com"
            )
        )
        assertEquals("https://phishing.example.invalid/login", shadowWebView.lastLoadedUrl)
    }

    @Test
    fun `safe browsing hit shows webpage privacy warning and Close or Open Anyway works`() {
        var rootView: View? = null
        var backToSafetyCalled = false

        composeRule.setContent {
            rootView = LocalView.current
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://example.com",
                    navigationTriggerId = 3L,
                    dnsProvider = DnsProvider.SYSTEM,
                    adBlockEnabled = true,
                    safeBrowsingEnabled = true,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        val webView = findWebView(rootView)!!
        val client = Shadows.shadowOf(webView).webViewClient
        val callback = object : SafeBrowsingResponse() {
            override fun showInterstitial(allowReporting: Boolean) {}
            override fun proceed(report: Boolean) {}
            override fun backToSafety(report: Boolean) {
                backToSafetyCalled = true
            }
        }

        composeRule.runOnUiThread {
            client.onSafeBrowsingHit(webView, fakeMainRequest("https://unsafe-privacy.example/page"), 1, callback)
        }
        composeRule.waitForIdle()

        assertTrue(backToSafetyCalled)
        composeRule.onNodeWithTag("security_blocked_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("Privacy & Security Warning").assertIsDisplayed()
        composeRule.onNodeWithTag("security_close_tab_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("security_proceed_anyway_btn").assertIsDisplayed()

        composeRule.onNodeWithTag("security_proceed_anyway_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(ContentBlockerEngine.isUnsafeHostAllowedForSession("unsafe-privacy.example"))
        assertEquals("https://unsafe-privacy.example/page", Shadows.shadowOf(webView).lastLoadedUrl)
    }

    @Test
    fun `upgraded app security detects unicode spoof, brand impersonation, obfuscated ip, data dropper, encoded double ext, and kyc lures`() {
        // Bidi / zero-width spoofing in URL and download filename
        val urlUnicode = AppSecurityGuard.inspectWebsite("https://bank.example/\u202Egpj.apk")
        assertNotNull(urlUnicode)
        assertEquals("app-security:unicode-spoof", urlUnicode!!.ruleId)

        val fileUnicode = AppSecurityGuard.inspectDownload(
            url = "https://example.com/file.bin",
            fileName = "report\u202Efdp.exe",
            mimeType = "application/octet-stream"
        )
        assertEquals(DownloadRiskLevel.DANGEROUS, fileUnicode.riskLevel)
        assertEquals("app-security:unicode-filename-spoof", fileUnicode.ruleId)

        // Brand subdomain impersonation & high-risk TLD phishing
        val subSpoof = AppSecurityGuard.inspectWebsite("https://paypal.com.evil.xyz/signin")
        assertNotNull(subSpoof)
        assertEquals("app-security:brand-subdomain-spoof", subSpoof!!.ruleId)

        val abuseTld = AppSecurityGuard.inspectWebsite("https://google-verify.top/account/login")
        assertNotNull(abuseTld)
        assertEquals("app-security:brand-abuse-tld", abuseTld!!.ruleId)

        // Obfuscated hex and decimal public IPv4 HTTP payloads
        val hexIp = AppSecurityGuard.inspectWebsite("http://0xcb00712d/app.apk")
        assertNotNull(hexIp)
        assertEquals("app-security:insecure-ip-payload", hexIp!!.ruleId)

        val decIp = AppSecurityGuard.inspectWebsite("http://3405803821/login")
        assertNotNull(decIp)
        assertEquals("app-security:insecure-ip-payload", decIp!!.ruleId)

        // Inline data: URI executable dropper
        val dataDropper = AppSecurityGuard.inspectDownload(
            url = "data:application/vnd.android.package-archive;base64,UEsDBAo=",
            fileName = "update.apk",
            mimeType = "application/vnd.android.package-archive"
        )
        assertEquals(DownloadRiskLevel.DANGEROUS, dataDropper.riskLevel)
        assertEquals("app-security:data-uri-dropper", dataDropper.ruleId)

        // Percent-encoded double extension disguise
        val encodedExt = AppSecurityGuard.inspectDownload(
            url = "https://cdn.example.net/doc%2epdf%2eexe",
            fileName = "doc%2epdf%2eexe",
            mimeType = "application/octet-stream"
        )
        assertEquals(DownloadRiskLevel.DANGEROUS, encodedExt.riskLevel)
        assertEquals("app-security:double-extension", encodedExt.ruleId)

        // Unencrypted disk image archive over HTTP
        val httpIso = AppSecurityGuard.inspectDownload(
            url = "http://mirror.example.org/disk.iso",
            fileName = "disk.iso",
            mimeType = "application/x-iso9660-image"
        )
        assertEquals(DownloadRiskLevel.WARNING, httpIso.riskLevel)
        assertEquals("app-security:http-risk-archive", httpIso.ruleId)

        // KYC / crypto-drainer lures
        assertNotNull(AppSecurityGuard.inspectWebsite("https://bad.example.net/update-your-kyc"))
        assertNotNull(AppSecurityGuard.inspectWebsite("https://bad.example.net/wallet-connect-verify"))

        // Trusted brand sites remain unblocked
        assertNull(AppSecurityGuard.inspectWebsite("https://www.paypal.com/signin"))
        assertNull(AppSecurityGuard.inspectWebsite("https://accounts.google.com/signin"))
        assertNull(AppSecurityGuard.inspectWebsite("https://www.microsoft.com/en-us/security"))
    }
}
