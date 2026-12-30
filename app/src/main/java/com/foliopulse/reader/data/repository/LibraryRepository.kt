package com.foliopulse.reader.data.repository

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.foliopulse.reader.data.db.BookDao
import com.foliopulse.reader.data.db.BookEntity
import com.foliopulse.reader.data.db.BookmarkEntity
import com.foliopulse.reader.data.ebook.EbookParser
import com.foliopulse.reader.data.ebook.SampleLibrarySeeder
import com.foliopulse.reader.data.ebook.SeriesDetector
import com.foliopulse.reader.data.model.BookFormat
import com.foliopulse.reader.data.model.ParsedBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class FolderImportResult(
    val folderName: String,
    val totalFound: Int,
    val importedCount: Int,
    val skippedDuplicates: Int,
    val failedCount: Int,
    val detectedSeriesNames: List<String>
)

private data class FolderBookCandidate(
    val documentFile: DocumentFile,
    val displayName: String,
    val parentFolderName: String
)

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
                totalChapters = parsedWelcome.chapters.size,
                originalFileName = "welcome_foliopulse.epub"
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
                totalChapters = parsedSpace.chapters.size,
                originalFileName = "orbital_horizons.md"
            )
        )
    }

    suspend fun importBookFromUri(
        uri: Uri,
        overrideDisplayName: String? = null,
        folderName: String? = null,
        folderHasMultipleBooks: Boolean = false,
        skipIfDuplicate: Boolean = false
    ): Result<BookEntity?> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = overrideDisplayName
                ?: queryDisplayName(uri)
                ?: "imported_book_${System.currentTimeMillis()}.epub"
            val format = BookFormat.fromFilename(displayName)
            val safeFileName = "${System.currentTimeMillis()}_${displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
            val destFile = File(booksDir, safeFileName)

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: error("Could not read selected file")

            val parsed = runCatching { EbookParser.parseFile(destFile, format) }.getOrElse { err ->
                destFile.delete()
                throw err
            }

            val resolvedTitle = parsed.title.ifBlank { displayName.substringBeforeLast('.') }
            val seriesInfo = SeriesDetector.detectSeriesInfo(
                metadataSeries = parsed.seriesName,
                metadataIndex = parsed.seriesIndex,
                title = resolvedTitle,
                fileName = displayName,
                folderName = folderName,
                folderHasMultipleBooks = folderHasMultipleBooks
            )

            if (skipIfDuplicate) {
                val existing = bookDao.findExistingBook(
                    originalFileName = displayName,
                    title = resolvedTitle,
                    format = format.name,
                    seriesName = seriesInfo.seriesName
                )
                if (existing != null) {
                    destFile.delete()
                    return@runCatching null
                }
            }

            val totalUnits = if (format == BookFormat.PDF) {
                getPdfPageCount(destFile)
            } else {
                parsed.chapters.size.coerceAtLeast(1)
            }

            val colorKey = seriesInfo.seriesName ?: resolvedTitle
            val color = coverPalette[Math.abs(colorKey.hashCode()) % coverPalette.size]
            val entity = BookEntity(
                title = resolvedTitle,
                author = parsed.author,
                format = format.name,
                filePath = destFile.absolutePath,
                coverColorHex = color,
                description = parsed.description,
                totalChapters = totalUnits,
                seriesName = seriesInfo.seriesName,
                seriesIndex = seriesInfo.seriesIndex,
                originalFileName = displayName
            )
            val id = bookDao.insertBook(entity)
            entity.copy(id = id)
        }
    }

    suspend fun importFolderFromTreeUri(
        treeUri: Uri,
        onProgress: (processed: Int, total: Int, currentName: String) -> Unit = { _, _, _ -> }
    ): Result<FolderImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("Unable to access the selected folder.")
            val rootName = rootDoc.name?.trim().orEmpty().ifBlank { "Imported Folder" }

            // Recursively scan for supported ebook files
            val candidates = mutableListOf<FolderBookCandidate>()
            collectSupportedBooks(rootDoc, rootName, candidates, depth = 0)

            if (candidates.isEmpty()) {
                return@runCatching FolderImportResult(
                    folderName = rootName,
                    totalFound = 0,
                    importedCount = 0,
                    skippedDuplicates = 0,
                    failedCount = 0,
                    detectedSeriesNames = emptyList()
                )
            }

            // Group by immediate parent folder and sort naturally so series import in clean sequence
            val groupedByFolder = candidates.groupBy { it.parentFolderName }
            val orderedQueue = groupedByFolder.entries
                .sortedWith { a, b -> SeriesDetector.compareNatural(a.key, b.key) }
                .flatMap { (_, list) ->
                    list.sortedWith { a, b -> SeriesDetector.compareNatural(a.displayName, b.displayName) }
                }

            var imported = 0
            var skipped = 0
            var failed = 0
            val seriesNames = linkedSetOf<String>()

            orderedQueue.forEachIndexed { index, candidate ->
                onProgress(index + 1, orderedQueue.size, candidate.displayName)
                val folderCount = groupedByFolder[candidate.parentFolderName]?.size ?: 1
                val res = importBookFromUri(
                    uri = candidate.documentFile.uri,
                    overrideDisplayName = candidate.displayName,
                    folderName = candidate.parentFolderName,
                    folderHasMultipleBooks = folderCount >= 2,
                    skipIfDuplicate = true
                )
                res.onSuccess { book ->
                    if (book != null) {
                        imported++
                        book.seriesName?.let { seriesNames.add(it) }
                    } else {
                        skipped++
                    }
                }.onFailure {
                    failed++
                }
            }

            FolderImportResult(
                folderName = rootName,
                totalFound = orderedQueue.size,
                importedCount = imported,
                skippedDuplicates = skipped,
                failedCount = failed,
                detectedSeriesNames = seriesNames.toList()
            )
        }
    }

    private fun collectSupportedBooks(
        directory: DocumentFile,
        folderName: String,
        out: MutableList<FolderBookCandidate>,
        depth: Int
    ) {
        if (depth > 6) return
        val children = directory.listFiles()
        for (child in children) {
            val name = child.name?.trim().orEmpty()
            if (name.isBlank() || name.startsWith(".")) continue
            if (child.isDirectory) {
                collectSupportedBooks(child, name, out, depth + 1)
            } else if (child.isFile && BookFormat.isSupportedFilename(name)) {
                out.add(
                    FolderBookCandidate(
                        documentFile = child,
                        displayName = name,
                        parentFolderName = folderName
                    )
                )
            }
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
