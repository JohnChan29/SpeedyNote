package com.pdfnote.ui.viewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import kotlin.math.abs
import kotlin.math.sqrt

class PdfRenderView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var fullBitmap: Bitmap? = null
    private var previewBitmap: Bitmap? = null
    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f
    private var minScale = 0.3f
    private var maxScale = 8f

    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var lastMidX = 0f
    private var lastMidY = 0f
    private var isDragging = false
    private var isScaling = false
    private var lastSpan = 0f

    private var velocityTracker: VelocityTracker? = null
    private var flingAnimator: android.animation.ValueAnimator? = null

    private var onPageChanged: ((Int) -> Unit)? = null
    private var onScaleChanged: ((Float) -> Unit)? = null

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    fun setPdfBitmap(bitmap: Bitmap?) {
        fullBitmap = bitmap
        invalidate()
    }

    fun setPreviewBitmap(bitmap: Bitmap?) {
        previewBitmap = bitmap
        if (fullBitmap == null) invalidate()
    }

    fun clearPreview() {
        previewBitmap = null
    }

    fun setScaleLimits(min: Float, max: Float) {
        minScale = min
        maxScale = max
    }

    fun setOnPageChangedListener(listener: (Int) -> Unit) { onPageChanged = listener }
    fun setOnScaleChangedListener(listener: (Float) -> Unit) { onScaleChanged = listener }

    fun getScale(): Float = scale
    fun getOffsetX(): Float = offsetX
    fun getOffsetY(): Float = offsetY

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount > 1) {
            isScaling = true
            isDragging = false
            handleScale(event)
            return true
        }

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain()
                velocityTracker?.addMovement(event)
                lastTouchX = event.x
                lastTouchY = event.y
                isDragging = false
                flingAnimator?.cancel()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dx = event.x - lastTouchX
                val dy = event.y - lastTouchY
                if (abs(dx) > 1 || abs(dy) > 1) {
                    isDragging = true
                    offsetX += dx
                    offsetY += dy
                    lastTouchX = event.x
                    lastTouchY = event.y
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                velocityTracker?.addMovement(event)
                velocityTracker?.computeCurrentVelocity(1000)
                val vx = velocityTracker?.xVelocity ?: 0f
                val vy = velocityTracker?.yVelocity ?: 0f
                if (abs(vx) > 300 || abs(vy) > 300) {
                    startFling(vx, vy)
                } else if (!isDragging) {
                    performClick()
                }
                velocityTracker?.recycle()
                velocityTracker = null
                isScaling = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleScale(event: MotionEvent) {
        val dist = sqrt(
            (event.getX(0) - event.getX(1)) * (event.getX(0) - event.getX(1)) +
            (event.getY(0) - event.getY(1)) * (event.getY(0) - event.getY(1))
        )
        if (lastSpan > 0) {
            val factor = dist / lastSpan
            val newScale = (scale * factor).coerceIn(minScale, maxScale)
            val focusX = (event.getX(0) + event.getX(1)) / 2
            val focusY = (event.getY(0) + event.getY(1)) / 2
            offsetX = focusX - (focusX - offsetX) * (newScale / scale)
            offsetY = focusY - (focusY - offsetY) * (newScale / scale)
            scale = newScale
            onScaleChanged?.invoke(scale)
            invalidate()
        }
        lastSpan = dist
    }

    private fun startFling(vx: Float, vy: Float) {
        flingAnimator?.cancel()
        var cvx = vx; var cvy = vy
        var lastTime = SystemClock.uptimeMillis()
        flingAnimator = android.animation.ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 400
            addUpdateListener {
                val now = SystemClock.uptimeMillis()
                val dt = (now - lastTime) / 1000f; lastTime = now
                offsetX += cvx * dt; offsetY += cvy * dt
                cvx *= 0.92f; cvy *= 0.92f
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        val displayBitmap = fullBitmap ?: previewBitmap
        displayBitmap?.let { canvas.drawBitmap(it, 0f, 0f, bitmapPaint) }

        canvas.restore()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        flingAnimator?.cancel()
        velocityTracker?.recycle()
    }
}
