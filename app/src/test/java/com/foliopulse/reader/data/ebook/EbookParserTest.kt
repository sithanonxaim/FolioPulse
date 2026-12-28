package com.foliopulse.reader.data.ebook

import com.foliopulse.reader.data.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EbookParserTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun generatesAndParsesValidWelcomeEpubWithTocAndChapters() {
        val epubFile = tempFolder.newFile("welcome.epub")
        SampleLibrarySeeder.createWelcomeEpub(epubFile)

        val parsed = EbookParser.parseFile(epubFile, BookFormat.EPUB)
        assertEquals("Welcome to FolioPulse", parsed.title)
        assertEquals("FolioPulse Editorial", parsed.author)
        assertEquals(3, parsed.chapters.size)
        assertEquals("1. Your Distraction-Free E-Reader", parsed.chapters[0].title)
        assertEquals("2. Accessing Amazon Kindle Books", parsed.chapters[1].title)
        assertEquals("3. Tech, Auto, Gaming & Space News", parsed.chapters[2].title)
        assertTrue(parsed.chapters[1].paragraphs.any { it.contains("Kindle Cloud Reader") })
    }

    @Test
    fun parsesMarkdownBookIntoChapters() {
        val mdFile = tempFolder.newFile("space.md")
        SampleLibrarySeeder.createSpaceflightSampleMarkdown(mdFile)

        val parsed = EbookParser.parseFile(mdFile, BookFormat.MD)
        assertEquals("Orbital Horizons: A Brief History of Spaceflight", parsed.title)
        assertEquals(3, parsed.chapters.size)
        assertTrue(parsed.chapters[0].title.contains("Breaking the Gravity Well"))
        assertTrue(parsed.chapters[1].paragraphs.any { it.contains("Saturn V") })
    }

    @Test
    fun parsesPlainTextBookWithChapterHeaders() {
        val text = """
            CHAPTER 1: Ignition
            The countdown reached zero and the engines roared to life.

            The tower cleared in seconds.

            CHAPTER 2: Orbit
            Main engine cutoff arrived right on schedule.
        """.trimIndent()

        val parsed = EbookParser.parsePlainText(text, "Launch Log")
        assertEquals("Launch Log", parsed.title)
        assertEquals(2, parsed.chapters.size)
        assertEquals("CHAPTER 1: Ignition", parsed.chapters[0].title)
        assertEquals("CHAPTER 2: Orbit", parsed.chapters[1].title)
    }
}
