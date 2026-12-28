package com.foliopulse.reader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        BookEntity::class,
        BookmarkEntity::class,
        FeedEntity::class,
        ArticleEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FolioPulseDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun feedDao(): FeedDao
    abstract fun articleDao(): ArticleDao

    companion object {
        @Volatile
        private var INSTANCE: FolioPulseDatabase? = null

        fun getInstance(context: Context): FolioPulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FolioPulseDatabase::class.java,
                    "foliopulse.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
