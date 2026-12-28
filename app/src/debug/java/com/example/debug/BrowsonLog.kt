package com.example.debug

import android.util.Log

/**
 * Debug-only logging implementation.
 * Compiled exclusively into the `debug` build variant so release bytecode
 * carries zero logging calls or message formatting overhead.
 */
internal object BrowsonLog {
    inline fun d(tag: String, message: () -> String) {
        Log.d(tag, message())
    }
}
