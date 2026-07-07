package com.pdfnote.ui.viewer

import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import com.pdfnote.annotations.Point
import com.pdfnote.annotations.ToolType

class StylusInputHandler {

    private var isStylusActive = false
    private var lastStylusTime = 0L
    private var currentPath = mutableListOf<Point>()
    private var hoverPosition: Offset? = null
    private var maxPressureSeen = 0f
    private var pressureCalibrated = false

    var onStylusDraw: ((List<Point>, ToolType) -> Unit)? = null
    var onStylusHover: ((Offset?) -> Unit)? = null
    var onToolSwitch: ((ToolType) -> Unit)? = Unit.let { { } }
    var onToggleToolbar: (() -> Unit)? = null
    var onToggleZoom: (() -> Unit)? = null

    private var xiaomiPressureLevels = 4096
    private val toolCycle = listOf(ToolType.PEN, ToolType.HIGHLIGHTER, ToolType.ERASER, ToolType.TEXT, ToolType.SHAPE)
    private var currentToolIndex = 0

    private var buttonPressCount = 0
    private var lastButtonPressTime = 0L

    fun setDeviceCapabilities(capabilities: StylusCapabilities) {
        xiaomiPressureLevels = capabilities.maxPressure
    }

    fun setCurrentTool(tool: ToolType) {
        currentToolIndex = toolCycle.indexOf(tool).takeIf { it >= 0 } ?: 0
    }

    fun processMotionEvent(event: MotionEvent, currentTool: ToolType, scale: Float, offset: Offset): StylusResult {
        val toolType = event.getToolType(0)

        when (toolType) {
            MotionEvent.TOOL_TYPE_STYLUS -> {
                isStylusActive = true
                lastStylusTime = System.currentTimeMillis()
                return processStylusEvent(event, currentTool, scale, offset)
            }
            MotionEvent.TOOL_TYPE_FINGER -> {
                if (isStylusActive && (System.currentTimeMillis() - lastStylusTime) < PALM_REJECTION_DELAY_MS) {
                    return StylusResult.Rejected
                }
                isStylusActive = false
                return StylusResult.FingerInput
            }
            else -> return StylusResult.Unknown
        }
    }

    private fun processStylusEvent(event: MotionEvent, currentTool: ToolType, scale: Float, offset: Offset): StylusResult {
        val x = (event.x - offset.x) / scale
        val y = (event.y - offset.y) / scale
        val pressure = normalizePressure(event.pressure)

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                currentPath.clear()
                currentPath.add(Point(x, y, pressure))
                return StylusResult.StylusDown(Point(x, y, pressure))
            }

            MotionEvent.ACTION_MOVE -> {
                val point = Point(x, y, pressure)
                currentPath.add(point)
                return StylusResult.StylusMove(point, currentPath.toList())
            }

            MotionEvent.ACTION_UP -> {
                currentPath.add(Point(x, y, pressure))
                val completedPath = currentPath.toList()
                currentPath.clear()
                onStylusDraw?.invoke(completedPath, currentTool)
                return StylusResult.StylusUp(completedPath)
            }

            MotionEvent.ACTION_HOVER_ENTER -> {
                hoverPosition = Offset(x, y)
                onStylusHover?.invoke(hoverPosition)
                return StylusResult.HoverEnter(Offset(x, y))
            }

            MotionEvent.ACTION_HOVER_MOVE -> {
                hoverPosition = Offset(x, y)
                onStylusHover?.invoke(hoverPosition)
                return StylusResult.HoverMove(Offset(x, y))
            }

            MotionEvent.ACTION_HOVER_EXIT -> {
                hoverPosition = null
                onStylusHover?.invoke(null)
                return StylusResult.HoverExit
            }

            MotionEvent.ACTION_BUTTON_PRESS -> {
                return handleButtonPress(event, currentTool)
            }

