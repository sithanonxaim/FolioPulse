package com.foliopulse.reader

import android.app.Application
import com.foliopulse.reader.data.db.FolioPulseDatabase
import com.foliopulse.reader.data.preferences.ReaderPreferencesRepository
import com.foliopulse.reader.data.repository.LibraryRepository
import com.foliopulse.reader.data.repository.NewsRepository

class FolioPulseApp : Application() {
    val database: FolioPulseDatabase by lazy { FolioPulseDatabase.getInstance(this) }
    val preferencesRepository: ReaderPreferencesRepository by lazy { ReaderPreferencesRepository(this) }
    val libraryRepository: LibraryRepository by lazy { LibraryRepository(this, database.bookDao()) }
    val newsRepository: NewsRepository by lazy { NewsRepository(database.feedDao(), database.articleDao()) }
}
