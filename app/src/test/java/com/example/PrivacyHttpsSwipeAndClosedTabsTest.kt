package com.example

import android.content.Context
import android.webkit.WebViewClient
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackupRestoreManager
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.model.BrowserTab
import com.example.model.ClosedTabEntry
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.network.DnsProvider
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import com.example.ui.BrowserHeaderBar
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.DownloadScreen
import com.example.ui.components.PerSiteShieldSheet
import com.example.ui.components.TabsBottomSheet
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewRuntimeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrivacyHttpsSwipeAndClosedTabsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        SiteSettingsStore.init(context)
        listOf("legacy.example.org", "forced.example.org", "http-ok.example.org", "controls.example.com", "mixed.example.com")
            .forEach { SiteSettingsStore.clearRule(it) }
        SystemWebViewEngine.clearHttpsFallbackSession()
    }

    @After
    fun teardown() {
        SystemWebViewEngine.clearHttpsFallbackSession()
        listOf("legacy.example.org", "forced.example.org", "http-ok.example.org", "controls.example.com", "mixed.example.com")
            .forEach { SiteSettingsStore.clearRule(it) }
        Dispatchers.resetMain()
    }

    @Test
    fun `https first is default and auto upgrade falls back safely only for upgraded hosts`() {
        assertTrue(BrowserUiState().httpsOnlyMode)
        assertTrue(WebViewRuntimeConfig().httpsOnlyMode)

        // Proactively upgrade plain HTTP when HTTPS-only is on.
        val upgraded = SystemWebViewEngine.upgradeToHttpsWithSiteFallback(
            url = "http://legacy.example.org/path",
            httpsOnlyMode = true
        )
        assertEquals("https://legacy.example.org/path", upgraded)
        assertTrue(SystemWebViewEngine.isAutoUpgradedHttps(upgraded))

        // Auto-upgraded host falls back on SSL or connect errors.
        assertTrue(
            SystemWebViewEngine.shouldFallbackToHttpOnError(
                url = upgraded,
                errorCode = WebViewClient.ERROR_FAILED_SSL_HANDSHAKE,
                errorDescription = "ERR_SSL_PROTOCOL_ERROR",
                isSslError = true
            )
        )
        assertTrue(
            SystemWebViewEngine.shouldFallbackToHttpOnError(
                url = upgraded,
                errorCode = WebViewClient.ERROR_CONNECT,
                errorDescription = "ERR_CONNECTION_REFUSED",
                isSslError = false
            )
        )

        // Offline / DNS errors must NOT trigger HTTP downgrade.
        assertFalse(
            SystemWebViewEngine.shouldFallbackToHttpOnError(
                url = upgraded,
                errorCode = WebViewClient.ERROR_HOST_LOOKUP,
                errorDescription = "ERR_NAME_NOT_RESOLVED",
                isSslError = false
            )
        )
        assertFalse(
            SystemWebViewEngine.shouldFallbackToHttpOnError(
                url = upgraded,
                errorCode = WebViewClient.ERROR_CONNECT,
                errorDescription = "ERR_INTERNET_DISCONNECTED",
                isSslError = false
            )
        )

        // Direct HTTPS site (never auto-upgraded) must NOT downgrade.
        assertFalse(
            SystemWebViewEngine.shouldFallbackToHttpOnError(
                url = "https://strict-bank.example.com/",
                errorCode = WebViewClient.ERROR_FAILED_SSL_HANDSHAKE,
                errorDescription = "ERR_SSL_PROTOCOL_ERROR",
                isSslError = true
            )
        )

        // Recording fallback host skips subsequent upgrades for the session.
        SystemWebViewEngine.recordHttpFallbackHost(upgraded)
        assertTrue(SystemWebViewEngine.isHttpFallbackHost(upgraded))
        assertFalse(SystemWebViewEngine.shouldUpgradeToHttps("http://legacy.example.org/other", true))
        assertEquals(
            "http://legacy.example.org/other",
            SystemWebViewEngine.upgradeToHttpsWithSiteFallback("http://legacy.example.org/other", true)
        )

        // Per-site allowHttpFallback = false forces HTTPS and blocks downgrade.
        SystemWebViewEngine.clearHttpsFallbackSession()
        SiteSettingsStore.updateRule("forced.example.org") { it.copy(allowHttpFallback = false) }
        val forced = SystemWebViewEngine.upgradeToHttpsWithSiteFallback("http://forced.example.org/", true)
        assertEquals("https://forced.example.org/", forced)
        assertFalse(
            SystemWebViewEngine.shouldFallbackToHttpOnError(
                url = forced,
                errorCode = WebViewClient.ERROR_FAILED_SSL_HANDSHAKE,
                errorDescription = "ERR_SSL_PROTOCOL_ERROR",
                isSslError = true
            )
        )

        // Per-site allowHttpFallback = true skips auto-upgrade entirely.
        SiteSettingsStore.updateRule("http-ok.example.org") { it.copy(allowHttpFallback = true) }
        assertFalse(SystemWebViewEngine.shouldUpgradeToHttps("http://http-ok.example.org/", true))
    }

    @Test
    fun `new site rule fields and download swipe toggle round trip through backup`() {
        val domain = "controls.example.com"
        SiteSettingsStore.updateRule(domain) {
            it.copy(
                cookiesAllowed = false,
                thirdPartyCookiesAllowed = false,
                popupsAllowed = true,
                autoplayAllowed = false,
                protectedMediaAllowed = false,
                allowHttpFallback = false
            )
        }
        val persisted = SiteSettingsStore.getRule(domain)
        assertNotNull(persisted)
        assertEquals(false, persisted?.cookiesAllowed)
        assertEquals(false, persisted?.thirdPartyCookiesAllowed)
        assertEquals(true, persisted?.popupsAllowed)
        assertEquals(false, persisted?.autoplayAllowed)
        assertEquals(false, persisted?.protectedMediaAllowed)
        assertEquals(false, persisted?.allowHttpFallback)

        val state = BrowserUiState(
            httpsOnlyMode = true,
            downloadSwipeGesturesEnabled = false
        )
        val json = BackupRestoreManager.exportBackupJson(state)
        val parsed = BackupRestoreManager.parseBackupJson(json).getOrThrow()
        assertEquals(true, parsed.httpsOnlyMode)
        assertEquals(false, parsed.downloadSwipeGesturesEnabled)
        val restoredRule = parsed.siteRules.firstOrNull { it.domain == domain }
        assertNotNull(restoredRule)
        assertEquals(false, restoredRule?.cookiesAllowed)
        assertEquals(false, restoredRule?.thirdPartyCookiesAllowed)
        assertEquals(true, restoredRule?.popupsAllowed)
        assertEquals(false, restoredRule?.autoplayAllowed)
        assertEquals(false, restoredRule?.protectedMediaAllowed)
        assertEquals(false, restoredRule?.allowHttpFallback)
    }

    @Test
    fun `incognito tabs are never saved in recently closed history across close actions`() {
        val viewModel = BrowserViewModel()

        // Create two incognito tabs, group one, and close them individually/bulk.
        viewModel.addNewTab(isIncognito = true)
        val incogTab1 = viewModel.uiState.value.activeTabId
        viewModel.addNewTab(isIncognito = true)
        val incogTab2 = viewModel.uiState.value.activeTabId
        viewModel.setTabGroup(incogTab1, "SecretGroup", 0xFF6750A4)
        viewModel.setTabGroup(incogTab2, "SecretGroup", 0xFF6750A4)

        viewModel.closeTab(incogTab1)
        assertTrue(viewModel.uiState.value.closedTabsHistory.none { it.tab.isIncognito })
        assertNull(viewModel.uiState.value.lastClosedTab)
        assertFalse(viewModel.uiState.value.showClosedTabPopup)

        viewModel.addNewTab(isIncognito = true)
        viewModel.closeOtherTabs(viewModel.uiState.value.activeTabId)
        assertTrue(viewModel.uiState.value.closedTabsHistory.none { it.tab.isIncognito })

        viewModel.closeTabGroup("SecretGroup")
        assertTrue(viewModel.uiState.value.closedTabsHistory.none { it.tab.isIncognito })

        viewModel.closeAllTabs()
        assertTrue(viewModel.uiState.value.closedTabsHistory.isEmpty())
        assertNull(viewModel.uiState.value.lastClosedTab)
        assertFalse(viewModel.uiState.value.showClosedTabPopup)

        // Defensive reopen guard: incognito fallback tab must be ignored.
        val incogFallback = BrowserTab(
            id = "incog_fallback",
            title = "Private",
            url = "https://example.org",
            isIncognito = true
        )
        viewModel.reopenClosedTab(incogFallback.id, fallbackTab = incogFallback)
        assertTrue(viewModel.uiState.value.incognitoTabs.none { it.id == "incog_fallback" })
    }

    @Test
    fun `removeClosedTab removes single entry and updates popup state`() {
        val viewModel = BrowserViewModel()
        viewModel.addNewTab(isIncognito = false)
        val tab1 = viewModel.uiState.value.activeTabId
        viewModel.addNewTab(isIncognito = false)
        val tab2 = viewModel.uiState.value.activeTabId

        viewModel.closeTab(tab1)
        viewModel.closeTab(tab2)
        assertEquals(2, viewModel.uiState.value.closedTabsHistory.size)

        viewModel.removeClosedTab(tab2)
        assertEquals(1, viewModel.uiState.value.closedTabsHistory.size)
        assertEquals(tab1, viewModel.uiState.value.closedTabsHistory.first().tab.id)
        assertEquals(tab1, viewModel.uiState.value.lastClosedTab?.id)

        viewModel.removeClosedTab(tab1)
        assertTrue(viewModel.uiState.value.closedTabsHistory.isEmpty())
        assertNull(viewModel.uiState.value.lastClosedTab)
        assertFalse(viewModel.uiState.value.showClosedTabPopup)
    }

    @Test
    fun `resetSitePermissionsForDomain clears only permission fields and preserves non-permission overrides`() {
        val viewModel = BrowserViewModel()
        val domain = "mixed.example.com"
        viewModel.updateSiteRule(domain) {
            SiteRule(
                domain = domain,
                adBlockEnabled = false,
                javaScriptEnabled = false,
                desktopMode = true,
                cameraAllowed = false,
                micAllowed = false,
                locationAllowed = false,
                cookiesAllowed = false,
                thirdPartyCookiesAllowed = false,
                popupsAllowed = false,
                autoplayAllowed = false,
                protectedMediaAllowed = false,
                allowHttpFallback = false
            )
        }
        viewModel.resetSitePermissionsForDomain(domain)
        val after = SiteSettingsStore.getRule(domain)
        assertNotNull(after)
        assertEquals(false, after?.adBlockEnabled)
        assertEquals(false, after?.javaScriptEnabled)
        assertEquals(true, after?.desktopMode)
        assertNull(after?.cameraAllowed)
        assertNull(after?.micAllowed)
        assertNull(after?.locationAllowed)
        assertNull(after?.cookiesAllowed)
        assertNull(after?.thirdPartyCookiesAllowed)
        assertNull(after?.popupsAllowed)
        assertNull(after?.autoplayAllowed)
        assertNull(after?.protectedMediaAllowed)
        assertNull(after?.allowHttpFallback)

        viewModel.setDownloadSwipeGesturesEnabled(false)
        assertFalse(viewModel.uiState.value.downloadSwipeGesturesEnabled)
        viewModel.setDownloadSwipeGesturesEnabled(true)
        assertTrue(viewModel.uiState.value.downloadSwipeGesturesEnabled)
    }

    @Test
    fun `tabs bottom sheet renders clear button for each closed tab item`() {
        val closedTab = BrowserTab(id = "closed_1", title = "Example Docs", url = "https://example.com/docs")
        val openTab = BrowserTab(id = "open_1", title = "Home", url = "")
        var removedId: String? = null

        composeRule.setContent {
            BrowsonTheme {
                TabsBottomSheet(
                    tabs = listOf(openTab),
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = openTab.id,
                    closedTabs = listOf(ClosedTabEntry(tab = closedTab, closedAtMillis = System.currentTimeMillis())),
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onRemoveClosedTab = { removedId = it },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_menu_undo_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("closed_tab_remove_closed_1").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("closed_1", removedId)
    }

    @Test
    fun `download screen respects swipe gestures toggle`() {
        val item = DownloadItem(
            id = "dl_1",
            fileName = "guide.pdf",
            url = "https://example.com/guide.pdf",
            totalBytes = 1024L,
            downloadedBytes = 1024L,
            status = DownloadStatus.COMPLETED
        )

        composeRule.setContent {
            BrowsonTheme {
                DownloadScreen(
                    downloadItems = listOf(item),
                    onPauseOrResume = {},
                    onDeleteDownload = {},
                    onPauseAll = {},
                    onResumeAll = {},
                    onClearCompleted = {},
                    onOpenSettings = {},
                    onClose = {},
                    swipeGesturesEnabled = true
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("download_swipe_box_dl_1").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `download screen hides swipe wrapper when swipe gestures disabled`() {
        val item = DownloadItem(
            id = "dl_2",
            fileName = "notes.txt",
            url = "https://example.com/notes.txt",
            totalBytes = 512L,
            downloadedBytes = 512L,
            status = DownloadStatus.COMPLETED
        )

        composeRule.setContent {
            BrowsonTheme {
                DownloadScreen(
                    downloadItems = listOf(item),
                    onPauseOrResume = {},
                    onDeleteDownload = {},
                    onPauseAll = {},
                    onResumeAll = {},
                    onClearCompleted = {},
                    onOpenSettings = {},
                    onClose = {},
                    swipeGesturesEnabled = false
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("download_swipe_box_dl_2").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `per site shield sheet exposes granular cookies storage and permissions controls`() {
        var clearedCookies = false
        var clearedStorage = false
        var resetPerms = false

        composeRule.setContent {
            BrowsonTheme {
                PerSiteShieldSheet(
                    currentUrl = "https://example.com",
                    host = "example.com",
                    isHttps = true,
                    isIncognito = false,
                    siteRule = SiteRule(domain = "example.com"),
                    globalAdBlockEnabled = true,
                    globalJavaScriptEnabled = true,
                    globalDesktopMode = false,
                    globalZoomPercent = 100,
                    adsBlockedCount = 0,
                    dnsBlockedCount = 0,
                    blockerAdsCount = 0,
                    blockerTrackersCount = 0,
                    blockerMalwareCount = 0,
                    dnsProvider = DnsProvider.SYSTEM,
                    customDnsServers = emptyList(),
                    activeCustomDns = null,
                    lastResolvedHost = null,
                    lastResolvedIp = null,
                    lastDnsLatencyMs = 0L,
                    onToggleGlobalAdBlock = {},
                    onUpdateSiteRule = {},
                    onResetSiteRule = {},
                    onClearSiteData = {},
                    onClearCookiesOnly = { clearedCookies = true },
                    onClearStorageOnly = { clearedStorage = true },
                    onResetPermissionsOnly = { resetPerms = true },
                    onDnsProviderChange = {},
                    onSelectCustomDns = {},
                    onOpenPrivacyDashboard = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("site_clear_cookies_only_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("site_clear_storage_only_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("site_reset_permissions_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(clearedCookies)
        assertTrue(clearedStorage)
        assertTrue(resetPerms)
    }

    @Test
    fun `browser header bar shows http warning badge on plain http and fallback hosts`() {
        SystemWebViewEngine.recordHttpFallbackHost("http://legacy.example.org/page")
        val focusRequester = FocusRequester()
        composeRule.setContent {
            BrowsonTheme {
                BrowserHeaderBar(
                    currentDisplayUrl = "http://legacy.example.org/page",
                    isEditingUrl = false,
                    editedUrlText = "",
                    isLoading = false,
                    showMenu = false,
                    showFindInPage = false,
                    findQuery = "",
                    clipboardPasteUrl = null,
                    adBlockEnabled = true,
                    dnsBlocksAds = false,
                    hasSiteBarColor = false,
                    isLightSiteBar = false,
                    barBg = Color.White,
                    barPrimaryContentColor = Color.Black,
                    barSecondaryContentColor = Color.Gray,
                    barAccentColor = Color.Blue,
                    barBorder = Color.LightGray,
                    addressFocusRequester = focusRequester,
                    onShowProtectionDialog = {},
                    onEditedUrlChange = {},
                    onStartEditingUrl = {},
                    onClearEditingUrl = {},
                    onSubmitAddress = {},
                    onReloadOrStop = {},
                    onMenuExpandedChange = {},
                    onSharePage = {},
                    onAddToBookmarks = {},
                    onAddToSpeedDial = {},
                    onOpenFindInPage = {},
                    onToggleZoomBar = {},
                    onSaveOffline = {},
                    onCopyLink = {},
                    onPasteAndGo = {},
                    onInsertClipPaste = {},
                    onFindQueryChange = {},
                    onFindNext = {},
                    onCloseFind = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("address_bar_http_warning_badge").assertIsDisplayed()
    }

    @Test
    fun `per site shield sheet shows multi profile warning in incognito on unsupported webview`() {
        // In Robolectric, WebViewFeature.MULTI_PROFILE is not supported.
        assertFalse(SystemWebViewEngine.supportsMultiProfile())
        composeRule.setContent {
            BrowsonTheme {
                PerSiteShieldSheet(
                    currentUrl = "https://example.com",
                    host = "example.com",
                    isHttps = true,
                    isIncognito = true,
                    siteRule = SiteRule(domain = "example.com"),
                    globalAdBlockEnabled = true,
                    globalJavaScriptEnabled = true,
                    globalDesktopMode = false,
                    globalZoomPercent = 100,
                    adsBlockedCount = 0,
                    dnsBlockedCount = 0,
                    blockerAdsCount = 0,
                    blockerTrackersCount = 0,
                    blockerMalwareCount = 0,
                    dnsProvider = DnsProvider.SYSTEM,
                    customDnsServers = emptyList(),
                    activeCustomDns = null,
                    lastResolvedHost = null,
                    lastResolvedIp = null,
                    lastDnsLatencyMs = 0L,
                    onToggleGlobalAdBlock = {},
                    onUpdateSiteRule = {},
                    onResetSiteRule = {},
                    onClearSiteData = {},
                    onDnsProviderChange = {},
                    onSelectCustomDns = {},
                    onOpenPrivacyDashboard = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("incognito_multiprofile_warning").assertIsDisplayed()
    }
}
