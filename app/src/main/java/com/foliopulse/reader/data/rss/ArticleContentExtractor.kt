package com.foliopulse.reader.data.rss

import org.jsoup.Jsoup

object ArticleContentExtractor {
    /**
     * Extracts clean reader-mode text from a fetched web page HTML document.
     */
    fun extractReadableArticle(html: String, baseUrl: String = ""): String {
        val doc = Jsoup.parse(html, baseUrl)
        doc.select(
            "script, style, nav, header, footer, aside, form, iframe, noscript, svg, " +
                ".advertisement, .ad, .ads, .comments, #comments, .related, .newsletter, .share"
        ).remove()

        val root = doc.selectFirst("article")
            ?: doc.selectFirst("main")
            ?: doc.selectFirst("[role=main]")
            ?: doc.selectFirst(".post-content, .article-content, .entry-content, .story-body")
            ?: doc.body()

        val paragraphs = mutableListOf<String>()
        root?.select("h2, h3, p, blockquote, li")?.forEach { el ->
            val text = el.text().trim()
            if (text.length >= 25 || (el.tagName() in listOf("h2", "h3") && text.length >= 4)) {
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

        return paragraphs.joinToString("\n\n")
    }
}
