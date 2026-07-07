package com.pdfnote.ui.viewer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import com.pdfnote.annotations.Point
import com.pdfnote.annotations.ToolType
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.sqrt

class DrawingView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var currentTool = ToolType.PEN
    private var currentColor = Color.BLACK
    private var currentStrokeWidth = 3f
    private var currentScale = 1f
    private var panOffsetX = 0f
    private var panOffsetY = 0f

    private val penPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.BLACK
    }

    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.YELLOW
    }

    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }

    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.GRAY
    }

    private val completedStrokes = CopyOnWriteArrayList<StrokeData>()
    private val activePoints = ArrayList<Point>(256)
    private val pointPool = object {
        private val pool = ArrayList<Point>(512)
        fun obtain(x: Float, y: Float, pressure: Float): Point {
            return if (pool.isNotEmpty()) pool.removeAt(pool.size - 1).copy(x = x, y = y, pressure = pressure)
            else Point(x, y, pressure)
        }
        fun recycle(point: Point) { if (pool.size < 1024) pool.add(point) }
        fun recycleAll(points: List<Point>) { points.forEach { recycle(it) } }
    }

    private var hoverX = -1f
    private var hoverY = -1f
    private var isHovering = false
    private val isDrawing = AtomicBoolean(false)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (isDrawing.get()) {
                invalidate()
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }

    private var onStrokeCompleted: ((List<Point>, ToolType, Int, Float) -> Unit)? = null
    private var onToolSwitchRequested: ((ToolType) -> Unit)? = null
    private var onToggleToolbar: (() -> Unit)? = null
    private var buttonPressCount = 0
    private var lastButtonPressTime = 0L

    fun setStrokeCompletedListener(listener: (List<Point>, ToolType, Int, Float) -> Unit) {
        onStrokeCompleted = listener
    }

    fun setToolSwitchListener(listener: (ToolType) -> Unit) {
        onToolSwitchRequested = listener
    }

    fun setToggleToolbarListener(listener: () -> Unit) {
        onToggleToolbar = listener
    }

    fun configure(tool: ToolType, color: Int, strokeWidth: Float, scale: Float, offsetX: Float, offsetY: Float) {
        currentTool = tool
        currentColor = color
        currentStrokeWidth = strokeWidth
        currentScale = scale
        panOffsetX = offsetX
        panOffsetY = offsetY

        penPaint.color = color
        penPaint.strokeWidth = strokeWidth

        highlightPaint.color = color
        highlightPaint.alpha = 80

        eraserPaint.strokeWidth = strokeWidth * 3
    }

    fun setCompletedStrokes(strokes: List<StrokeData>) {
        completedStrokes.clear()
        completedStrokes.addAll(strokes)
        invalidate()
    }

    fun clearActiveStroke() {
        activePoints.forEach { pointPool.recycle(it) }
        activePoints.clear()
        isDrawing.set(false)
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val toolType = event.getToolType(0)

        if (toolType == MotionEvent.TOOL_TYPE_STYLUS) {
            return handleStylusEvent(event)
        }

        if (toolType == MotionEvent.TOOL_TYPE_FINGER) {
            if (isDrawing.get()) return false
            return super.onTouchEvent(event)
        }

        return super.onTouchEvent(event)
    }

    private fun handleStylusEvent(event: MotionEvent): Boolean {
        val x = (event.x - panOffsetX) / currentScale
        val y = (event.y - panOffsetY) / currentScale
        val pressure = event.pressure.coerceIn(0.05f, 1.0f)

        return when (event.action) {
            MotionEvent.ACTION_DOWN -> handleStylusDown(x, y, pressure)
            MotionEvent.ACTION_MOVE -> handleStylusMove(x, y, pressure)
            MotionEvent.ACTION_UP -> handleStylusUp(x, y, pressure)
            MotionEvent.ACTION_HOVER_ENTER -> { isHovering = true; hoverX = x; hoverY = y; invalidate(); true }
            MotionEvent.ACTION_HOVER_MOVE -> { hoverX = x; hoverY = y; invalidate(); true }
            MotionEvent.ACTION_HOVER_EXIT -> { isHovering = false; invalidate(); true }
            MotionEvent.ACTION_BUTTON_PRESS -> handleStylusButton(event)
            else -> false
        }
    }

    private fun handleStylusDown(x: Float, y: Float, pressure: Float): Boolean {
        isDrawing.set(true)
        activePoints.add(pointPool.obtain(x, y, pressure))
        Choreographer.getInstance().postFrameCallback(frameCallback)
        return true
    }

    private fun handleStylusMove(x: Float, y: Float, pressure: Float): Boolean {
        if (!isDrawing.get()) return false
        activePoints.add(pointPool.obtain(x, y, pressure))
        invalidate()
        return true
    }

    private fun handleStylusUp(x: Float, y: Float, pressure: Float): Boolean {
        if (!isDrawing.get()) return false
        activePoints.add(pointPool.obtain(x, y, pressure))
        if (activePoints.size >= 2) {
            val strokeData = StrokeData(ArrayList(activePoints), currentTool, currentColor, currentStrokeWidth, 0)
            completedStrokes.add(strokeData)
            onStrokeCompleted?.invoke(activePoints.toList(), currentTool, 0, currentStrokeWidth)
        }
        activePoints.forEach { pointPool.recycle(it) }
        activePoints.clear()
        isDrawing.set(false)
        invalidate()
        return true
    }

    private fun handleStylusButton(event: MotionEvent): Boolean {
        val now = System.currentTimeMillis()
        val toolCycle = listOf(ToolType.PEN, ToolType.HIGHLIGHTER, ToolType.ERASER, ToolType.TEXT)

        // Triple-click detection
        if (now - lastButtonPressTime < TRIPLE_CLICK_THRESHOLD_MS) {
            buttonPressCount++
        } else {
            buttonPressCount = 1
        }
        lastButtonPressTime = now

        if (buttonPressCount >= 3) {
            buttonPressCount = 0
            onToggleToolbar?.invoke()
            return true
        }

        when (event.buttonState) {
            MotionEvent.BUTTON_STYLUS_PRIMARY -> {
                val nextIdx = (toolCycle.indexOf(currentTool) + 1) % toolCycle.size
                onToolSwitchRequested?.invoke(toolCycle[nextIdx])
                return true
            }
            MotionEvent.BUTTON_STYLUS_SECONDARY -> {
                val prevIdx = (toolCycle.indexOf(currentTool) - 1 + toolCycle.size) % toolCycle.size
                onToolSwitchRequested?.invoke(toolCycle[prevIdx])
                return true
            }
            MotionEvent.BUTTON_STYLUS_ERASER -> {
                onToggleToolbar?.invoke()
                return true
            }
        }
        return false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        canvas.save()
        canvas.translate(panOffsetX, panOffsetY)
        canvas.scale(currentScale, currentScale)

        for (stroke in completedStrokes) {
            drawStroke(canvas, stroke.points, stroke.toolType, stroke.color, stroke.strokeWidth)
        }

        if (activePoints.size >= 2) {
            drawStroke(canvas, activePoints, currentTool, currentColor, currentStrokeWidth)
        }

        if (isHovering && isDrawing.get()) {
            cursorPaint.color = currentColor
            cursorPaint.alpha = 128
            canvas.drawCircle(hoverX, hoverY, currentStrokeWidth * 1.5f, cursorPaint)
        }

        canvas.restore()
    }

    private fun drawStroke(canvas: Canvas, points: List<Point>, tool: ToolType, color: Int, width: Float) {
        if (points.size < 2) return

        when (tool) {
            ToolType.PEN -> {
                penPaint.color = color
                penPaint.strokeWidth = width

                for (i in 1 until points.size) {
                    val prev = points[i - 1]
                    val curr = points[i]
                    val pressure = curr.pressure
                    val dynamicWidth = width * (0.3f + 0.7f * pressure)
                    val alpha = (100 + 155 * pressure).toInt()

                    penPaint.alpha = alpha
                    penPaint.strokeWidth = dynamicWidth
                    canvas.drawLine(prev.x, prev.y, curr.x, curr.y, penPaint)
                }

                if (points.size >= 3) {
                    val smoothPath = buildSmoothPath(points)
                    penPaint.alpha = 180
                    penPaint.strokeWidth = width * 0.4f
                    canvas.drawPath(smoothPath, penPaint)
                }
            }

            ToolType.HIGHLIGHTER -> {
                highlightPaint.color = color
                highlightPaint.alpha = 80
                highlightPaint.strokeWidth = width * 3

                for (i in 1 until points.size) {
                    val prev = points[i - 1]
                    val curr = points[i]
                    canvas.drawLine(prev.x, prev.y, curr.x, curr.y, highlightPaint)
                }
            }

            ToolType.ERASER -> {
                eraserPaint.strokeWidth = width * 3

                for (i in 1 until points.size) {
                    val prev = points[i - 1]
                    val curr = points[i]
                    canvas.drawLine(prev.x, prev.y, curr.x, curr.y, eraserPaint)
                }

                val last = points.last()
                cursorPaint.color = Color.GRAY
                cursorPaint.alpha = 150
                canvas.drawCircle(last.x, last.y, width * 1.5f, cursorPaint)
            }

            else -> {}
        }
    }

    private fun buildSmoothPath(points: List<Point>): Path {
        val path = Path()
        if (points.isEmpty()) return path

        path.moveTo(points[0].x, points[0].y)

        for (i in 1 until points.size - 1) {
            val curr = points[i]
            val next = points[i + 1]
            val midX = (curr.x + next.x) / 2f
            val midY = (curr.y + next.y) / 2f
            path.quadTo(curr.x, curr.y, midX, midY)
        }

        val last = points.last()
        path.lineTo(last.x, last.y)

        return path
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        activePoints.forEach { pointPool.recycle(it) }
        activePoints.clear()
    }

    companion object {
        private const val TRIPLE_CLICK_THRESHOLD_MS = 600L
    }
}

data class StrokeData(
    val points: List<Point>,
    val toolType: ToolType,
    val color: Int,
    val strokeWidth: Float,
    val pageIndex: Int
)
