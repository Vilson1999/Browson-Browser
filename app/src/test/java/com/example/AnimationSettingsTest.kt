package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.model.AnimationType
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.theme.BrowsonTheme
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnimationSettingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `default animation scale is 1x and normal mode with toggle disabling animation type too`() {
        val viewModel = BrowserViewModel()
        assertEquals(1f, viewModel.uiState.value.animationScale, 0.001f)
        assertEquals(AnimationType.NORMAL, viewModel.uiState.value.animationType)

        composeRule.setContent {
            val state by viewModel.uiState.collectAsState()
            BrowsonTheme(
                themeMode = state.themeMode,
                animationScale = state.animationScale,
                animationType = state.animationType
            ) {
                SettingsScreen(
                    uiState = state,
                    initialSubPage = SettingsMenuPage.UI_AND_DESIGN,
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onAnimationScaleChange = { viewModel.setAnimationScale(it) },
                    onToggleAnimationsEnabled = { viewModel.setAnimationsEnabled(it) },
                    onAnimationTypeChange = { viewModel.setAnimationType(it) },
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

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("toggle_animation_scale"))
        composeRule.onNodeWithTag("toggle_animation_scale").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_scale_pill_High"))
        composeRule.onNodeWithTag("animation_scale_pill_High").assertIsDisplayed()
        composeRule.onNodeWithTag("animation_scale_pill_Medium").assertIsDisplayed()
        composeRule.onNodeWithTag("animation_scale_pill_Low").assertIsDisplayed()
        composeRule.onNodeWithTag("animation_scale_pill_Smooth").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_type_lite"))
        composeRule.onNodeWithTag("animation_type_lite").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_type_normal"))
        composeRule.onNodeWithTag("animation_type_normal").assertIsDisplayed()

        // Select Low (0.5x) pill and Lite Mode
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_scale_pill_Low"))
        composeRule.onNodeWithTag("animation_scale_pill_Low").performClick()
        composeRule.waitForIdle()
        assertEquals(0.5f, viewModel.uiState.value.animationScale, 0.001f)

        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_type_lite"))
        composeRule.onNodeWithTag("animation_type_lite").performClick()
        composeRule.waitForIdle()
        assertEquals(AnimationType.LITE, viewModel.uiState.value.animationType)

        // Turn Animation Scale OFF -> scale becomes 0f and Animation Type turns off too
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("toggle_animation_scale"))
        composeRule.onNodeWithTag("toggle_animation_scale").performClick()
        composeRule.waitForIdle()
        assertEquals(0f, viewModel.uiState.value.animationScale, 0.001f)
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_type_normal"))
        composeRule.onNodeWithTag("animation_type_lite").assertIsNotEnabled()
        composeRule.onNodeWithTag("animation_type_normal").assertIsNotEnabled()

        // Turn Animation Scale back ON -> restores 0.5x and Lite Mode
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("toggle_animation_scale"))
        composeRule.onNodeWithTag("toggle_animation_scale").performClick()
        composeRule.waitForIdle()
        assertEquals(0.5f, viewModel.uiState.value.animationScale, 0.001f)
        assertEquals(AnimationType.LITE, viewModel.uiState.value.animationType)
    }

    @Test
    fun `theme motionSpec resolves snap when off, tween in lite mode, and spring in normal mode`() {
        var offEnabled = true
        var offType: AnimationType? = AnimationType.NORMAL
        var offSpecIsSnap = false
        var liteSpecIsTween = false
        var normalSpecIsSpring = false

        composeRule.setContent {
            BrowsonTheme(animationScale = 0f, animationType = AnimationType.NORMAL) {
                val t = LocalAppTheme.current
                offEnabled = t.isAnimationEnabled
                offType = t.effectiveAnimationType
                offSpecIsSnap = t.motionSpec<Float>() is SnapSpec
            }
            BrowsonTheme(animationScale = 0.75f, animationType = AnimationType.LITE) {
                liteSpecIsTween = LocalAppTheme.current.motionSpec<Float>() is TweenSpec
            }
            BrowsonTheme(animationScale = 1f, animationType = AnimationType.NORMAL) {
                normalSpecIsSpring = LocalAppTheme.current.motionSpec<Float>() is SpringSpec
            }
        }

        composeRule.waitForIdle()
        assertFalse(offEnabled)
        assertNull(offType)
        assertTrue(offSpecIsSnap)
        assertTrue(liteSpecIsTween)
        assertTrue(normalSpecIsSpring)
    }

    @Test
    fun `animation scale and animation type persist across viewmodel restart`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm1 = BrowserViewModel()
        vm1.attachPersistence(context)
        Thread.sleep(200L)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        vm1.setAnimationScale(0.25f)
        vm1.setAnimationType(AnimationType.LITE)
        vm1.setAnimationsEnabled(false)
        Thread.sleep(250L)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val vm2 = BrowserViewModel()
        vm2.attachPersistence(context)
        Thread.sleep(250L)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals(0f, vm2.uiState.value.animationScale, 0.001f)
        assertEquals(0.25f, vm2.uiState.value.lastActiveAnimationScale, 0.001f)
        assertEquals(AnimationType.LITE, vm2.uiState.value.animationType)

        vm2.setAnimationsEnabled(true)
        assertEquals(0.25f, vm2.uiState.value.animationScale, 0.001f)
    }

    @Test
    fun `click animation profile uses bounce overshoot in normal mode and zoom only in lite mode`() {
        val normal = com.example.ui.components.resolveClickAnimationProfile(
            animationType = AnimationType.NORMAL,
            animationScale = 1f,
            requestedPressedScale = 0.88f
        )
        assertTrue(normal.usesBounceSpring)
        assertTrue(normal.pressedTargetScale in 0.82f..0.92f)
        assertTrue(normal.overshootPeakScale > 1.03f)
        assertTrue(normal.springDampingRatio < 0.6f)
        assertTrue(normal.downDurationMs > 0)
        assertTrue(normal.upDurationMs > 0)

        val lite = com.example.ui.components.resolveClickAnimationProfile(
            animationType = AnimationType.LITE,
            animationScale = 1f,
            requestedPressedScale = 0.88f
        )
        assertFalse(lite.usesBounceSpring)
        assertTrue(lite.pressedTargetScale in 0.88f..0.94f)
        assertEquals(1f, lite.overshootPeakScale, 0.0001f)
        assertTrue(lite.downDurationMs > 0)
        assertTrue(lite.upDurationMs > 0)

        val off = com.example.ui.components.resolveClickAnimationProfile(
            animationType = AnimationType.NORMAL,
            animationScale = 0f,
            requestedPressedScale = 0.88f
        )
        assertFalse(off.usesBounceSpring)
        assertEquals(1f, off.pressedTargetScale, 0.0001f)
        assertEquals(1f, off.overshootPeakScale, 0.0001f)
        assertEquals(0, off.downDurationMs)
        assertEquals(0, off.upDurationMs)
    }

    @Test
    fun `ui design tiers configure animation, default theme and color, blur, and transparency`() {
        val viewModel = BrowserViewModel()
        viewModel.setSingleAppColor(0xFFFACC15L)
        viewModel.setUiGradient("sunset_glow")
        viewModel.setThemeMode(com.example.ui.ThemeMode.DARK)
        viewModel.setAmoledMode(true)
        viewModel.setMaterialDesignUi(true)
        viewModel.setFloatingToolbarEnabled(true)
        viewModel.setFloatingAddressBarEnabled(true)

        // Smooth (lowest device)
        viewModel.setUiDesignTier(com.example.model.UiDesignTier.LITE)
        val smoothState = viewModel.uiState.value
        val smoothPreset = com.example.model.presetForUiDesignTier(com.example.model.UiDesignTier.LITE)
        assertEquals(0.25f, smoothState.animationScale, 0.001f)
        assertEquals(AnimationType.LITE, smoothState.animationType)
        assertTrue(smoothState.reduceAnimations)
        assertEquals(com.example.ui.ThemeMode.SYSTEM, smoothState.themeMode)
        assertNull(smoothState.customPrimaryHex)
        assertNull(smoothState.uiGradientId)
        assertFalse(smoothState.amoledMode)
        assertFalse(smoothState.materialDesignUi)
        assertFalse(smoothState.floatingToolbarEnabled)
        assertFalse(smoothState.floatingAddressBarEnabled)
        assertFalse(smoothPreset.allowBlur)
        assertFalse(smoothPreset.allowTransparency)

        // Lite
        viewModel.setSingleAppColor(0xFFDC2626L)
        viewModel.setThemeMode(com.example.ui.ThemeMode.DARK)
        viewModel.setUiDesignTier(com.example.model.UiDesignTier.LITE_BALANCE)
        val liteState = viewModel.uiState.value
        val litePreset = com.example.model.presetForUiDesignTier(com.example.model.UiDesignTier.LITE_BALANCE)
        assertEquals(0.50f, liteState.animationScale, 0.001f)
        assertEquals(AnimationType.LITE, liteState.animationType)
        assertTrue(liteState.reduceAnimations)
        assertEquals(com.example.ui.ThemeMode.SYSTEM, liteState.themeMode)
        assertNull(liteState.customPrimaryHex)
        assertFalse(litePreset.allowBlur)
        assertFalse(litePreset.allowTransparency)

        // Normal preserves custom color and enables transparency without blur
        viewModel.setSingleAppColor(0xFF2563EBL)
        viewModel.setUiDesignTier(com.example.model.UiDesignTier.NORMAL)
        val normalState = viewModel.uiState.value
        val normalPreset = com.example.model.presetForUiDesignTier(com.example.model.UiDesignTier.NORMAL)
        assertEquals(0.75f, normalState.animationScale, 0.001f)
        assertEquals(AnimationType.NORMAL, normalState.animationType)
        assertFalse(normalState.reduceAnimations)
        assertEquals(0xFF2563EBL, normalState.customPrimaryHex)
        assertFalse(normalPreset.allowBlur)
        assertTrue(normalPreset.allowTransparency)

        // Balance & High enable blur and transparency
        viewModel.setUiDesignTier(com.example.model.UiDesignTier.HIGH_BALANCE)
        val balancePreset = com.example.model.presetForUiDesignTier(com.example.model.UiDesignTier.HIGH_BALANCE)
        assertEquals(0.75f, viewModel.uiState.value.animationScale, 0.001f)
        assertEquals(AnimationType.NORMAL, viewModel.uiState.value.animationType)
        assertTrue(balancePreset.allowBlur)
        assertTrue(balancePreset.allowTransparency)

        viewModel.setUiDesignTier(com.example.model.UiDesignTier.HIGH)
        val highPreset = com.example.model.presetForUiDesignTier(com.example.model.UiDesignTier.HIGH)
        assertEquals(1.0f, viewModel.uiState.value.animationScale, 0.001f)
        assertEquals(AnimationType.NORMAL, viewModel.uiState.value.animationType)
        assertEquals(0xFF2563EBL, viewModel.uiState.value.customPrimaryHex)
        assertTrue(highPreset.allowBlur)
        assertTrue(highPreset.allowTransparency)
    }
}
