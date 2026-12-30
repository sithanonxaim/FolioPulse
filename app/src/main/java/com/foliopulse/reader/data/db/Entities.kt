package com.foliopulse.reader.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String,
    val format: String,
    val filePath: String,
    val coverColorHex: Long,
    val description: String = "",
    val totalChapters: Int = 1,
    val currentChapter: Int = 0,
    val currentScrollOffset: Int = 0,
    val progressPercent: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0,
    val seriesName: String? = null,
    val seriesIndex: Double? = null,
    val originalFileName: String = ""
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val chapterIndex: Int,
    val chapterTitle: String,
    val excerpt: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "feeds",
    indices = [Index(value = ["url"], unique = true)]
)
data class FeedEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val siteUrl: String = "",
    val category: String,
    val isEnabled: Boolean = true,
    val isDefault: Boolean = false,
    val lastFetchedAt: Long = 0,
    val lastError: String? = null
)

@Entity(
    tableName = "articles",
    foreignKeys = [
        ForeignKey(
            entity = FeedEntity::class,
            parentColumns = ["id"],
            childColumns = ["feedId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("feedId"),
        Index(value = ["link"], unique = true),
        Index("category"),
        Index("publishedAt")
    ]
)
data class ArticleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val feedId: Long,
    val feedTitle: String,
    val category: String,
    val title: String,
    val link: String,
    val author: String = "",
    val summary: String = "",
    val fullContent: String = "",
    val imageUrl: String? = null,
    val publishedAt: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val isSaved: Boolean = false,
    val fetchedAt: Long = System.currentTimeMillis()
)
