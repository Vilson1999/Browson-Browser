package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AutoBackupConfig
import com.example.data.AutoBackupManager
import com.example.data.MasterBackupManager
import com.example.data.MasterBackupSection
import com.example.model.BookmarkItem
import com.example.ui.BrowserUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutoBackupChangeDetectionTest {

    @Test
    fun canonicalHashMatchesWhenDataUnchangedAndChangesOnEdit() {
        val sections = setOf(MasterBackupSection.BROWSER, MasterBackupSection.BOOKMARKS)
        val baseState = BrowserUiState(
            bookmarks = listOf(
                BookmarkItem(
                    id = "b1",
                    title = "Example",
                    url = "https://example.com",
                    initial = "EX",
                    colorHex = 0xFF10B981
                )
            )
        )

        val hash1 = MasterBackupManager.computeMasterBackupHash(
            uiState = baseState,
            sections = sections,
            savedLogins = emptyList(),
            neverSaveDomains = emptySet(),
            isEncrypted = false,
            targetKey = "Downloads/Browson"
        )
        Thread.sleep(15L)
        val hash2 = MasterBackupManager.computeMasterBackupHash(
            uiState = baseState,
            sections = sections,
            savedLogins = emptyList(),
            neverSaveDomains = emptySet(),
            isEncrypted = false,
            targetKey = "Downloads/Browson"
        )
        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)

        val changedBookmark = baseState.copy(
            bookmarks = baseState.bookmarks + BookmarkItem(
                id = "b2",
                title = "Kotlin",
                url = "https://kotlinlang.org",
                initial = "KO",
                colorHex = 0xFF6366F1
            )
        )
        val hashBookmarkChanged = MasterBackupManager.computeMasterBackupHash(
            uiState = changedBookmark,
            sections = sections,
            savedLogins = emptyList(),
            neverSaveDomains = emptySet(),
            isEncrypted = false,
            targetKey = "Downloads/Browson"
        )
        assertNotEquals(hash1, hashBookmarkChanged)

        val hashEncrypted = MasterBackupManager.computeMasterBackupHash(
            uiState = baseState,
            sections = sections,
            savedLogins = emptyList(),
            neverSaveDomains = emptySet(),
            isEncrypted = true,
            targetKey = "Downloads/Browson"
        )
        assertNotEquals(hash1, hashEncrypted)
    }

    @Test
    fun runAutoBackupNowSkipsUnchangedOnlyWhenRequestedAndWritesAfterChange() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AutoBackupManager.init(context)
        AutoBackupManager.clearPassphrase()
        AutoBackupManager.saveConfig(
            AutoBackupConfig(
                enabled = true,
                includeSettings = true,
                includeSpeedDials = false,
                includeBookmarks = true,
                includeHomeBookmarks = false,
                includeHistory = false,
                includePasswords = false,
                lastBackupAtMillis = 0L,
                lastBackupSucceeded = true
            ),
            sync = true
        )

        val baseState = BrowserUiState(
            bookmarks = listOf(
                BookmarkItem(
                    id = "b1",
                    title = "Example",
                    url = "https://example.com",
                    initial = "EX",
                    colorHex = 0xFF10B981
                )
            )
        )

        val first = AutoBackupManager.runAutoBackupNow(
            context = context,
            uiState = baseState,
            skipIfUnchanged = true
        ).getOrThrow()
        assertFalse(first.skippedUnchanged)

        val skipped = AutoBackupManager.runAutoBackupNow(
            context = context,
            uiState = baseState,
            skipIfUnchanged = true
        ).getOrThrow()
        assertTrue(skipped.skippedUnchanged)
        assertEquals(first.timestampMillis, skipped.timestampMillis)

        // Manual backup (skipIfUnchanged = false) always writes
        val manual = AutoBackupManager.runAutoBackupNow(
            context = context,
            uiState = baseState,
            skipIfUnchanged = false
        ).getOrThrow()
        assertFalse(manual.skippedUnchanged)

        // Real data change triggers a fresh automatic backup
        val updatedState = baseState.copy(
            bookmarks = baseState.bookmarks + BookmarkItem(
                id = "b2",
                title = "Docs",
                url = "https://developer.android.com",
                initial = "DO",
                colorHex = 0xFF3B82F6
            )
        )
        val afterChange = AutoBackupManager.runAutoBackupNow(
            context = context,
            uiState = updatedState,
            skipIfUnchanged = true
        ).getOrThrow()
        assertFalse(afterChange.skippedUnchanged)
    }
}
