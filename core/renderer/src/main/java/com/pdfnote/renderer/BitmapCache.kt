package com.pdfnote.renderer

import android.graphics.Bitmap
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable

class BitmapCache(maxSize: Int = 20 * 1024 * 1024) : Closeable {
    private val cache = object : LruCache<String, Bitmap>(maxSize) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
            if (evicted && newValue == null) oldValue.recycle()
        }
    }
    private val mutex = Mutex()

    private fun key(pageIndex: Int, width: Int, height: Int) = "${pageIndex}_${width}_${height}"

    suspend fun get(pageIndex: Int, width: Int, height: Int, renderer: PdfRenderer): Bitmap = mutex.withLock {
        val k = key(pageIndex, width, height)
        cache.get(k) ?: renderer.renderPage(pageIndex, width, height).also { cache.put(k, it) }
    }

    suspend fun invalidateAll() = mutex.withLock { cache.evictAll() }

    override fun close() { cache.evictAll() }
}
