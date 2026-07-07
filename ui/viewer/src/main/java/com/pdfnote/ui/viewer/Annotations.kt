package com.pdfnote.ui.viewer

import com.pdfnote.annotations.Annotation
import com.pdfnote.annotations.Path
import com.pdfnote.annotations.Point
import com.pdfnote.annotations.ToolType
import com.pdfnote.storage.entity.AnnotationEntity
import com.pdfnote.storage.repository.AnnotationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class AnnotationManager(
    private val repository: AnnotationRepository?,
    private val scope: CoroutineScope
) {
    private val pageCache = java.util.concurrent.ConcurrentHashMap<Int, MutableList<Annotation>>()
    private var saveJob: Job? = null

    fun loadPageAnnotations(notebookId: String, pageIndex: Int, onLoaded: (List<Annotation>) -> Unit) {
        if (notebookId.isEmpty()) return
        scope.launch {
            val entities = repository?.getAnnotationsForPageSync(notebookId, pageIndex) ?: return@launch
            val annotations = entities.map { entity ->
                val points = repository.pointsFromJson(entity.pointsJson)
                Annotation.Freehand(
                    id = entity.id, pageIndex = entity.pageIndex, timestamp = entity.timestamp,
                    color = entity.color, strokeWidth = entity.strokeWidth,
                    paths = listOf(Path(points)),
                    toolType = when (entity.toolType) { "HIGHLIGHTER" -> ToolType.HIGHLIGHTER; "ERASER" -> ToolType.ERASER; else -> ToolType.PEN }
                )
            }
            pageCache[pageIndex] = annotations.toMutableList()
            withContext(Dispatchers.Main) { onLoaded(annotations) }
        }
    }

    fun savePageAnnotations(notebookId: String, pageIndex: Int, annotations: List<Annotation>, geometry: CoordinateAnchor.PageGeometry?) {
        if (notebookId.isEmpty() || repository == null) return
        saveJob?.cancel()
        saveJob = scope.launch(Dispatchers.IO) {
            repository.deleteAnnotationsForPage(notebookId, pageIndex)
            val entities = annotations.mapNotNull { ann ->
                when (ann) {
                    is Annotation.Freehand -> {
                        val screenPoints = ann.paths.flatMap { it.points }
                        val pdfPoints = geometry?.let { CoordinateAnchor.screenPointsToPdf(screenPoints, it) } ?: screenPoints
                        val pointsJson = repository.pointsToJson(pdfPoints.map { floatArrayOf(it.x, it.y, it.pressure) })
                        AnnotationEntity(
                            id = ann.id, notebookId = notebookId, pageIndex = ann.pageIndex, type = "freehand",
                            color = ann.color, strokeWidth = ann.strokeWidth, toolType = ann.toolType.name,
                            opacity = 1.0f, timestamp = ann.timestamp, pointsJson = pointsJson,
                            pdfX = pdfPoints.minOfOrNull { it.x } ?: 0f, pdfY = pdfPoints.minOfOrNull { it.y } ?: 0f,
                            pdfWidth = (pdfPoints.maxOfOrNull { it.x } ?: 0f) - (pdfPoints.minOfOrNull { it.x } ?: 0f),
                            pdfHeight = (pdfPoints.maxOfOrNull { it.y } ?: 0f) - (pdfPoints.minOfOrNull { it.y } ?: 0f)
                        )
                    }
                    else -> null
                }
            }
            repository.saveAnnotations(notebookId, entities)
            pageCache[pageIndex] = annotations.toMutableList()
        }
    }

    fun getCachedAnnotations(pageIndex: Int): List<Annotation> = pageCache[pageIndex]?.toList() ?: emptyList()
}

class UndoRedoManager(private val maxStack: Int = 50) {
    private val undoStack = mutableListOf<List<Annotation>>()
    private val redoStack = mutableListOf<List<Annotation>>()

    fun pushState(annotations: List<Annotation>) {
        if (undoStack.size > maxStack) undoStack.removeFirst()
        undoStack.add(annotations)
        redoStack.clear()
    }

    fun undo(currentAnnotations: List<Annotation>): List<Annotation>? {
        if (undoStack.isEmpty()) return null
        redoStack.add(currentAnnotations)
        return undoStack.removeLast()
    }

    fun redo(currentAnnotations: List<Annotation>): List<Annotation>? {
        if (redoStack.isEmpty()) return null
        undoStack.add(currentAnnotations)
        return redoStack.removeLast()
    }

    fun clear() { undoStack.clear(); redoStack.clear() }
}

object StrokeSimplifier {
    fun simplify(points: List<Point>, tolerance: Float = 1.5f): List<Point> {
        if (points.size < 3) return points
        val result = mutableListOf(points.first())
        var i = 1
        while (i < points.size - 1) {
            val prev = result.last()
            val curr = points[i]
            val next = points[i + 1]
            val dx = next.x - prev.x; val dy = next.y - prev.y
            val lenSq = dx * dx + dy * dy
            val dist = if (lenSq < 0.001f) {
                val ex = curr.x - prev.x; val ey = curr.y - prev.y; kotlin.math.sqrt(ex * ex + ey * ey)
            } else {
                val t = ((curr.x - prev.x) * dx + (curr.y - prev.y) * dy) / lenSq
                val ct = t.coerceIn(0f, 1f)
                val px = prev.x + ct * dx; val py = prev.y + ct * dy
                val ex = curr.x - px; val ey = curr.y - py; kotlin.math.sqrt(ex * ex + ey * ey)
            }
            if (dist > tolerance) result.add(curr)
            i++
        }
        result.add(points.last())
        return result
    }
}
