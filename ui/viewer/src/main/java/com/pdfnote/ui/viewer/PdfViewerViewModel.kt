package com.pdfnote.ui.viewer

import android.graphics.Bitmap
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfnote.annotations.Annotation
import com.pdfnote.annotations.Path
import com.pdfnote.annotations.Point
import com.pdfnote.annotations.ToolType
import com.pdfnote.renderer.StreamingPdfRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class PdfViewerUiState(
    val fileName: String = "",
    val notebookId: String = "",
    val currentPage: Int = 0,
    val pageCount: Int = 0,
    val currentBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val isLoading: Boolean = false,
    val isHighQuality: Boolean = false,
    val error: String? = null,
    val isAnnotationMode: Boolean = false,
    val currentTool: ToolType = ToolType.PEN,
    val currentColor: Long = 0xFF000000,
    val currentStrokeWidth: Float = 3f,
    val annotations: List<Annotation> = emptyList(),
    val isBookmarked: Boolean = false,
    val activeDrawingPoints: List<Point> = emptyList(),
    val isStylusConnected: Boolean = false,
    val pageWidth: Int = 0,
    val pageHeight: Int = 0,
    val viewWidth: Int = 0,
    val viewHeight: Int = 0,
    val cacheUsed: Int = 0,
    val hasUnsavedChanges: Boolean = false
)

class PdfViewerViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(PdfViewerUiState())
    val uiState: StateFlow<PdfViewerUiState> = _uiState.asStateFlow()

    private val undoRedoManager = UndoRedoManager()
    private val annotationManager = AnnotationManager(null, viewModelScope)
    private var loadPageJob: Job? = null
    private var preloadJob: Job? = null
    private var renderer: StreamingPdfRenderer? = null
    private var currentGeometry: CoordinateAnchor.PageGeometry? = null

    private val bitmapCache = object : LruCache<Int, Bitmap>(30 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap) = value.allocationByteCount
        override fun entryRemoved(evicted: Boolean, key: Int, oldValue: Bitmap, newValue: Bitmap?) {
            if (evicted && newValue == null) oldValue.recycle()
        }
    }

    suspend fun openPdf(file: File, notebookId: String = UUID.randomUUID().toString()) {
        try {
            _uiState.update { it.copy(isLoading = true, error = null, notebookId = notebookId) }
            val r = StreamingPdfRenderer.open(file)
            renderer = r
            r.setCacheSize(30)
            val dims = r.getPageDimensions(0)
            _uiState.update {
                it.copy(fileName = file.nameWithoutExtension, pageCount = r.pageCount,
                    currentPage = 0, pageWidth = dims.first, pageHeight = dims.second, isLoading = false)
            }
            loadPage(0)
        } catch (e: Exception) {
            _uiState.update { it.copy(isLoading = false, error = "无法打开文件: ${e.message}") }
        }
    }

    fun setViewSize(width: Int, height: Int) { _uiState.update { it.copy(viewWidth = width, viewHeight = height) } }

    fun loadPage(pageIndex: Int) {
        if (pageIndex == _uiState.value.currentPage && _uiState.value.currentBitmap != null) return
        loadPageJob?.cancel()
        saveCurrentPageAnnotations()
        loadPageJob = viewModelScope.launch {
            delay(30)
            _uiState.update { it.copy(isLoading = true, isHighQuality = false) }
            try {
                val r = renderer ?: return@launch
                val dims = r.getPageDimensions(pageIndex)
                val pageW = dims.first; val pageH = dims.second
                if (pageW <= 0 || pageH <= 0) return@launch

                val cached = bitmapCache.get(pageIndex)
                if (cached != null && !cached.isRecycled) {
                    swapBitmap(pageIndex, cached, pageW, pageH, isFullQuality = true)
                    preloadNearbyPages(pageIndex)
                    return@launch
                }

                val (renderW, renderH) = computeRenderSize(pageW, pageH)
                val preview = withContext(Dispatchers.Default) { r.renderPageLowQuality(pageIndex, renderW / 2, renderH / 2) }
                _uiState.update { it.copy(previewBitmap = preview, currentPage = pageIndex, pageWidth = pageW, pageHeight = pageH, isLoading = false) }

                val full = withContext(Dispatchers.Default) { r.renderPage(pageIndex, renderW, renderH) }
                bitmapCache.put(pageIndex, full)
                swapBitmap(pageIndex, full, pageW, pageH, isFullQuality = true)
                preloadNearbyPages(pageIndex)
            } catch (e: Exception) { _uiState.update { it.copy(isLoading = false, error = e.message) } }
        }
    }

    private fun computeRenderSize(pageW: Int, pageH: Int): Pair<Int, Int> {
        val maxDim = 2048
        val scale = if (pageW > pageH) { if (pageW > maxDim) maxDim.toFloat() / pageW else 1f } else { if (pageH > maxDim) maxDim.toFloat() / pageH else 1f }
        return (pageW * scale).toInt().coerceAtLeast(1) to (pageH * scale).toInt().coerceAtLeast(1)
    }

    private fun swapBitmap(pageIndex: Int, newBitmap: Bitmap, pageW: Int, pageH: Int, isFullQuality: Boolean) {
        val old = _uiState.value.currentBitmap
        _uiState.update { it.copy(currentBitmap = newBitmap, previewBitmap = null, isLoading = false, isHighQuality = isFullQuality, currentPage = pageIndex, pageWidth = pageW, pageHeight = pageH) }
        if (old != null && old != newBitmap && !bitmapCache.snapshot().values.contains(old)) old.recycle()
    }

    private fun preloadNearbyPages(currentPage: Int) {
        preloadJob?.cancel()
        preloadJob = viewModelScope.launch(Dispatchers.Default) {
            val r = renderer ?: return@launch
            val start = (currentPage - 2).coerceAtLeast(0)
            val end = (currentPage + 5).coerceAtLeast(0).coerceAtMost(r.pageCount - 1)
            r.preloadPages(start, end - start + 1)
        }
    }

    fun nextPage() { val c = _uiState.value.currentPage; if (c < _uiState.value.pageCount - 1) loadPage(c + 1) }
    fun previousPage() { val c = _uiState.value.currentPage; if (c > 0) loadPage(c - 1) }
    fun toggleAnnotationMode() { _uiState.update { it.copy(isAnnotationMode = !it.isAnnotationMode, activeDrawingPoints = emptyList()) } }
    fun setTool(tool: ToolType) { _uiState.update { it.copy(currentTool = tool) } }
    fun setColor(color: Long) { _uiState.update { it.copy(currentColor = color) } }
    fun setStrokeWidth(width: Float) { _uiState.update { it.copy(currentStrokeWidth = width) } }
    fun setStylusConnected(connected: Boolean) { _uiState.update { it.copy(isStylusConnected = connected) } }
    fun startDrawing(point: Point) { _uiState.update { it.copy(activeDrawingPoints = listOf(point)) } }
    fun continueDrawing(path: List<Point>) { _uiState.update { it.copy(activeDrawingPoints = path) } }

    fun finishDrawing(path: List<Point>) {
        if (path.size < 2) { _uiState.update { it.copy(activeDrawingPoints = emptyList()) }; return }
        val simplified = StrokeSimplifier.simplify(path)
        val annotation = createAnnotation(simplified) ?: return
        addAnnotation(annotation)
        saveCurrentPageAnnotations()
        _uiState.update { it.copy(activeDrawingPoints = emptyList(), hasUnsavedChanges = false) }
    }

    private fun createAnnotation(points: List<Point>): Annotation? {
        return when (_uiState.value.currentTool) {
            ToolType.PEN -> Annotation.Freehand(UUID.randomUUID().toString(), _uiState.value.currentPage, System.currentTimeMillis(), _uiState.value.currentColor, _uiState.value.currentStrokeWidth, listOf(Path(points)), ToolType.PEN)
            ToolType.HIGHLIGHTER -> Annotation.Freehand(UUID.randomUUID().toString(), _uiState.value.currentPage, System.currentTimeMillis(), _uiState.value.currentColor, _uiState.value.currentStrokeWidth * 3, listOf(Path(points)), ToolType.HIGHLIGHTER)
            ToolType.ERASER -> Annotation.Freehand(UUID.randomUUID().toString(), _uiState.value.currentPage, System.currentTimeMillis(), 0xFFFFFFFF, _uiState.value.currentStrokeWidth * 3, listOf(Path(points)), ToolType.ERASER)
            else -> null
        }
    }

    fun finishDrawingFromNative(points: List<FloatArray>) { if (points.size >= 2) finishDrawing(points.map { Point(it[0], it[1], it[2]) }) }

    fun addAnnotation(annotation: Annotation) {
        undoRedoManager.pushState(_uiState.value.annotations)
        _uiState.update { it.copy(annotations = it.annotations + annotation, hasUnsavedChanges = true) }
    }

    fun undo() { undoRedoManager.undo(_uiState.value.annotations)?.let { _uiState.update { s -> s.copy(annotations = it, hasUnsavedChanges = true) } } }
    fun redo() { undoRedoManager.redo(_uiState.value.annotations)?.let { _uiState.update { s -> s.copy(annotations = it, hasUnsavedChanges = true) } } }

    fun saveAnnotations() {
        saveCurrentPageAnnotations()
        viewModelScope.launch { delay(100); _uiState.update { it.copy(hasUnsavedChanges = false) } }
    }

    private fun saveCurrentPageAnnotations() {
        annotationManager.savePageAnnotations(_uiState.value.notebookId, _uiState.value.currentPage, _uiState.value.annotations, currentGeometry)
    }

    fun updateGeometry(scale: Float, offsetX: Float, offsetY: Int) {
        val s = _uiState.value
        if (s.pageWidth > 0 && s.pageHeight > 0 && s.viewWidth > 0 && s.viewHeight > 0) {
            currentGeometry = CoordinateAnchor.computePageGeometry(s.pageWidth, s.pageHeight, s.viewWidth, s.viewHeight, scale, offsetX, offsetY.toFloat())
        }
    }

    fun toggleBookmark() { _uiState.update { it.copy(isBookmarked = !it.isBookmarked) } }

    override fun onCleared() {
        super.onCleared()
        saveCurrentPageAnnotations()
        bitmapCache.evictAll()
        undoRedoManager.clear()
        renderer?.cancelPreload(); renderer?.close(); renderer = null
    }
}
