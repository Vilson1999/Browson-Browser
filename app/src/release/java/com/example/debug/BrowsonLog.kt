package com.example.debug

/**
 * Release no-op logging stub.
 * Calls inline away completely during compilation before R8 even runs.
 */
internal object BrowsonLog {
    @Suppress("UNUSED_PARAMETER")
    inline fun d(tag: String, message: () -> String) = Unit
}
