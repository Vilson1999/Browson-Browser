package com.example.webview

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.webkit.WebView
import com.example.ui.components.applyIncognitoImeFlag

/**
 * WebView subclass that keeps Chromium's internal window visibility at [View.VISIBLE]
 * while background media playback is actively allowed for the tab, preventing Chromium
 * from auto-pausing HTML5 audio/video when the screen locks or the tab moves off-screen.
 * Also applies [EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING] while [isIncognitoImeMode] is true,
 * tunes overlay scrollbars and overscroll behavior for smooth rendering, and dispatches
 * hardware keyboard browser shortcuts when attached.
 */
class BackgroundCapableWebView(context: Context) : WebView(context) {

    @Volatile
    var keepVisibleForBackgroundMedia: Boolean = false
        private set

    @Volatile
    var isIncognitoImeMode: Boolean = false

    @Volatile
    var onBrowserKeyShortcut: ((KeyEvent) -> Boolean)? = null

    @Volatile
    private var lastRealWindowVisibility: Int = View.VISIBLE

    init {
        runCatching {
            isFocusable = true
            isFocusableInTouchMode = true
            scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
            overScrollMode = View.OVER_SCROLL_NEVER
        }
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val inputConnection = super.onCreateInputConnection(outAttrs)
        applyIncognitoImeFlag(outAttrs, isIncognitoImeMode)
        return inputConnection
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val handler = onBrowserKeyShortcut
            if (handler != null && isBrowserShortcutEvent(event)) {
                if (handler(event)) {
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        lastRealWindowVisibility = visibility
        if (keepVisibleForBackgroundMedia && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    fun setPullToRefreshOverScrollMode(pullToRefreshEnabled: Boolean) {
        val desired = if (pullToRefreshEnabled) {
            View.OVER_SCROLL_NEVER
        } else {
            View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        if (overScrollMode != desired) {
            runCatching { overScrollMode = desired }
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

    fun safeScrollToEdge(top: Boolean, smooth: Boolean = true) {
        runCatching {
            if (smooth) {
                val script = if (top) {
                    "window.scrollTo({top:0,behavior:'smooth'})"
                } else {
                    "window.scrollTo({top:Math.max(document.documentElement.scrollHeight,document.body?document.body.scrollHeight:0),behavior:'smooth'})"
                }
                evaluateJavascript(script, null)
            } else {
                if (top) {
                    scrollTo(0, 0)
                } else {
                    pageDown(true)
                }
            }
        }
    }

    fun safeScrollByPage(down: Boolean) {
        runCatching {
            if (down) pageDown(false) else pageUp(false)
        }
    }

    companion object {
        internal fun isBrowserShortcutEvent(event: KeyEvent): Boolean {
            val ctrlOrMeta = event.isCtrlPressed || event.isMetaPressed
            val alt = event.isAltPressed
            return when (event.keyCode) {
                KeyEvent.KEYCODE_R,
                KeyEvent.KEYCODE_F,
                KeyEvent.KEYCODE_L,
                KeyEvent.KEYCODE_PLUS,
                KeyEvent.KEYCODE_EQUALS,
                KeyEvent.KEYCODE_NUMPAD_ADD,
                KeyEvent.KEYCODE_MINUS,
                KeyEvent.KEYCODE_NUMPAD_SUBTRACT,
                KeyEvent.KEYCODE_0,
                KeyEvent.KEYCODE_NUMPAD_0 -> ctrlOrMeta
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT -> alt
                KeyEvent.KEYCODE_FORWARD,
                KeyEvent.KEYCODE_REFRESH,
                KeyEvent.KEYCODE_ESCAPE -> true
                else -> false
            }
        }
    }
}
