package com.pdfnote.storage.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

@Entity(tableName = "annotations")
@TypeConverters(AnnotationConverters::class)
data class AnnotationEntity(
    @PrimaryKey val id: String,
    val notebookId: String,
    val pageIndex: Int,
    val type: String,
    val color: Long,
    val strokeWidth: Float,
    val toolType: String,
    val opacity: Float,
    val timestamp: Long,
    val pointsJson: String,
    val x: Float = 0f,
    val y: Float = 0f,
    val width: Float = 0f,
    val height: Float = 0f,
    val text: String = "",
    val fontSize: Float = 14f,
    val pdfX: Float = 0f,
    val pdfY: Float = 0f,
    val pdfWidth: Float = 0f,
    val pdfHeight: Float = 0f
)

class AnnotationConverters {
    @TypeConverter
    fun fromStringList(value: List<String>): String = Gson().toJson(value)

    @TypeConverter
    fun toStringList(value: String): List<String> {
        val type = object : TypeToken<List<String>>() {}.type
        return Gson().fromJson(value, type)
    }
}
