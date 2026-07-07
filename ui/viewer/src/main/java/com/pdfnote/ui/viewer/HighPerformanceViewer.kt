package com.pdfnote.ui.viewer

import android.content.Context
import android.graphics.Bitmap
import android.util.AttributeSet
import android.widget.FrameLayout
import com.pdfnote.annotations.ToolType

class HighPerformanceViewer @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    val pdfRenderView: PdfRenderView
    val drawingView: NativeDrawingView

    private var isAnnotationMode = false

    init {
        pdfRenderView = PdfRenderView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        drawingView = NativeDrawingView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        addView(pdfRenderView)
        addView(drawingView)
    }

    fun setPdfBitmap(bitmap: Bitmap?) { pdfRenderView.setPdfBitmap(bitmap) }
    fun setPreviewBitmap(bitmap: Bitmap?) { pdfRenderView.setPreviewBitmap(bitmap) }
    fun clearPreview() { pdfRenderView.clearPreview() }
    fun setPageInfo(current: Int, total: Int) { pdfRenderView.setPageInfo(current, total) }

    fun configureDrawing(tool: ToolType, color: Int, strokeWidth: Float, scale: Float, offsetX: Float, offsetY: Float) {
        drawingView.configure(tool, color, strokeWidth, scale, offsetX, offsetY)
    }

    fun setAnnotationMode(enabled: Boolean) {
        isAnnotationMode = enabled
        drawingView.visibility = if (enabled) VISIBLE else INVISIBLE
        drawingView.setAnnotationMode(enabled)
    }

    fun setStrokeCompletedListener(listener: (List<FloatArray>, ToolType, Int, Float) -> Unit) {
        drawingView.setStrokeCompletedListener(listener)
    }

    fun setToolSwitchListener(listener: (ToolType) -> Unit) {
        drawingView.setToolSwitchListener(listener)
    }

    fun setToggleToolbarListener(listener: () -> Unit) {
        drawingView.setToggleToolbarListener(listener)
    }

    fun setOnScaleChangedListener(listener: (Float) -> Unit) {
        pdfRenderView.setOnScaleChangedListener(listener)
    }

    fun clearActiveStroke() { drawingView.clearStrokes() }

    fun getCurrentScale(): Float = pdfRenderView.getScale()
    fun getCurrentOffset(): Pair<Float, Float> = pdfRenderView.getOffsetX() to pdfRenderView.getOffsetY()

    override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (isAnnotationMode && ev.toolType == android.view.MotionEvent.TOOL_TYPE_STYLUS) return true
        return super.onInterceptTouchEvent(ev)
    }
}
