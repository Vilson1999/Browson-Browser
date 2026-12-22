package com.example.webview

import android.content.Context
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.webkit.WebView
import com.example.ui.components.applyIncognitoImeFlag

/**
 * WebView subclass that keeps Chromium's internal window visibility at [View.VISIBLE]
 * while background media playback is actively allowed for the tab, preventing Chromium
 * from auto-pausing HTML5 audio/video when the screen locks or the tab moves off-screen.
 * Also applies [EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING] while [isIncognitoImeMode] is true.
 */
class BackgroundCapableWebView(context: Context) : WebView(context) {

    @Volatile
    var keepVisibleForBackgroundMedia: Boolean = false
        private set

    @Volatile
    var isIncognitoImeMode: Boolean = false

    @Volatile
    private var lastRealWindowVisibility: Int = View.VISIBLE

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val inputConnection = super.onCreateInputConnection(outAttrs)
        applyIncognitoImeFlag(outAttrs, isIncognitoImeMode)
        return inputConnection
    }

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
