package com.example.data.downloads

import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DownloadRepository(private val downloadDao: DownloadDao) {

    val allDownloads: Flow<List<DownloadItem>> = downloadDao.observeAll().map { list ->
        list.map { it.toDownloadItem() }
    }

    suspend fun getAllOnce(): List<DownloadItem> =
        downloadDao.getAllOnce().map { it.toDownloadItem() }

    suspend fun getActiveOnce(): List<DownloadItem> =
        downloadDao.getActiveOnce().map { it.toDownloadItem() }

    suspend fun getWifiQueuedOnce(): List<DownloadItem> =
        downloadDao.getWifiQueuedOnce().map { it.toDownloadItem() }

    suspend fun getById(id: String): DownloadItem? =
        downloadDao.getById(id)?.toDownloadItem()

    suspend fun getBySystemDownloadId(systemId: Long): DownloadItem? =
        downloadDao.getBySystemDownloadId(systemId)?.toDownloadItem()

    suspend fun upsert(item: DownloadItem) {
        downloadDao.upsert(item.toEntity())
    }

    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        isDownloading: Boolean,
        status: DownloadStatus,
        localUri: String? = null,
        errorReason: String? = null
    ) {
        downloadDao.updateProgress(
            id = id,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            speedBytesPerSec = speedBytesPerSec,
            isDownloading = isDownloading,
            status = status.name,
            localUri = localUri,
            errorReason = errorReason
        )
    }

    suspend fun updateSystemDownloadId(
        id: String,
        systemId: Long,
        status: DownloadStatus,
        isDownloading: Boolean
    ) {
        downloadDao.updateSystemDownloadId(
            id = id,
            systemId = systemId,
            status = status.name,
            isDownloading = isDownloading
        )
    }

    suspend fun updateWaitForWifi(id: String, waitForWifi: Boolean) {
        downloadDao.updateWaitForWifi(id, waitForWifi)
    }

    suspend fun updateQueueState(
        id: String,
        status: DownloadStatus,
        isDownloading: Boolean,
        waitForWifi: Boolean,
        systemId: Long,
        errorReason: String? = null
    ) {
        downloadDao.updateQueueState(
            id = id,
            status = status.name,
            isDownloading = isDownloading,
            waitForWifi = waitForWifi,
            systemId = systemId,
            errorReason = errorReason
        )
    }

    suspend fun deleteById(id: String) {
        downloadDao.deleteById(id)
    }

    suspend fun deleteCompleted() {
        downloadDao.deleteCompleted()
    }

    suspend fun deleteAll() {
        downloadDao.deleteAll()
    }
}
