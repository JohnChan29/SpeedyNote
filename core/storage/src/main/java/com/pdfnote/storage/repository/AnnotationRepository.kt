package com.pdfnote.storage.repository

import com.pdfnote.storage.PDFNoteDatabase
import com.pdfnote.storage.entity.AnnotationEntity
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class AnnotationRepository(private val database: PDFNoteDatabase) {

    private val annotationDao get() = database.annotationDao()

    fun getAnnotationsForPage(notebookId: String, pageIndex: Int): Flow<List<AnnotationEntity>> =
        annotationDao.getAnnotationsForPage(notebookId, pageIndex)

    fun getAllAnnotations(notebookId: String): Flow<List<AnnotationEntity>> =
        annotationDao.getAllAnnotations(notebookId)

    suspend fun getAnnotationsForPageSync(notebookId: String, pageIndex: Int): List<AnnotationEntity> =
        annotationDao.getAnnotationsForPageSync(notebookId, pageIndex)

    suspend fun saveAnnotation(
        notebookId: String,
        id: String,
        pageIndex: Int,
        type: String,
        color: Long,
        strokeWidth: Float,
        toolType: String,
        opacity: Float,
        points: List<FloatArray>,
        pdfX: Float = 0f,
        pdfY: Float = 0f,
        pdfWidth: Float = 0f,
        pdfHeight: Float = 0f
    ) {
        val pointsJson = pointsToJson(points)
        val entity = AnnotationEntity(
            id = id,
            notebookId = notebookId,
            pageIndex = pageIndex,
            type = type,
            color = color,
            strokeWidth = strokeWidth,
            toolType = toolType,
            opacity = opacity,
            timestamp = System.currentTimeMillis(),
            pointsJson = pointsJson,
            pdfX = pdfX,
            pdfY = pdfY,
            pdfWidth = pdfWidth,
            pdfHeight = pdfHeight
        )
        annotationDao.insertAnnotation(entity)
    }

    suspend fun saveAnnotations(notebookId: String, annotations: List<AnnotationEntity>) {
        annotationDao.insertAnnotations(annotations)
    }

    suspend fun deleteAnnotation(annotation: AnnotationEntity) {
        annotationDao.deleteAnnotation(annotation)
    }

    suspend fun deleteAllAnnotations(notebookId: String) {
        annotationDao.deleteAllAnnotations(notebookId)
    }

    suspend fun deleteAnnotationsForPage(notebookId: String, pageIndex: Int) {
        annotationDao.deleteAnnotationsForPage(notebookId, pageIndex)
    }

    suspend fun getAnnotationCount(notebookId: String): Int =
        annotationDao.getAnnotationCount(notebookId)

    fun pointsToJson(points: List<FloatArray>): String {
        val jsonArray = JSONArray()
        for (point in points) {
            val pointObj = JSONObject()
            pointObj.put("x", point[0].toDouble())
            pointObj.put("y", point[1].toDouble())
            pointObj.put("pressure", point[2].toDouble())
            jsonArray.put(pointObj)
        }
        return jsonArray.toString()
    }

    fun pointsFromJson(json: String): List<FloatArray> {
        val points = mutableListOf<FloatArray>()
        try {
            val jsonArray = JSONArray(json)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                points.add(floatArrayOf(
                    obj.getDouble("x").toFloat(),
                    obj.getDouble("y").toFloat(),
                    obj.getDouble("pressure").toFloat()
                ))
            }
        } catch (e: Exception) {
            android.util.Log.w("AnnotationRepo", "Failed to parse points JSON: ${e.message}")
        }
        return points
    }
}
