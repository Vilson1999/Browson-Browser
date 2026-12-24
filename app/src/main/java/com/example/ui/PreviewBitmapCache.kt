package com.example.ui

import android.graphics.Bitmap

internal class PreviewBitmapCache(
    private val maxBytes: Int = 12 * 1024 * 1024
) {
    private data class Entry(
        val tabId: String,
        val bitmap: Bitmap,
        val byteSize: Int
    )

    private val entries = LinkedHashMap<String, Entry>(32, 0.75f, true)
    private var totalBytes: Int = 0

    @Synchronized
    fun get(tabId: String, urlKey: String): Bitmap? {
        val compositeKey = "$tabId|$urlKey"
        val entry = entries[compositeKey] ?: return null
        if (entry.bitmap.isRecycled) {
            entries.remove(compositeKey)
            totalBytes = (totalBytes - entry.byteSize).coerceAtLeast(0)
            return null
        }
        return entry.bitmap
    }

    @Synchronized
    fun put(tabId: String, urlKey: String, bitmap: Bitmap): Bitmap? {
        if (bitmap.isRecycled) return null
        val compositeKey = "$tabId|$urlKey"
        val size = estimateBytes(bitmap)
        val replaced = entries.remove(compositeKey)?.also { old ->
            totalBytes = (totalBytes - old.byteSize).coerceAtLeast(0)
        }?.bitmap
        if (size <= maxBytes) {
            entries[compositeKey] = Entry(tabId = tabId, bitmap = bitmap, byteSize = size)
            totalBytes += size
        }
        trimToMaxBytesLocked(maxBytes)
        return replaced?.takeIf { it !== bitmap && !it.isRecycled }
    }

    @Synchronized
    fun retainTabs(allowedTabIds: Set<String>) {
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            if (item.value.tabId !in allowedTabIds) {
                totalBytes = (totalBytes - item.value.byteSize).coerceAtLeast(0)
                iterator.remove()
            }
        }
    }

    @Synchronized
    fun removeTab(tabId: String) {
        if (tabId.isBlank()) return
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            if (item.value.tabId == tabId) {
                totalBytes = (totalBytes - item.value.byteSize).coerceAtLeast(0)
                iterator.remove()
            }
        }
    }

    @Synchronized
    fun trimToMaxBytes(targetBytes: Int) {
        trimToMaxBytesLocked(targetBytes.coerceAtLeast(0))
    }

    @Synchronized
    fun clear() {
        entries.clear()
        totalBytes = 0
    }

    @Synchronized
    fun currentByteCount(): Int = totalBytes

    private fun trimToMaxBytesLocked(limit: Int) {
        val iterator = entries.entries.iterator()
        while (totalBytes > limit && iterator.hasNext()) {
            val eldest = iterator.next()
            totalBytes = (totalBytes - eldest.value.byteSize).coerceAtLeast(0)
            iterator.remove()
        }
    }

    private fun estimateBytes(bitmap: Bitmap): Int {
        val bytes = runCatching { bitmap.allocationByteCount }
            .getOrElse { bitmap.byteCount }
        return bytes.coerceAtLeast(1)
    }
}
