package com.pdfnote.annotations

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.abs

class AnnotationEngine {

    private val drawingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 48f
        typeface = android.graphics.Typeface.DEFAULT
    }

    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun renderAnnotation(canvas: Canvas, annotation: Annotation, scale: Float) {
        when (annotation) {
            is Annotation.Drawing -> renderDrawing(canvas, annotation, scale)
            is Annotation.Highlight -> renderHighlight(canvas, annotation, scale)
            is Annotation.TextNote -> renderTextNote(canvas, annotation, scale)
            is Annotation.Shape -> renderShape(canvas, annotation, scale)
            is Annotation.StickyNote -> renderStickyNote(canvas, annotation, scale)
            is Annotation.Freehand -> renderFreehand(canvas, annotation, scale)
        }
    }

    private fun renderDrawing(canvas: Canvas, drawing: Annotation.Drawing, scale: Float) {
        drawingPaint.color = drawing.color.toInt()
        drawingPaint.strokeWidth = drawing.strokeWidth * scale
        drawingPaint.alpha = (drawing.opacity * 255).toInt()

        drawing.paths.forEach { path ->
            val androidPath = Path()
            val points = path.points
            if (points.isNotEmpty()) {
                androidPath.moveTo(points[0].x * scale, points[0].y * scale)
                for (i in 1 until points.size) {
                    val prev = points[i - 1]
                    val curr = points[i]
                    val midX = (prev.x + curr.x) / 2 * scale
                    val midY = (prev.y + curr.y) / 2 * scale
                    androidPath.quadTo(prev.x * scale, prev.y * scale, midX, midY)
                }
            }
            canvas.drawPath(androidPath, drawingPaint)
        }
    }

    private fun renderHighlight(canvas: Canvas, highlight: Annotation.Highlight, scale: Float) {
        highlightPaint.color = highlight.color.toInt()
        highlightPaint.alpha = (highlight.opacity * 255).toInt()

        highlight.regions.forEach { region ->
            val rect = RectF(
                region.left * scale,
                region.top * scale,
                region.right * scale,
                region.bottom * scale
            )
            canvas.drawRect(rect, highlightPaint)
        }
    }

    private fun renderTextNote(canvas: Canvas, note: Annotation.TextNote, scale: Float) {
        textPaint.color = note.color.toInt()
        textPaint.textSize = note.fontSize * scale

        val x = note.x * scale
        val y = note.y * scale
        val maxWidth = note.width * scale

        val words = note.text.split(" ")
        var line = ""
        var lineY = y

        for (word in words) {
            val testLine = if (line.isEmpty()) word else "$line $word"
            val textWidth = textPaint.measureText(testLine)
            if (textWidth > maxWidth && line.isNotEmpty()) {
                canvas.drawText(line, x, lineY, textPaint)
                line = word
                lineY += textPaint.textSize * 1.4f
            } else {
                line = testLine
            }
        }
        if (line.isNotEmpty()) {
            canvas.drawText(line, x, lineY, textPaint)
        }
    }

    private fun renderShape(canvas: Canvas, shape: Annotation.Shape, scale: Float) {
        shapePaint.color = shape.color.toInt()
        shapePaint.strokeWidth = shape.strokeWidth * scale

        val left = shape.left * scale
        val top = shape.top * scale
        val right = shape.right * scale
        val bottom = shape.bottom * scale

        when (shape.shapeType) {
            ShapeType.RECTANGLE -> {
                val rect = RectF(left, top, right, bottom)
                if (shape.filled) {
                    shapePaint.style = Paint.Style.FILL
                    shapePaint.color = shape.fillColor.toInt()
                    canvas.drawRect(rect, shapePaint)
                    shapePaint.style = Paint.Style.STROKE
                    shapePaint.color = shape.color.toInt()
                }
                canvas.drawRect(rect, shapePaint)
            }
            ShapeType.ELLIPSE -> {
                val rect = RectF(left, top, right, bottom)
                if (shape.filled) {
                    shapePaint.style = Paint.Style.FILL
                    shapePaint.color = shape.fillColor.toInt()
                    canvas.drawOval(rect, shapePaint)
                    shapePaint.style = Paint.Style.STROKE
                    shapePaint.color = shape.color.toInt()
                }
                canvas.drawOval(rect, shapePaint)
            }
            ShapeType.LINE -> {
                canvas.drawLine(left, top, right, bottom, shapePaint)
            }
            ShapeType.ARROW -> {
                canvas.drawLine(left, top, right, bottom, shapePaint)
                drawArrowHead(canvas, left, top, right, bottom, shapePaint, scale)
            }
            ShapeType.TRIANGLE -> {
                val path = Path()
                path.moveTo((left + right) / 2, top)
                path.lineTo(right, bottom)
                path.lineTo(left, bottom)
                path.close()
                if (shape.filled) {
                    shapePaint.style = Paint.Style.FILL
                    shapePaint.color = shape.fillColor.toInt()
                    canvas.drawPath(path, shapePaint)
                    shapePaint.style = Paint.Style.STROKE
                    shapePaint.color = shape.color.toInt()
                }
                canvas.drawPath(path, shapePaint)
            }
        }
    }

    private fun drawArrowHead(canvas: Canvas, startX: Float, startY: Float,
                               endX: Float, endY: Float, paint: Paint, scale: Float) {
        val angle = Math.atan2((endY - startY).toDouble(), (endX - startX).toDouble())
        val arrowLength = 20f * scale
        val arrowAngle = Math.PI / 6

        val x1 = endX - arrowLength * Math.cos(angle - arrowAngle).toFloat()
        val y1 = endY - arrowLength * Math.sin(angle - arrowAngle).toFloat()
        val x2 = endX - arrowLength * Math.cos(angle + arrowAngle).toFloat()
        val y2 = endY - arrowLength * Math.sin(angle + arrowAngle).toFloat()

        canvas.drawLine(endX, endY, x1, y1, paint)
        canvas.drawLine(endX, endY, x2, y2, paint)
    }

    private fun renderStickyNote(canvas: Canvas, sticky: Annotation.StickyNote, scale: Float) {
        val x = sticky.x * scale
        val y = sticky.y * scale
        val noteSize = 40f * scale

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sticky.color.toInt()
            style = Paint.Style.FILL
        }

        canvas.drawRoundRect(
            RectF(x, y, x + noteSize, y + noteSize),
            4f * scale, 4f * scale, bgPaint
        )

        if (sticky.isExpanded && sticky.text.isNotEmpty()) {
            textPaint.color = Color.BLACK
            textPaint.textSize = 12f * scale
            val textLines = sticky.text.split("\n")
            var lineY = y + 16f * scale
            for (line in textLines.take(5)) {
                canvas.drawText(line, x + 4f * scale, lineY, textPaint)
                lineY += 14f * scale
            }
        }
    }

    private fun renderFreehand(canvas: Canvas, freehand: Annotation.Freehand, scale: Float) {
        when (freehand.toolType) {
            ToolType.PEN -> {
                drawingPaint.color = freehand.color.toInt()
                drawingPaint.strokeWidth = freehand.strokeWidth * scale
                drawingPaint.alpha = 255
            }
            ToolType.HIGHLIGHTER -> {
                highlightPaint.color = freehand.color.toInt()
                highlightPaint.alpha = 80
            }
            ToolType.ERASER -> {
                drawingPaint.color = Color.WHITE
                drawingPaint.strokeWidth = freehand.strokeWidth * scale * 3
                drawingPaint.alpha = 255
            }
            else -> return
        }

        freehand.paths.forEach { path ->
            val androidPath = Path()
            val points = path.points
            if (points.isNotEmpty()) {
                androidPath.moveTo(points[0].x * scale, points[0].y * scale)
                for (i in 1 until points.size) {
                    androidPath.lineTo(points[i].x * scale, points[i].y * scale)
                }
            }
            canvas.drawPath(androidPath, drawingPaint)
        }
    }

    fun hitTest(x: Float, y: Float, annotations: List<Annotation>, scale: Float): Annotation? {
        for (annotation in annotations.reversed()) {
            when (annotation) {
                is Annotation.TextNote -> {
                    if (x >= annotation.x && x <= annotation.x + annotation.width &&
                        y >= annotation.y && y <= annotation.y + annotation.height) {
                        return annotation
                    }
                }
                is Annotation.StickyNote -> {
                    val noteSize = 40f
                    if (x >= annotation.x && x <= annotation.x + noteSize &&
                        y >= annotation.y && y <= annotation.y + noteSize) {
                        return annotation
                    }
                }
                is Annotation.Shape -> {
                    if (x >= annotation.left && x <= annotation.right &&
                        y >= annotation.top && y <= annotation.bottom) {
                        return annotation
                    }
                }
                else -> continue
            }
        }
        return null
    }

    fun simplifyPath(points: List<Point>, tolerance: Float = 2f): List<Point> {
        if (points.size < 3) return points

        val result = mutableListOf(points.first())
        var lastKept = points.first()

        for (i in 1 until points.size - 1) {
            val prev = result.last()
            val curr = points[i]
            val next = points[i + 1]

            val dist = abs((next.y - prev.y) * curr.x - (next.x - prev.x) * curr.y +
                    next.x * prev.y - next.y * prev.x) /
                    Math.sqrt(
                        ((next.y - prev.y) * (next.y - prev.y) +
                                (next.x - prev.x) * (next.x - prev.x)).toDouble()
                    ).toFloat()

            if (dist > tolerance) {
                result.add(curr)
                lastKept = curr
            }
        }

        result.add(points.last())
        return result
    }
}
