package com.foliopulse.reader.data.rss

import com.foliopulse.reader.data.db.FeedEntity
import com.foliopulse.reader.data.model.NewsCategory

object DefaultFeeds {
    val curatedFeeds: List<FeedEntity> = listOf(
        // Tech
        FeedEntity(
            title = "Ars Technica",
            url = "https://feeds.arstechnica.com/arstechnica/index",
            siteUrl = "https://arstechnica.com",
            category = NewsCategory.TECH.name,
            isDefault = true
        ),
        FeedEntity(
            title = "The Verge",
            url = "https://www.theverge.com/rss/index.xml",
            siteUrl = "https://www.theverge.com",
            category = NewsCategory.TECH.name,
            isDefault = true
        ),
        FeedEntity(
            title = "Hacker News",
            url = "https://hnrss.org/frontpage",
            siteUrl = "https://news.ycombinator.com",
            category = NewsCategory.TECH.name,
            isDefault = true
        ),
        FeedEntity(
            title = "TechCrunch",
            url = "https://techcrunch.com/feed/",
            siteUrl = "https://techcrunch.com",
            category = NewsCategory.TECH.name,
            isDefault = true
        ),

        // Auto
        FeedEntity(
            title = "Motor1",
            url = "https://www.motor1.com/rss/news/all/",
            siteUrl = "https://www.motor1.com",
            category = NewsCategory.AUTO.name,
            isDefault = true
        ),
        FeedEntity(
            title = "Car and Driver",
            url = "https://www.caranddriver.com/rss/all.xml/",
            siteUrl = "https://www.caranddriver.com",
            category = NewsCategory.AUTO.name,
            isDefault = true
        ),
        FeedEntity(
            title = "Jalopnik",
            url = "https://jalopnik.com/rss",
            siteUrl = "https://jalopnik.com",
            category = NewsCategory.AUTO.name,
            isDefault = true
        ),
        FeedEntity(
            title = "Electrek",
            url = "https://electrek.co/feed/",
            siteUrl = "https://electrek.co",
            category = NewsCategory.AUTO.name,
            isDefault = true
        ),

        // Gaming
        FeedEntity(
            title = "IGN",
            url = "https://feeds.feedburner.com/ign/all",
            siteUrl = "https://www.ign.com",
            category = NewsCategory.GAMING.name,
            isDefault = true
        ),
        FeedEntity(
            title = "PC Gamer",
            url = "https://www.pcgamer.com/rss/",
            siteUrl = "https://www.pcgamer.com",
            category = NewsCategory.GAMING.name,
            isDefault = true
        ),
        FeedEntity(
            title = "Eurogamer",
            url = "https://www.eurogamer.net/feed",
            siteUrl = "https://www.eurogamer.net",
            category = NewsCategory.GAMING.name,
            isDefault = true
        ),
        FeedEntity(
            title = "Kotaku",
            url = "https://kotaku.com/rss",
            siteUrl = "https://kotaku.com",
            category = NewsCategory.GAMING.name,
            isDefault = true
        ),

        // Space
        FeedEntity(
            title = "NASA Breaking News",
            url = "https://www.nasa.gov/rss/dyn/breaking_news.rss",
            siteUrl = "https://www.nasa.gov",
            category = NewsCategory.SPACE.name,
            isDefault = true
        ),
        FeedEntity(
            title = "Space.com",
            url = "https://www.space.com/feeds/all",
            siteUrl = "https://www.space.com",
            category = NewsCategory.SPACE.name,
            isDefault = true
        ),
        FeedEntity(
            title = "NASASpaceFlight",
            url = "https://www.nasaspaceflight.com/feed/",
            siteUrl = "https://www.nasaspaceflight.com",
            category = NewsCategory.SPACE.name,
            isDefault = true
        ),
        FeedEntity(
            title = "Ars Technica Space",
            url = "https://feeds.arstechnica.com/arstechnica/science",
            siteUrl = "https://arstechnica.com/space/",
            category = NewsCategory.SPACE.name,
            isDefault = true
        )
    )
}
