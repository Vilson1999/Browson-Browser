package com.example

import android.content.Context
import android.os.Build
import android.view.View
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.bookmarks.BookmarkRepository
import com.example.data.history.BrowsonDatabase
import com.example.data.history.HistoryRepository
import com.example.ui.BrowserViewModel
import com.example.ui.HomeScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewCommand
import com.example.webview.WebViewRuntimeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class IncognitoModeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: BrowsonDatabase
    private lateinit var historyRepository: HistoryRepository
    private lateinit var bookmarkRepository: BookmarkRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, BrowsonDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        historyRepository = HistoryRepository(database.historyDao())
        bookmarkRepository = BookmarkRepository(database.bookmarkDao())
    }

    @After
    fun teardown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `webview private browsing flag configures WebSettings and Autofill cleanly`() {
        val webView = WebView(context)

        val privateConfig = WebViewRuntimeConfig(
            isIncognito = true,
            privateBrowsingEnabled = true
        )
        assertTrue(privateConfig.isPrivateSession)

        SystemWebViewEngine.applySettings(webView, privateConfig)

        assertEquals(WebSettings.LOAD_NO_CACHE, webView.settings.cacheMode)
        assertFalse(webView.settings.domStorageEnabled)
        @Suppress("DEPRECATION")
        assertFalse(webView.settings.databaseEnabled)
        @Suppress("DEPRECATION")
        assertFalse(webView.settings.saveFormData)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS, webView.importantForAutofill)
        }

        // Switching back to normal browsing restores standard WebView persistence settings
        val normalConfig = WebViewRuntimeConfig(
            isIncognito = false,
            privateBrowsingEnabled = false
        )
        assertFalse(normalConfig.isPrivateSession)
        SystemWebViewEngine.applySettings(webView, normalConfig)

        assertEquals(WebSettings.LOAD_DEFAULT, webView.settings.cacheMode)
        assertTrue(webView.settings.domStorageEnabled)
        @Suppress("DEPRECATION")
        assertTrue(webView.settings.databaseEnabled)
        @Suppress("DEPRECATION")
        assertTrue(webView.settings.saveFormData)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            assertEquals(View.IMPORTANT_FOR_AUTOFILL_AUTO, webView.importantForAutofill)
        }
    }

    @Test
    fun `incognito mode skips history tracking and isolates incognito tabs`() {
        val viewModel = BrowserViewModel()
        val initialHistorySize = viewModel.uiState.value.historyItems.size

        viewModel.addNewTab(isIncognito = true)
        assertTrue(viewModel.uiState.value.isIncognitoMode)
        assertEquals(1, viewModel.uiState.value.incognitoTabs.size)

        viewModel.navigateToUrl("https://private.example.org/secret", "Secret Page")
        assertEquals(initialHistorySize, viewModel.uiState.value.historyItems.size)
        assertTrue(viewModel.uiState.value.historyItems.none { it.url == "https://private.example.org/secret" })

        val incogTabId = viewModel.uiState.value.activeTabId
        viewModel.closeTab(incogTabId)
        assertTrue(viewModel.uiState.value.isIncognitoMode)
        assertEquals(1, viewModel.uiState.value.incognitoTabs.size)
        assertTrue(viewModel.uiState.value.incognitoTabs.first().isHome)
        assertFalse(viewModel.uiState.value.isViewingWeb)

        // Manually switch back to normal mode
        viewModel.setIncognitoMode(false)
        assertFalse(viewModel.uiState.value.isIncognitoMode)

        viewModel.navigateToUrl("https://public.example.org", "Public Site")
        assertTrue(viewModel.uiState.value.historyItems.any { it.url == "https://public.example.org" })
    }

    @Test
    fun `keyboard incognito mode flag is enabled only when browser is in incognito mode`() {
        val webView = com.example.webview.BackgroundCapableWebView(context)
        val normalAttrs = android.view.inputmethod.EditorInfo()
        SystemWebViewEngine.applySettings(webView, WebViewRuntimeConfig(isIncognito = false))
        assertFalse(webView.isIncognitoImeMode)
        webView.onCreateInputConnection(normalAttrs)
        assertEquals(0, normalAttrs.imeOptions and android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)

        val incognitoAttrs = android.view.inputmethod.EditorInfo()
        SystemWebViewEngine.applySettings(webView, WebViewRuntimeConfig(isIncognito = true))
        assertTrue(webView.isIncognitoImeMode)
        webView.onCreateInputConnection(incognitoAttrs)
        assertTrue(
            (incognitoAttrs.imeOptions and android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        )

        val helperAttrs = android.view.inputmethod.EditorInfo().apply {
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO
        }
        com.example.ui.components.applyIncognitoImeFlag(helperAttrs, isIncognito = false)
        assertEquals(android.view.inputmethod.EditorInfo.IME_ACTION_GO, helperAttrs.imeOptions)
        com.example.ui.components.applyIncognitoImeFlag(helperAttrs, isIncognito = true)
        assertEquals(
            android.view.inputmethod.EditorInfo.IME_ACTION_GO or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING,
            helperAttrs.imeOptions
        )
    }

    @Test
    fun `home screen shows purple incognito watermark only when incognito mode is on`() {
        val incognitoState = androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK, isIncognito = incognitoState.value) {
                HomeScreen(
                    searchQuery = "",
                    speedDials = emptyList(),
                    bookmarks = emptyList(),
                    onSearchQueryChange = {},
                    onSearchSubmit = {},
                    onSpeedDialClick = {},
                    onEditSpeedDial = {},
                    onRemoveSpeedDial = {},
                    onBookmarkClick = {},
                    onEditBookmark = {},
                    onDeleteBookmark = {},
                    onRemoveBookmark = {},
                    isIncognito = incognitoState.value
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("incognito_home_wallpaper", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("incognito_home_watermark", useUnmergedTree = true).assertDoesNotExist()

        incognitoState.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("incognito_home_wallpaper", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("incognito_home_watermark", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `browser header bar shows incognito icon left of security icon only in incognito mode`() {
        val incognitoState = androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK, isIncognito = incognitoState.value) {
                val appTheme = com.example.ui.theme.LocalAppTheme.current
                val focusRequester = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
                com.example.ui.BrowserHeaderBar(
                    currentDisplayUrl = "https://example.com",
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
                    barBg = appTheme.topBarBg,
                    barPrimaryContentColor = appTheme.onSurface,
                    barSecondaryContentColor = appTheme.onSurfaceVariant,
                    barAccentColor = appTheme.primary,
                    barBorder = appTheme.topBarBorder,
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
                    onCloseFind = {},
                    isIncognito = incognitoState.value
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_header_incognito_icon", useUnmergedTree = true).assertDoesNotExist()

        incognitoState.value = true
        composeRule.waitForIdle()
        val iconBounds = composeRule.onNodeWithTag("browser_header_incognito_icon", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val shieldBounds = composeRule.onNodeWithTag("webview_protection_shield", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Incognito icon should be placed left of security icon", iconBounds.right <= shieldBounds.left + 2f)
    }

    @Test
    fun `tabs bottom sheet shows incognito icon before 3 dot menu and watermark only on incognito tabs`() {
        val normalTab = com.example.model.BrowserTab("norm-1", "Normal", "https://normal.example.com", isHome = false, isIncognito = false)
        val incogTab = com.example.model.BrowserTab("inc-1", "Secret", "https://secret.example.com", isHome = false, isIncognito = true)
        val showIncogState = androidx.compose.runtime.mutableStateOf(true)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK, isIncognito = showIncogState.value) {
                com.example.ui.components.TabsBottomSheet(
                    tabs = listOf(normalTab),
                    incognitoTabs = listOf(incogTab),
                    isIncognitoMode = showIncogState.value,
                    activeTabId = if (showIncogState.value) incogTab.id else normalTab.id,
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tabs_menu_incognito_watermark", useUnmergedTree = true).assertIsDisplayed()
        val iconBounds = composeRule.onNodeWithTag("tab_poster_incognito_icon_inc-1", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val menuBounds = composeRule.onNodeWithTag("tab_poster_menu_inc-1", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Incognito tab icon should sit before 3-dot menu", iconBounds.right <= menuBounds.left + 2f)

        showIncogState.value = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_poster_incognito_icon_norm-1", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("tabs_menu_incognito_watermark", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `tool menu does not show incognito watermark even when incognito mode is on`() {
        val incognitoState = androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK, isIncognito = incognitoState.value) {
                com.example.ui.components.MenuBottomSheet(
                    themeMode = ThemeMode.DARK,
                    onThemeModeChange = {},
                    onAddSpeedDial = {},
                    onOpenSettings = {},
                    onToolSelected = {},
                    isIncognito = incognitoState.value,
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_menu_incognito_watermark", useUnmergedTree = true).assertDoesNotExist()

        incognitoState.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_menu_incognito_watermark", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `incognito theme colors topbar and bottombar light purple in light mode and dark purple in dark mode`() {
        var lightTopBar: androidx.compose.ui.graphics.Color? = null
        var lightBottomBar: androidx.compose.ui.graphics.Color? = null
        var darkTopBar: androidx.compose.ui.graphics.Color? = null
        var darkBottomBar: androidx.compose.ui.graphics.Color? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT, isIncognito = true) {
                val t = com.example.ui.theme.LocalAppTheme.current
                lightTopBar = t.topBarBg
                lightBottomBar = t.toolbarBg
            }
            BrowsonTheme(themeMode = ThemeMode.DARK, isIncognito = true) {
                val t = com.example.ui.theme.LocalAppTheme.current
                darkTopBar = t.topBarBg
                darkBottomBar = t.toolbarBg
            }
        }
        composeRule.waitForIdle()
        assertEquals(com.example.ui.theme.IncognitoBarBgLight, lightTopBar)
        assertEquals(com.example.ui.theme.IncognitoBarBgLight, lightBottomBar)
        assertEquals(com.example.ui.theme.IncognitoBarBgDark, darkTopBar)
        assertEquals(com.example.ui.theme.IncognitoBarBgDark, darkBottomBar)
    }
}
