package com.pdfnote.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.pdfnote.storage.dao.AnnotationDao
import com.pdfnote.storage.dao.BookmarkDao
import com.pdfnote.storage.dao.FolderDao
import com.pdfnote.storage.dao.NotebookDao
import com.pdfnote.storage.dao.RecentFileDao
import com.pdfnote.storage.entity.AnnotationEntity
import com.pdfnote.storage.entity.BookmarkEntity
import com.pdfnote.storage.entity.FolderEntity
import com.pdfnote.storage.entity.NotebookEntity
import com.pdfnote.storage.entity.RecentFileEntity

@Database(
    entities = [
        NotebookEntity::class, FolderEntity::class, BookmarkEntity::class,
        RecentFileEntity::class, AnnotationEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PDFNoteDatabase : RoomDatabase() {
    abstract fun notebookDao(): NotebookDao
    abstract fun folderDao(): FolderDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun recentFileDao(): RecentFileDao
    abstract fun annotationDao(): AnnotationDao

    companion object {
        @Volatile private var INSTANCE: PDFNoteDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS annotations_new (" +
                    "id TEXT PRIMARY KEY NOT NULL, notebookId TEXT NOT NULL, pageIndex INTEGER NOT NULL, " +
                    "type TEXT NOT NULL, color INTEGER NOT NULL, strokeWidth REAL NOT NULL, " +
                    "toolType TEXT NOT NULL, opacity REAL NOT NULL, timestamp INTEGER NOT NULL, " +
                    "pointsJson TEXT NOT NULL, pdfX REAL NOT NULL DEFAULT 0, pdfY REAL NOT NULL DEFAULT 0, " +
                    "pdfWidth REAL NOT NULL DEFAULT 0, pdfHeight REAL NOT NULL DEFAULT 0, " +
                    "x REAL NOT NULL DEFAULT 0, y REAL NOT NULL DEFAULT 0, " +
                    "width REAL NOT NULL DEFAULT 0, height REAL NOT NULL DEFAULT 0, " +
                    "text TEXT NOT NULL DEFAULT '', fontSize REAL NOT NULL DEFAULT 14)")
                db.execSQL("DROP TABLE IF EXISTS annotations")
                db.execSQL("ALTER TABLE annotations_new RENAME TO annotations")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_annotations_notebook_page ON annotations(notebookId, pageIndex)")
            }
        }

        fun getInstance(context: Context): PDFNoteDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext, PDFNoteDatabase::class.java, "pdfnote_database"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
