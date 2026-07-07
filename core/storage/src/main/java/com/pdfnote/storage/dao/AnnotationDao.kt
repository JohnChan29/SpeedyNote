package com.pdfnote.storage.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.pdfnote.storage.entity.AnnotationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations WHERE notebookId = :notebookId AND pageIndex = :pageIndex ORDER BY timestamp")
    fun getAnnotationsForPage(notebookId: String, pageIndex: Int): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE notebookId = :notebookId ORDER BY pageIndex, timestamp")
    fun getAllAnnotations(notebookId: String): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE notebookId = :notebookId AND pageIndex = :pageIndex")
    suspend fun getAnnotationsForPageSync(notebookId: String, pageIndex: Int): List<AnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnnotation(annotation: AnnotationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnnotations(annotations: List<AnnotationEntity>)

    @Delete
    suspend fun deleteAnnotation(annotation: AnnotationEntity)

    @Query("DELETE FROM annotations WHERE notebookId = :notebookId")
    suspend fun deleteAllAnnotations(notebookId: String)

    @Query("DELETE FROM annotations WHERE notebookId = :notebookId AND pageIndex = :pageIndex")
    suspend fun deleteAnnotationsForPage(notebookId: String, pageIndex: Int)

    @Query("SELECT COUNT(*) FROM annotations WHERE notebookId = :notebookId")
    suspend fun getAnnotationCount(notebookId: String): Int
}
