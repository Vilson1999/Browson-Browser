package com.example

import com.example.data.AutoBackupConfig
import com.example.data.AutoBackupFrequency
import com.example.data.AutoBackupManager
import com.example.data.MasterBackupSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupManagerTest {

    @Test
    fun frequencyFromName_alwaysReturnsOnExit() {
        assertEquals(AutoBackupFrequency.ON_EXIT, AutoBackupFrequency.fromName("on_exit"))
        assertEquals(AutoBackupFrequency.ON_EXIT, AutoBackupFrequency.fromName("EVERY_6_HOURS"))
        assertEquals(AutoBackupFrequency.ON_EXIT, AutoBackupFrequency.fromName("  Daily "))
        assertEquals(AutoBackupFrequency.ON_EXIT, AutoBackupFrequency.fromName("weekly"))
        assertEquals(AutoBackupFrequency.ON_EXIT, AutoBackupFrequency.fromName(null))
        assertEquals(AutoBackupFrequency.ON_EXIT, AutoBackupFrequency.fromName("unknown"))
        assertEquals(listOf(AutoBackupFrequency.ON_EXIT), AutoBackupFrequency.entries)
    }

    @Test
    fun selectedSections_mapsAllSixCategories() {
        val all = AutoBackupConfig(
            includeSettings = true,
            includeSpeedDials = true,
            includeBookmarks = true,
            includeHomeBookmarks = true,
            includeHistory = true,
            includePasswords = true
        )
        assertEquals(
            setOf(
                MasterBackupSection.BROWSER,
                MasterBackupSection.SPEED_DIALS,
                MasterBackupSection.BOOKMARKS,
                MasterBackupSection.HOME_BOOKMARKS,
                MasterBackupSection.HISTORY,
                MasterBackupSection.PASSWORDS
            ),
            AutoBackupManager.selectedSections(all)
        )

        val subset = AutoBackupConfig(
            includeSettings = false,
            includeSpeedDials = true,
            includeBookmarks = false,
            includeHomeBookmarks = true,
            includeHistory = true,
            includePasswords = true
        )
        assertEquals(
            setOf(
                MasterBackupSection.SPEED_DIALS,
                MasterBackupSection.HOME_BOOKMARKS,
                MasterBackupSection.HISTORY,
                MasterBackupSection.PASSWORDS
            ),
            AutoBackupManager.selectedSections(subset)
        )

        val none = AutoBackupConfig(
            includeSettings = false,
            includeSpeedDials = false,
            includeBookmarks = false,
            includeHomeBookmarks = false,
            includeHistory = false,
            includePasswords = false
        )
        assertTrue(AutoBackupManager.selectedSections(none).isEmpty())
    }

    @Test
    fun shouldRunAutoBackup_blocksWhenDisabledEmptyOrNotExitAndAllowsOptionalPassword() {
        val now = 1_700_000_000_000L

        assertFalse(
            AutoBackupManager.shouldRunAutoBackup(
                AutoBackupConfig(enabled = false, hasPassphrase = true),
                nowMs = now,
                isAppExit = true
            )
        )

        assertFalse(
            AutoBackupManager.shouldRunAutoBackup(
                AutoBackupConfig(
                    enabled = true,
                    includeSettings = false,
                    includeSpeedDials = false,
                    includeBookmarks = false,
                    includeHomeBookmarks = false,
                    includeHistory = false,
                    includePasswords = false,
                    hasPassphrase = true
                ),
                nowMs = now,
                isAppExit = true
            )
        )

        assertTrue(
            AutoBackupManager.shouldRunAutoBackup(
                AutoBackupConfig(
                    enabled = true,
                    includePasswords = true,
                    hasPassphrase = false
                ),
                nowMs = now,
                isAppExit = true
            )
        )

        assertFalse(
            AutoBackupManager.shouldRunAutoBackup(
                AutoBackupConfig(
                    enabled = true,
                    includePasswords = false,
                    includeSettings = true,
                    hasPassphrase = false
                ),
                nowMs = now,
                isAppExit = false
            )
        )
    }

    @Test
    fun shouldRunAutoBackup_enforcesOnExitGap() {
        val now = 1_700_000_000_000L

        val onExitFirst = AutoBackupConfig(
            enabled = true,
            frequency = AutoBackupFrequency.ON_EXIT,
            hasPassphrase = false,
            lastBackupAtMillis = 0L
        )
        assertTrue(AutoBackupManager.shouldRunAutoBackup(onExitFirst, now, isAppExit = true))
        assertFalse(AutoBackupManager.shouldRunAutoBackup(onExitFirst, now, isAppExit = false))

        val onExitTooSoon = onExitFirst.copy(lastBackupAtMillis = now - 5_000L)
        assertFalse(AutoBackupManager.shouldRunAutoBackup(onExitTooSoon, now, isAppExit = true))

        val onExitReady = onExitFirst.copy(lastBackupAtMillis = now - 15_000L)
        assertTrue(AutoBackupManager.shouldRunAutoBackup(onExitReady, now, isAppExit = true))
    }

    @Test
    fun sanitizeBackupFileName_blocksTraversalAndInvalidChars() {
        assertEquals(
            "evil.json",
            AutoBackupManager.sanitizeBackupFileName("../../evil.json")
        )
        assertEquals(
            "backup_file_1.enc.json",
            AutoBackupManager.sanitizeBackupFileName("folder\\sub/backup file:1.enc.json")
        )
        assertEquals(
            AutoBackupManager.LATEST_ENCRYPTED_FILE_NAME,
            AutoBackupManager.sanitizeBackupFileName("..")
        )
        assertEquals(
            AutoBackupManager.LATEST_ENCRYPTED_FILE_NAME,
            AutoBackupManager.sanitizeBackupFileName(".")
        )
        assertEquals(
            AutoBackupManager.LATEST_ENCRYPTED_FILE_NAME,
            AutoBackupManager.sanitizeBackupFileName("   ")
        )
        val longName = "a".repeat(200) + ".json"
        assertEquals(120, AutoBackupManager.sanitizeBackupFileName(longName).length)
    }

    @Test
    fun resolveFolderLocation_defaultsToAutoBackupSubfolderInsideSelectedDownloadFolder() {
        assertEquals(
            "Downloads/Browson/Auto Backup",
            AutoBackupManager.resolveEffectiveBackupFolderLabel(
                backupTreeUri = null,
                backupLabel = AutoBackupManager.DEFAULT_FOLDER_LABEL,
                downloadLocationLabel = "Downloads/Browson"
            )
        )
        assertEquals(
            "Documents/Auto Backup",
            AutoBackupManager.resolveEffectiveBackupFolderLabel(
                backupTreeUri = null,
                backupLabel = AutoBackupManager.DEFAULT_FOLDER_LABEL,
                downloadLocationLabel = "Documents"
            )
        )
        assertEquals(
            "MyCustomFolder",
            AutoBackupManager.resolveEffectiveBackupFolderLabel(
                backupTreeUri = "content://com.android.externalstorage.documents/tree/primary%3AMyCustomFolder",
                backupLabel = "MyCustomFolder",
                downloadLocationLabel = "Documents"
            )
        )
        assertEquals(
            "internal/download/browson/auto backup",
            AutoBackupManager.resolveFolderLocationDisplay(
                treeUriString = null,
                downloadDirectoryType = "Download",
                downloadTreeUri = null,
                downloadLocationLabel = "Downloads/Browson"
            )
        )
        assertEquals(
            "internal/documents/auto backup",
            AutoBackupManager.resolveFolderLocationDisplay(
                treeUriString = null,
                downloadDirectoryType = "Documents",
                downloadTreeUri = null,
                downloadLocationLabel = "Documents"
            )
        )
        assertEquals(
            "Internal/MyCustomFolder",
            AutoBackupManager.resolveFolderLocationDisplay(
                treeUriString = "content://com.android.externalstorage.documents/tree/primary%3AMyCustomFolder",
                fallbackLabel = "MyCustomFolder",
                downloadDirectoryType = "Documents",
                downloadTreeUri = null,
                downloadLocationLabel = "Documents"
            )
        )
    }
}
