package com.foliopulse.reader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookEntity::class,
        BookmarkEntity::class,
        FeedEntity::class,
        ArticleEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class FolioPulseDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun feedDao(): FeedDao
    abstract fun articleDao(): ArticleDao

    companion object {
        @Volatile
        private var INSTANCE: FolioPulseDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN seriesName TEXT")
                db.execSQL("ALTER TABLE books ADD COLUMN seriesIndex REAL")
                db.execSQL("ALTER TABLE books ADD COLUMN originalFileName TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): FolioPulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FolioPulseDatabase::class.java,
                    "foliopulse.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
