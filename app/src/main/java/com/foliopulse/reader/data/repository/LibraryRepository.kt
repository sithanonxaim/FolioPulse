package com.foliopulse.reader.data.repository

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.foliopulse.reader.data.db.BookDao
import com.foliopulse.reader.data.db.BookEntity
import com.foliopulse.reader.data.db.BookmarkEntity
import com.foliopulse.reader.data.ebook.EbookParser
import com.foliopulse.reader.data.ebook.SampleLibrarySeeder
import com.foliopulse.reader.data.model.BookFormat
import com.foliopulse.reader.data.model.ParsedBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class LibraryRepository(
    private val context: Context,
    private val bookDao: BookDao
) {
    private val booksDir: File
        get() = File(context.filesDir, "books").apply { mkdirs() }

    private val coverPalette = listOf(
        0xFF1E3A5F,
        0xFF7C2D12,
        0xFF14532D,
        0xFF4C1D95,
        0xFF831843,
        0xFF164E63,
        0xFF3F3F46
    )

    fun observeAllBooks(): Flow<List<BookEntity>> = bookDao.observeAllBooks()

    fun observeBook(bookId: Long): Flow<BookEntity?> = bookDao.observeBookById(bookId)

    fun observeBookmarks(bookId: Long): Flow<List<BookmarkEntity>> = bookDao.observeBookmarksForBook(bookId)

    suspend fun seedStarterBooksIfEmpty() = withContext(Dispatchers.IO) {
        if (bookDao.getBookCount() > 0) return@withContext

        val welcomeFile = File(booksDir, "welcome_foliopulse.epub")
        SampleLibrarySeeder.createWelcomeEpub(welcomeFile)
        val parsedWelcome = EbookParser.parseFile(welcomeFile, BookFormat.EPUB)
        bookDao.insertBook(
            BookEntity(
                title = parsedWelcome.title,
                author = parsedWelcome.author,
                format = BookFormat.EPUB.name,
                filePath = welcomeFile.absolutePath,
                coverColorHex = coverPalette[0],
                description = parsedWelcome.description,
                totalChapters = parsedWelcome.chapters.size
            )
        )

        val spaceFile = File(booksDir, "orbital_horizons.md")
        SampleLibrarySeeder.createSpaceflightSampleMarkdown(spaceFile)
        val parsedSpace = EbookParser.parseFile(spaceFile, BookFormat.MD)
        bookDao.insertBook(
            BookEntity(
                title = parsedSpace.title,
                author = "FolioPulse Classics",
                format = BookFormat.MD.name,
                filePath = spaceFile.absolutePath,
                coverColorHex = coverPalette[5],
                description = "From Sputnik and Apollo to reusable orbital boosters and L2 telescopes.",
                totalChapters = parsedSpace.chapters.size
            )
        )
    }

    suspend fun importBookFromUri(uri: Uri): Result<BookEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri) ?: "imported_book_${System.currentTimeMillis()}.epub"
            val format = BookFormat.fromFilename(displayName)
            val safeFileName = "${System.currentTimeMillis()}_${displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
            val destFile = File(booksDir, safeFileName)

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: error("Could not read selected file")

            val parsed = EbookParser.parseFile(destFile, format)
            val totalUnits = if (format == BookFormat.PDF) {
                getPdfPageCount(destFile)
            } else {
                parsed.chapters.size.coerceAtLeast(1)
            }

            val color = coverPalette[Math.abs(parsed.title.hashCode()) % coverPalette.size]
            val entity = BookEntity(
                title = parsed.title.ifBlank { displayName.substringBeforeLast('.') },
                author = parsed.author,
                format = format.name,
                filePath = destFile.absolutePath,
                coverColorHex = color,
                description = parsed.description,
                totalChapters = totalUnits
            )
            val id = bookDao.insertBook(entity)
            entity.copy(id = id)
        }
    }

    suspend fun loadParsedBook(book: BookEntity): Result<ParsedBook> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(book.filePath)
            require(file.exists()) { "Book file not found on device storage." }
            EbookParser.parseFile(file, BookFormat.fromString(book.format))
        }
    }

    suspend fun updateProgress(
        bookId: Long,
        chapterIndex: Int,
        scrollOffset: Int,
        totalChapters: Int,
        progressPercentOverride: Int? = null
    ) {
        val safeTotal = totalChapters.coerceAtLeast(1)
        val percent = progressPercentOverride?.coerceIn(0, 100)
            ?: (((chapterIndex + 1).toFloat() / safeTotal.toFloat()) * 100f).toInt().coerceIn(0, 100)
        bookDao.updateReadingProgress(
            bookId = bookId,
            chapter = chapterIndex.coerceIn(0, safeTotal - 1),
            scrollOffset = scrollOffset,
            progressPercent = percent
        )
    }

    suspend fun addBookmark(bookId: Long, chapterIndex: Int, chapterTitle: String, excerpt: String) {
        bookDao.insertBookmark(
            BookmarkEntity(
                bookId = bookId,
                chapterIndex = chapterIndex,
                chapterTitle = chapterTitle,
                excerpt = excerpt.take(160)
            )
        )
    }

    suspend fun deleteBookmark(bookmark: BookmarkEntity) {
        bookDao.deleteBookmark(bookmark)
    }

    suspend fun deleteBook(book: BookEntity) = withContext(Dispatchers.IO) {
        bookDao.deleteBook(book)
        runCatching { File(book.filePath).delete() }
    }

    private fun getPdfPageCount(file: File): Int {
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount.coerceAtLeast(1)
                }
            }
        }.getOrDefault(1)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
