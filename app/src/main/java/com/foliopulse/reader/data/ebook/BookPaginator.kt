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

data class MeasuredLineBlock(
    val lineCount: Int,
    val totalHeightPx: Float,
    val lineBottomsPx: FloatArray,
    val lineStarts: IntArray,
    val lineEnds: IntArray
)

fun interface TextBlockMeasurer {
    fun measure(text: String, isQuote: Boolean, isHeader: Boolean): MeasuredLineBlock
}

object BookPaginator {

    /**
     * Paginates all [chapters] using exact measured line pixel metrics so every page
     * fills cleanly down to the bottom margin without awkward gaps or vertical clipping.
     */
    fun paginateBookMeasured(
        chapters: List<BookChapter>,
        pageHeightPx: Float,
        paragraphSpacingPx: Float,
        headerExtraPx: Float,
        measurer: TextBlockMeasurer
    ): List<BookPage> {
        if (chapters.isEmpty()) return emptyList()
        val safePageHeight = pageHeightPx.coerceAtLeast(64f)
        val pages = mutableListOf<BookPage>()

        for (chapter in chapters) {
            val chapterPages = paginateChapterMeasured(
                chapter = chapter,
                pageHeightPx = safePageHeight,
                paragraphSpacingPx = paragraphSpacingPx,
                headerExtraPx = headerExtraPx,
                measurer = measurer,
                startPageIndex = pages.size
            )
            pages.addAll(chapterPages)
        }
        return pages
    }

    private fun paginateChapterMeasured(
        chapter: BookChapter,
        pageHeightPx: Float,
        paragraphSpacingPx: Float,
        headerExtraPx: Float,
        measurer: TextBlockMeasurer,
        startPageIndex: Int
    ): List<BookPage> {
        val result = mutableListOf<BookPage>()
        var currentParagraphs = mutableListOf<String>()
        var showHeaderOnPage = true

        val headerBlock = measurer.measure(chapter.title, isQuote = false, isHeader = true)
        var usedHeightPx = (headerBlock.totalHeightPx + headerExtraPx)
            .coerceAtMost(pageHeightPx * 0.45f)

        fun flushPage() {
            if (currentParagraphs.isEmpty() && !showHeaderOnPage) return
            result.add(
                BookPage(
                    pageIndex = startPageIndex + result.size,
                    chapterIndex = chapter.index,
                    pageInChapter = result.size,
                    chapterTitle = chapter.title,
                    showChapterHeader = showHeaderOnPage,
                    paragraphs = currentParagraphs.toList()
                )
            )
            currentParagraphs = mutableListOf()
            showHeaderOnPage = false
            usedHeightPx = 0f
        }

        val queue = ArrayDeque<String>()
        chapter.paragraphs.filter { it.isNotBlank() }.forEach { queue.addLast(it) }

        if (queue.isEmpty()) {
            flushPage()
            return result
        }

        while (queue.isNotEmpty()) {
            val paragraph = queue.removeFirst()
            val isQuote = paragraph.startsWith("“") && paragraph.endsWith("”")
            val measured = measurer.measure(paragraph, isQuote = isQuote, isHeader = false)

            val spacingBefore = if (currentParagraphs.isEmpty() && !showHeaderOnPage) 0f else paragraphSpacingPx
            val remainingPx = pageHeightPx - usedHeightPx - spacingBefore

            if (measured.totalHeightPx <= remainingPx) {
                currentParagraphs.add(paragraph)
                usedHeightPx += spacingBefore + measured.totalHeightPx
                continue
            }

            // Find the last wrapped line that fits cleanly in the remaining vertical space
            var lastFittingLine = -1
            for (lineIdx in 0 until measured.lineCount) {
                if (measured.lineBottomsPx[lineIdx] <= remainingPx) {
                    lastFittingLine = lineIdx
                } else {
                    break
                }
            }

            when {
                // At least 1 line fits right down to the bottom of the current page:
                // split cleanly at the exact wrapped line break so zero vertical space is wasted!
                lastFittingLine >= 0 && lastFittingLine + 1 < measured.lineCount -> {
                    val headEnd = measured.lineEnds[lastFittingLine].coerceIn(0, paragraph.length)
                    val tailStart = measured.lineStarts[lastFittingLine + 1].coerceIn(headEnd, paragraph.length)
                    val head = paragraph.substring(0, headEnd).trimEnd()
                    val tail = paragraph.substring(tailStart).trimStart()

                    if (head.isNotBlank()) {
                        currentParagraphs.add(head)
                    }
                    flushPage()
                    if (tail.isNotBlank()) {
                        queue.addFirst(tail)
                    }
                }

                // Nothing fits on the remaining sliver of the current page -> move to a fresh page
                currentParagraphs.isNotEmpty() || showHeaderOnPage -> {
                    flushPage()
                    queue.addFirst(paragraph)
                }

                // Edge case: even 1 line exceeds a very small viewport on an empty page -> force progress
                else -> {
                    if (measured.lineCount > 1) {
                        val headEnd = measured.lineEnds[0].coerceIn(1, paragraph.length)
                        val tailStart = measured.lineStarts[1].coerceIn(headEnd, paragraph.length)
                        currentParagraphs.add(paragraph.substring(0, headEnd).trimEnd())
                        flushPage()
                        val tail = paragraph.substring(tailStart).trimStart()
                        if (tail.isNotBlank()) queue.addFirst(tail)
                    } else {
                        currentParagraphs.add(paragraph)
                        flushPage()
                    }
                }
            }
        }

        if (currentParagraphs.isNotEmpty() || result.isEmpty()) {
            flushPage()
        }

        return result
    }

