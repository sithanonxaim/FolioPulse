package com.foliopulse.reader.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.foliopulse.reader.FolioPulseApp
import com.foliopulse.reader.data.db.ArticleEntity
import com.foliopulse.reader.data.db.BookEntity
import com.foliopulse.reader.data.db.BookmarkEntity
import com.foliopulse.reader.data.db.FeedEntity
import com.foliopulse.reader.data.model.AmazonRegion
import com.foliopulse.reader.data.model.NewsCategory
import com.foliopulse.reader.data.model.ParsedBook
import com.foliopulse.reader.data.model.ReaderFont
import com.foliopulse.reader.data.model.ReaderSettings
import com.foliopulse.reader.data.model.ReaderTheme
import com.foliopulse.reader.data.model.ReadingMode
import com.foliopulse.reader.data.preferences.ReaderPreferencesRepository
import com.foliopulse.reader.data.repository.LibraryRepository
import com.foliopulse.reader.data.repository.NewsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class NewsFilter(val label: String) {
    ALL("All"),
    TECH("Tech"),
    AUTO("Auto"),
    GAMING("Gaming"),
    SPACE("Space"),
    CUSTOM("Custom"),
    SAVED("Saved");

    fun toCategoryOrNull(): NewsCategory? = when (this) {
        TECH -> NewsCategory.TECH
        AUTO -> NewsCategory.AUTO
        GAMING -> NewsCategory.GAMING
        SPACE -> NewsCategory.SPACE
        CUSTOM -> NewsCategory.CUSTOM
        ALL, SAVED -> null
    }
}

