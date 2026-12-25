package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserUiCacheManager
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.SpeedDialItem
import com.example.model.UiDesignTier
import com.example.ui.BrowserUiState
import com.example.ui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserUiCacheManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "ui_cache").deleteRecursively()
        BrowserUiCacheManager.resetInMemoryStateForTests()
    }

    @Test
    fun `versioned ui snapshot saves once skips unchanged writes and reloads cleanly`() {
        val state = BrowserUiState(
            themeMode = ThemeMode.DARK,
            amoledMode = true,
            uiDesignTier = UiDesignTier.HIGH,
            floatingToolbarEnabled = true,
            floatingAddressBarEnabled = true,
            narrowBarsEnabled = true,
            customPrimaryHex = 0xFF2563EBL,
            homeWallpaperEnabled = true,
            selectedHomeWallpaperId = "wp-aurora",
            showSpeedDialsOnHome = true,
            showBookmarksOnHome = false,
            showRecentOnHome = true,
            activeToolMenuIds = listOf("ad_block", "desktop", "history"),
            speedDials = listOf(SpeedDialItem("sd-1", "Example", "https://example.com", "E", 0xFF123456)),
            bookmarks = listOf(BookmarkItem("bm-1", "Docs", "https://developer.android.com", "D", 0xFF10B981)),
            bookmarkFolders = listOf(BookmarkFolder("f-1", "Dev", 0xFF0EA5E9, isDefault = false)),
            tabs = listOf(BrowserTab("tab-a", "Example", "https://example.com", isHome = false)),
            activeTabId = "tab-a"
        )

        val firstWrite = BrowserUiCacheManager.saveSnapshotIfChanged(context, state, selectedHomePill = 2, async = false)
        assertTrue("First snapshot save should write to disk", firstWrite)

        val secondWrite = BrowserUiCacheManager.saveSnapshotIfChanged(context, state, selectedHomePill = 2, async = false)
        assertFalse("Unchanged snapshot should skip disk write", secondWrite)

        val changedWrite = BrowserUiCacheManager.saveSnapshotIfChanged(
            context,
            state.copy(narrowBarsEnabled = false),
            selectedHomePill = 2,
            async = false
        )
        assertTrue("Modified snapshot should write to disk", changedWrite)

        BrowserUiCacheManager.resetInMemoryStateForTests()
        val restored = BrowserUiCacheManager.loadSnapshot(context, BrowserUiState())
        assertNotNull(restored)
        assertEquals(ThemeMode.DARK, restored!!.themeMode)
        assertTrue(restored.amoledMode)
        assertEquals(UiDesignTier.HIGH, restored.uiDesignTier)
        assertTrue(restored.floatingToolbarEnabled)
        assertTrue(restored.floatingAddressBarEnabled)
        assertFalse(restored.narrowBarsEnabled)
        assertEquals(0xFF2563EBL, restored.customPrimaryHex)
        assertEquals("wp-aurora", restored.selectedHomeWallpaperId)
        assertEquals(listOf("ad_block", "desktop", "history"), restored.activeToolMenuIds)
        assertEquals(1, restored.speedDials.size)
        assertEquals("https://example.com", restored.speedDials.first().url)
        assertEquals(1, restored.bookmarks.size)
        assertEquals("Docs", restored.bookmarks.first().title)
        assertEquals(1, restored.bookmarkFolders.size)
        assertEquals("tab-a", restored.activeTabId)
    }

    @Test
    fun `offline favicon pinning stores by domain and resolves from local file`() {
        assertEquals("example.org", BrowserUiCacheManager.domainKeyForUrl("https://www.example.org/path?a=1"))
        assertEquals(
            "github.com",
            BrowserUiCacheManager.domainKeyForUrl("https://www.google.com/s2/favicons?sz=64&domain_url=https://www.github.com/trending")
        )

        assertNull(BrowserUiCacheManager.resolvePinnedFaviconFile(context, "https://github.com"))

        val icon = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
        }
        val saved = BrowserUiCacheManager.pinFaviconBitmap(context, "https://www.google.com/s2/favicons?sz=64&domain_url=https://github.com", icon)
        assertNotNull(saved)
        assertTrue(saved!!.exists() && saved.length() > 0L)
        assertTrue(saved.absolutePath.contains("ui_cache${File.separator}favicons"))

        val resolved = BrowserUiCacheManager.resolvePinnedFaviconFile(context, "https://www.github.com/explore")
        assertNotNull(resolved)
        assertEquals(saved.absolutePath, resolved!!.absolutePath)
    }

    @Test
    fun `compressed tab previews persist on disk and prune closed tabs`() {
        val preview = Bitmap.createBitmap(640, 960, Bitmap.Config.RGB_565).apply {
            eraseColor(Color.DKGRAY)
        }
        val file1 = BrowserUiCacheManager.saveTabPreviewSync(context, "tab-1", preview)
        val file2 = BrowserUiCacheManager.saveTabPreviewSync(context, "tab-2", preview)
        assertNotNull(file1)
        assertNotNull(file2)

        val loaded1 = BrowserUiCacheManager.loadTabPreview(context, "tab-1")
        assertNotNull(loaded1)
        assertTrue("Saved tab preview should be downscaled <= 420px wide", loaded1!!.width <= 420)

        BrowserUiCacheManager.retainTabPreviews(context, setOf("tab-1"))
        assertNotNull(BrowserUiCacheManager.loadTabPreview(context, "tab-1"))
        assertNull(BrowserUiCacheManager.loadTabPreview(context, "tab-2"))
    }

    @Test
    fun `warm wallpaper cache saves loads and deletes cleanly`() {
        val wallpaper = Bitmap.createBitmap(320, 640, Bitmap.Config.RGB_565).apply {
            eraseColor(Color.CYAN)
        }
        assertNull(BrowserUiCacheManager.loadWarmWallpaperBitmap(context, "wp-1", 1600))

        val saved = BrowserUiCacheManager.saveWarmWallpaperSync(context, "wp-1", 1600, wallpaper)
        assertNotNull(saved)
        assertTrue(saved!!.exists() && saved.length() > 0L)

        val loaded = BrowserUiCacheManager.loadWarmWallpaperBitmap(context, "wp-1", 1600)
        assertNotNull(loaded)
        assertEquals(320, loaded!!.width)
        assertEquals(640, loaded.height)

        BrowserUiCacheManager.deleteWarmWallpaper(context, "wp-1")
        assertNull(BrowserUiCacheManager.loadWarmWallpaperBitmap(context, "wp-1", 1600))
    }
}
