package com.foliopulse.reader.data.ebook

import com.foliopulse.reader.data.model.BookChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookPaginatorTest {

    @Test
    fun paginatesMultiChapterBookWithoutLosingWords() {
        val chapters = listOf(
            BookChapter(
                index = 0,
                title = "Chapter 1: Departure",
                paragraphs = listOf(
                    "Alpha bravo charlie delta echo foxtrot golf hotel india juliet kilo lima mike november oscar papa quebec romeo sierra tango.",
                    "Uniform victor whiskey xray yankee zulu one two three four five six seven eight nine ten eleven twelve thirteen fourteen."
                )
            ),
            BookChapter(
                index = 1,
                title = "Chapter 2: Arrival",
                paragraphs = listOf(
                    "Landing burn initiated cleanly across the upper atmosphere with nominal guidance telemetry."
                )
            )
        )

        val pages = BookPaginator.paginateBook(chapters, maxCharsPerLine = 28, maxLinesPerPage = 8)
        assertTrue("Expected multiple swipeable pages", pages.size >= 3)

        // First page of each chapter shows its header; continuation pages do not
        val ch0Pages = pages.filter { it.chapterIndex == 0 }
        assertTrue(ch0Pages.size >= 2)
        assertTrue(ch0Pages.first().showChapterHeader)
        assertFalse(ch0Pages[1].showChapterHeader)

        val ch1Pages = pages.filter { it.chapterIndex == 1 }
        assertTrue(ch1Pages.isNotEmpty())
        assertTrue(ch1Pages.first().showChapterHeader)

        // Verify zero words lost during pagination
        val originalWords = chapters.flatMap { it.paragraphs }.joinToString(" ").split(Regex("\\s+"))
        val paginatedWords = pages.flatMap { it.paragraphs }.joinToString(" ").split(Regex("\\s+"))
        assertEquals(originalWords, paginatedWords)

        // Page indices must be contiguous 0..N-1
        assertEquals((0 until pages.size).toList(), pages.map { it.pageIndex })
    }

    @Test
    fun splitsVeryLongSingleParagraphAcrossMultiplePages() {
        val longParagraph = (1..180).joinToString(" ") { "word$it" }
        val chapters = listOf(BookChapter(0, "Long Chapter", listOf(longParagraph)))

        val pages = BookPaginator.paginateBook(chapters, maxCharsPerLine = 32, maxLinesPerPage = 10)
        assertTrue("Long paragraph should split across at least 3 pages", pages.size >= 3)

        val reconstructed = pages.flatMap { it.paragraphs }.joinToString(" ")
        assertEquals(longParagraph, reconstructed)
    }

    @Test
    fun fillsEveryNonFinalPageDownToBottomMarginWithoutLargeGaps() {
        // Construct a chapter of medium 6-line paragraphs on a 10-line page:
        // Without line-level splitting, each page would only hold 1 paragraph (60% full, 40% gap).
        // With line-level splitting, page 0+ must fill ~90-100% of pageHeightPx!
        val mediumPara = (1..36).joinToString(" ") { "token$it" }
        val chapters = listOf(BookChapter(0, "Dense Chapter", List(6) { mediumPara }))

        val lineHeightPx = 20f
        val pageHeightPx = 220f // 11 lines
        val spacingPx = 12f
        val headerExtraPx = 13f
        val measurer = BookPaginator.EstimatedBlockMeasurer(maxCharsPerLine = 36, lineHeightPx = lineHeightPx)

        val pages = BookPaginator.paginateBookMeasured(
            chapters = chapters,
            pageHeightPx = pageHeightPx,
            paragraphSpacingPx = spacingPx,
            headerExtraPx = headerExtraPx,
            measurer = measurer
        )

        assertTrue("Should produce multiple pages", pages.size >= 3)

        // Every page except the last page of the chapter must fill at least 85% of the viewport height
        for (page in pages.dropLast(1)) {
            var height = 0f
            if (page.showChapterHeader) {
                height += measurer.measure(page.chapterTitle, isQuote = false, isHeader = true).totalHeightPx + headerExtraPx
            }
            page.paragraphs.forEachIndexed { idx, p ->
                if (idx > 0 || page.showChapterHeader) height += spacingPx
                height += measurer.measure(p, isQuote = false, isHeader = false).totalHeightPx
            }
            assertTrue(
                "Page ${page.pageIndex} filled ${height}px / ${pageHeightPx}px (expected >= 85% and <= 100%)",
                height >= pageHeightPx * 0.85f && height <= pageHeightPx + 0.1f
            )
        }

        // And zero words lost across all splits
        val expectedWords = chapters.flatMap { it.paragraphs }.joinToString(" ").split(Regex("\\s+"))
        val actualWords = pages.flatMap { it.paragraphs }.joinToString(" ").split(Regex("\\s+"))
        assertEquals(expectedWords, actualWords)
    }
}
