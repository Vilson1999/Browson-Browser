package com.example.downloads

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class DownloadNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val action = intent.action ?: return
        val downloadId = intent.getStringExtra(BrowserDownloadManager.EXTRA_DOWNLOAD_ID)?.trim().orEmpty()
        if (downloadId.isEmpty()) return
        BrowserDownloadManager.dispatchNotificationAction(action, downloadId)
    }
}
