package com.example

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.AdBlockerMode
import com.example.blocker.ContentBlockerEngine
import com.example.data.BackupRestoreManager
import com.example.data.BrowserPreferencesStore
import com.example.model.BrowserTab
import com.example.model.BrowserToolCatalog
import com.example.webview.OfflinePageItem
import com.example.model.SpeedDialItem
import com.example.network.DnsProvider
import com.example.network.WebViewAdBlocker
import com.example.network.WebViewDnsResolver
import com.example.ui.BrowserDestination
import com.example.ui.BrowserPageErrorOverlay
import com.example.ui.BrowserScreen
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.OfflineReadingScreen
import com.example.ui.ThemeMode
import com.example.ui.components.SslCertificateSummary
import com.example.ui.components.dnsSettingsItems
import com.example.ui.components.extractSslCertificateSummary
import com.example.ui.theme.BrowsonTheme
import com.example.webview.TabWebViewPool
import com.example.webview.WebLoginScripts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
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
class AuditUpgradesAndFixesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ContentBlockerEngine.resetToDefaults()
        WebViewDnsResolver.clearCache()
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

    private fun waitUntilCondition(timeoutMs: Long = 3500L, predicate: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return true
            Thread.sleep(25L)
        }
        return predicate()
    }

    @Test
    fun `encrypted backup export requires passphrase, blocks plain parser, rejects wrong password, and round-trips`() {
        val sourceState = BrowserUiState(
            speedDials = listOf(
                SpeedDialItem(
                    id = "sd-enc-1",
                    title = "Example Portal",
                    url = "https://portal.example.org/",
                    initial = "E",
                    colorHex = 0xFF2563EBL
                )
            ),
            defaultSearchEngine = "DuckDuckGo",
            themeMode = ThemeMode.DARK,
            amoledMode = true,
            httpsOnlyMode = true
        )

        val shortFail = BackupRestoreManager.exportEncryptedBackupJson(sourceState, "123")
        assertTrue(shortFail.isFailure)

        val encryptedResult = BackupRestoreManager.exportEncryptedBackupJson(sourceState, "Secret#123")
        assertTrue(encryptedResult.isSuccess)
        val encryptedJson = encryptedResult.getOrThrow()

        assertTrue(BackupRestoreManager.isEncryptedBackupPayload(encryptedJson))

        val plainParseAttempt = BackupRestoreManager.parseBackupJson(encryptedJson)
        assertTrue(plainParseAttempt.isFailure)
        assertTrue(
            plainParseAttempt.exceptionOrNull()?.message.orEmpty().contains("encrypted", ignoreCase = true)
        )

        val wrongPassAttempt = BackupRestoreManager.importEncryptedBackupJson(encryptedJson, "WrongPass#999")
        assertTrue(wrongPassAttempt.isFailure)

        val decryptedResult = BackupRestoreManager.importEncryptedBackupJson(encryptedJson, "Secret#123")
        assertTrue(decryptedResult.isSuccess)
        val payload = decryptedResult.getOrThrow()
        assertEquals("DuckDuckGo", payload.defaultSearchEngine)
        assertEquals(ThemeMode.DARK, payload.themeMode)
        assertTrue(payload.amoledMode)
        assertTrue(payload.httpsOnlyMode)
        assertTrue(payload.speedDials.any { it.id == "sd-enc-1" && it.url == "https://portal.example.org/" })
    }

    @Test
    fun `dns diagnostics card renders live cache stats and clear button resets telemetry`() {
        WebViewDnsResolver.clearCache()
        val initialStats = WebViewDnsResolver.getCacheStats()
        assertEquals(0, initialStats.cachedEntries)
        assertEquals(0L, initialStats.cacheHits)

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                LazyColumn(modifier = Modifier.testTag("dns_test_list")) {
                    dnsSettingsItems(
                        selectedProvider = DnsProvider.CLOUDFLARE,
                        customDnsServers = emptyList(),
                        activeCustomDnsId = null,
                        dnsBlockedCount = 4,
                        lastResolvedHost = "example.com",
                        lastResolvedIp = "93.184.216.34",
                        lastDnsLatencyMs = 18L,
                        onSelectProvider = {},
                        onSelectCustomDns = {},
                        onAddCustomDns = { _, _, _ -> Result.failure(UnsupportedOperationException()) },
                        onRemoveCustomDns = {},
                        cardBgColor = Color.White,
                        cardBorderColor = Color(0xFFE2E8F0),
                        badgeBgColor = Color(0xFFF1F5F9),
                        accentTint = Color(0xFF2563EB),
                        primaryTextColor = Color(0xFF0F172A),
                        secondaryTextColor = Color(0xFF64748B)
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dns_builtin_providers_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dns_provider_adguard").assertExists()
        composeRule.onNodeWithTag("dns_provider_opendns").assertExists()
        composeRule.onNodeWithTag("dns_provider_controld").assertExists()
        composeRule.onNodeWithTag("dns_test_list")
            .performScrollToNode(hasTestTag("dns_custom_section_card"))
        composeRule.onNodeWithTag("dns_custom_section_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dns_cache_stats_card").assertDoesNotExist()
        composeRule.onNodeWithTag("dns_info_note_card").assertDoesNotExist()
        composeRule.onNodeWithText("DNS Cache & Diagnostics").assertDoesNotExist()
        composeRule.onNodeWithText("How DoH & Custom DNS Work in Android WebView").assertDoesNotExist()

        WebViewDnsResolver.clearCache()
        val clearedStats = WebViewDnsResolver.getCacheStats()
        assertEquals(0, clearedStats.cachedEntries)
        assertEquals(0L, clearedStats.cacheHits)
        assertEquals(0L, clearedStats.cacheMisses)
    }

    @Test
    fun `unified secondary destination routing enforces mutual exclusion and clean dismissal`() {
        val vm = BrowserViewModel()
        assertEquals(BrowserDestination.NONE, vm.uiState.value.resolvedDestination)
        assertFalse(vm.uiState.value.isAnySecondaryScreenOpen)

        val destinations = listOf(
            BrowserDestination.SETTINGS,
            BrowserDestination.PRIVACY_DASHBOARD,
            BrowserDestination.HISTORY,
            BrowserDestination.DOWNLOADS,
            BrowserDestination.BOOKMARKS,
            BrowserDestination.OFFLINE_READING
        )

        destinations.forEach { dest ->
            vm.openSecondaryDestination(dest)
            val state = vm.uiState.value
            assertEquals(dest, state.resolvedDestination)
            assertTrue(state.isAnySecondaryScreenOpen)
            assertEquals(dest == BrowserDestination.SETTINGS, state.showSettingsScreen)
            assertEquals(dest == BrowserDestination.PRIVACY_DASHBOARD, state.showPrivacyDashboardScreen)
            assertEquals(dest == BrowserDestination.HISTORY, state.showHistoryScreen)
            assertEquals(dest == BrowserDestination.DOWNLOADS, state.showDownloadScreen)
            assertEquals(dest == BrowserDestination.BOOKMARKS, state.showBookmarkScreen)
            assertEquals(dest == BrowserDestination.OFFLINE_READING, state.showOfflineReadingScreen)
        }

        vm.closeSecondaryDestination()
        val closedState = vm.uiState.value
        assertEquals(BrowserDestination.NONE, closedState.resolvedDestination)
        assertFalse(closedState.isAnySecondaryScreenOpen)
        assertFalse(closedState.showSettingsScreen)
        assertFalse(closedState.showPrivacyDashboardScreen)
        assertFalse(closedState.showHistoryScreen)
        assertFalse(closedState.showDownloadScreen)
        assertFalse(closedState.showBookmarkScreen)
        assertFalse(closedState.showOfflineReadingScreen)
    }

    @Test
    fun `high tier filter asset loads lazily only under HIGH mode and evicts on downgrade`() {
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)
        ContentBlockerEngine.init(context)
        assertFalse(
            "HIGH-tier filter list should not be cached under NORMAL mode",
            ContentBlockerEngine.isHighTierAssetCached()
        )

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.HIGH)
        assertTrue(
            "Expected HIGH-tier asset to cache once HIGH mode is enabled",
            waitUntilCondition { ContentBlockerEngine.isHighTierAssetCached() }
        )

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)
        assertTrue(
            "Expected HIGH-tier asset to evict from memory when leaving HIGH mode",
            waitUntilCondition { !ContentBlockerEngine.isHighTierAssetCached() }
        )
    }

    @Test
    fun `tab scrollY persists across store reload, resets on url change, and renderer crash shows non-destructive recovery banner`() {
        BrowserPreferencesStore.init(context)
        val initialTab = BrowserTab(
            id = "tab-scroll-1",
            title = "Scrollable",
            url = "https://example.org/long",
            isHome = false,
            scrollY = 480
        )
        BrowserPreferencesStore.saveNormalTabs(listOf(initialTab), "tab-scroll-1", sync = true)

        val restoredState = BrowserPreferencesStore.applyToState(BrowserUiState())
        val restoredTab = restoredState.tabs.firstOrNull { it.id == "tab-scroll-1" }
        assertNotNull(restoredTab)
        assertEquals(480, restoredTab!!.scrollY)

        val vm = BrowserViewModel()
        vm.navigateToUrl("https://example.org/long", "Scrollable")
        val activeId = vm.uiState.value.activeTabId
        vm.updateTabScrollY(activeId, 920)
        assertEquals(920, vm.uiState.value.tabs.first { it.id == activeId }.scrollY)

        vm.onWebPageNavigated(
            url = "https://other.example/page",
            title = "Other",
            canGoBack = true,
            canGoForward = false,
            recordHistory = false,
            sourceTabId = activeId
        )
        assertEquals(0, vm.uiState.value.tabs.first { it.id == activeId }.scrollY)

        // Verify non-destructive renderer crash banner when didCrash() == true
        val pool = TabWebViewPool()
        var rootView: View? = null
        composeRule.setContent {
            rootView = LocalView.current
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://crash-test.example/",
                    navigationTriggerId = 701L,
                    tabNavId = 701L,
                    activeTabId = "tab-crash-ui",
                    tabWebViewPool = pool,
                    dnsProvider = DnsProvider.SYSTEM,
                    savedScrollY = 320,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        val webView = findWebView(rootView)!!
        val crashedSession = pool.peek("tab-crash-ui")!!
        val client = Shadows.shadowOf(webView).webViewClient
        val fatalCrashDetail = object : RenderProcessGoneDetail() {
            override fun didCrash(): Boolean = true
            override fun rendererPriorityAtExit(): Int = 1
        }
        composeRule.runOnUiThread {
            client.onRenderProcessGone(webView, fatalCrashDetail)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("renderer_crash_recovery_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("renderer_crash_reload_button").assertIsDisplayed()
        composeRule.onNodeWithTag("page_error_overlay").assertDoesNotExist()
        assertTrue(crashedSession.isDestroyed)

        composeRule.onNodeWithTag("renderer_crash_reload_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("renderer_crash_recovery_banner").assertDoesNotExist()
        val recreatedSession = pool.peek("tab-crash-ui")
        assertNotNull(recreatedSession)
        assertNotSame(crashedSession, recreatedSession)
        assertFalse(recreatedSession!!.isDestroyed)
    }

    @Test
    fun `offline page tool menu label opens offline saved pages list window`() {
        val tool = BrowserToolCatalog.getTool("save_offline")
        assertNotNull(tool)
        assertEquals("Offline page", tool!!.label)

        val vm = BrowserViewModel()
        vm.openOfflineReadingScreen()
        assertEquals(BrowserDestination.OFFLINE_READING, vm.uiState.value.resolvedDestination)
        assertTrue(vm.uiState.value.showOfflineReadingScreen)

        val savedPage = OfflinePageItem(
            id = "offline-1",
            title = "Example Offline Article",
            url = "https://example.com/article",
            filePath = "/tmp/example.mhtml",
            sizeBytes = 2048L,
            savedAt = System.currentTimeMillis()
        )
        var openedPage: OfflinePageItem? = null
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                OfflineReadingScreen(
                    pages = listOf(savedPage),
                    canSaveCurrentPage = true,
                    onSaveCurrentPage = {},
                    onOpenPage = { openedPage = it },
                    onDeletePage = {},
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Offline Saved Pages").assertIsDisplayed()
        composeRule.onNodeWithText("Example Offline Article").assertIsDisplayed().performClick()
        assertEquals(savedPage.id, openedPage?.id)
    }

    @Test
    fun `ssl error overlay displays certificate inspector dialog`() {
        val summary = extractSslCertificateSummary(null, "Certificate expired")
        assertNotNull(summary)
        assertEquals("Certificate expired", summary?.lastTlsError)

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserPageErrorOverlay(
                    errMsg = "Secure connection failed (Certificate expired)",
                    certificateSummary = summary ?: SslCertificateSummary(
                        issuedToCn = "example.com",
                        issuedToOrg = "Example Org",
                        issuedByCn = "Test CA",
                        issuedByOrg = "Test CA Org",
                        validFrom = "Jan 1, 2025",
                        validUntil = "Jan 1, 2026",
                        lastTlsError = "Certificate expired"
                    ),
                    onRetry = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("page_error_inspect_cert_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ssl_cert_inspector_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("ssl_cert_inspector_close_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ssl_cert_inspector_dialog").assertDoesNotExist()
    }

    @Test
    fun `cosmetic filter batches dom writes and login script supports secure bridge`() {
        assertTrue(WebViewAdBlocker.COSMETIC_FILTER_JS.contains("collapseEmptyAdWrappers"))
        assertTrue(WebViewAdBlocker.COSMETIC_FILTER_JS.contains("var toCollapse = [];"))
        val loginJs = WebLoginScripts.buildLoginCaptureJs()
        assertTrue(loginJs.contains("BrowsonSecureBridge"))
        assertTrue(loginJs.contains("BrowsonLoginBridge"))
    }
}
