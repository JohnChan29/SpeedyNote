package com.pdfnote.renderer

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile

class StreamingPdfRenderer private constructor(
    private val fileDescriptor: ParcelFileDescriptor,
    private val nativeHandle: Long
) : Closeable {

    private var isClosed = false

    val pageCount: Int
        get() = if (isClosed) 0 else nativeGetPageCount(nativeHandle)

    suspend fun getPageDimensions(pageIndex: Int): Pair<Int, Int> = withContext(Dispatchers.Default) {
        check(!isClosed) { "Renderer is closed" }
        val dims = nativeGetPageDimensions(nativeHandle, pageIndex)
        if (dims != null && dims.size == 2) dims[0] to dims[1] else 0 to 0
    }

    suspend fun renderPage(
        pageIndex: Int,
        width: Int,
        height: Int
    ): Bitmap = withContext(Dispatchers.Default) {
        check(!isClosed) { "Renderer is closed" }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        nativeRenderPage(nativeHandle, pageIndex, bitmap, width, height)
        bitmap
    }

    suspend fun renderPageTiled(
        pageIndex: Int,
        tileX: Int,
        tileY: Int,
        tileWidth: Int,
        tileHeight: Int,
        outputWidth: Int,
        outputHeight: Int
    ): Bitmap = withContext(Dispatchers.Default) {
        check(!isClosed) { "Renderer is closed" }
        val bitmap = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        nativeRenderPageTiled(nativeHandle, pageIndex, tileX, tileY, tileWidth, tileHeight,
            bitmap, outputWidth, outputHeight)
        bitmap
    }

    suspend fun renderPageLowQuality(pageIndex: Int, width: Int, height: Int): Bitmap =
        withContext(Dispatchers.Default) {
            check(!isClosed) { "Renderer is closed" }
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            nativeRenderPageLowQuality(nativeHandle, pageIndex, bitmap, width, height)
            bitmap
        }

    fun preloadPages(startPage: Int, count: Int) {
        if (!isClosed) nativePreloadPages(nativeHandle, startPage, count)
    }

    fun cancelPreload() {
        if (!isClosed) nativeCancelPreload(nativeHandle)
    }

    fun isPageCached(pageIndex: Int): Boolean {
        return !isClosed && nativeIsPageCached(nativeHandle, pageIndex)
    }

    fun setCacheSize(maxPages: Int) {
        if (!isClosed) nativeSetCacheSize(nativeHandle, maxPages)
    }

    fun getCacheUsed(): Int {
        return if (isClosed) 0 else nativeGetCacheUsed(nativeHandle)
    }

    suspend fun searchText(pageIndex: Int, query: String): List<Rect> = withContext(Dispatchers.Default) {
        if (isClosed) emptyList()
        else nativeSearchText(nativeHandle, pageIndex, query)?.toList() ?: emptyList()
    }

    override fun close() {
        if (!isClosed) {
            isClosed = true
            nativeClose(nativeHandle)
            fileDescriptor.close()
        }
    }

    companion object {
        init {
            System.loadLibrary("pdf_renderer")
        }

        suspend fun open(file: File): StreamingPdfRenderer = withContext(Dispatchers.IO) {
            require(file.exists() && file.canRead()) { "File not accessible: ${file.path}" }
            val fileSize = file.length()
            val raf = RandomAccessFile(file, "r")
            val fd = raf.fd
            val parcelFd = ParcelFileDescriptor.dup(fd)
            raf.close()
            try {
                val handle = nativeOpen(parcelFd.fd, fileSize)
                if (handle == 0L) {
                    parcelFd.close()
                    throw IOException("Failed to open streaming PDF: nativeOpen returned 0")
                }
                StreamingPdfRenderer(parcelFd, handle)
            } catch (e: Exception) {
                try { parcelFd.close() } catch (_: Exception) {}
                throw e
            }
        }

        @JvmStatic private external fun nativeOpen(fd: Int, fileSize: Long): Long
        @JvmStatic private external fun nativeGetPageCount(handle: Long): Int
        @JvmStatic private external fun nativeGetPageDimensions(handle: Long, pageIndex: Int): IntArray
        @JvmStatic private external fun nativeRenderPage(handle: Long, pageIndex: Int, bitmap: Bitmap, width: Int, height: Int)
        @JvmStatic private external fun nativeRenderPageTiled(handle: Long, pageIndex: Int, tileX: Int, tileY: Int, tileWidth: Int, tileHeight: Int, bitmap: Bitmap, outputWidth: Int, outputHeight: Int)
        @JvmStatic private external fun nativeRenderPageLowQuality(handle: Long, pageIndex: Int, bitmap: Bitmap, width: Int, height: Int)
        @JvmStatic private external fun nativePreloadPages(handle: Long, startPage: Int, count: Int)
        @JvmStatic private external fun nativeCancelPreload(handle: Long)
        @JvmStatic private external fun nativeIsPageCached(handle: Long, pageIndex: Int): Boolean
        @JvmStatic private external fun nativeSetCacheSize(handle: Long, maxPages: Int)
        @JvmStatic private external fun nativeGetCacheUsed(handle: Long): Int
        @JvmStatic private external fun nativeSearchText(handle: Long, pageIndex: Int, query: String): Array<Rect>?
        @JvmStatic private external fun nativeClose(handle: Long)
    }
}
