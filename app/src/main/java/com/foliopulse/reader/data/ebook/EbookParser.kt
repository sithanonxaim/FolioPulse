package com.foliopulse.reader.data.ebook

import com.foliopulse.reader.data.model.BookChapter
import com.foliopulse.reader.data.model.BookFormat
import com.foliopulse.reader.data.model.ParsedBook
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

object EbookParser {

    fun parseFile(file: File, format: BookFormat): ParsedBook {
        return when (format) {
            BookFormat.EPUB -> file.inputStream().use { parseEpub(it, file.nameWithoutExtension) }
            BookFormat.TXT -> parsePlainText(file.readText(), file.nameWithoutExtension)
            BookFormat.MD -> parseMarkdown(file.readText(), file.nameWithoutExtension)
            BookFormat.HTML -> parseHtmlBook(file.readText(), file.nameWithoutExtension)
            BookFormat.PDF -> ParsedBook(
                title = file.nameWithoutExtension,
                author = "PDF Document",
                description = "Rendered with native Android PDF renderer.",
                chapters = emptyList()
            )
        }
    }

    fun parseEpub(inputStream: InputStream, fallbackTitle: String = "Untitled Book"): ParsedBook {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[normalizeZipPath(entry.name)] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        // Locate OPF path via META-INF/container.xml
        val containerXml = entries["META-INF/container.xml"]?.toString(Charsets.UTF_8)
        var opfPath = containerXml?.let { xml ->
            val doc = Jsoup.parse(xml, "", Parser.xmlParser())
            doc.selectFirst("rootfile")?.attr("full-path")?.let { normalizeZipPath(it) }
        }
        if (opfPath == null) {
            opfPath = entries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }
        }

        if (opfPath == null || !entries.containsKey(opfPath)) {
            // Fallback: parse any HTML/XHTML entries in sorted order
            val htmlKeys = entries.keys
                .filter { it.endsWith(".xhtml", true) || it.endsWith(".html", true) || it.endsWith(".htm", true) }
                .sorted()
            val chapters = htmlKeys.mapIndexedNotNull { idx, key ->
                val html = entries[key]?.toString(Charsets.UTF_8).orEmpty()
                extractChapterFromHtml(idx, html, "Chapter ${idx + 1}")
            }
            return ParsedBook(
                title = fallbackTitle,
                author = "Unknown Author",
                description = "",
                chapters = chapters.ifEmpty {
                    listOf(BookChapter(0, "Content", listOf("Unable to extract readable text from this EPUB file.")))
                }
            )
        }

        val opfBaseDir = opfPath.substringBeforeLast('/', "")
        val opfXml = entries[opfPath]!!.toString(Charsets.UTF_8)
        val opfDoc = Jsoup.parse(opfXml, "", Parser.xmlParser())

        val title = opfDoc.selectFirst("dc|title, title")?.text()?.trim().orEmpty().ifBlank { fallbackTitle }
        val author = opfDoc.selectFirst("dc|creator, creator")?.text()?.trim().orEmpty().ifBlank { "Unknown Author" }
        val description = Jsoup.parse(
            opfDoc.selectFirst("dc|description, description")?.text().orEmpty()
        ).text().trim()

        // Extract series metadata (Calibre EPUB 2 + EPUB 3 belongs-to-collection)
        var metaSeriesName = opfDoc.selectFirst("meta[name=calibre:series]")?.attr("content")?.trim()?.takeIf { it.isNotBlank() }
        var metaSeriesIndex = opfDoc.selectFirst("meta[name=calibre:series_index]")?.attr("content")?.trim()?.toDoubleOrNull()

        if (metaSeriesName == null) {
            val collectionEl = opfDoc.selectFirst("meta[property=belongs-to-collection]")
            if (collectionEl != null) {
                metaSeriesName = collectionEl.text().trim().takeIf { it.isNotBlank() }
                val colId = collectionEl.attr("id").trim()
                if (metaSeriesIndex == null && colId.isNotBlank()) {
                    metaSeriesIndex = opfDoc.selectFirst("meta[refines=#$colId][property=group-position]")
                        ?.text()?.trim()?.toDoubleOrNull()
                }
            }
        }
        if (metaSeriesIndex == null) {
            metaSeriesIndex = opfDoc.selectFirst("meta[property=group-position]")
                ?.text()?.trim()?.toDoubleOrNull()
        }

        // Manifest id -> href
        val manifest = mutableMapOf<String, String>()
        var ncxPath: String? = null
        var navPath: String? = null

        for (item in opfDoc.select("manifest > item")) {
            val id = item.attr("id")
            val href = item.attr("href")
            val mediaType = item.attr("media-type")
            val props = item.attr("properties")
            if (id.isNotBlank() && href.isNotBlank()) {
                val resolved = resolvePath(opfBaseDir, href)
                manifest[id] = resolved
                if (mediaType.equals("application/x-dtbncx+xml", ignoreCase = true)) {
                    ncxPath = resolved
                }
                if (props.contains("nav", ignoreCase = true)) {
                    navPath = resolved
                }
            }
        }

