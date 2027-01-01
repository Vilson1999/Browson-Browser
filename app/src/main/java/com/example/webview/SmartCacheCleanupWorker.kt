package com.example.webview

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters

/**
 * Legacy background cleanup worker kept only to cancel previously scheduled jobs.
 * Scheduled auto-clean (24h / 7d / 14d) now runs exclusively while the app is in the foreground.
 */
class SmartCacheCleanupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = Result.success()

    companion object {
        private const val PERIODIC_WORK_NAME = "browson_periodic_cache_cleanup"

        fun schedule(context: Context) {
            cancel(context)
        }

        fun cancel(context: Context) {
            val appCtx = context.applicationContext ?: context
            runCatching {
                WorkManager.getInstance(appCtx).cancelUniqueWork(PERIODIC_WORK_NAME)
            }
        }
    }
}
