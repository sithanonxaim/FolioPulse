package com.foliopulse.reader.data.ebook

import com.foliopulse.reader.data.model.BookChapter

data class BookPage(
    val pageIndex: Int,
    val chapterIndex: Int,
    val pageInChapter: Int,
    val chapterTitle: String,
    val showChapterHeader: Boolean,
    val paragraphs: List<String>
)

object BookPaginator {

    /**
     * Splits all [chapters] into screen-sized [BookPage] items so horizontal swipe
     * turns pages both within long chapters and seamlessly across chapter boundaries.
     */
    fun paginateBook(
        chapters: List<BookChapter>,
        maxCharsPerLine: Int,
        maxLinesPerPage: Int
    ): List<BookPage> {
        if (chapters.isEmpty()) return emptyList()

        val safeCharsPerLine = maxCharsPerLine.coerceAtLeast(16)
        val safeLinesPerPage = maxLinesPerPage.coerceAtLeast(6)
        val pages = mutableListOf<BookPage>()

        for (chapter in chapters) {
            val chapterPages = paginateChapter(
                chapter = chapter,
                maxCharsPerLine = safeCharsPerLine,
                maxLinesPerPage = safeLinesPerPage,
                startPageIndex = pages.size
            )
            pages.addAll(chapterPages)
        }

        return pages
    }

    private fun paginateChapter(
        chapter: BookChapter,
        maxCharsPerLine: Int,
        maxLinesPerPage: Int,
        startPageIndex: Int
    ): List<BookPage> {
        val result = mutableListOf<BookPage>()
        var currentParagraphs = mutableListOf<String>()
        var isFirstPageOfChapter = true

        // Reserve lines for the chapter heading + divider on the first page of each chapter
        val headerLines = (estimateWrappedLines(chapter.title, (maxCharsPerLine * 0.78f).toInt().coerceAtLeast(12)) + 2)
            .coerceAtMost((maxLinesPerPage / 2).coerceAtLeast(3))
        var usedLines = headerLines

        fun flushPage() {
            if (currentParagraphs.isEmpty() && !isFirstPageOfChapter) return
            result.add(
                BookPage(
                    pageIndex = startPageIndex + result.size,
                    chapterIndex = chapter.index,
                    pageInChapter = result.size,
                    chapterTitle = chapter.title,
                    showChapterHeader = isFirstPageOfChapter,
                    paragraphs = currentParagraphs.toList()
                )
            )
            currentParagraphs = mutableListOf()
            isFirstPageOfChapter = false
            usedLines = 0
        }

        val paragraphQueue = ArrayDeque<String>()
        chapter.paragraphs.filter { it.isNotBlank() }.forEach { paragraphQueue.addLast(it) }

        if (paragraphQueue.isEmpty()) {
            flushPage()
            return result
        }

        while (paragraphQueue.isNotEmpty()) {
            val paragraph = paragraphQueue.removeFirst()
            val spacingLines = if (currentParagraphs.isEmpty()) 0 else 1
            val neededLines = estimateWrappedLines(paragraph, maxCharsPerLine)
            val remainingLines = maxLinesPerPage - usedLines - spacingLines

            when {
                neededLines <= remainingLines -> {
                    currentParagraphs.add(paragraph)
                    usedLines += spacingLines + neededLines
                }

                // Doesn't fit on current page, and current page already has content:
                // if the paragraph fits cleanly on a fresh page, move it to the next page.
                currentParagraphs.isNotEmpty() && neededLines <= maxLinesPerPage -> {
                    flushPage()
                    paragraphQueue.addFirst(paragraph)
                }

                // Very long paragraph: split cleanly at word boundaries across pages.
                else -> {
                    val budgetLines = if (remainingLines >= 3) {
                        remainingLines
                    } else {
                        if (currentParagraphs.isNotEmpty() || isFirstPageOfChapter) {
                            flushPage()
                        }
                        maxLinesPerPage
                    }

                    val (head, tail) = splitParagraphToFitLines(paragraph, maxCharsPerLine, budgetLines)
                    if (head.isNotBlank()) {
                        currentParagraphs.add(head)
                    }
                    flushPage()
                    if (tail.isNotBlank()) {
                        paragraphQueue.addFirst(tail)
                    }
                }
            }
        }

        if (currentParagraphs.isNotEmpty() || result.isEmpty()) {
            flushPage()
        }

        return result
    }

    fun estimateWrappedLines(text: String, maxCharsPerLine: Int): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        val width = maxCharsPerLine.coerceAtLeast(1)
        val words = trimmed.split(Regex("\\s+"))
        var lines = 1
        var currentLineLen = 0

        for (word in words) {
            if (currentLineLen == 0) {
                if (word.length <= width) {
                    currentLineLen = word.length
                } else {
                    lines += (word.length - 1) / width
                    currentLineLen = word.length % width
                    if (currentLineLen == 0) currentLineLen = width
                }
            } else if (currentLineLen + 1 + word.length <= width) {
                currentLineLen += 1 + word.length
            } else {
                lines++
                if (word.length <= width) {
                    currentLineLen = word.length
                } else {
                    lines += (word.length - 1) / width
                    currentLineLen = word.length % width
                    if (currentLineLen == 0) currentLineLen = width
                }
            }
        }
        return lines
    }

    private fun splitParagraphToFitLines(
        text: String,
        maxCharsPerLine: Int,
        maxLines: Int
    ): Pair<String, String> {
        val words = text.trim().split(Regex("\\s+"))
        if (words.size <= 1) {
            val maxChars = (maxCharsPerLine * maxLines).coerceAtLeast(24)
            return if (text.length <= maxChars) {
                text to ""
            } else {
                text.substring(0, maxChars) to text.substring(maxChars)
            }
        }

        val width = maxCharsPerLine.coerceAtLeast(1)
        val allowedLines = maxLines.coerceAtLeast(1)
        var linesUsed = 1
        var currentLineLen = 0
        var splitIndex = 0

        for (i in words.indices) {
            val word = words[i]
            val nextLen = if (currentLineLen == 0) word.length else currentLineLen + 1 + word.length
            if (nextLen <= width) {
                currentLineLen = nextLen
                splitIndex = i + 1
            } else {
                if (linesUsed >= allowedLines) {
                    break
                }
                linesUsed++
                currentLineLen = word.length.coerceAtMost(width)
                splitIndex = i + 1
            }
        }

        if (splitIndex == 0) splitIndex = 1
        val head = words.subList(0, splitIndex).joinToString(" ")
        val tail = if (splitIndex < words.size) words.subList(splitIndex, words.size).joinToString(" ") else ""
        return head to tail
    }
}
