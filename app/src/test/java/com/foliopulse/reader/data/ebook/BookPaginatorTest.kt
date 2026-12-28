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
}