            MotionEvent.ACTION_BUTTON_RELEASE -> {
                return StylusResult.ButtonRelease
            }
        }

        return StylusResult.Unknown
    }

    private fun handleButtonPress(event: MotionEvent, currentTool: ToolType): StylusResult {
        val now = System.currentTimeMillis()
        val buttonState = event.buttonState

        // Triple-click detection: 3次连按 within 600ms → toggle toolbar
        if (now - lastButtonPressTime < TRIPLE_CLICK_THRESHOLD_MS) {
            buttonPressCount++
        } else {
            buttonPressCount = 1
        }
        lastButtonPressTime = now

        if (buttonPressCount >= 3) {
            buttonPressCount = 0
            onToggleToolbar?.invoke()
            onToggleZoom?.invoke()
            return StylusResult.ButtonPress(StylusButton.LASER, currentTool)
        }

        // Single button press handling
        when (buttonState) {
            MotionEvent.BUTTON_STYLUS_PRIMARY -> {
                currentToolIndex = (currentToolIndex + 1) % toolCycle.size
                val nextTool = toolCycle[currentToolIndex]
                onToolSwitch?.invoke(nextTool)
                return StylusResult.ButtonPress(StylusButton.TOOL_UP, nextTool)
            }

            MotionEvent.BUTTON_STYLUS_SECONDARY -> {
                currentToolIndex = (currentToolIndex - 1 + toolCycle.size) % toolCycle.size
                val prevTool = toolCycle[currentToolIndex]
                onToolSwitch?.invoke(prevTool)
                return StylusResult.ButtonPress(StylusButton.TOOL_DOWN, prevTool)
            }

            MotionEvent.BUTTON_STYLUS_ERASER -> {
                // Xiaomi Focus laser button: single press also toggles
                onToggleToolbar?.invoke()
                onToggleZoom?.invoke()
                return StylusResult.ButtonPress(StylusButton.LASER, currentTool)
            }
        }

        return StylusResult.Unknown
    }

    private fun normalizePressure(rawPressure: Float): Float {
        if (!pressureCalibrated) {
            if (rawPressure > 0.01f) {
                maxPressureSeen = rawPressure
                pressureCalibrated = true
            }
            return rawPressure.coerceIn(0.05f, 1.0f)
        }
        if (rawPressure > maxPressureSeen) maxPressureSeen = rawPressure
        return if (maxPressureSeen > 0f) (rawPressure / maxPressureSeen).coerceIn(0.05f, 1.0f)
        else rawPressure.coerceIn(0.05f, 1.0f)
    }

    fun isPalmRejectionRequired(): Boolean = isStylusActive
    fun getCurrentPath(): List<Point> = currentPath.toList()
    fun getHoverPosition(): Offset? = hoverPosition

    fun reset() {
        isStylusActive = false
        currentPath.clear()
        hoverPosition = null
        maxPressureSeen = 0f
        pressureCalibrated = false
        buttonPressCount = 0
        lastButtonPressTime = 0L
    }

    companion object {
        private const val PALM_REJECTION_DELAY_MS = 100L
        private const val TRIPLE_CLICK_THRESHOLD_MS = 600L
    }
}

enum class StylusButton {
    TOOL_UP, TOOL_DOWN, LASER, PRIMARY, SECONDARY, ERASER
}

sealed class StylusResult {
    data class StylusDown(val point: Point) : StylusResult()
    data class StylusMove(val point: Point, val path: List<Point>) : StylusResult()
    data class StylusUp(val path: List<Point>) : StylusResult()
    data class HoverEnter(val position: Offset) : StylusResult()
    data class HoverMove(val position: Offset) : StylusResult()
    data object HoverExit : StylusResult()
    data class ButtonPress(val button: StylusButton, val switchTo: ToolType) : StylusResult()
    data object ButtonRelease : StylusResult()
    data object FingerInput : StylusResult()
    data object Rejected : StylusResult()
    data object Unknown : StylusResult()
}
