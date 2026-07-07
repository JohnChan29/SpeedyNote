package com.pdfnote.storage.repository

import com.pdfnote.storage.PDFNoteDatabase
import com.pdfnote.storage.entity.BookmarkEntity
import com.pdfnote.storage.entity.FolderEntity
import com.pdfnote.storage.entity.NotebookEntity
import com.pdfnote.storage.entity.RecentFileEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class NotebookRepository(private val database: PDFNoteDatabase) {
    private val notebookDao get() = database.notebookDao()
    private val folderDao get() = database.folderDao()
    private val bookmarkDao get() = database.bookmarkDao()
    private val recentFileDao get() = database.recentFileDao()

    fun getAllNotebooks(): Flow<List<NotebookEntity>> = notebookDao.getAllNotebooks()
    fun getFavoriteNotebooks(): Flow<List<NotebookEntity>> = notebookDao.getFavoriteNotebooks()
    fun getNotebooksByFolder(folderId: String): Flow<List<NotebookEntity>> = notebookDao.getNotebooksByFolder(folderId)
    fun searchNotebooks(query: String): Flow<List<NotebookEntity>> = notebookDao.searchNotebooks(query)
    suspend fun getNotebook(id: String): NotebookEntity? = notebookDao.getNotebookById(id)

    suspend fun addNotebook(name: String, filePath: String, fileSize: Long, pageCount: Int, thumbnailPath: String? = null, folderId: String? = null) {
        notebookDao.insertNotebook(NotebookEntity(
            id = UUID.randomUUID().toString(), name = name, filePath = filePath,
            fileSize = fileSize, pageCount = pageCount, thumbnailPath = thumbnailPath,
            createdAt = System.currentTimeMillis(), lastOpenedAt = System.currentTimeMillis(),
            lastModifiedAt = System.currentTimeMillis(), folderId = folderId
        ))
    }

    suspend fun updateNotebook(notebook: NotebookEntity) = notebookDao.updateNotebook(notebook.copy(lastModifiedAt = System.currentTimeMillis()))
    suspend fun deleteNotebook(notebook: NotebookEntity) = notebookDao.deleteNotebook(notebook)
    suspend fun toggleFavorite(id: String) { notebookDao.getNotebookById(id)?.let { notebookDao.updateFavorite(id, !it.isFavorite) } }
    suspend fun updateLastOpened(id: String) = notebookDao.updateLastOpened(id, System.currentTimeMillis())

    fun getRootFolders(): Flow<List<FolderEntity>> = folderDao.getRootFolders()
    suspend fun createFolder(name: String, parentId: String? = null): FolderEntity {
        val folder = FolderEntity(id = UUID.randomUUID().toString(), name = name, parentId = parentId, createdAt = System.currentTimeMillis())
        folderDao.insertFolder(folder)
        return folder
    }

    fun getBookmarks(notebookId: String): Flow<List<BookmarkEntity>> = bookmarkDao.getBookmarksForNotebook(notebookId)
    suspend fun addBookmark(notebookId: String, pageIndex: Int, label: String) {
        bookmarkDao.insertBookmark(BookmarkEntity(id = UUID.randomUUID().toString(), notebookId = notebookId, pageIndex = pageIndex, label = label, createdAt = System.currentTimeMillis()))
    }

    fun getRecentFiles(): Flow<List<RecentFileEntity>> = recentFileDao.getRecentFiles()
    suspend fun updateRecentFile(notebookId: String, lastPage: Int, scrollX: Float = 0f, scrollY: Float = 0f) {
        recentFileDao.insertOrUpdate(RecentFileEntity(notebookId = notebookId, openedAt = System.currentTimeMillis(), lastPage = lastPage, scrollX = scrollX, scrollY = scrollY))
    }
}
