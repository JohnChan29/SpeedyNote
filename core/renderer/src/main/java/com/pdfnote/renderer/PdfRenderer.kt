package com.pdfnote.renderer

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile

class PdfRenderer private constructor(
    private val fileDescriptor: ParcelFileDescriptor,
    private val nativeHandle: Long
) : Closeable {

    private val mutex = Mutex()
    private var isClosed = false

    val pageCount: Int get() = nativeGetPageCount(nativeHandle)

    suspend fun renderPage(pageIndex: Int, width: Int, height: Int, backgroundColor: Int = 0xFFFFFFFF.toInt()): Bitmap = mutex.withLock {
        check(!isClosed) { "PdfRenderer is closed" }
        check(pageIndex in 0 until pageCount) { "Page index $pageIndex out of range [0, $pageCount)" }
        withContext(Dispatchers.Default) {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(backgroundColor)
            nativeRenderPage(nativeHandle, pageIndex, bitmap, width, height)
            bitmap
        }
    }

    suspend fun getPageDimensions(pageIndex: Int): Pair<Int, Int> = mutex.withLock {
        check(!isClosed) { "PdfRenderer is closed" }
        check(pageIndex in 0 until pageCount) { "Page index $pageIndex out of range [0, $pageCount)" }
        withContext(Dispatchers.Default) {
            val dimensions = IntArray(2)
            nativeGetPageDimensions(nativeHandle, pageIndex, dimensions)
            dimensions[0] to dimensions[1]
        }
    }

    override fun close() {
        if (!isClosed) {
            isClosed = true
            nativeClose(nativeHandle)
            fileDescriptor.close()
        }
    }

    companion object {
        init { System.loadLibrary("pdf_renderer") }

        suspend fun open(file: File): PdfRenderer = withContext(Dispatchers.IO) {
            require(file.exists() && file.canRead()) { "File not accessible: ${file.path}" }
            val fd = RandomAccessFile(file, "r").use { it.fd }
            val parcelFd = ParcelFileDescriptor.dup(fd)
            try {
                val handle = nativeOpen(parcelFd.fd)
                if (handle == 0L) {
                    parcelFd.close()
                    throw IOException("Failed to open PDF: nativeOpen returned 0")
                }
                PdfRenderer(parcelFd, handle)
            } catch (e: Exception) {
                try { parcelFd.close() } catch (_: Exception) {}
                throw e
            }
        }

        @JvmStatic private external fun nativeOpen(fd: Int): Long
        @JvmStatic private external fun nativeGetPageCount(handle: Long): Int
        @JvmStatic private external fun nativeRenderPage(handle: Long, pageIndex: Int, bitmap: Bitmap, width: Int, height: Int)
        @JvmStatic private external fun nativeGetPageDimensions(handle: Long, pageIndex: Int, dimensions: IntArray)
        @JvmStatic private external fun nativeClose(handle: Long)
    }
}