        // Extract chapter titles from NCX or EPUB3 NAV
        val tocTitleByPath = mutableMapOf<String, String>()
        ncxPath?.let { path ->
            entries[path]?.toString(Charsets.UTF_8)?.let { ncxXml ->
                val ncxBase = path.substringBeforeLast('/', "")
                val ncxDoc = Jsoup.parse(ncxXml, "", Parser.xmlParser())
                for (navPoint in ncxDoc.select("navPoint")) {
                    val label = navPoint.selectFirst("navLabel > text")?.text()?.trim().orEmpty()
                    val src = navPoint.selectFirst("content")?.attr("src")?.substringBefore('#').orEmpty()
                    if (label.isNotBlank() && src.isNotBlank()) {
                        tocTitleByPath.putIfAbsent(resolvePath(ncxBase, src), label)
                    }
                }
            }
        }
        if (tocTitleByPath.isEmpty() && navPath != null) {
            entries[navPath]?.toString(Charsets.UTF_8)?.let { navHtml ->
                val navBase = navPath.substringBeforeLast('/', "")
                val navDoc = Jsoup.parse(navHtml)
                for (a in navDoc.select("nav a[href]")) {
                    val label = a.text().trim()
                    val href = a.attr("href").substringBefore('#')
                    if (label.isNotBlank() && href.isNotBlank()) {
                        tocTitleByPath.putIfAbsent(resolvePath(navBase, href), label)
                    }
                }
            }
        }

        // Read spine order
        val spinePaths = opfDoc.select("spine > itemref").mapNotNull { itemRef ->
            manifest[itemRef.attr("idref")]
        }

        val chapters = mutableListOf<BookChapter>()
        for (chapterPath in spinePaths) {
            val rawBytes = entries[chapterPath] ?: continue
            val html = rawBytes.toString(Charsets.UTF_8)
            val fallbackChapterTitle = tocTitleByPath[chapterPath] ?: "Chapter ${chapters.size + 1}"
            val chapter = extractChapterFromHtml(chapters.size, html, fallbackChapterTitle)
            if (chapter != null) {
                chapters.add(chapter)
            }
        }

