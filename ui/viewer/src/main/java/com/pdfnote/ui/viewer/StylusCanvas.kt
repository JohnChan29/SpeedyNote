package com.pdfnote.ui.viewer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.pdfnote.annotations.Point
import kotlin.math.abs
import kotlin.math.sqrt

@Composable
fun StylusCanvas(
    modifier: Modifier = Modifier,
    activePoints: List<Point>,
    baseColor: Color,
    strokeWidth: Float,
    toolType: com.pdfnote.annotations.ToolType,
    scale: Float = 1f
) {
    val animatedWidth by animateFloatAsState(
        targetValue = strokeWidth,
        animationSpec = tween(50),
        label = "strokeWidth"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        when (toolType) {
            com.pdfnote.annotations.ToolType.PEN -> drawPenPath(activePoints, baseColor, animatedWidth, scale)
            com.pdfnote.annotations.ToolType.HIGHLIGHTER -> drawHighlightPath(activePoints, baseColor, animatedWidth, scale)
            com.pdfnote.annotations.ToolType.ERASER -> drawEraserPath(activePoints, animatedWidth, scale)
            else -> {}
        }
    }
}

private fun DrawScope.drawPenPath(points: List<Point>, color: Color, baseWidth: Float, scale: Float) {
    if (points.size < 2) return

    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val pressure = curr.pressure.coerceIn(0.1f, 1.0f)

        val dynamicWidth = baseWidth * pressure * scale
        val alpha = 0.6f + 0.4f * pressure

        drawLine(
            color = color.copy(alpha = alpha),
            start = Offset(prev.x * scale, prev.y * scale),
            end = Offset(curr.x * scale, curr.y * scale),
            strokeWidth = dynamicWidth,
            cap = StrokeCap.Round
        )
    }

    if (points.size >= 3) {
        val smoothPath = smoothPath(points, scale)
        drawPath(
            path = smoothPath,
            color = color,
            style = Stroke(
                width = baseWidth * scale * 0.5f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

private fun DrawScope.drawHighlightPath(points: List<Point>, color: Color, baseWidth: Float, scale: Float) {
    if (points.size < 2) return

    val highlightColor = color.copy(alpha = 0.3f)
    val width = baseWidth * 3 * scale

    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]

        drawLine(
            color = highlightColor,
            start = Offset(prev.x * scale, prev.y * scale),
            end = Offset(curr.x * scale, curr.y * scale),
            strokeWidth = width,
            cap = StrokeCap.Butt
        )
    }
}

private fun DrawScope.drawEraserPath(points: List<Point>, baseWidth: Float, scale: Float) {
    if (points.size < 2) return

    val eraserWidth = baseWidth * 3 * scale
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]

        drawLine(
            color = Color.White,
            start = Offset(prev.x * scale, prev.y * scale),
            end = Offset(curr.x * scale, curr.y * scale),
            strokeWidth = eraserWidth,
            cap = StrokeCap.Round
        )
    }

    drawCircle(
        color = Color.Gray.copy(alpha = 0.5f),
        radius = eraserWidth / 2,
        center = Offset(points.last().x * scale, points.last().y * scale),
        style = Stroke(width = 1f)
    )
}

private fun smoothPath(points: List<Point>, scale: Float): Path {
    val path = Path()
    if (points.isEmpty()) return path

    path.moveTo(points[0].x * scale, points[0].y * scale)

    for (i in 1 until points.size - 1) {
        val prev = points[i - 1]
        val curr = points[i]
        val next = points[i + 1]

        val midX1 = (prev.x + curr.x) / 2 * scale
        val midY1 = (prev.y + curr.y) / 2 * scale
        val midX2 = (curr.x + next.x) / 2 * scale
        val midY2 = (curr.y + next.y) / 2 * scale

        path.quadTo(curr.x * scale, curr.y * scale, midX2, midY2)
    }

    val last = points.last()
    path.lineTo(last.x * scale, last.y * scale)

    return path
}

fun simplifyStylusPath(points: List<Point>, tolerance: Float = 1.5f): List<Point> {
    if (points.size < 3) return points

    val result = mutableListOf(points.first())

    var i = 1
    while (i < points.size - 1) {
        val prev = result.last()
        val curr = points[i]
        val next = points[i + 1]

        val dist = pointToLineDistance(curr, prev, next)
        if (dist > tolerance) {
            result.add(curr)
        }
        i++
    }

    result.add(points.last())
    return result
}

private fun pointToLineDistance(point: Point, lineStart: Point, lineEnd: Point): Float {
    val dx = lineEnd.x - lineStart.x
    val dy = lineEnd.y - lineStart.y
    val lengthSquared = dx * dx + dy * dy

    if (lengthSquared == 0f) {
        val ex = point.x - lineStart.x
        val ey = point.y - lineStart.y
        return sqrt(ex * ex + ey * ey)
    }

    val t = ((point.x - lineStart.x) * dx + (point.y - lineStart.y) * dy) / lengthSquared
    val clampedT = t.coerceIn(0f, 1f)

    val projX = lineStart.x + clampedT * dx
    val projY = lineStart.y + clampedT * dy

    val ex = point.x - projX
    val ey = point.y - projY
    return sqrt(ex * ex + ey * ey)
}
