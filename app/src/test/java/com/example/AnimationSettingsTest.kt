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
                    initialSubPage = SettingsMenuPage.APPEARANCE,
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
                    onSelectDualColor = { _, _ -> },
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
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_scale_pill_1x"))
        composeRule.onNodeWithTag("animation_scale_pill_1x").assertIsDisplayed()
        composeRule.onNodeWithTag("animation_scale_pill_0.75x").assertIsDisplayed()
        composeRule.onNodeWithTag("animation_scale_pill_0.5x").assertIsDisplayed()
        composeRule.onNodeWithTag("animation_scale_pill_0.25x").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_type_lite"))
        composeRule.onNodeWithTag("animation_type_lite").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_type_normal"))
        composeRule.onNodeWithTag("animation_type_normal").assertIsDisplayed()

        // Select 0.5x pill and Lite Mode
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_scale_pill_0.5x"))
        composeRule.onNodeWithTag("animation_scale_pill_0.5x").performClick()
        composeRule.waitForIdle()
        assertEquals(0.5f, viewModel.uiState.value.animationScale, 0.001f)

        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_type_lite"))
        composeRule.onNodeWithTag("animation_type_lite").performClick()
        composeRule.waitForIdle()
        assertEquals(AnimationType.LITE, viewModel.uiState.value.animationType)
        composeRule.onNodeWithTag("animation_type_status").assertTextEquals("Lite Mode")

        // Turn Animation Scale OFF -> scale becomes 0f and Animation Type turns off too
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("toggle_animation_scale"))
        composeRule.onNodeWithTag("toggle_animation_scale").performClick()
        composeRule.waitForIdle()
        assertEquals(0f, viewModel.uiState.value.animationScale, 0.001f)
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("animation_type_normal"))
        composeRule.onNodeWithTag("animation_type_status").assertTextEquals("Off").assertIsDisplayed()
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
}
