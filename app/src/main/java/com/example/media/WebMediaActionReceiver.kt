package com.example.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class WebMediaActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        WebMediaSessionController.dispatchBroadcastAction(action)
    }
}