        return ParsedBook(
            title = title,
            author = author,
            description = description,
            chapters = chapters.ifEmpty {
                listOf(BookChapter(0, "Chapter 1", listOf("No readable chapters found in this EPUB.")))
            },
            seriesName = metaSeriesName,
            seriesIndex = metaSeriesIndex
        )
    }

    private fun extractChapterFromHtml(index: Int, html: String, defaultTitle: String): BookChapter? {
        val doc = Jsoup.parse(html)
        doc.select("script, style, nav").remove()

        val heading = doc.selectFirst("h1, h2, h3")?.text()?.trim().orEmpty()
        val chapterTitle = when {
            defaultTitle.isNotBlank() && !defaultTitle.startsWith("Chapter ") -> defaultTitle
            heading.isNotBlank() && heading.length <= 100 -> heading
            else -> defaultTitle
        }

        val paragraphs = mutableListOf<String>()
        val blockElements = doc.body().select("h1, h2, h3, h4, p, blockquote, li")
        if (blockElements.isNotEmpty()) {
            for (el in blockElements) {
                val text = el.text().trim()
                if (text.isNotBlank()) {
                    val formatted = when (el.tagName().lowercase()) {
                        "blockquote" -> "“$text”"
                        "li" -> "• $text"
                        else -> text
                    }
                    if (paragraphs.lastOrNull() != formatted) {
                        paragraphs.add(formatted)
                    }
                }
            }
        } else {
            val plain = doc.body().text().trim()
            if (plain.isNotBlank()) {
                paragraphs.add(plain)
            }
        }

        if (paragraphs.isEmpty()) return null
        return BookChapter(index = index, title = chapterTitle, paragraphs = paragraphs)
    }

    fun parsePlainText(content: String, fallbackTitle: String): ParsedBook {
        val normalized = content.replace("\r\n", "\n")
        val chapterRegex = Regex("(?m)^(CHAPTER\\s+[\\w\\d]+.*|PART\\s+[\\w\\d]+.*)$", RegexOption.IGNORE_CASE)
        val matches = chapterRegex.findAll(normalized).toList()

        val chapters = if (matches.size >= 2) {
            matches.mapIndexed { idx, match ->
                val start = match.range.first
                val end = if (idx + 1 < matches.size) matches[idx + 1].range.first else normalized.length
                val chunk = normalized.substring(start, end)
                val lines = chunk.split("\n")
                val heading = lines.first().trim()
                val bodyParagraphs = lines.drop(1)
                    .joinToString("\n")
                    .split(Regex("\n\\s*\n"))
                    .map { it.replace(Regex("\\s+"), " ").trim() }
                    .filter { it.isNotBlank() }
                BookChapter(idx, heading, bodyParagraphs.ifEmpty { listOf(heading) })
            }
        } else {
            val allParagraphs = normalized.split(Regex("\n\\s*\n"))
                .map { it.replace(Regex("\\s+"), " ").trim() }
                .filter { it.isNotBlank() }

            // Split long plain text into ~25-paragraph sections for smooth navigation
            val chunkSize = 25
            allParagraphs.chunked(chunkSize).mapIndexed { idx, chunk ->
                val title = if (allParagraphs.size <= chunkSize) fallbackTitle else "Section ${idx + 1}"
                BookChapter(idx, title, chunk)
            }.ifEmpty {
                listOf(BookChapter(0, fallbackTitle, listOf("Empty document.")))
            }
        }

        return ParsedBook(
            title = fallbackTitle,
            author = "Local Document",
            description = "${chapters.size} section(s)",
            chapters = chapters
        )
    }

    fun parseMarkdown(content: String, fallbackTitle: String): ParsedBook {
        val normalized = content.replace("\r\n", "\n")
        val lines = normalized.lines()
        var bookTitle = fallbackTitle
        val chapters = mutableListOf<BookChapter>()

        var currentTitle = "Introduction"
        val currentParagraphs = mutableListOf<String>()
        val buffer = StringBuilder()

        fun flushBuffer() {
            val text = buffer.toString().trim()
            if (text.isNotBlank()) {
                currentParagraphs.add(stripInlineMarkdown(text))
            }
            buffer.clear()
        }

        for (rawLine in lines) {
            val line = rawLine.trim()
            when {
                line.startsWith("# ") && bookTitle == fallbackTitle && chapters.isEmpty() && currentParagraphs.isEmpty() -> {
                    bookTitle = stripInlineMarkdown(line.removePrefix("# ").trim())
                }
                line.startsWith("## ") || line.startsWith("# ") -> {
                    flushBuffer()
                    if (currentParagraphs.isNotEmpty()) {
                        chapters.add(BookChapter(chapters.size, currentTitle, currentParagraphs.toList()))
                        currentParagraphs.clear()
                    }
                    currentTitle = stripInlineMarkdown(line.trimStart('#').trim())
                }
                line.isBlank() -> flushBuffer()
                line.startsWith("- ") || line.startsWith("* ") -> {
                    flushBuffer()
                    currentParagraphs.add("• ${stripInlineMarkdown(line.drop(2).trim())}")
                }
                line.startsWith("> ") -> {
                    flushBuffer()
                    currentParagraphs.add("“${stripInlineMarkdown(line.drop(2).trim())}”")
                }
                else -> {
                    if (buffer.isNotEmpty()) buffer.append(' ')
                    buffer.append(line)
                }
            }
        }
        flushBuffer()
        if (currentParagraphs.isNotEmpty()) {
            chapters.add(BookChapter(chapters.size, currentTitle, currentParagraphs.toList()))
        }

        return ParsedBook(
            title = bookTitle,
            author = "Markdown Document",
            description = "${chapters.size} chapter(s)",
            chapters = chapters.ifEmpty {
                listOf(BookChapter(0, bookTitle, listOf("Empty markdown file.")))
            }
        )
    }

    fun parseHtmlBook(html: String, fallbackTitle: String): ParsedBook {
        val doc = Jsoup.parse(html)
        val title = doc.title().trim().ifBlank { fallbackTitle }
        val chapter = extractChapterFromHtml(0, html, title)
            ?: BookChapter(0, title, listOf("Empty HTML document."))
        return ParsedBook(
            title = title,
            author = "HTML Document",
            description = "",
            chapters = listOf(chapter)
        )
    }

    private fun stripInlineMarkdown(text: String): String {
        return text
            .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("__(.+?)__"), "$1")
            .replace(Regex("\\*(.+?)\\*"), "$1")
            .replace(Regex("_(.+?)_"), "$1")
            .replace(Regex("`(.+?)`"), "$1")
            .replace(Regex("\\[(.+?)]\\(.+?\\)"), "$1")
    }

    private fun normalizeZipPath(path: String): String {
        return path.replace('\\', '/').trimStart('/')
    }

    private fun resolvePath(baseDir: String, relative: String): String {
        val decoded = relative.replace("%20", " ").trimStart('/')
        if (baseDir.isBlank()) return decoded
        val combined = "$baseDir/$decoded"
        val parts = mutableListOf<String>()
        for (segment in combined.split('/')) {
            when (segment) {
                "", "." -> continue
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts.add(segment)
            }
        }
        return parts.joinToString("/")
    }
}
