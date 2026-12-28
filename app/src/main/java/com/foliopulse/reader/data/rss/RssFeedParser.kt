package com.foliopulse.reader.data.rss

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ParsedFeed(
    val title: String,
    val siteUrl: String,
    val items: List<ParsedArticleItem>
)

data class ParsedArticleItem(
    val title: String,
    val link: String,
    val author: String,
    val summary: String,
    val fullContent: String,
    val imageUrl: String?,
    val publishedAt: Long
)

object RssFeedParser {
    private val rfcDateFormatters = listOf(
        DateTimeFormatter.RFC_1123_DATE_TIME,
        DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss z", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss Z", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH)
    )

    fun parse(xmlContent: String, fallbackUrl: String = ""): ParsedFeed {
        val doc = Jsoup.parse(xmlContent, fallbackUrl, Parser.xmlParser())
        val atomEntries = doc.select("feed > entry")
        if (atomEntries.isNotEmpty()) {
            return parseAtom(doc, fallbackUrl)
        }
        return parseRss(doc, fallbackUrl)
    }

    private fun parseRss(doc: org.jsoup.nodes.Document, fallbackUrl: String): ParsedFeed {
        val channel = doc.selectFirst("channel") ?: doc
        val feedTitle = cleanText(channel.selectFirst("title")?.text().orEmpty())
            .ifBlank { fallbackUrl }
        val siteUrl = channel.selectFirst("link")?.text()?.trim().orEmpty().ifBlank { fallbackUrl }

        val items = doc.select("item").mapNotNull { item ->
            val title = cleanText(item.selectFirst("title")?.text().orEmpty())
            val link = item.selectFirst("link")?.text()?.trim().orEmpty()
                .ifBlank { item.selectFirst("guid")?.text()?.trim().orEmpty() }
            if (title.isBlank() || link.isBlank()) return@mapNotNull null

            val author = cleanText(
                item.selectFirst("dc|creator")?.text()
                    ?: item.selectFirst("author")?.text()
                    ?: item.selectFirst("creator")?.text()
                    ?: ""
            )

            val rawEncoded = item.selectFirst("content|encoded")?.text().orEmpty()
            val rawDescription = item.selectFirst("description")?.text().orEmpty()
            val bestHtml = if (rawEncoded.length > rawDescription.length) rawEncoded else rawDescription

            val fullText = htmlToReadableParagraphs(bestHtml)
            val summary = buildSummary(
                if (rawDescription.isNotBlank()) htmlToPlainText(rawDescription) else fullText
            )

            val imageUrl = extractImageUrl(item, rawEncoded, rawDescription)
            val dateString = item.selectFirst("pubDate")?.text()
                ?: item.selectFirst("dc|date")?.text()
                ?: item.selectFirst("date")?.text()
                ?: ""
            val publishedAt = parseDateMillis(dateString)

            ParsedArticleItem(
                title = title,
                link = link,
                author = author,
                summary = summary,
                fullContent = fullText,
                imageUrl = imageUrl,
                publishedAt = publishedAt
            )
        }

        return ParsedFeed(
            title = feedTitle,
            siteUrl = siteUrl,
            items = items
        )
    }

    private fun parseAtom(doc: org.jsoup.nodes.Document, fallbackUrl: String): ParsedFeed {
        val feed = doc.selectFirst("feed") ?: doc
        val feedTitle = cleanText(feed.selectFirst("> title")?.text().orEmpty())
            .ifBlank { fallbackUrl }
        val siteUrl = feed.select("> link")
            .firstOrNull { it.attr("rel").isBlank() || it.attr("rel") == "alternate" }
            ?.attr("href")?.trim().orEmpty()
            .ifBlank { fallbackUrl }

        val items = feed.select("> entry").mapNotNull { entry ->
            val title = cleanText(entry.selectFirst("title")?.text().orEmpty())
            val link = entry.select("link")
                .firstOrNull { it.attr("rel").isBlank() || it.attr("rel") == "alternate" }
                ?.attr("href")?.trim().orEmpty()
                .ifBlank { entry.selectFirst("id")?.text()?.trim().orEmpty() }
            if (title.isBlank() || link.isBlank()) return@mapNotNull null

            val author = cleanText(entry.selectFirst("author > name")?.text().orEmpty())
            val rawContent = entry.selectFirst("content")?.text().orEmpty()
            val rawSummary = entry.selectFirst("summary")?.text().orEmpty()
            val bestHtml = if (rawContent.length > rawSummary.length) rawContent else rawSummary

            val fullText = htmlToReadableParagraphs(bestHtml)
            val summary = buildSummary(
                if (rawSummary.isNotBlank()) htmlToPlainText(rawSummary) else fullText
            )

            val imageUrl = extractImageUrl(entry, rawContent, rawSummary)
            val dateString = entry.selectFirst("published")?.text()
                ?: entry.selectFirst("updated")?.text()
                ?: ""
            val publishedAt = parseDateMillis(dateString)

            ParsedArticleItem(
                title = title,
                link = link,
                author = author,
                summary = summary,
                fullContent = fullText,
                imageUrl = imageUrl,
                publishedAt = publishedAt
            )
        }

        return ParsedFeed(
            title = feedTitle,
            siteUrl = siteUrl,
            items = items
        )
    }

    private fun extractImageUrl(element: Element, vararg htmlSnippets: String): String? {
        // 1. media:content or media:thumbnail
        val mediaElements = element.select("media|content, media|thumbnail, thumbnail")
        for (media in mediaElements) {
            val url = media.attr("url").trim()
            val medium = media.attr("medium").lowercase()
            val type = media.attr("type").lowercase()
            if (url.startsWith("http") && (medium.isBlank() || medium == "image" || type.startsWith("image/"))) {
                return url
            }
        }

        // 2. enclosure with image mime type
        val enclosure = element.selectFirst("enclosure")
        if (enclosure != null) {
            val url = enclosure.attr("url").trim()
            val type = enclosure.attr("type").lowercase()
            if (url.startsWith("http") && (type.startsWith("image/") || url.matches(Regex(".*\\.(jpg|jpeg|png|webp)(\\?.*)?", RegexOption.IGNORE_CASE)))) {
                return url
            }
        }

        // 3. First <img> tag inside HTML content/description
        for (html in htmlSnippets) {
            if (html.isBlank()) continue
            val parsedHtml = Jsoup.parseBodyFragment(html)
            val img = parsedHtml.select("img")
                .firstOrNull { imgEl ->
                    val src = imgEl.attr("src").trim()
                    src.startsWith("http") &&
                        !src.contains("pixel", ignoreCase = true) &&
                        !src.contains("feedburner.com/~ff", ignoreCase = true) &&
                        !src.contains("1x1", ignoreCase = true)
                }
            if (img != null) return img.attr("src").trim()
        }

        return null
    }

    fun htmlToReadableParagraphs(html: String): String {
        if (html.isBlank()) return ""
        val doc = Jsoup.parseBodyFragment(html)
        doc.select("script, style, iframe, noscript, svg").remove()

        val blocks = mutableListOf<String>()
        val candidates = doc.body().select("p, h1, h2, h3, h4, li, blockquote")
        if (candidates.isNotEmpty()) {
            for (el in candidates) {
                val text = el.text().trim()
                if (text.isNotBlank()) {
                    val formatted = when (el.tagName().lowercase()) {
                        "li" -> "• $text"
                        "blockquote" -> "“$text”"
                        else -> text
                    }
                    if (blocks.lastOrNull() != formatted) {
                        blocks.add(formatted)
                    }
                }
            }
        }
        return if (blocks.isNotEmpty()) {
            blocks.joinToString("\n\n")
        } else {
            cleanText(doc.text())
        }
    }

    fun htmlToPlainText(html: String): String {
        if (html.isBlank()) return ""
        return cleanText(Jsoup.parseBodyFragment(html).text())
    }

    private fun buildSummary(text: String): String {
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        return if (normalized.length <= 240) normalized else normalized.take(237).trimEnd() + "…"
    }

    private fun cleanText(text: String): String {
        return Jsoup.parse(text).text().replace(Regex("\\s+"), " ").trim()
    }

    fun parseDateMillis(dateStr: String): Long {
        val trimmed = dateStr.trim()
        if (trimmed.isBlank()) return System.currentTimeMillis()

        // Try ISO-8601 instant / offset first
        runCatching { return Instant.parse(trimmed).toEpochMilli() }
        runCatching { return OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
        runCatching { return ZonedDateTime.parse(trimmed).toInstant().toEpochMilli() }

        for (formatter in rfcDateFormatters) {
            runCatching {
                return ZonedDateTime.parse(trimmed, formatter).toInstant().toEpochMilli()
            }
        }
        return System.currentTimeMillis()
    }
}
