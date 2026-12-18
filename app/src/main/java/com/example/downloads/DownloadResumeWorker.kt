package com.example.downloads

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.BrowserPreferencesStore
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class DownloadResumeWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val wifiOnly = BrowserPreferencesStore.isWifiOnlyDownloadsEnabled(applicationContext)
        if (wifiOnly && !BrowserDownloadManager.isUnmeteredWifiConnected(applicationContext)) {
            return@withContext Result.retry()
        }

        val activeManager = BrowserDownloadManager.activeInstance()
        if (activeManager != null) {
            activeManager.wakeOrResumeWaitingDownloads()
            return@withContext Result.success()
        }

        val dao = BrowsonDatabase.getInstance(applicationContext).downloadDao()
        val repository = DownloadRepository(dao)
        val pendingItems = runCatching { repository.getActiveOnce() }.getOrDefault(emptyList())
        if (pendingItems.isEmpty()) {
            return@withContext Result.success()
        }

        val workerManager = BrowserDownloadManager(
            context = applicationContext,
            repository = repository
        )
        workerManager.setWifiOnlyEnabled(wifiOnly)

        return@withContext try {
            // Allow init -> resumeTrackingIfNeeded() to enqueue active DB downloads.
            delay(600L)
            val deadlineMs = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(15)
            while (!isStopped && System.currentTimeMillis() < deadlineMs) {
                val stillActive = workerManager.activeExecutionCount() > 0 || workerManager.waitingQueueCount() > 0
                if (!stillActive) break
                val wifiLost = BrowserPreferencesStore.isWifiOnlyDownloadsEnabled(applicationContext) &&
                    !BrowserDownloadManager.isUnmeteredWifiConnected(applicationContext)
                if (wifiLost) {
                    return@withContext Result.retry()
                }
                delay(500L)
            }
            if (isStopped) Result.retry() else Result.success()
        } finally {
            workerManager.release()
        }
    }

    companion object {
        const val WORK_NAME = "browson_download_resume_work"

        fun schedule(context: Context, wifiOnly: Boolean) {
            runCatching {
                val appCtx = context.applicationContext ?: context
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(
                        if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
                    )
                    .build()
                val request = OneTimeWorkRequestBuilder<DownloadResumeWorker>()
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(appCtx).enqueueUniqueWork(
                    WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
        }

        fun cancel(context: Context) {
            runCatching {
                val appCtx = context.applicationContext ?: context
                WorkManager.getInstance(appCtx).cancelUniqueWork(WORK_NAME)
            }
        }
    }
}
