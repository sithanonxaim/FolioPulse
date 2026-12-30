package com.foliopulse.reader.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY CASE WHEN lastOpenedAt > 0 THEN lastOpenedAt ELSE addedAt END DESC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
    suspend fun getBookById(bookId: Long): BookEntity?

    @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
    fun observeBookById(bookId: Long): Flow<BookEntity?>

    @Query("SELECT COUNT(*) FROM books")
    suspend fun getBookCount(): Int

    @Query(
        """
        SELECT * FROM books 
        WHERE (originalFileName != '' AND originalFileName = :originalFileName AND IFNULL(seriesName, '') = IFNULL(:seriesName, ''))
           OR (title = :title AND format = :format AND IFNULL(seriesName, '') = IFNULL(:seriesName, ''))
        LIMIT 1
        """
    )
    suspend fun findExistingBook(originalFileName: String, title: String, format: String, seriesName: String?): BookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(book: BookEntity): Long

    @Update
    suspend fun updateBook(book: BookEntity)

    @Query(
        """
        UPDATE books 
        SET currentChapter = :chapter,
            currentScrollOffset = :scrollOffset,
            progressPercent = :progressPercent,
            lastOpenedAt = :openedAt
        WHERE id = :bookId
        """
    )
    suspend fun updateReadingProgress(
        bookId: Long,
        chapter: Int,
        scrollOffset: Int,
        progressPercent: Int,
        openedAt: Long = System.currentTimeMillis()
    )

    @Delete
    suspend fun deleteBook(book: BookEntity)

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY createdAt DESC")
    fun observeBookmarksForBook(bookId: Long): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Delete
    suspend fun deleteBookmark(bookmark: BookmarkEntity)
}

@Dao
interface FeedDao {
    @Query("SELECT * FROM feeds ORDER BY category ASC, title ASC")
    fun observeAllFeeds(): Flow<List<FeedEntity>>

    @Query("SELECT * FROM feeds WHERE isEnabled = 1")
    suspend fun getEnabledFeeds(): List<FeedEntity>

    @Query("SELECT * FROM feeds WHERE isEnabled = 1 AND category = :category")
    suspend fun getEnabledFeedsByCategory(category: String): List<FeedEntity>

    @Query("SELECT * FROM feeds WHERE url = :url LIMIT 1")
    suspend fun getFeedByUrl(url: String): FeedEntity?

    @Query("SELECT COUNT(*) FROM feeds")
    suspend fun getFeedCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFeed(feed: FeedEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFeeds(feeds: List<FeedEntity>)

    @Update
    suspend fun updateFeed(feed: FeedEntity)

    @Query("UPDATE feeds SET isEnabled = :enabled WHERE id = :feedId")
    suspend fun setFeedEnabled(feedId: Long, enabled: Boolean)

    @Query("UPDATE feeds SET lastFetchedAt = :timestamp, lastError = :error WHERE id = :feedId")
    suspend fun updateFetchStatus(feedId: Long, timestamp: Long, error: String?)

    @Delete
    suspend fun deleteFeed(feed: FeedEntity)
}

@Dao
interface ArticleDao {
    @Query(
        """
        SELECT a.* FROM articles a
        INNER JOIN feeds f ON a.feedId = f.id
        WHERE f.isEnabled = 1
        ORDER BY a.publishedAt DESC
        LIMIT 300
        """
    )
    fun observeAllArticles(): Flow<List<ArticleEntity>>

    @Query(
        """
        SELECT a.* FROM articles a
        INNER JOIN feeds f ON a.feedId = f.id
        WHERE f.isEnabled = 1 AND a.category = :category
        ORDER BY a.publishedAt DESC
        LIMIT 150
        """
    )
    fun observeArticlesByCategory(category: String): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE isSaved = 1 ORDER BY publishedAt DESC")
    fun observeSavedArticles(): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE id = :articleId LIMIT 1")
    fun observeArticleById(articleId: Long): Flow<ArticleEntity?>

    @Query("SELECT * FROM articles WHERE id = :articleId LIMIT 1")
    suspend fun getArticleById(articleId: Long): ArticleEntity?

    @Query("SELECT * FROM articles WHERE link = :link LIMIT 1")
    suspend fun getArticleByLink(link: String): ArticleEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArticles(articles: List<ArticleEntity>): List<Long>

    @Query("UPDATE articles SET isRead = :isRead WHERE id = :articleId")
    suspend fun setRead(articleId: Long, isRead: Boolean)

    @Query("UPDATE articles SET isSaved = :isSaved WHERE id = :articleId")
    suspend fun setSaved(articleId: Long, isSaved: Boolean)

    @Query("UPDATE articles SET fullContent = :fullContent WHERE id = :articleId")
    suspend fun updateFullContent(articleId: Long, fullContent: String)

    @Query("DELETE FROM articles WHERE isSaved = 0 AND fetchedAt < :olderThanMillis")
    suspend fun pruneOldArticles(olderThanMillis: Long)

    @Query("DELETE FROM articles WHERE isSaved = 0")
    suspend fun clearUnsavedCache()
}
