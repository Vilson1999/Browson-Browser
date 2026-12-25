package com.example.downloads

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import com.example.model.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DownloadNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val action = intent.action ?: return
        val downloadId = intent.getStringExtra(BrowserDownloadManager.EXTRA_DOWNLOAD_ID)?.trim().orEmpty()
        if (downloadId.isEmpty()) return

        if (BrowserDownloadManager.dispatchNotificationAction(action, downloadId)) {
            return
        }

        val appCtx = context.applicationContext ?: context
        val pendingResult = runCatching { goAsync() }.getOrNull()
        val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
        CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler).launch {
            try {
                val dao = BrowsonDatabase.getInstance(appCtx).downloadDao()
                val repo = DownloadRepository(dao)
                val existing = repo.getById(downloadId) ?: return@launch
                when (action) {
                    BrowserDownloadManager.ACTION_NOTIFICATION_PAUSE -> {
                        if (!existing.isCompleted) {
                            repo.updateProgress(
                                id = downloadId,
                                downloadedBytes = existing.downloadedBytes,
                                totalBytes = existing.totalBytes,
                                speedBytesPerSec = 0L,
                                isDownloading = false,
                                status = DownloadStatus.PAUSED,
                                localUri = existing.localUri,
                                errorReason = null
                            )
                        }
                        runCatching {
                            NotificationManagerCompat.from(appCtx)
                                .cancel(BrowserDownloadManager.progressNotificationId(downloadId))
                        }
                    }
                    BrowserDownloadManager.ACTION_NOTIFICATION_CANCEL -> {
                        repo.deleteById(downloadId)
                        runCatching {
                            NotificationManagerCompat.from(appCtx)
                                .cancel(BrowserDownloadManager.progressNotificationId(downloadId))
                            NotificationManagerCompat.from(appCtx)
                                .cancel(BrowserDownloadManager.completionNotificationId(downloadId))
                        }
                    }
                }
                val remainingActive = repo.getActiveOnce()
                if (remainingActive.isEmpty()) {
                    DownloadForegroundService.stop(appCtx)
                    DownloadResumeWorker.cancel(appCtx)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Ignore background teardown errors from invalidated DB/receiver state.
            } finally {
                runCatching { pendingResult?.finish() }
            }
        }
    }
}
