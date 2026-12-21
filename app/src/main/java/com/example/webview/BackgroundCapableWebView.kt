package com.example.webview

import android.content.Context
import android.view.View
import android.webkit.WebView

/**
 * WebView subclass that keeps Chromium's internal window visibility at [View.VISIBLE]
 * while background media playback is actively allowed for the tab, preventing Chromium
 * from auto-pausing HTML5 audio/video when the screen locks or the tab moves off-screen.
 */
class BackgroundCapableWebView(context: Context) : WebView(context) {

    @Volatile
    var keepVisibleForBackgroundMedia: Boolean = false
        private set

    @Volatile
    private var lastRealWindowVisibility: Int = View.VISIBLE

    override fun onWindowVisibilityChanged(visibility: Int) {
        lastRealWindowVisibility = visibility
        if (keepVisibleForBackgroundMedia && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    fun updateKeepVisibleForBackgroundMedia(keepVisible: Boolean) {
        if (keepVisibleForBackgroundMedia == keepVisible) return
        keepVisibleForBackgroundMedia = keepVisible
        if (!isAttachedToWindow) return
        val realVis = lastRealWindowVisibility
        if (realVis == View.VISIBLE) return
        runCatching {
            if (keepVisible) {
                super.onWindowVisibilityChanged(View.VISIBLE)
            } else {
                super.onWindowVisibilityChanged(realVis)
            }
        }
    }
}
