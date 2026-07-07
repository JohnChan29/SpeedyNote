package com.pdfnote.storage.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notebooks")
data class NotebookEntity(
    @PrimaryKey val id: String,
    val name: String,
    val filePath: String,
    val fileSize: Long,
    val pageCount: Int,
    val thumbnailPath: String?,
    val createdAt: Long,
    val lastOpenedAt: Long,
    val lastModifiedAt: Long,
    val color: Long = 0xFF1A73E8,
    val isFavorite: Boolean = false,
    val folderId: String? = null
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val parentId: String? = null,
    val color: Long = 0xFF5F6368,
    val createdAt: Long,
    val sortOrder: Int = 0
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val notebookId: String,
    val pageIndex: Int,
    val label: String,
    val createdAt: Long
)

@Entity(tableName = "recent_files")
data class RecentFileEntity(
    @PrimaryKey val notebookId: String,
    val openedAt: Long,
    val lastPage: Int,
    val scrollX: Float = 0f,
    val scrollY: Float = 0f
)
