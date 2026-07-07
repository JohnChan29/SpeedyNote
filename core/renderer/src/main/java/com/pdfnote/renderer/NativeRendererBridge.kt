package com.pdfnote.renderer

import android.view.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class NativeRendererBridge {

    private var isInitialized = false

    fun init(surface: Surface): Boolean {
        isInitialized = nativeInit(surface)
        return isInitialized
    }

    fun resize(width: Int, height: Int) {
        if (isInitialized) nativeResize(width, height)
    }

    fun drawFrame() {
        if (isInitialized) nativeDrawFrame()
    }

    fun beginStroke(toolType: Int, color: Int, strokeWidth: Float) {
        if (isInitialized) nativeBeginStroke(toolType, color, strokeWidth)
    }

    fun addStrokePoint(x: Float, y: Float, pressure: Float, timestamp: Float) {
        if (isInitialized) nativeAddStrokePoint(x, y, pressure, timestamp)
    }

    fun endStroke() {
        if (isInitialized) nativeEndStroke()
    }

    fun cancelStroke() {
        if (isInitialized) nativeCancelStroke()
    }

    fun setTransform(scale: Float, offsetX: Float, offsetY: Float) {
        if (isInitialized) nativeSetTransform(scale, offsetX, offsetY)
    }

    fun setAnnotationMode(enabled: Boolean) {
        if (isInitialized) nativeSetAnnotationMode(enabled)
    }

    fun setHoverPosition(x: Float, y: Float, active: Boolean) {
        if (isInitialized) nativeSetHoverPosition(x, y, active)
    }

    fun setToolType(toolType: Int) {
        if (isInitialized) nativeSetToolType(toolType)
    }

    fun setStrokeColor(color: Int) {
        if (isInitialized) nativeSetStrokeColor(color)
    }

    fun setStrokeWidth(width: Float) {
        if (isInitialized) nativeSetStrokeWidth(width)
    }

    fun clearStrokes() {
        if (isInitialized) nativeClearStrokes()
    }

    fun getStrokePointCount(): Int {
        return if (isInitialized) nativeGetStrokePointCount() else 0
    }

    fun getLastFrameTimeMs(): Float {
        return if (isInitialized) nativeGetLastFrameTimeMs() else 0f
    }

    fun destroy() {
        if (isInitialized) {
            nativeDestroy()
            isInitialized = false
        }
    }

    companion object {
        init {
            System.loadLibrary("pdf_renderer")
        }

        @JvmStatic private external fun nativeInit(surface: Surface): Boolean
        @JvmStatic private external fun nativeResize(width: Int, height: Int)
        @JvmStatic private external fun nativeDrawFrame()
        @JvmStatic private external fun nativeBeginStroke(toolType: Int, color: Int, strokeWidth: Float)
        @JvmStatic private external fun nativeAddStrokePoint(x: Float, y: Float, pressure: Float, timestamp: Float)
        @JvmStatic private external fun nativeEndStroke()
        @JvmStatic private external fun nativeCancelStroke()
        @JvmStatic private external fun nativeSetTransform(scale: Float, offsetX: Float, offsetY: Float)
        @JvmStatic private external fun nativeSetAnnotationMode(enabled: Boolean)
        @JvmStatic private external fun nativeSetHoverPosition(x: Float, y: Float, active: Boolean)
        @JvmStatic private external fun nativeSetToolType(toolType: Int)
        @JvmStatic private external fun nativeSetStrokeColor(color: Int)
        @JvmStatic private external fun nativeSetStrokeWidth(width: Float)
        @JvmStatic private external fun nativeClearStrokes()
        @JvmStatic private external fun nativeGetStrokePointCount(): Int
        @JvmStatic private external fun nativeGetLastFrameTimeMs(): Float
        @JvmStatic private external fun nativeDestroy()
    }
}
