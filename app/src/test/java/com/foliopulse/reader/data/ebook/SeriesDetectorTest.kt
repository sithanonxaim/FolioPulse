package com.foliopulse.reader.data.ebook

import com.foliopulse.reader.data.db.BookEntity
import com.foliopulse.reader.data.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SeriesDetectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun sortsSeriesBooksInExactNumericSequenceIncludingDecimalsAndDoubleDigits() {
        fun fakeBook(id: Long, title: String, file: String, idx: Double?) = BookEntity(
            id = id,
            title = title,
            author = "James S. A. Corey",
            format = "EPUB",
            filePath = "/tmp/$id.epub",
            coverColorHex = 0xFF1E3A5F,
            seriesName = "The Expanse",
            seriesIndex = idx,
            originalFileName = file
        )

        val unsorted = listOf(
            fakeBook(1, "Leviathan Falls", "09 - Leviathan Falls.epub", 9.0),
            fakeBook(2, "Tiamat's Wrath", "10 - Memory's Legion.epub", 10.0),
            fakeBook(3, "Caliban's War", "02 - Caliban's War.epub", 2.0),
            fakeBook(4, "The Churn", "2.5 - The Churn.epub", 2.5),
            fakeBook(5, "Leviathan Wakes", "01 - Leviathan Wakes.epub", 1.0),
            fakeBook(6, "Bonus Lore", "Appendix.epub", null)
        )

        val sorted = SeriesDetector.sortBooksInSeries(unsorted)
        assertEquals(
            listOf(1.0, 2.0, 2.5, 9.0, 10.0, null),
            sorted.map { it.seriesIndex }
        )
        assertEquals("1", SeriesDetector.formatSeriesIndex(1.0))
        assertEquals("2.5", SeriesDetector.formatSeriesIndex(2.5))
    }

    @Test
    fun detectsSequenceFromFilenamesTitlesAndFolderNames() {
        val leading = SeriesDetector.detectSeriesInfo(
            metadataSeries = null,
            metadataIndex = null,
            title = "Leviathan Wakes",
            fileName = "01 - Leviathan Wakes.epub",
            folderName = "The Expanse",
            folderHasMultipleBooks = true
        )
        assertEquals("The Expanse", leading.seriesName)
        assertEquals(1.0, leading.seriesIndex!!, 0.001)

        val roman = SeriesDetector.detectSeriesInfo(
            metadataSeries = null,
            metadataIndex = null,
            title = "Foundation Book IV",
            fileName = "Foundation Book IV.pdf",
            folderName = "Downloads",
            folderHasMultipleBooks = true
        )
        // Generic "Downloads" folder is ignored as a series name
        assertNull(roman.seriesName)
        assertEquals(4.0, roman.seriesIndex!!, 0.001)

        val bracketed = SeriesDetector.detectSeriesInfo(
            metadataSeries = null,
            metadataIndex = null,
            title = "The Well of Ascension (Mistborn, Book 2)",
            fileName = "well_of_ascension.epub",
            folderName = null,
            folderHasMultipleBooks = false
        )
        assertEquals("Mistborn", bracketed.seriesName)
        assertEquals(2.0, bracketed.seriesIndex!!, 0.001)
    }

    @Test
    fun extractsCalibreAndEpub3SeriesMetadataFromEpub() {
        val calibreEpub = createTestEpub(
            name = "calibre_series.epub",
            extraMeta = """
                <meta name="calibre:series" content="Dune Chronicles"/>
                <meta name="calibre:series_index" content="2"/>
            """.trimIndent()
        )
        val parsedCalibre = EbookParser.parseFile(calibreEpub, BookFormat.EPUB)
        assertEquals("Dune Chronicles", parsedCalibre.seriesName)
        assertEquals(2.0, parsedCalibre.seriesIndex!!, 0.001)

        val epub3Series = createTestEpub(
            name = "epub3_series.epub",
            extraMeta = """
                <meta property="belongs-to-collection" id="c01">Stormlight Archive</meta>
                <meta refines="#c01" property="group-position">3.5</meta>
            """.trimIndent()
        )
        val parsedEpub3 = EbookParser.parseFile(epub3Series, BookFormat.EPUB)
        assertEquals("Stormlight Archive", parsedEpub3.seriesName)
        assertEquals(3.5, parsedEpub3.seriesIndex!!, 0.001)
    }

    @Test
    fun naturalSortOrdersBook2BeforeBook10() {
        val files = listOf("Dune 10.pdf", "Dune 2.pdf", "Dune 1.pdf", "Dune 3.pdf")
        val sorted = files.sortedWith { a, b -> SeriesDetector.compareNatural(a, b) }
        assertEquals(listOf("Dune 1.pdf", "Dune 2.pdf", "Dune 3.pdf", "Dune 10.pdf"), sorted)
    }

    private fun createTestEpub(name: String, extraMeta: String): File {
        val file = tempFolder.newFile(name)
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            fun add(path: String, text: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(text.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            add("mimetype", "application/epub+zip")
            add(
                "META-INF/container.xml",
                """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""
            )
            add(
                "content.opf",
                """<?xml version="1.0"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:title>Test Book</dc:title>
                    <dc:creator>Test Author</dc:creator>
                    $extraMeta
                  </metadata>
                  <manifest><item id="c1" href="c1.xhtml" media-type="application/xhtml+xml"/></manifest>
                  <spine><itemref idref="c1"/></spine>
                </package>""".trimIndent()
            )
            add("c1.xhtml", "<html><body><h1>Ch 1</h1><p>Hello world.</p></body></html>")
        }
        return file
    }
}
