package com.example

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.ui.BrowserViewModel
import com.example.ui.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class PersistenceAcrossRestartTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun drainMainAndIo(waitMs: Long = 200L) {
        Thread.sleep(waitMs)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun waitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `all settings customizations speed dials tabs bookmarks and history persist across viewmodel restart`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val vm1 = BrowserViewModel()
        vm1.attachPersistence(context)

        // Wait for initial Room startup and repository attachment before saving mutations
        waitUntil(timeoutMs = 5_000L) { vm1.uiState.value.bookmarkFolders.isNotEmpty() }
        drainMainAndIo(400L)

        // 1. Change settings across Appearance, Search, Home, Privacy, Controls, Toolbars
        vm1.setThemeMode(ThemeMode.DARK)
        vm1.setAmoledMode(true)
        vm1.setMaterialDesignUi(true)
        vm1.setReduceAnimations(true)
        vm1.setAnimationScale(0.35f)
        vm1.setDefaultSearchEngine("DuckDuckGo")
        vm1.setSearchSuggestionsEnabled(false)
        vm1.setUiGradient("emerald_mist")
        vm1.setSingleAppColor(0xFF112233)
        vm1.setShowSpeedDialsOnHome(false)
        vm1.setShowBookmarksOnHome(false)
        vm1.setShowRecentOnHome(true)
        vm1.setHideAddressBarOnScroll(false)
        vm1.setHideToolbarOnScroll(true)
        vm1.submitSearch("jetpack compose")
        vm1.submitSearch("android webview")
        vm1.setDesktopMode(true)
        vm1.setJavaScriptEnabled(false)
        vm1.setBlockThirdPartyCookies(false)
        vm1.setSafeBrowsingEnabled(false)
        vm1.setHttpsOnlyMode(true)
        vm1.setForceDarkWeb(true)
        vm1.setTextZoomPercent(125)
        vm1.removeToolFromMenu("translate")
        vm1.addToolToToolbar("history")

        // 2. Save a custom speed dial, bookmark, folder, and history visit
        vm1.addSpeedDial("Kotlin Docs", "kotlinlang.org/docs")
        vm1.createBookmarkFolder("Saved Tech", 0xFF6366F1)
        val folderId = vm1.uiState.value.bookmarkFolders.first { it.name == "Saved Tech" }.id
        vm1.addBookmark("Saved Kotlin", "https://kotlinlang.org", folderId, "Saved Tech")
        vm1.navigateToUrl("https://developer.android.com/jetpack", "Jetpack")

        // Let IO Room writes finish
        drainMainAndIo(1_000L)

        // 3. Simulate app close & reopen with a fresh ViewModel instance
        val vm2 = BrowserViewModel()
        vm2.attachPersistence(context)
        waitUntil(timeoutMs = 10_000L) {
            val s = vm2.uiState.value
            s.speedDials.any { it.title == "Kotlin Docs" } &&
                s.bookmarkFolders.any { it.name == "Saved Tech" } &&
                s.bookmarks.any { it.title == "Saved Kotlin" } &&
                s.historyItems.any { it.url == "https://developer.android.com/jetpack" }
        }

        val restored = vm2.uiState.value
        assertEquals(ThemeMode.DARK, restored.themeMode)
        assertTrue(restored.amoledMode)
        assertTrue(restored.materialDesignUi)
        assertTrue(restored.reduceAnimations)
        assertEquals(0.35f, restored.animationScale, 0.001f)
        assertEquals("DuckDuckGo", restored.defaultSearchEngine)
        assertFalse(restored.searchSuggestionsEnabled)
        assertEquals("emerald_mist", restored.uiGradientId)
        assertEquals(0xFF112233L, restored.customPrimaryHex)
        assertFalse(restored.showSpeedDialsOnHome)
        assertFalse(restored.showBookmarksOnHome)
        assertTrue(restored.showRecentOnHome)
        assertFalse(restored.hideAddressBarOnScroll)
        assertTrue(restored.hideToolbarOnScroll)
        assertEquals(listOf("android webview", "jetpack compose"), restored.recentSearches)
        assertTrue(restored.desktopMode)
        assertFalse(restored.javaScriptEnabled)
        assertFalse(restored.blockThirdPartyCookies)
        assertFalse(restored.safeBrowsingEnabled)
        assertTrue(restored.httpsOnlyMode)
        assertTrue(restored.forceDarkWeb)
        assertEquals(125, restored.textZoomPercent)
        assertFalse("translate" in restored.activeToolMenuIds)
        assertTrue("history" in restored.activeToolbarToolIds)

        assertTrue(restored.speedDials.any { it.title == "Kotlin Docs" && it.url == "https://kotlinlang.org/docs" })
        assertTrue(restored.bookmarkFolders.any { it.name == "Saved Tech" })
        assertTrue(restored.bookmarks.any { it.title == "Saved Kotlin" && it.url == "https://kotlinlang.org" })
        assertTrue(restored.historyItems.any { it.url == "https://developer.android.com/jetpack" })
        assertTrue(restored.isViewingWeb)
        assertEquals("https://developer.android.com/jetpack", restored.currentUrl)
    }
}
