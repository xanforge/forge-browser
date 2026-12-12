package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsFeedTest {

    private val rss = """
        <?xml version="1.0"?><rss version="2.0"
          xmlns:media="http://search.yahoo.com/mrss/">
        <channel><title>Punch</title>
        <item>
          <title><![CDATA[Nigeria &amp; the &#8217;future]]></title>
          <link>https://punchng.com/story/?utm_source=rss</link>
          <pubDate>Sat, 12 Dec 2026 07:45:34 +0000</pubDate>
          <enclosure url='https://cdn.punchng.com/img.jpg' type='image/jpeg'/>
        </item>
        <item>
          <title>Second story</title>
          <link>https://punchng.com/second/</link>
          <pubDate>Sat, 12 Dec 2026 06:00:00 +0000</pubDate>
          <media:thumbnail url="https://cdn.punchng.com/thumb.png"/>
          <media:content url="https://cdn.punchng.com/v.mp4" duration="95"/>
        </item>
        <item><title>No link item</title></item>
        </channel></rss>
    """.trimIndent()

    private val atom = """
        <feed xmlns:yt="http://www.youtube.com/xml/schemas/2015"
              xmlns:media="http://search.yahoo.com/mrss/">
        <entry>
          <yt:videoId>abc123XYZ</yt:videoId>
          <title>Short clip #shorts</title>
          <link rel="alternate" href="https://www.youtube.com/watch?v=abc123XYZ"/>
          <author><name>BBC News</name></author>
          <published>2026-12-12T05:30:00+00:00</published>
          <media:group>
            <media:thumbnail url="https://i.ytimg.com/vi/abc123XYZ/hqdefault.jpg"/>
          </media:group>
        </entry>
        </feed>
    """.trimIndent()

    @Test
    fun `rss items parse title link date thumbnail`() {
        val items = FeedParser.parse(rss, "Punch")
        assertEquals(2, items.size)
        assertEquals("Nigeria & the ’future", items[0].title)
        assertEquals("Punch", items[0].source)
        assertTrue(items[0].publishedMs > 0L)
        assertEquals("https://cdn.punchng.com/img.jpg", items[0].thumbnailUrl)
        assertEquals("https://cdn.punchng.com/thumb.png", items[1].thumbnailUrl)
        assertEquals(95, items[1].durationSec)
    }

    @Test
    fun `youtube atom entries parse with author and thumbnail`() {
        val items = FeedParser.parse(atom, "BBC News · YouTube")
        assertEquals(1, items.size)
        assertEquals("https://www.youtube.com/watch?v=abc123XYZ", items[0].link)
        assertEquals("BBC News", items[0].source)
        assertEquals(
            "https://i.ytimg.com/vi/abc123XYZ/hqdefault.jpg",
            items[0].thumbnailUrl,
        )
        assertTrue(items[0].publishedMs > 0L)
    }

    @Test
    fun `cache codec round trips and merge sorts newest first`() {
        val items = FeedParser.parse(rss, "Punch") + FeedParser.parse(atom, "YT")
        val decoded = FeedCache.decode(FeedCache.encode(items))
        assertEquals(items.size, decoded.size)
        assertEquals(items[0].title, decoded[0].title)
        val merged = FeedCache.merge(items + items, cap = 10)
        assertEquals(3, merged.size) // deduped by link
        assertTrue(merged[0].publishedMs >= merged[1].publishedMs)
    }

    @Test
    fun `staleness relative time and duration`() {
        val now = 1_000_000_000_000L
        assertTrue(FeedSources.isStale(0L, now))
        assertTrue(FeedSources.isStale(now - FeedSources.STALE_MS, now))
        assertFalse(FeedSources.isStale(now - 60_000L, now))
        assertEquals("just now", FeedSources.relativeTime(now - 10_000L, now))
        assertEquals("5m ago", FeedSources.relativeTime(now - 5 * 60_000L, now))
        assertEquals("3h ago", FeedSources.relativeTime(now - 3 * 3_600_000L, now))
        assertEquals("", FeedSources.relativeTime(0L, now))
        assertEquals("1:35", FeedSources.formatDuration(95))
        assertEquals("1:02:03", FeedSources.formatDuration(3723))
        assertNull(FeedSources.formatDuration(null))
    }

    @Test
    fun `feed sources are public rss endpoints`() {
        assertTrue(FeedSources.NEWS.any { it.first == "Punch" })
        assertTrue(FeedSources.NEWS.all { it.second.startsWith("https://") })
        assertTrue(FeedSources.VIDEOS.all { it.second.startsWith("https://") })
        assertTrue(FeedSources.VIDEOS.any { "youtube.com/feeds" in it.second })
    }
}
