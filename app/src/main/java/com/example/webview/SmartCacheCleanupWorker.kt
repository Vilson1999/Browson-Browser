package com.example.webview

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.BrowserPreferencesStore
import com.example.data.SessionRestoreMode
import com.example.ui.BrowserUiState
import java.util.concurrent.TimeUnit

class SmartCacheCleanupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        BrowserPreferencesStore.init(ctx)
        val snapshotState = BrowserPreferencesStore.applyToState(BrowserUiState())
        val activeNormalTabIds = snapshotState.tabs
            .filter { !it.isIncognito && !it.isHome && it.url.isNotBlank() }
            .map { it.id }
            .toSet()
        val retainSmart = snapshotState.sessionRestoreMode != SessionRestoreMode.START_CLEAN_HOME
        runCatching {
            SmartCacheManager.runScheduledCleanupIfDue(
                context = ctx,
                activeNormalTabIds = activeNormalTabIds,
                retainActiveSmartCache = retainSmart,
                smartCacheEnabled = snapshotState.smartCacheEnabled
            )
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "browson_periodic_cache_cleanup"

        fun schedule(context: Context) {
            val appCtx = context.applicationContext ?: context
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()
                val request = PeriodicWorkRequestBuilder<SmartCacheCleanupWorker>(24L, TimeUnit.HOURS)
                    .setInitialDelay(24L, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }
        }
    }
}
