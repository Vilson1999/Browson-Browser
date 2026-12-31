package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.data.BrowserUiCacheManager
import com.example.model.UiDesignTier
import com.example.ui.BrowserHeaderBar
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.components.BottomToolbar
import com.example.ui.theme.BrowsonTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class FloatingBarsSettingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.resetInMemoryStateForTests()
        File(context.filesDir, "ui_cache").deleteRecursively()
        context.getSharedPreferences("browson_app_preferences", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        BrowserPreferencesStore.init(context)
    }

    @After
    fun tearDown() {
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.resetInMemoryStateForTests()
        File(context.filesDir, "ui_cache").deleteRecursively()
    }

    @Test
    fun appearanceSettingsShowsSeparateFloatingToolbarAndAddressBarToggles() {
        var floatingToolbarState by mutableStateOf(false)
        var pillAddressBarState by mutableStateOf(false)
        var floatingAddressBarState by mutableStateOf(false)

        composeRule.setContent {
            BrowsonTheme {
                SettingsScreen(
                    uiState = BrowserUiState(
                        floatingToolbarEnabled = floatingToolbarState,
                        pillAddressBarEnabled = pillAddressBarState,
                        floatingAddressBarEnabled = floatingAddressBarState
                    ),
                    initialSubPage = SettingsMenuPage.APPEARANCE,
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onToggleFloatingToolbar = { floatingToolbarState = it },
                    onTogglePillAddressBar = { pillAddressBarState = it },
                    onToggleFloatingAddressBar = { floatingAddressBarState = it },
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
                    onToggleSpeedDialsOnHome = {},
                    onToggleBookmarksOnHome = {},
                    onToggleRecentOnHome = {},
                    onRemoveTool = {},
                    onAddTool = {},
                    onMoveTool = { _, _ -> },
                    onResetTools = {},
                    onRemoveToolbarTool = { true },
                    onAddToolbarTool = { true },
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
                    onResetAllSettings = {}
                )
            }
        }

        val toolbarSwitch = hasAnyAncestor(hasTestTag("toggle_floating_toolbar")) and isToggleable()
        val addressBarSwitch = hasAnyAncestor(hasTestTag("toggle_floating_address_bar")) and isToggleable()

        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("toggle_floating_toolbar"))
        composeRule.onNodeWithTag("toggle_floating_toolbar").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pill Toolbar / Address Bar").assertIsDisplayed()
        composeRule.onNode(toolbarSwitch).assertIsOff()

        composeRule.onNodeWithTag("toggle_floating_address_bar").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Floating Address Bar").assertIsDisplayed()
        composeRule.onNode(addressBarSwitch).assertIsOff()

        composeRule.onNodeWithTag("toggle_floating_toolbar").performScrollTo().performClick()
        assertTrue(floatingToolbarState)
        assertTrue(pillAddressBarState)
        assertFalse(floatingAddressBarState)
        composeRule.onNode(toolbarSwitch).assertIsOn()
        composeRule.onNode(addressBarSwitch).assertIsOff()

        composeRule.onNodeWithTag("toggle_floating_address_bar").performScrollTo().performClick()
        assertTrue(floatingToolbarState)
        assertTrue(pillAddressBarState)
        assertTrue(floatingAddressBarState)
        composeRule.onNode(toolbarSwitch).assertIsOn()
        composeRule.onNode(addressBarSwitch).assertIsOn()
        composeRule.onNodeWithText("Pill bottom bar • Address bar switched to Floating").assertIsDisplayed()
    }

    @Test
    fun appearanceSettingsShowsNarrowBarsToggleAndPersists() {
        var narrowBarsState by mutableStateOf(false)
        composeRule.setContent {
            BrowsonTheme {
                SettingsScreen(
                    uiState = BrowserUiState(narrowBarsEnabled = narrowBarsState),
                    initialSubPage = SettingsMenuPage.APPEARANCE,
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onToggleNarrowBars = { narrowBarsState = it },
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
                    onToggleSpeedDialsOnHome = {},
                    onToggleBookmarksOnHome = {},
                    onToggleRecentOnHome = {},
                    onRemoveTool = {},
                    onAddTool = {},
                    onMoveTool = { _, _ -> },
                    onResetTools = {},
                    onRemoveToolbarTool = { true },
                    onAddToolbarTool = { true },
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
                    onResetAllSettings = {}
                )
            }
        }

        val narrowSwitch = hasAnyAncestor(hasTestTag("toggle_narrow_bars")) and isToggleable()
        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("toggle_narrow_bars"))
        composeRule.onNodeWithTag("toggle_narrow_bars").performScrollTo().assertIsDisplayed()
        composeRule.onNode(narrowSwitch).assertIsOff()

        composeRule.onNodeWithTag("toggle_narrow_bars").performClick()
        assertTrue(narrowBarsState)
        composeRule.onNode(narrowSwitch).assertIsOn()

        val vm1 = BrowserViewModel()
        vm1.attachPersistence(context)
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse("Expected narrowBarsEnabled default false", vm1.uiState.value.narrowBarsEnabled)

        vm1.setNarrowBarsEnabled(true)
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()

        val vm2 = BrowserViewModel()
        vm2.attachPersistence(context)
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Expected narrowBarsEnabled to persist as true", vm2.uiState.value.narrowBarsEnabled)

        vm2.resetAllSettings()
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()
        assertFalse("Expected narrowBarsEnabled reset to false", vm2.uiState.value.narrowBarsEnabled)
    }

    @Test
    fun narrowBarsToggleSwitchesHeaderAndToolbarHeights() {
        val focusRequester = FocusRequester()
        var narrowBars by mutableStateOf(false)
        composeRule.setContent {
            BrowsonTheme(
                uiDesignTier = UiDesignTier.NORMAL,
                floatingToolbarEnabled = false,
                floatingAddressBarEnabled = false,
                narrowBarsEnabled = narrowBars
            ) {
                val theme = com.example.ui.theme.LocalAppTheme.current
                androidx.compose.foundation.layout.Column {
                    BrowserHeaderBar(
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
                        isLightSiteBar = true,
                        barBg = theme.surface,
                        barPrimaryContentColor = theme.onSurface,
                        barSecondaryContentColor = theme.onSurfaceVariant,
                        barAccentColor = theme.primary,
                        barBorder = theme.topBarBorder,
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
                        chromeMorphProgress = 1f
                    )
                    BottomToolbar(
                        canGoBack = true,
                        canGoForward = false,
                        tabsCount = 2,
                        onBackClick = {},
                        onForwardClick = {},
                        onHomeClick = {},
                        onTabsClick = {},
                        onMenuClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val defaultHeaderH = composeRule.onNodeWithTag("classic_top_address_bar").fetchSemanticsNode().boundsInRoot.height
        val defaultToolbarH = composeRule.onNodeWithTag("bottom_toolbar").fetchSemanticsNode().boundsInRoot.height

        composeRule.runOnIdle { narrowBars = true }
        composeRule.mainClock.advanceTimeBy(1000L)
        composeRule.waitForIdle()
        val narrowHeaderH = composeRule.onNodeWithTag("classic_top_address_bar").fetchSemanticsNode().boundsInRoot.height
        val narrowToolbarH = composeRule.onNodeWithTag("bottom_toolbar").fetchSemanticsNode().boundsInRoot.height

        assertTrue("Narrow header ($narrowHeaderH) should be shorter than default ($defaultHeaderH)", narrowHeaderH < defaultHeaderH)
        assertTrue("Narrow toolbar ($narrowToolbarH) should be shorter than default ($defaultToolbarH)", narrowToolbarH < defaultToolbarH)
    }

    @Test
    fun floatingToolbarAndAddressBarPersistIndependentlyAndReset() {
        val vm1 = BrowserViewModel()
        vm1.attachPersistence(context)
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertFalse("Expected floatingToolbarEnabled default false", vm1.uiState.value.floatingToolbarEnabled)
        assertFalse("Expected pillAddressBarEnabled default false", vm1.uiState.value.pillAddressBarEnabled)
        assertFalse("Expected floatingAddressBarEnabled default false", vm1.uiState.value.floatingAddressBarEnabled)

        vm1.setFloatingToolbarEnabled(true)
        vm1.setPillAddressBarEnabled(true)
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()
        assertTrue("Expected floatingToolbarEnabled true after set", vm1.uiState.value.floatingToolbarEnabled)
        assertTrue("Expected pillAddressBarEnabled true after set", vm1.uiState.value.pillAddressBarEnabled)
        assertFalse("Expected floatingAddressBarEnabled still false", vm1.uiState.value.floatingAddressBarEnabled)

        val vm2 = BrowserViewModel()
        vm2.attachPersistence(context)
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Expected floatingToolbarEnabled to persist as true", vm2.uiState.value.floatingToolbarEnabled)
        assertTrue("Expected pillAddressBarEnabled to persist as true", vm2.uiState.value.pillAddressBarEnabled)
        assertFalse("Expected floatingAddressBarEnabled to persist as false", vm2.uiState.value.floatingAddressBarEnabled)

        vm2.setFloatingToolbarEnabled(false)
        vm2.setPillAddressBarEnabled(false)
        vm2.setFloatingAddressBarEnabled(true)
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()

        val vm3 = BrowserViewModel()
        vm3.attachPersistence(context)
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse("Expected floatingToolbarEnabled to persist as false", vm3.uiState.value.floatingToolbarEnabled)
        assertFalse("Expected pillAddressBarEnabled to persist as false", vm3.uiState.value.pillAddressBarEnabled)
        assertTrue("Expected floatingAddressBarEnabled to persist as true", vm3.uiState.value.floatingAddressBarEnabled)

        vm3.resetAllSettings()
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()
        assertFalse("Expected floatingToolbarEnabled reset to false", vm3.uiState.value.floatingToolbarEnabled)
        assertFalse("Expected pillAddressBarEnabled reset to false", vm3.uiState.value.pillAddressBarEnabled)
        assertFalse("Expected floatingAddressBarEnabled reset to false", vm3.uiState.value.floatingAddressBarEnabled)
    }

    @Test
    fun floatingBarsRenderCleanlyAcrossThemeTiers() {
        val focusRequester = FocusRequester()
        composeRule.setContent {
            BrowsonTheme(
                uiDesignTier = UiDesignTier.NORMAL,
                floatingToolbarEnabled = true,
                floatingAddressBarEnabled = true
            ) {
                val theme = com.example.ui.theme.LocalAppTheme.current
                assertTrue(theme.usesFloatingToolbar)
                assertTrue(theme.usesFloatingAddressBar)
                assertEquals(26f, theme.toolbarCornerRadius.value, 0.01f)
                assertEquals(24f, theme.addressBarCornerRadius.value, 0.01f)

                androidx.compose.foundation.layout.Column {
                    BrowserHeaderBar(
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
                        isLightSiteBar = true,
                        barBg = theme.surface,
                        barPrimaryContentColor = theme.onSurface,
                        barSecondaryContentColor = theme.onSurfaceVariant,
                        barAccentColor = theme.primary,
                        barBorder = theme.topBarBorder,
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
                    BottomToolbar(
                        canGoBack = true,
                        canGoForward = false,
                        tabsCount = 2,
                        onBackClick = {},
                        onForwardClick = {},
                        onHomeClick = {},
                        onTabsClick = {},
                        onMenuClick = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("classic_top_address_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_toolbar").assertIsDisplayed()
    }

    @Test
    fun browserHeaderBarMorphsSmoothlyFromHomePillToDockedWebBar() {
        val focusRequester = FocusRequester()
        var morphProgress by mutableStateOf(0f)
        composeRule.setContent {
            BrowsonTheme(
                uiDesignTier = UiDesignTier.NORMAL,
                floatingToolbarEnabled = false,
                floatingAddressBarEnabled = false,
                narrowBarsEnabled = true
            ) {
                val theme = com.example.ui.theme.LocalAppTheme.current
                BrowserHeaderBar(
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
                    isLightSiteBar = true,
                    barBg = theme.surface,
                    barPrimaryContentColor = theme.onSurface,
                    barSecondaryContentColor = theme.onSurfaceVariant,
                    barAccentColor = theme.primary,
                    barBorder = theme.topBarBorder,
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
                    chromeMorphProgress = morphProgress
                )
            }
        }

        composeRule.waitForIdle()
        val homeBounds = composeRule.onNodeWithTag("classic_top_address_bar").fetchSemanticsNode().boundsInRoot
        assertTrue("Expected homeBounds.left > 0 but was ${homeBounds.left}", homeBounds.left > 0f)
        assertTrue("Expected homeBounds.top > 0 but was ${homeBounds.top}", homeBounds.top > 0f)

        composeRule.runOnIdle { morphProgress = 0.5f }
        composeRule.waitForIdle()
        val midBounds = composeRule.onNodeWithTag("classic_top_address_bar").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected 0 < midBounds.left (${midBounds.left}) < homeBounds.left (${homeBounds.left})",
            midBounds.left < homeBounds.left && midBounds.left > 0f
        )
        assertTrue(
            "Expected midBounds.height (${midBounds.height}) < homeBounds.height (${homeBounds.height})",
            midBounds.height < homeBounds.height
        )

        composeRule.runOnIdle { morphProgress = 1f }
        composeRule.waitForIdle()
        val webBounds = composeRule.onNodeWithTag("classic_top_address_bar").fetchSemanticsNode().boundsInRoot
        assertEquals(0f, webBounds.left, 0.5f)
        assertEquals(0f, webBounds.top, 0.5f)
        assertTrue(
            "Expected webBounds.height (${webBounds.height}) < midBounds.height (${midBounds.height})",
            webBounds.height < midBounds.height
        )
    }

    @Test
    fun appearanceSettingsShowsAddressBarPositionPillsAndUpdatesSelection() {
        var floatingEnabled by mutableStateOf(true)
        var position by mutableStateOf(com.example.model.AddressBarPosition.TOP)

        composeRule.setContent {
            BrowsonTheme(floatingAddressBarEnabled = floatingEnabled) {
                SettingsScreen(
                    uiState = BrowserUiState(
                        floatingAddressBarEnabled = floatingEnabled,
                        addressBarPosition = position
                    ),
                    initialSubPage = SettingsMenuPage.APPEARANCE,
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onToggleFloatingAddressBar = { floatingEnabled = it },
                    onAddressBarPositionChange = { position = it },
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
                    onResetAllSettings = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("address_bar_position_row"))
        val topBounds = composeRule.onNodeWithTag("address_bar_position_top").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val bottomBounds = composeRule.onNodeWithTag("address_bar_position_bottom").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

        // Top and Bottom pills sit side-by-side on one row
        assertEquals(topBounds.top, bottomBounds.top, 4f)

        composeRule.onNodeWithTag("address_bar_position_bottom").performClick()
        assertEquals(com.example.model.AddressBarPosition.BOTTOM, position)

        composeRule.onNodeWithTag("address_bar_position_top").performClick()
        assertEquals(com.example.model.AddressBarPosition.TOP, position)
    }

    @Test
    fun floatingAddressBarPositionPersistsAndAutoHideDelayIsThreeSeconds() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        com.example.data.BrowserPreferencesStore.init(context)
        assertEquals(3_000L, com.example.ui.FLOATING_ADDRESS_BAR_AUTO_HIDE_MS)

        val vm = com.example.ui.BrowserViewModel()
        assertEquals(com.example.model.AddressBarPosition.TOP, vm.uiState.value.addressBarPosition)

        vm.setFloatingAddressBarEnabled(true)
        vm.setAddressBarPosition(com.example.model.AddressBarPosition.BOTTOM)
        assertEquals(com.example.model.AddressBarPosition.BOTTOM, vm.uiState.value.addressBarPosition)

        com.example.data.BrowserPreferencesStore.saveSettings(vm.uiState.value, sync = true)
        val restored = com.example.data.BrowserPreferencesStore.applyToState(BrowserUiState())
        assertTrue(restored.floatingAddressBarEnabled)
        assertEquals(com.example.model.AddressBarPosition.BOTTOM, restored.addressBarPosition)
    }

    @Test
    fun floatingAddressBarRendersAboveToolbarWhenBottomSelected() {
        composeRule.setContent {
            BrowsonTheme(floatingAddressBarEnabled = true) {
                com.example.ui.BrowserScreen(
                    url = "https://example.com",
                    addressBarPosition = com.example.model.AddressBarPosition.BOTTOM,
                    bottomOverlayHeightPx = 120,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("floating_address_bar_bottom_host").assertIsDisplayed()
        composeRule.onNodeWithTag("floating_address_bar_top_host").assertDoesNotExist()
    }

    @Test
    fun floatingAddressBarShowsOnlyWhenScrollingDownTowardTop() {
        assertFalse(com.example.ui.shouldShowFloatingAddressBarOnScroll(0))
        assertFalse(com.example.ui.shouldShowFloatingAddressBarOnScroll(12))
        assertFalse(com.example.ui.shouldShowFloatingAddressBarOnScroll(1))
        assertTrue(com.example.ui.shouldShowFloatingAddressBarOnScroll(-1))
        assertTrue(com.example.ui.shouldShowFloatingAddressBarOnScroll(-24))
    }

    @Test
    fun blurUiTogglePersistsAndDrivesThemeAllowBlur() {
        var blurState by mutableStateOf(false)
        var capturedAllowBlur = false
        composeRule.setContent {
            BrowsonTheme(blurUiEnabled = blurState) {
                capturedAllowBlur = com.example.ui.theme.LocalAppTheme.current.allowBlur
                SettingsScreen(
                    uiState = BrowserUiState(blurUiEnabled = blurState),
                    initialSubPage = SettingsMenuPage.UI_AND_DESIGN,
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onToggleBlurUi = { blurState = it },
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
                    onToggleSpeedDialsOnHome = {},
                    onToggleBookmarksOnHome = {},
                    onToggleRecentOnHome = {},
                    onRemoveTool = {},
                    onAddTool = {},
                    onMoveTool = { _, _ -> },
                    onResetTools = {},
                    onRemoveToolbarTool = { true },
                    onAddToolbarTool = { true },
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
                    onResetAllSettings = {}
                )
            }
        }

        val blurSwitch = hasAnyAncestor(hasTestTag("toggle_blur_ui")) and isToggleable()
        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("toggle_blur_ui"))
        composeRule.onNodeWithTag("toggle_blur_ui").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Blur UI").assertIsDisplayed()
        composeRule.onNode(blurSwitch).assertIsOff()
        assertFalse(capturedAllowBlur)

        composeRule.onNodeWithTag("toggle_blur_ui").performClick()
        composeRule.waitForIdle()
        assertTrue(blurState)
        assertTrue(capturedAllowBlur)
        composeRule.onNode(blurSwitch).assertIsOn()

        val vm1 = BrowserViewModel()
        vm1.attachPersistence(context)
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse("Expected blurUiEnabled default false", vm1.uiState.value.blurUiEnabled)

        vm1.setBlurUiEnabled(true)
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()

        val vm2 = BrowserViewModel()
        vm2.attachPersistence(context)
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Expected blurUiEnabled to persist as true", vm2.uiState.value.blurUiEnabled)

        vm2.resetAllSettings()
        BrowserPreferencesStore.flushPendingWrites()
        BrowserUiCacheManager.flushPendingWrites()
        assertFalse("Expected blurUiEnabled reset to false", vm2.uiState.value.blurUiEnabled)
    }
}

