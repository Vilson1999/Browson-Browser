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
    fun frequencyFromName_parsesCaseInsensitivelyAndFallsBackToDaily() {
        assertEquals(AutoBackupFrequency.ON_EXIT, AutoBackupFrequency.fromName("on_exit"))
        assertEquals(AutoBackupFrequency.EVERY_6_HOURS, AutoBackupFrequency.fromName("EVERY_6_HOURS"))
        assertEquals(AutoBackupFrequency.DAILY, AutoBackupFrequency.fromName("  Daily "))
        assertEquals(AutoBackupFrequency.WEEKLY, AutoBackupFrequency.fromName("weekly"))
        assertEquals(AutoBackupFrequency.DAILY, AutoBackupFrequency.fromName(null))
        assertEquals(AutoBackupFrequency.DAILY, AutoBackupFrequency.fromName("unknown"))
    }

    @Test
    fun selectedSections_mapsAllFourCategories() {
        val all = AutoBackupConfig(
            includeSettings = true,
            includeSpeedDials = true,
            includeBookmarks = true,
            includePasswords = true
        )
        assertEquals(
            setOf(
                MasterBackupSection.BROWSER,
                MasterBackupSection.SPEED_DIALS,
                MasterBackupSection.BOOKMARKS,
                MasterBackupSection.PASSWORDS
            ),
            AutoBackupManager.selectedSections(all)
        )

        val subset = AutoBackupConfig(
            includeSettings = false,
            includeSpeedDials = true,
            includeBookmarks = false,
            includePasswords = true
        )
        assertEquals(
            setOf(MasterBackupSection.SPEED_DIALS, MasterBackupSection.PASSWORDS),
            AutoBackupManager.selectedSections(subset)
        )

        val none = AutoBackupConfig(
            includeSettings = false,
            includeSpeedDials = false,
            includeBookmarks = false,
            includePasswords = false
        )
        assertTrue(AutoBackupManager.selectedSections(none).isEmpty())
    }

    @Test
    fun shouldRunAutoBackup_blocksWhenDisabledEmptyOrMissingPassphraseForPasswords() {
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
                    includePasswords = false,
                    hasPassphrase = true
                ),
                nowMs = now,
                isAppExit = true
            )
        )

        assertFalse(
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

        assertTrue(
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
    fun shouldRunAutoBackup_enforcesOnExitGapAndScheduleIntervals() {
        val now = 1_700_000_000_000L

        val onExitFirst = AutoBackupConfig(
            enabled = true,
            frequency = AutoBackupFrequency.ON_EXIT,
            hasPassphrase = true,
            lastBackupAtMillis = 0L
        )
        assertTrue(AutoBackupManager.shouldRunAutoBackup(onExitFirst, now, isAppExit = true))
        assertFalse(AutoBackupManager.shouldRunAutoBackup(onExitFirst, now, isAppExit = false))

        val onExitTooSoon = onExitFirst.copy(lastBackupAtMillis = now - 5_000L)
        assertFalse(AutoBackupManager.shouldRunAutoBackup(onExitTooSoon, now, isAppExit = true))

        val onExitReady = onExitFirst.copy(lastBackupAtMillis = now - 15_000L)
        assertTrue(AutoBackupManager.shouldRunAutoBackup(onExitReady, now, isAppExit = true))

        val sixHours = AutoBackupConfig(
            enabled = true,
            frequency = AutoBackupFrequency.EVERY_6_HOURS,
            hasPassphrase = true,
            lastBackupAtMillis = now - (5L * 3_600_000L)
        )
        assertFalse(AutoBackupManager.shouldRunAutoBackup(sixHours, now, isAppExit = false))
        assertTrue(
            AutoBackupManager.shouldRunAutoBackup(
                sixHours.copy(lastBackupAtMillis = now - (6L * 3_600_000L)),
                now,
                isAppExit = false
            )
        )

        val daily = AutoBackupConfig(
            enabled = true,
            frequency = AutoBackupFrequency.DAILY,
            hasPassphrase = true,
            lastBackupAtMillis = now - (23L * 3_600_000L)
        )
        assertFalse(AutoBackupManager.shouldRunAutoBackup(daily, now, isAppExit = true))
        assertTrue(
            AutoBackupManager.shouldRunAutoBackup(
                daily.copy(lastBackupAtMillis = now - (24L * 3_600_000L)),
                now,
                isAppExit = false
            )
        )

        val weekly = AutoBackupConfig(
            enabled = true,
            frequency = AutoBackupFrequency.WEEKLY,
            hasPassphrase = true,
            lastBackupAtMillis = now - (167L * 3_600_000L)
        )
        assertFalse(AutoBackupManager.shouldRunAutoBackup(weekly, now, isAppExit = false))
        assertTrue(
            AutoBackupManager.shouldRunAutoBackup(
                weekly.copy(lastBackupAtMillis = now - (168L * 3_600_000L)),
                now,
                isAppExit = false
            )
        )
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
}
