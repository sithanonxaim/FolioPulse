package com.foliopulse.reader.data.rss

import com.foliopulse.reader.data.db.FeedEntity
import com.foliopulse.reader.data.model.NewsCategory
import org.jsoup.Jsoup
import org.jsoup.parser.Parser

object OpmlHelper {
    fun exportToOpml(feeds: List<FeedEntity>): String {
        val grouped = feeds.groupBy { NewsCategory.fromString(it.category) }
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<opml version="2.0">""")
        sb.appendLine("  <head>")
        sb.appendLine("    <title>FolioPulse Feeds</title>")
        sb.appendLine("  </head>")
        sb.appendLine("  <body>")
        for ((category, catFeeds) in grouped) {
            sb.appendLine("""    <outline text="${escapeXml(category.displayName)}" title="${escapeXml(category.displayName)}">""")
            for (feed in catFeeds) {
                sb.appendLine(
                    """      <outline type="rss" text="${escapeXml(feed.title)}" title="${escapeXml(feed.title)}" xmlUrl="${escapeXml(feed.url)}" htmlUrl="${escapeXml(feed.siteUrl)}" />"""
                )
            }
            sb.appendLine("    </outline>")
        }
        sb.appendLine("  </body>")
        sb.appendLine("</opml>")
        return sb.toString()
    }

    fun parseOpml(opmlXml: String): List<FeedEntity> {
        val doc = Jsoup.parse(opmlXml, "", Parser.xmlParser())
        val result = mutableListOf<FeedEntity>()

        for (outline in doc.select("outline[xmlUrl]")) {
            val xmlUrl = outline.attr("xmlUrl").trim()
            if (xmlUrl.isBlank()) continue
            val title = outline.attr("title").ifBlank { outline.attr("text") }.trim().ifBlank { xmlUrl }
            val htmlUrl = outline.attr("htmlUrl").trim()
            val parentName = outline.parent()?.let { p ->
                if (p.tagName().equals("outline", ignoreCase = true)) {
                    p.attr("title").ifBlank { p.attr("text") }
                } else ""
            }.orEmpty()
            val category = NewsCategory.entries.firstOrNull {
                it.displayName.equals(parentName, ignoreCase = true) ||
                    it.name.equals(parentName, ignoreCase = true)
            } ?: NewsCategory.CUSTOM

            result.add(
                FeedEntity(
                    title = title,
                    url = xmlUrl,
                    siteUrl = htmlUrl,
                    category = category.name,
                    isEnabled = true,
                    isDefault = false
                )
            )
        }
        return result
    }

    private fun escapeXml(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
