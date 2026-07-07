package com.pdfnote.ui.viewer

import android.content.Context
import android.graphics.PixelFormat
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.pdfnote.annotations.ToolType
import com.pdfnote.renderer.NativeRendererBridge

class NativeDrawingView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : SurfaceView(context, attrs, defStyleAttr), SurfaceHolder.Callback {

    private val renderer = NativeRendererBridge()
    private var renderThread: RenderThread? = null
    private var isDrawing = false

    private var currentTool = ToolType.PEN
    private var currentColor = 0xFF000000.toInt()
    private var currentStrokeWidth = 3f
    private var currentScale = 1f
    private var panOffsetX = 0f
    private var panOffsetY = 0f

    private var onStrokeCompleted: ((List<FloatArray>, ToolType, Int, Float) -> Unit)? = null
    private var onToolSwitchRequested: ((ToolType) -> Unit)? = null
    private var onToggleToolbar: (() -> Unit)? = null

    private var buttonPressCount = 0
    private var lastButtonPressTime = 0L

    private val activePoints = mutableListOf<FloatArray>()

    init {
        holder.addCallback(this)
        setZOrderOnTop(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
    }

    fun setStrokeCompletedListener(listener: (List<FloatArray>, ToolType, Int, Float) -> Unit) {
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

        renderer.setStrokeColor(color)
        renderer.setStrokeWidth(strokeWidth)
        renderer.setToolType(tool.ordinal)
        renderer.setTransform(scale, offsetX, offsetY)
    }

    fun setAnnotationMode(enabled: Boolean) {
        renderer.setAnnotationMode(enabled)
    }

    fun clearStrokes() {
        renderer.clearStrokes()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        renderer.init(holder.surface)
        renderThread = RenderThread().also { it.start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        renderer.resize(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        renderThread?.requestStop()
        renderThread?.join(1000)
        renderThread = null
        renderer.destroy()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val toolType = event.getToolType(0)

        if (toolType == MotionEvent.TOOL_TYPE_STYLUS) {
            return handleStylusEvent(event)
        }

        if (toolType == MotionEvent.TOOL_TYPE_FINGER) {
            if (isDrawing) return false
            return super.onTouchEvent(event)
        }

        return super.onTouchEvent(event)
    }

    private fun handleStylusEvent(event: MotionEvent): Boolean {
        val x = (event.x - panOffsetX) / currentScale
        val y = (event.y - panOffsetY) / currentScale
        val pressure = event.pressure.coerceIn(0.05f, 1.0f)
        val timestamp = event.eventTime.toFloat()

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                isDrawing = true
                renderer.beginStroke(currentTool.ordinal, currentColor, currentStrokeWidth)
                renderer.addStrokePoint(x, y, pressure, timestamp)
                activePoints.clear()
                activePoints.add(floatArrayOf(x, y, pressure))
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isDrawing) return false
                renderer.addStrokePoint(x, y, pressure, timestamp)
                activePoints.add(floatArrayOf(x, y, pressure))
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (!isDrawing) return false
                renderer.addStrokePoint(x, y, pressure, timestamp)
                renderer.endStroke()
                activePoints.add(floatArrayOf(x, y, pressure))

                if (activePoints.size >= 2) {
                    onStrokeCompleted?.invoke(activePoints.toList(), currentTool, 0, currentStrokeWidth)
                }

                activePoints.clear()
                isDrawing = false
                return true
            }

            MotionEvent.ACTION_HOVER_ENTER -> {
                renderer.setHoverPosition(x, y, true)
                return true
            }

            MotionEvent.ACTION_HOVER_MOVE -> {
                renderer.setHoverPosition(x, y, true)
                return true
            }

            MotionEvent.ACTION_HOVER_EXIT -> {
                renderer.setHoverPosition(x, y, false)
                return true
            }

            MotionEvent.ACTION_BUTTON_PRESS -> {
                val now = System.currentTimeMillis()
                val buttonState = event.buttonState

                // Triple-click: 3次连按 within 600ms → toggle toolbar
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

                // Single press: tool switch
                val toolCycle = listOf(ToolType.PEN, ToolType.HIGHLIGHTER, ToolType.ERASER, ToolType.TEXT)
                when (buttonState) {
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
        }

        return false
    }

    private inner class RenderThread : Thread("NativeRenderThread") {
        @Volatile
        private var running = true

        fun requestStop() {
            running = false
        }

        override fun run() {
            while (running) {
                renderer.drawFrame()
                Thread.sleep(8)
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        renderThread?.requestStop()
        renderThread?.join(1000)
        renderThread = null
        renderer.destroy()
    }

    companion object {
        private const val TRIPLE_CLICK_THRESHOLD_MS = 600L
    }
}