    /**
     * Pure-Kotlin line-count paginator (used as a deterministic fallback and in JVM unit tests).
     */
    fun paginateBook(
        chapters: List<BookChapter>,
        maxCharsPerLine: Int,
        maxLinesPerPage: Int
    ): List<BookPage> {
        val safeChars = maxCharsPerLine.coerceAtLeast(16)
        val safeLines = maxLinesPerPage.coerceAtLeast(6)
        val lineHeightPx = 10f
        val measurer = EstimatedBlockMeasurer(
            maxCharsPerLine = safeChars,
            lineHeightPx = lineHeightPx
        )
        return paginateBookMeasured(
            chapters = chapters,
            pageHeightPx = safeLines * lineHeightPx,
            paragraphSpacingPx = lineHeightPx * 0.6f,
            headerExtraPx = lineHeightPx * 1.2f,
            measurer = measurer
        )
    }

    internal class EstimatedBlockMeasurer(
        private val maxCharsPerLine: Int,
        private val lineHeightPx: Float
    ) : TextBlockMeasurer {
        override fun measure(text: String, isQuote: Boolean, isHeader: Boolean): MeasuredLineBlock {
            val width = when {
                isHeader -> (maxCharsPerLine * 0.78f).toInt().coerceAtLeast(12)
                isQuote -> (maxCharsPerLine * 0.92f).toInt().coerceAtLeast(12)
                else -> maxCharsPerLine
            }
            val effectiveLineHeight = if (isHeader) lineHeightPx * 1.25f else lineHeightPx

            val starts = mutableListOf<Int>()
            val ends = mutableListOf<Int>()

            var idx = 0
            val len = text.length
            while (idx < len) {
                while (idx < len && text[idx].isWhitespace()) idx++
                if (idx >= len) break
                val lineStart = idx
                var lineEnd = (idx + width).coerceAtMost(len)
                if (lineEnd < len && !text[lineEnd].isWhitespace()) {
                    val lastSpace = text.lastIndexOf(' ', lineEnd)
                    if (lastSpace > lineStart) {
                        lineEnd = lastSpace
                    }
                }
                starts.add(lineStart)
                ends.add(lineEnd)
                idx = lineEnd
            }

            if (starts.isEmpty()) {
                return MeasuredLineBlock(
                    lineCount = 1,
                    totalHeightPx = effectiveLineHeight,
                    lineBottomsPx = floatArrayOf(effectiveLineHeight),
                    lineStarts = intArrayOf(0),
                    lineEnds = intArrayOf(text.length)
                )
            }

            val bottoms = FloatArray(starts.size) { i -> (i + 1) * effectiveLineHeight }
            return MeasuredLineBlock(
                lineCount = starts.size,
                totalHeightPx = starts.size * effectiveLineHeight,
                lineBottomsPx = bottoms,
                lineStarts = starts.toIntArray(),
                lineEnds = ends.toIntArray()
            )
        }
    }
}
