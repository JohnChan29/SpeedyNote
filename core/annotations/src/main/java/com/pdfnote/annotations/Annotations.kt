package com.pdfnote.annotations

import kotlinx.serialization.Serializable

@Serializable
sealed class Annotation {
    abstract val id: String
    abstract val pageIndex: Int
    abstract val timestamp: Long
    abstract val color: Long
    abstract val strokeWidth: Float

    @Serializable
    data class Drawing(
        override val id: String, override val pageIndex: Int, override val timestamp: Long,
        override val color: Long, override val strokeWidth: Float,
        val paths: List<Path>, val opacity: Float = 1.0f
    ) : Annotation()

    @Serializable
    data class Highlight(
        override val id: String, override val pageIndex: Int, override val timestamp: Long,
        override val color: Long, override val strokeWidth: Float,
        val regions: List<HighlightRegion>, val opacity: Float = 0.3f
    ) : Annotation()

    @Serializable
    data class TextNote(
        override val id: String, override val pageIndex: Int, override val timestamp: Long,
        override val color: Long, override val strokeWidth: Float,
        val text: String, val x: Float, val y: Float, val width: Float, val height: Float,
        val fontSize: Float = 14f
    ) : Annotation()

    @Serializable
    data class Shape(
        override val id: String, override val pageIndex: Int, override val timestamp: Long,
        override val color: Long, override val strokeWidth: Float,
        val shapeType: ShapeType, val left: Float, val top: Float, val right: Float, val bottom: Float,
        val filled: Boolean = false, val fillColor: Long = 0x00000000
    ) : Annotation()

    @Serializable
    data class StickyNote(
        override val id: String, override val pageIndex: Int, override val timestamp: Long,
        override val color: Long, override val strokeWidth: Float,
        val x: Float, val y: Float, val text: String, val isExpanded: Boolean = false
    ) : Annotation()

    @Serializable
    data class Freehand(
        override val id: String, override val pageIndex: Int, override val timestamp: Long,
        override val color: Long, override val strokeWidth: Float,
        val paths: List<Path>, val toolType: ToolType = ToolType.PEN
    ) : Annotation()
}

@Serializable
enum class ShapeType { RECTANGLE, ELLIPSE, LINE, ARROW, TRIANGLE }

@Serializable
enum class ToolType { PEN, HIGHLIGHTER, ERASER, TEXT, SHAPE, STICKY_NOTE, SELECT }

@Serializable
data class Path(val points: List<Point>, val isComplete: Boolean = true)

@Serializable
data class Point(val x: Float, val y: Float, val pressure: Float = 1.0f)

@Serializable
data class HighlightRegion(val left: Float, val top: Float, val right: Float, val bottom: Float)

@Serializable
data class AnnotationSet(val pdfId: String, val annotations: List<Annotation>, val lastModified: Long = System.currentTimeMillis())