class MainViewModel(
    private val libraryRepository: LibraryRepository,
    private val newsRepository: NewsRepository,
    private val preferencesRepository: ReaderPreferencesRepository
) : ViewModel() {

    val books: StateFlow<List<BookEntity>> = libraryRepository.observeAllBooks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val feeds: StateFlow<List<FeedEntity>> = newsRepository.observeAllFeeds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val readerSettings: StateFlow<ReaderSettings> = preferencesRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderSettings())

    private val _selectedNewsFilter = MutableStateFlow(NewsFilter.ALL)
    val selectedNewsFilter: StateFlow<NewsFilter> = _selectedNewsFilter.asStateFlow()

    private val _newsSearchQuery = MutableStateFlow("")
    val newsSearchQuery: StateFlow<String> = _newsSearchQuery.asStateFlow()

    private val _isRefreshingNews = MutableStateFlow(false)
    val isRefreshingNews: StateFlow<Boolean> = _isRefreshingNews.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isAddingFeed = MutableStateFlow(false)
    val isAddingFeed: StateFlow<Boolean> = _isAddingFeed.asStateFlow()

    private val _folderImportStatus = MutableStateFlow<String?>(null)
    val folderImportStatus: StateFlow<String?> = _folderImportStatus.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val rawArticles: Flow<List<ArticleEntity>> = _selectedNewsFilter.flatMapLatest { filter ->
        when (filter) {
            NewsFilter.ALL -> newsRepository.observeAllArticles()
            NewsFilter.SAVED -> newsRepository.observeSavedArticles()
            else -> newsRepository.observeArticlesByCategory(filter.toCategoryOrNull() ?: NewsCategory.TECH)
        }
    }

    val filteredArticles: StateFlow<List<ArticleEntity>> = combine(
        rawArticles,
        _newsSearchQuery
    ) { articles, query ->
        val q = query.trim()
        if (q.isBlank()) {
            articles
        } else {
            articles.filter { article ->
                article.title.contains(q, ignoreCase = true) ||
                    article.summary.contains(q, ignoreCase = true) ||
                    article.feedTitle.contains(q, ignoreCase = true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            libraryRepository.seedStarterBooksIfEmpty()
            newsRepository.seedDefaultFeedsIfEmpty()
            refreshNews(silent = true)
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun postMessage(message: String) {
        _statusMessage.value = message
    }

    // --- Library Operations ---

    fun importBook(uri: Uri) {
        viewModelScope.launch {
            libraryRepository.importBookFromUri(uri)
                .onSuccess { book ->
                    if (book != null) {
                        val seriesSuffix = book.seriesName?.let { s ->
                            val idxStr = book.seriesIndex?.let { " #${com.foliopulse.reader.data.ebook.SeriesDetector.formatSeriesIndex(it)}" }.orEmpty()
                            " • $s$idxStr"
                        }.orEmpty()
                        _statusMessage.value = "Imported “${book.title}” (${book.format}$seriesSuffix)"
                    }
                }
                .onFailure { err ->
                    _statusMessage.value = "Import failed: ${err.message ?: "Unsupported file"}"
                }
        }
    }

    fun importFolder(treeUri: Uri) {
        if (_folderImportStatus.value != null) return
        viewModelScope.launch {
            _folderImportStatus.value = "Scanning folder for books…"
            try {
                libraryRepository.importFolderFromTreeUri(treeUri) { processed, total, name ->
                    _folderImportStatus.value = "Importing $processed/$total: $name"
                }.onSuccess { result ->
                    _statusMessage.value = when {
                        result.totalFound == 0 ->
                            "No EPUB, PDF, MD, HTML, or TXT books found in “${result.folderName}”."
                        result.importedCount == 0 && result.skippedDuplicates > 0 ->
                            "All ${result.skippedDuplicates} book(s) in “${result.folderName}” are already in your library."
                        else -> buildString {
                            append("Imported ${result.importedCount} book(s) from “${result.folderName}”")
                            if (result.detectedSeriesNames.isNotEmpty()) {
                                append(" (${result.detectedSeriesNames.joinToString(", ")})")
                            }
                            if (result.skippedDuplicates > 0) {
                                append(" • ${result.skippedDuplicates} already imported")
                            }
                            if (result.failedCount > 0) {
                                append(" • ${result.failedCount} failed")
                            }
                        }
                    }
                }.onFailure { err ->
                    _statusMessage.value = "Folder import failed: ${err.message ?: "Could not read folder"}"
                }
            } finally {
                _folderImportStatus.value = null
            }
        }
    }

    fun deleteBook(book: BookEntity) {
        viewModelScope.launch {
            libraryRepository.deleteBook(book)
            _statusMessage.value = "Removed “${book.title}” from library"
        }
    }

    fun observeBook(bookId: Long): Flow<BookEntity?> = libraryRepository.observeBook(bookId)

    fun observeBookmarks(bookId: Long): Flow<List<BookmarkEntity>> = libraryRepository.observeBookmarks(bookId)

    suspend fun loadParsedBook(book: BookEntity): Result<ParsedBook> = libraryRepository.loadParsedBook(book)

    fun updateBookProgress(
        bookId: Long,
        chapterIndex: Int,
        scrollOffset: Int,
        totalChapters: Int,
        progressPercentOverride: Int? = null
    ) {
        viewModelScope.launch {
            libraryRepository.updateProgress(bookId, chapterIndex, scrollOffset, totalChapters, progressPercentOverride)
        }
    }

    fun addBookmark(bookId: Long, chapterIndex: Int, chapterTitle: String, excerpt: String) {
        viewModelScope.launch {
            libraryRepository.addBookmark(bookId, chapterIndex, chapterTitle, excerpt)
            _statusMessage.value = "Bookmarked $chapterTitle"
        }
    }

    fun deleteBookmark(bookmark: BookmarkEntity) {
        viewModelScope.launch {
            libraryRepository.deleteBookmark(bookmark)
        }
    }

    // --- News & RSS Operations ---

    fun setNewsFilter(filter: NewsFilter) {
        _selectedNewsFilter.value = filter
    }

    fun setNewsSearchQuery(query: String) {
        _newsSearchQuery.value = query
    }

    fun refreshNews(silent: Boolean = false) {
        if (_isRefreshingNews.value) return
        viewModelScope.launch {
            _isRefreshingNews.value = true
            try {
                val category = _selectedNewsFilter.value.toCategoryOrNull()
                val summary = newsRepository.refreshFeeds(category)
                if (!silent) {
                    _statusMessage.value = when {
                        summary.feedsAttempted == 0 -> "No enabled feeds to refresh."
                        summary.feedsSucceeded == 0 -> "Could not reach feeds. Check your internet connection."
                        summary.newArticlesAdded > 0 ->
                            "Updated ${summary.feedsSucceeded}/${summary.feedsAttempted} feeds (+${summary.newArticlesAdded} new)"
                        else -> "All ${summary.feedsSucceeded} feeds are up to date."
                    }
                }
            } finally {
                _isRefreshingNews.value = false
            }
        }
    }

    fun observeArticle(articleId: Long): Flow<ArticleEntity?> = newsRepository.observeArticle(articleId)

    fun markArticleRead(articleId: Long) {
        viewModelScope.launch {
            newsRepository.setArticleRead(articleId, true)
        }
    }

    fun toggleArticleSaved(article: ArticleEntity) {
        viewModelScope.launch {
            newsRepository.toggleArticleSaved(article)
            _statusMessage.value = if (article.isSaved) "Removed from Saved" else "Saved for offline reading"
        }
    }

    fun fetchFullArticle(article: ArticleEntity, onFinished: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            newsRepository.fetchFullArticleContent(article)
                .onSuccess {
                    _statusMessage.value = "Loaded full article text"
                    onFinished(true)
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Could not extract full article"
                    onFinished(false)
                }
        }
    }

    fun addCustomFeed(url: String, title: String?, category: NewsCategory, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAddingFeed.value = true
            try {
                newsRepository.addCustomFeed(url, title, category)
                    .onSuccess { feed ->
                        _statusMessage.value = "Subscribed to ${feed.title}"
                        onSuccess()
                    }
                    .onFailure { err ->
                        _statusMessage.value = err.message ?: "Could not add RSS feed"
                    }
            } finally {
                _isAddingFeed.value = false
            }
        }
    }

    fun toggleFeedEnabled(feed: FeedEntity, enabled: Boolean) {
        viewModelScope.launch {
            newsRepository.setFeedEnabled(feed.id, enabled)
        }
    }

    fun deleteFeed(feed: FeedEntity) {
        viewModelScope.launch {
            newsRepository.deleteFeed(feed)
            _statusMessage.value = "Unsubscribed from ${feed.title}"
        }
    }

    fun restoreDefaultFeeds() {
        viewModelScope.launch {
            newsRepository.restoreMissingDefaultFeeds()
            _statusMessage.value = "Restored curated Tech, Auto, Gaming & Space feeds"
            refreshNews(silent = true)
        }
    }

    fun clearArticleCache() {
        viewModelScope.launch {
            newsRepository.clearArticleCache()
            _statusMessage.value = "Cleared unsaved news cache"
        }
    }

    suspend fun exportOpml(): String = newsRepository.exportOpml(feeds.value)

    fun importOpml(xml: String) {
        viewModelScope.launch {
            val added = newsRepository.importOpml(xml)
            _statusMessage.value = if (added > 0) {
                "Imported $added feed(s) from OPML"
            } else {
                "No new feeds found in OPML"
            }
            if (added > 0) refreshNews(silent = true)
        }
    }

    // --- Reader & Kindle Preferences ---

    fun setReaderTheme(theme: ReaderTheme) {
        viewModelScope.launch { preferencesRepository.setTheme(theme) }
    }

    fun setReaderFont(font: ReaderFont) {
        viewModelScope.launch { preferencesRepository.setFont(font) }
    }

    fun setFontSize(sizeSp: Float) {
        viewModelScope.launch { preferencesRepository.setFontSize(sizeSp) }
    }

    fun setLineHeight(multiplier: Float) {
        viewModelScope.launch { preferencesRepository.setLineHeight(multiplier) }
    }

    fun setHorizontalMargin(marginDp: Int) {
        viewModelScope.launch { preferencesRepository.setHorizontalMargin(marginDp) }
    }

    fun setReadingMode(mode: ReadingMode) {
        viewModelScope.launch { preferencesRepository.setReadingMode(mode) }
    }

    fun setAmazonRegion(region: AmazonRegion) {
        viewModelScope.launch { preferencesRepository.setAmazonRegion(region) }
    }

    fun setKindleDesktopMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setKindleDesktopMode(enabled) }
    }

    fun setKindleTintMode(mode: String) {
        viewModelScope.launch { preferencesRepository.setKindleTintMode(mode) }
    }

    companion object {
        fun factory(app: FolioPulseApp): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(
                    libraryRepository = app.libraryRepository,
                    newsRepository = app.newsRepository,
                    preferencesRepository = app.preferencesRepository
                ) as T
            }
        }
    }
}
