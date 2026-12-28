package com.foliopulse.reader.data.repository

import com.foliopulse.reader.data.db.ArticleDao
import com.foliopulse.reader.data.db.ArticleEntity
import com.foliopulse.reader.data.db.FeedDao
import com.foliopulse.reader.data.db.FeedEntity
import com.foliopulse.reader.data.model.NewsCategory
import com.foliopulse.reader.data.rss.ArticleContentExtractor
import com.foliopulse.reader.data.rss.DefaultFeeds
import com.foliopulse.reader.data.rss.OpmlHelper
import com.foliopulse.reader.data.rss.RssFeedParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class SyncSummary(
    val feedsAttempted: Int,
    val feedsSucceeded: Int,
    val newArticlesAdded: Int
)

class NewsRepository(
    private val feedDao: FeedDao,
    private val articleDao: ArticleDao,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val userAgent = "FolioPulse/1.0 (Android RSS Reader; +https://foliopulse.app)"

    fun observeAllFeeds(): Flow<List<FeedEntity>> = feedDao.observeAllFeeds()

    fun observeAllArticles(): Flow<List<ArticleEntity>> = articleDao.observeAllArticles()

    fun observeArticlesByCategory(category: NewsCategory): Flow<List<ArticleEntity>> =
        articleDao.observeArticlesByCategory(category.name)

    fun observeSavedArticles(): Flow<List<ArticleEntity>> = articleDao.observeSavedArticles()

    fun observeArticle(articleId: Long): Flow<ArticleEntity?> = articleDao.observeArticleById(articleId)

    suspend fun seedDefaultFeedsIfEmpty() = withContext(Dispatchers.IO) {
        if (feedDao.getFeedCount() == 0) {
            feedDao.insertFeeds(DefaultFeeds.curatedFeeds)
        }
    }

    suspend fun restoreMissingDefaultFeeds() = withContext(Dispatchers.IO) {
        feedDao.insertFeeds(DefaultFeeds.curatedFeeds)
    }

    suspend fun refreshFeeds(category: NewsCategory? = null): SyncSummary = withContext(Dispatchers.IO) {
        val targets = if (category == null) {
            feedDao.getEnabledFeeds()
        } else {
            feedDao.getEnabledFeedsByCategory(category.name)
        }

        if (targets.isEmpty()) return@withContext SyncSummary(0, 0, 0)

        var succeeded = 0
        var totalInserted = 0

        coroutineScope {
            val results = targets.map { feed ->
                async {
                    fetchAndStoreFeed(feed)
                }
            }.awaitAll()

            for (res in results) {
                if (res.isSuccess) {
                    succeeded++
                    totalInserted += res.getOrDefault(0)
                }
            }
        }

        // Prune unsaved articles older than 14 days
        val fourteenDaysAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(14)
        articleDao.pruneOldArticles(fourteenDaysAgo)

        SyncSummary(
            feedsAttempted = targets.size,
            feedsSucceeded = succeeded,
            newArticlesAdded = totalInserted
        )
    }

    private suspend fun fetchAndStoreFeed(feed: FeedEntity): Result<Int> {
        return runCatching {
            val xml = fetchUrlBody(feed.url)
            val parsed = RssFeedParser.parse(xml, feed.url)
            val now = System.currentTimeMillis()

            val entities = parsed.items.take(35).map { item ->
                ArticleEntity(
                    feedId = feed.id,
                    feedTitle = feed.title,
                    category = feed.category,
                    title = item.title,
                    link = item.link,
                    author = item.author,
                    summary = item.summary,
                    fullContent = item.fullContent,
                    imageUrl = item.imageUrl,
                    publishedAt = item.publishedAt,
                    fetchedAt = now
                )
            }

            val insertedIds = articleDao.insertArticles(entities)
            val newlyInserted = insertedIds.count { it != -1L }
            feedDao.updateFetchStatus(feed.id, now, null)
            newlyInserted
        }.onFailure { err ->
            feedDao.updateFetchStatus(
                feed.id,
                System.currentTimeMillis(),
                err.message?.take(120) ?: "Failed to fetch feed"
            )
        }
    }

    suspend fun addCustomFeed(
        rawUrl: String,
        customTitle: String?,
        category: NewsCategory
    ): Result<FeedEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = rawUrl.trim().let {
                if (!it.startsWith("http://", true) && !it.startsWith("https://", true)) "https://$it" else it
            }

            val existing = feedDao.getFeedByUrl(normalizedUrl)
            require(existing == null) { "This RSS feed is already in your subscriptions." }

            val xml = fetchUrlBody(normalizedUrl)
            val parsed = RssFeedParser.parse(xml, normalizedUrl)
            require(parsed.items.isNotEmpty() || parsed.title.isNotBlank()) {
                "URL does not appear to be a valid RSS or Atom feed."
            }

            val feed = FeedEntity(
                title = customTitle?.takeIf { it.isNotBlank() } ?: parsed.title,
                url = normalizedUrl,
                siteUrl = parsed.siteUrl,
                category = category.name,
                isEnabled = true,
                isDefault = false,
                lastFetchedAt = System.currentTimeMillis()
            )
            val feedId = feedDao.insertFeed(feed)
            val savedFeed = feed.copy(id = feedId)

            val articles = parsed.items.take(35).map { item ->
                ArticleEntity(
                    feedId = feedId,
                    feedTitle = savedFeed.title,
                    category = savedFeed.category,
                    title = item.title,
                    link = item.link,
                    author = item.author,
                    summary = item.summary,
                    fullContent = item.fullContent,
                    imageUrl = item.imageUrl,
                    publishedAt = item.publishedAt
                )
            }
            articleDao.insertArticles(articles)
            savedFeed
        }
    }

    suspend fun fetchFullArticleContent(article: ArticleEntity): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val html = fetchUrlBody(article.link)
            val extracted = ArticleContentExtractor.extractReadableArticle(html, article.link)
            require(extracted.length > 100) { "Could not extract additional text from this webpage." }
            articleDao.updateFullContent(article.id, extracted)
            extracted
        }
    }

    suspend fun setArticleRead(articleId: Long, isRead: Boolean) {
        articleDao.setRead(articleId, isRead)
    }

    suspend fun toggleArticleSaved(article: ArticleEntity) {
        articleDao.setSaved(article.id, !article.isSaved)
    }

    suspend fun setFeedEnabled(feedId: Long, enabled: Boolean) {
        feedDao.setFeedEnabled(feedId, enabled)
    }

    suspend fun deleteFeed(feed: FeedEntity) {
        feedDao.deleteFeed(feed)
    }

    suspend fun clearArticleCache() {
        articleDao.clearUnsavedCache()
    }

    suspend fun exportOpml(feeds: List<FeedEntity>): String = OpmlHelper.exportToOpml(feeds)

    suspend fun importOpml(opmlXml: String): Int = withContext(Dispatchers.IO) {
        val parsed = OpmlHelper.parseOpml(opmlXml)
        var added = 0
        for (feed in parsed) {
            if (feedDao.insertFeed(feed) != -1L) added++
        }
        added
    }

    private fun fetchUrlBody(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, text/html, */*")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code} ${response.message}")
            }
            return response.body?.string() ?: error("Empty response body")
        }
    }
}
