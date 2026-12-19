package com.example.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.bookmarks.BookmarkRepository
import com.example.data.history.BrowsonDatabase
import com.example.dns.CustomDnsStore
import com.example.network.SearchSettingsStore
import com.example.ui.BrowserUiState
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        BrowserPreferencesStore.init(ctx)
        SiteSettingsStore.init(ctx)
        CustomDnsStore.init(ctx)
        SearchSettingsStore.init(ctx)
        SavedLoginStore.init(ctx)
        AutoBackupManager.init(ctx)

        val config = AutoBackupManager.loadConfig()
        if (!config.enabled) return Result.success()

        val db = BrowsonDatabase.getInstance(ctx)
        val bmRepo = BookmarkRepository(db.bookmarkDao())
        val loadedBookmarks = runCatching { bmRepo.allBookmarks.first() }.getOrDefault(emptyList())
        val loadedFolders = runCatching { bmRepo.allFolders.first() }.getOrDefault(emptyList())

        val snapshotState = BrowserPreferencesStore.applyToState(
            BrowserUiState(
                bookmarks = loadedBookmarks,
                bookmarkFolders = loadedFolders
            )
        )

        val outcome = AutoBackupManager.runAutoBackupNow(
            context = ctx,
            uiState = snapshotState,
            savedLogins = SavedLoginStore.getAllLogins(),
            neverSaveDomains = SavedLoginStore.getNeverSaveDomains(),
            configOverride = config
        )
        return if (outcome.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "browson_periodic_auto_backup"

        fun scheduleOrCancel(context: Context, config: AutoBackupConfig) {
            val appCtx = context.applicationContext ?: context
            runCatching {
                val wm = WorkManager.getInstance(appCtx)
                val hours = config.frequency.intervalHours
                if (!config.enabled || hours == null) {
                    wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                    return@runCatching
                }
                val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(hours, TimeUnit.HOURS)
                    .setInitialDelay(hours, TimeUnit.HOURS)
                    .build()
                wm.enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            }
        }
    }
}
