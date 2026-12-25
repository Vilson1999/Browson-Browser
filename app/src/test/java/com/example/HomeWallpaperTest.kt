package com.example

import com.example.data.HomeWallpaperItem
import com.example.data.HomeWallpaperStore
import com.example.ui.BrowserUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeWallpaperTest {

    @Test
    fun supportsOnlyJpegJpgAndPngFormats() {
        assertEquals("jpg", HomeWallpaperStore.resolveSupportedExtension("image/jpeg", "photo.webp"))
        assertEquals("jpg", HomeWallpaperStore.resolveSupportedExtension("image/jpg", "photo.bin"))
        assertEquals("png", HomeWallpaperStore.resolveSupportedExtension("image/png", "wall.bin"))
        assertEquals("jpg", HomeWallpaperStore.resolveSupportedExtension(null, "sunset.JPG"))
        assertEquals("jpg", HomeWallpaperStore.resolveSupportedExtension("application/octet-stream", "sunset.jpeg"))
        assertEquals("png", HomeWallpaperStore.resolveSupportedExtension(null, "abstract.png"))

        assertFalse(HomeWallpaperStore.isSupportedFormat("image/webp", "photo.jpg"))
        assertFalse(HomeWallpaperStore.isSupportedFormat("image/gif", "anim.gif"))
        assertFalse(HomeWallpaperStore.isSupportedFormat("image/heic", "iphone.heic"))
        assertFalse(HomeWallpaperStore.isSupportedFormat("image/svg+xml", "vector.svg"))
        assertFalse(HomeWallpaperStore.isSupportedFormat("application/pdf", "doc.pdf"))
        assertFalse(HomeWallpaperStore.isSupportedFormat(null, "photo.bmp"))
    }

    @Test
    fun validatesMagicBytesForJpegAndPng() {
        val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val pngHeader = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
        )
        val gifHeader = "GIF89a".toByteArray()

        assertEquals("jpg", HomeWallpaperStore.detectMagicByteExtension(jpegHeader, jpegHeader.size))
        assertEquals("png", HomeWallpaperStore.detectMagicByteExtension(pngHeader, pngHeader.size))
        assertNull(HomeWallpaperStore.detectMagicByteExtension(gifHeader, gifHeader.size))
    }

    @Test
    fun computesDominantColorAndLuminance() {
        val pixels = intArrayOf(
            0xFF204060.toInt(),
            0xFF204060.toInt(),
            0x00FFFFFF // transparent ignored
        )
        val dominant = HomeWallpaperStore.computeDominantColorHex(pixels)
        assertEquals(0xFF204060L, dominant)
        assertFalse(HomeWallpaperStore.isLightColor(dominant))
        assertTrue(HomeWallpaperStore.isLightColor(0xFFF5F5F5L))
    }

    @Test
    fun encodesAndDecodesWallpapersWithPinnedState() {
        val items = listOf(
            HomeWallpaperItem("id-1", "wp_1.jpg", "Mountain", 0xFF112233L, addedAtMillis = 100L, isPinned = true),
            HomeWallpaperItem("id-2", "wp_2.png", "Ocean", 0xFF445566L, addedAtMillis = 200L, isPinned = false)
        )
        val json = HomeWallpaperStore.encodeWallpapers(items)
        val decoded = HomeWallpaperStore.decodeWallpapers(json)

        assertEquals(2, decoded.size)
        assertEquals("id-1", decoded[0].id)
        assertTrue(decoded[0].isPinned)
        assertEquals("Mountain", decoded[0].displayName)
        assertEquals(0xFF112233L, decoded[0].dominantColorHex)
        assertEquals("id-2", decoded[1].id)
        assertFalse(decoded[1].isPinned)
    }

    @Test
    fun sortsPinnedWallpapersFirstThenNewest() {
        val oldPinned = HomeWallpaperItem("a", "a.jpg", "Old Pinned", 0xFF000000L, addedAtMillis = 100L, isPinned = true)
        val newUnpinned = HomeWallpaperItem("b", "b.jpg", "New Unpinned", 0xFF000000L, addedAtMillis = 500L, isPinned = false)
        val newPinned = HomeWallpaperItem("c", "c.png", "New Pinned", 0xFF000000L, addedAtMillis = 300L, isPinned = true)
        val oldUnpinned = HomeWallpaperItem("d", "d.png", "Old Unpinned", 0xFF000000L, addedAtMillis = 200L, isPinned = false)

        val sorted = HomeWallpaperStore.sortWallpapersWithPinnedFirst(
            listOf(oldPinned, newUnpinned, oldUnpinned, newPinned)
        )
        assertEquals(listOf("c", "a", "b", "d"), sorted.map { it.id })
    }

    @Test
    fun activeHomeWallpaperRespectsEnabledAndSelection() {
        val wp = HomeWallpaperItem("wp-1", "wp_1.jpg", "Forest", 0xFF123456L)
        val disabledState = BrowserUiState(
            homeWallpaperEnabled = false,
            homeWallpapers = listOf(wp),
            selectedHomeWallpaperId = wp.id
        )
        assertNull(disabledState.activeHomeWallpaper)

        val enabledState = disabledState.copy(homeWallpaperEnabled = true)
        assertNotNull(enabledState.activeHomeWallpaper)
        assertEquals("wp-1", enabledState.activeHomeWallpaper?.id)

        val missingSelectionState = enabledState.copy(selectedHomeWallpaperId = "unknown")
        assertNull(missingSelectionState.activeHomeWallpaper)
    }

    @Test
    fun activeWallpaperBitmapIsCachedUntilCleared() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val builtIn = HomeWallpaperStore.BUILT_IN_WALLPAPERS.first()

        HomeWallpaperStore.clearActiveWallpaperCache()
        assertNull(HomeWallpaperStore.getCachedWallpaperBitmap(builtIn, maxDimension = 256))

        val loaded = HomeWallpaperStore.loadWallpaperBitmap(context, builtIn, maxDimension = 256)
        assertNotNull(loaded)
        val cached = HomeWallpaperStore.getCachedWallpaperBitmap(builtIn, maxDimension = 256)
        assertTrue(cached === loaded)

        HomeWallpaperStore.clearActiveWallpaperCache()
        assertNull(HomeWallpaperStore.getCachedWallpaperBitmap(builtIn, maxDimension = 256))
    }

    @Test
    fun builtInWallpapersReplaceFrostWithFourNewGradients() {
        val all = HomeWallpaperStore.BUILT_IN_WALLPAPERS
        assertEquals(12, all.size)
        assertTrue(all.none { it.id.contains("frost", ignoreCase = true) })
        assertTrue(all.none { it.displayName.contains("frost", ignoreCase = true) })

        val newIds = listOf(
            "builtin_gradient_crimson",
            "builtin_gradient_amber",
            "builtin_gradient_midnight",
            "builtin_gradient_teal"
        )
        newIds.forEach { id ->
            val item = com.example.data.BuiltInWallpapers.findById(id)
            assertNotNull("Missing new gradient wallpaper $id", item)
            val bmp = com.example.data.BuiltInWallpapers.renderBitmap(id, width = 128, height = 256)
            assertEquals(128, bmp.width)
            assertEquals(256, bmp.height)
            bmp.recycle()
        }
    }
}
