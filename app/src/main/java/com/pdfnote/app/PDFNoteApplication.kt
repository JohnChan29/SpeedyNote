package com.pdfnote.app

import android.app.Application
import com.pdfnote.storage.PDFNoteDatabase
import com.pdfnote.storage.repository.NotebookRepository

class PDFNoteApplication : Application() {

    val database by lazy { PDFNoteDatabase.getInstance(this) }
    val repository by lazy { NotebookRepository(database) }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: PDFNoteApplication
            private set
    }
}
