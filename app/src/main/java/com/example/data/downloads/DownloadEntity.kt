package com.example.data.downloads

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.DownloadItem
import com.example.model.DownloadStatus

@Entity(
    tableName = "downloads",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["systemDownloadId"])
    ]
)
data class DownloadEntity(
    @PrimaryKey
    val id: String,
    val fileName: String,
    val url: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val speedBytesPerSec: Long,
    val isDownloading: Boolean,
    val extension: String,
    val timestamp: Long,
    val systemDownloadId: Long,
    val localUri: String?,
    val mimeType: String,
    val status: String,
    val errorReason: String?,
    val userAgent: String = "",
    val referer: String? = null,
    val directoryType: String? = null,
    val treeUri: String? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val lastPhase: String? = null,
    val failureCategory: String? = null,
    val recoveryHint: String? = null
) {
    fun toDownloadItem(): DownloadItem {
        val parsedStatus = runCatching { DownloadStatus.valueOf(status) }
            .getOrDefault(DownloadStatus.PAUSED)
        return DownloadItem(
            id = id,
            fileName = fileName,
            url = url,
            totalBytes = totalBytes,
            downloadedBytes = downloadedBytes,
            speedBytesPerSec = speedBytesPerSec,
            isDownloading = isDownloading,
            extension = extension,
            timestamp = timestamp,
            systemDownloadId = systemDownloadId,
            localUri = localUri,
            mimeType = mimeType,
            status = parsedStatus,
            errorReason = errorReason,
            userAgent = userAgent,
            referer = referer,
            directoryType = directoryType,
            treeUri = treeUri,
            etag = etag,
            lastModified = lastModified,
            lastPhase = lastPhase,
            failureCategory = failureCategory,
            recoveryHint = recoveryHint
        )
    }
}

fun DownloadItem.toEntity(): DownloadEntity = DownloadEntity(
    id = id,
    fileName = fileName,
    url = url,
    totalBytes = totalBytes,
    downloadedBytes = downloadedBytes,
    speedBytesPerSec = speedBytesPerSec,
    isDownloading = isDownloading,
    extension = extension,
    timestamp = timestamp,
    systemDownloadId = systemDownloadId,
    localUri = localUri,
    mimeType = mimeType,
    status = status.name,
    errorReason = errorReason,
    userAgent = userAgent,
    referer = referer,
    directoryType = directoryType,
    treeUri = treeUri,
    etag = etag,
    lastModified = lastModified,
    lastPhase = lastPhase,
    failureCategory = failureCategory,
    recoveryHint = recoveryHint
)
