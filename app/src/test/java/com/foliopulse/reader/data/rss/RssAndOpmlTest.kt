package com.foliopulse.reader.data.rss

import com.foliopulse.reader.data.db.FeedEntity
import com.foliopulse.reader.data.model.NewsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RssAndOpmlTest {

    @Test
    fun parsesRss2FeedWithMediaAndContentEncoded() {
        val rssXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/" xmlns:media="http://search.yahoo.com/mrss/" xmlns:dc="http://purl.org/dc/elements/1.1/">
              <channel>
                <title>Space Exploration Daily</title>
                <link>https://space.example.com</link>
                <item>
                  <title>Starship Completes Orbital Flight Test</title>
                  <link>https://space.example.com/starship-test</link>
                  <dc:creator>Elena Vance</dc:creator>
                  <pubDate>Mon, 28 Dec 2026 14:30:00 GMT</pubDate>
                  <media:content url="https://space.example.com/img/starship.jpg" medium="image" />
                  <description><![CDATA[<p>Short teaser for the orbital mission.</p>]]></description>
                  <content:encoded><![CDATA[<p>First full paragraph of the flight test.</p><p>Second paragraph with orbital telemetry details.</p>]]></content:encoded>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val parsed = RssFeedParser.parse(rssXml)
        assertEquals("Space Exploration Daily", parsed.title)
        assertEquals("https://space.example.com", parsed.siteUrl)
        assertEquals(1, parsed.items.size)

        val item = parsed.items.first()
        assertEquals("Starship Completes Orbital Flight Test", item.title)
        assertEquals("https://space.example.com/starship-test", item.link)
        assertEquals("Elena Vance", item.author)
        assertEquals("https://space.example.com/img/starship.jpg", item.imageUrl)
        assertTrue(item.fullContent.contains("orbital telemetry details"))
        assertTrue(item.publishedAt > 0L)
    }

    @Test
    fun parsesAtomFeedWithAlternateLinkAndInlineImage() {
        val atomXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>The Tech Pulse</title>
              <link href="https://tech.example.com/" rel="alternate"/>
              <entry>
                <title>Next-Gen Solid State Batteries Enter Production</title>
                <link href="https://tech.example.com/batteries" rel="alternate"/>
                <published>2026-12-28T10:00:00Z</published>
                <author><name>Marcus Chen</name></author>
                <content type="html">&lt;img src="https://tech.example.com/battery.png"/&gt;&lt;p&gt;EV makers announce 900km range packs.&lt;/p&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val parsed = RssFeedParser.parse(atomXml)
        assertEquals("The Tech Pulse", parsed.title)
        assertEquals(1, parsed.items.size)

        val item = parsed.items.first()
        assertEquals("Next-Gen Solid State Batteries Enter Production", item.title)
        assertEquals("https://tech.example.com/batteries", item.link)
        assertEquals("Marcus Chen", item.author)
        assertEquals("https://tech.example.com/battery.png", item.imageUrl)
        assertTrue(item.fullContent.contains("900km range packs"))
    }

    @Test
    fun roundTripsOpmlExportAndImport() {
        val sampleFeeds = listOf(
            FeedEntity(title = "Ars Technica", url = "https://feeds.arstechnica.com/arstechnica/index", siteUrl = "https://arstechnica.com", category = NewsCategory.TECH.name),
            FeedEntity(title = "Motor1", url = "https://www.motor1.com/rss/news/all/", siteUrl = "https://www.motor1.com", category = NewsCategory.AUTO.name),
            FeedEntity(title = "PC Gamer", url = "https://www.pcgamer.com/rss/", siteUrl = "https://www.pcgamer.com", category = NewsCategory.GAMING.name),
            FeedEntity(title = "NASA", url = "https://www.nasa.gov/rss/dyn/breaking_news.rss", siteUrl = "https://www.nasa.gov", category = NewsCategory.SPACE.name)
        )

        val opml = OpmlHelper.exportToOpml(sampleFeeds)
        val imported = OpmlHelper.parseOpml(opml)

        assertEquals(4, imported.size)
        assertEquals(NewsCategory.TECH.name, imported.first { it.title == "Ars Technica" }.category)
        assertEquals(NewsCategory.AUTO.name, imported.first { it.title == "Motor1" }.category)
        assertEquals(NewsCategory.GAMING.name, imported.first { it.title == "PC Gamer" }.category)
        assertEquals(NewsCategory.SPACE.name, imported.first { it.title == "NASA" }.category)
    }

    @Test
    fun defaultCuratedFeedsCoverAllRequestedNewsCategories() {
        val categories = DefaultFeeds.curatedFeeds.map { NewsCategory.fromString(it.category) }.toSet()
        assertTrue(NewsCategory.TECH in categories)
        assertTrue(NewsCategory.AUTO in categories)
        assertTrue(NewsCategory.GAMING in categories)
        assertTrue(NewsCategory.SPACE in categories)
        assertNotNull(DefaultFeeds.curatedFeeds.firstOrNull { it.url.contains("nasa.gov") })
    }
}
