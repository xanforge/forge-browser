package com.xanforge.forgebrowser.core

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Real home-page feeds (Phoenix-style news + short videos), from
 * public RSS/Atom only — no API keys, no scraping, no placeholders.
 * Pure parsing/caching logic; Android layer fetches + renders.
 */
data class FeedItem(
    val title: String,
    val link: String,
    val source: String,
    val publishedMs: Long = 0L,
    val thumbnailUrl: String? = null,
    val durationSec: Int? = null,
)

object FeedSources {
    /** Nigerian-first news, then Africa/world/tech. All public RSS. */
    val NEWS: List<Pair<String, String>> = listOf(
        "Punch" to "https://punchng.com/feed/",
        "Vanguard" to "https://www.vanguardngr.com/feed/",
        "Premium Times" to "https://www.premiumtimesng.com/feed",
        "Daily Post" to "https://dailypost.ng/feed/",
        "TechCabal" to "https://techcabal.com/feed/",
        "BBC Africa" to "https://feeds.bbci.co.uk/news/world/africa/rss.xml",
        "Al Jazeera" to "https://www.aljazeera.com/xml/rss/all.xml",
        // Football scores/news RSS (public BBC Sport feed).
        "BBC Football" to "https://feeds.bbci.co.uk/sport/football/rss.xml",
    )

    /**
     * Short-video sources: YouTube channel RSS (Atom, media thumbnails)
     * + Vimeo Staff Picks RSS. Tap opens the watch page in a tab;
     * nothing is scraped or downloaded from protected streams.
     */
    val VIDEOS: List<Pair<String, String>> = listOf(
        "BBC News · YouTube" to
            "https://www.youtube.com/feeds/videos.xml?channel_id=UC16niRr50-MSBwiO3YDb3RA",
        "TED · YouTube" to
            "https://www.youtube.com/feeds/videos.xml?channel_id=UCAuUUnT6oDeKwE6v1NGQxug",
        "NASA · YouTube" to
            "https://www.youtube.com/feeds/videos.xml?channel_id=UCLA_DiR1FfKNvjuUpBHmylQ",
        "Vimeo Staff Picks" to "https://vimeo.com/channels/staffpicks/videos/rss",
    )

    const val STALE_MS: Long = 30L * 60L * 1000L

    fun isStale(fetchedAtMs: Long, nowMs: Long): Boolean =
        fetchedAtMs <= 0L || nowMs - fetchedAtMs >= STALE_MS

    fun relativeTime(publishedMs: Long, nowMs: Long): String {
        if (publishedMs <= 0L) return ""
        val diff = (nowMs - publishedMs).coerceAtLeast(0L)
        val mins = diff / 60_000L
        return when {
            mins < 1 -> "just now"
            mins < 60 -> "${mins}m ago"
            mins < 60 * 24 -> "${mins / 60}h ago"
            mins < 60 * 24 * 7 -> "${mins / (60 * 24)}d ago"
            else -> "${mins / (60 * 24 * 7)}w ago"
        }
    }

    fun formatDuration(durationSec: Int?): String? {
        if (durationSec == null || durationSec <= 0) return null
        val h = durationSec / 3600
        val m = (durationSec % 3600) / 60
        val sec = durationSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec)
        else "%d:%02d".format(m, sec)
    }
}

/** TSV cache codec for feed items (same escaping as other stores). */
object FeedCache {
    fun encode(items: List<FeedItem>): String = items.joinToString("\n") {
        listOf(
            StoreCodec.escape(it.title), StoreCodec.escape(it.link),
            StoreCodec.escape(it.source), it.publishedMs.toString(),
            StoreCodec.escape(it.thumbnailUrl.orEmpty()),
            (it.durationSec ?: 0).toString(),
        ).joinToString("\t")
    }

    fun decode(text: String): List<FeedItem> = text.lines().mapNotNull { line ->
        val p = line.split('\t')
        if (p.size < 3 || p[0].isBlank() || p[1].isBlank()) null
        else FeedItem(
            title = StoreCodec.unescape(p[0]),
            link = StoreCodec.unescape(p[1]),
            source = StoreCodec.unescape(p[2]),
            publishedMs = p.getOrNull(3)?.toLongOrNull() ?: 0L,
            thumbnailUrl = p.getOrNull(4)?.let { StoreCodec.unescape(it) }
                ?.takeIf { it.isNotBlank() },
            durationSec = p.getOrNull(5)?.toIntOrNull()?.takeIf { it > 0 },
        )
    }

    /** Newest first, deduped by link, capped. Undated items go last. */
    fun merge(items: List<FeedItem>, cap: Int): List<FeedItem> =
        items.distinctBy { it.link }
            .sortedWith(
                compareByDescending<FeedItem> { it.publishedMs > 0L }
                    .thenByDescending { it.publishedMs },
            )
            .take(cap)
}

object FeedParser {
    private val ITEM = Regex("(?is)<item[^>]*>(.*?)</item>")
    private val ENTRY = Regex("(?is)<entry[^>]*>(.*?)</entry>")
    private val CDATA = Regex("(?is)<!\\[CDATA\\[(.*?)]]>")

    private fun tag(body: String, name: String): String? =
        Regex("(?is)<$name(?:\\s[^>]*)?>(.*?)</$name>")
            .find(body)?.groupValues?.get(1)?.let { clean(it) }
            ?.takeIf { it.isNotBlank() }

    private fun attr(body: String, tag: String, attr: String): String? =
        Regex("(?is)<$tag\\b[^>]*\\b$attr\\s*=\\s*[\"']([^\"']+)[\"']")
            .find(body)?.groupValues?.get(1)?.let { clean(it) }
            ?.takeIf { it.isNotBlank() }

    fun clean(s: String): String {
        var out = CDATA.replace(s) { it.groupValues[1] }
        out = out.replace(Regex("<[^>]+>"), " ")
        out = out.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
            .replace("&nbsp;", " ")
        out = Regex("&#(\\d+);").replace(out) {
            it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: ""
        }
        return out.replace(Regex("\\s+"), " ").trim()
    }

    fun parseDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val text = raw.trim()
        runCatching { return Instant.parse(text).toEpochMilli() }
        runCatching { return OffsetDateTime.parse(text).toInstant().toEpochMilli() }
        val patterns = listOf(
            DateTimeFormatter.RFC_1123_DATE_TIME,
            DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US),
            DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US),
        )
        for (pattern in patterns) {
            runCatching {
                return ZonedDateTime.parse(text, pattern).toInstant().toEpochMilli()
            }
            runCatching {
                return OffsetDateTime.parse(text, pattern).toInstant().toEpochMilli()
            }
        }
        return 0L
    }

    private fun thumbnail(body: String): String? {
        attr(body, "media:thumbnail", "url")?.let { return it }
        // media:content that is an image
        Regex("(?is)<media:content\\b[^>]*>").findAll(body).forEach { m ->
            val tagText = m.value
            if ("image" in tagText || ".jpg" in tagText || ".png" in tagText) {
                Regex("url\\s*=\\s*[\"']([^\"']+)[\"']").find(tagText)
                    ?.groupValues?.get(1)?.let { return clean(it) }
            }
        }
        attr(body, "enclosure", "url")?.takeIf {
            it.contains(".jpg") || it.contains(".png") || it.contains(".webp")
        }?.let { return it }
        // First <img> inside description/content HTML.
        val html = tag(body, "description") ?: tag(body, "content:encoded") ?: ""
        Regex("(?is)<img[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']")
            .find(CDATA.replace(body) { it.groupValues[1] })
            ?.groupValues?.get(1)?.let { return clean(it) }
        if (html.startsWith("http")) return html
        return null
    }

    private fun duration(body: String): Int? {
        attr(body, "media:content", "duration")?.toIntOrNull()?.let { return it }
        tag(body, "itunes:duration")?.let { raw ->
            val parts = raw.split(':').mapNotNull { it.toIntOrNull() }
            if (parts.isNotEmpty()) {
                return parts.fold(0) { acc, part -> acc * 60 + part }
            }
            raw.toIntOrNull()?.let { return it }
        }
        return null
    }

    /** Parse RSS <item> or Atom <entry> (YouTube) into feed items. */
    fun parse(xml: String, source: String, limit: Int = 10): List<FeedItem> {
        val items = mutableListOf<FeedItem>()
        for (match in ITEM.findAll(xml)) {
            val body = match.groupValues[1]
            val title = tag(body, "title") ?: continue
            val link = tag(body, "link")
                ?: attr(body, "link", "href") ?: continue
            if (!link.startsWith("http")) continue
            items += FeedItem(
                title = title,
                link = link,
                source = source,
                publishedMs = parseDate(
                    tag(body, "pubDate") ?: tag(body, "dc:date") ?: tag(body, "published"),
                ),
                thumbnailUrl = thumbnail(body),
                durationSec = duration(body),
            )
            if (items.size >= limit) return items
        }
        if (items.isNotEmpty()) return items
        for (match in ENTRY.findAll(xml)) {
            val body = match.groupValues[1]
            val title = tag(body, "title") ?: continue
            val videoId = tag(body, "yt:videoId")
            val link = attr(body, "link", "href")
                ?: videoId?.let { "https://www.youtube.com/watch?v=$it" }
                ?: continue
            if (!link.startsWith("http")) continue
            val author = Regex("(?is)<author>.*?<name>(.*?)</name>")
                .find(body)?.groupValues?.get(1)?.let { clean(it) }
            items += FeedItem(
                title = title,
                link = link,
                source = author?.takeIf { it.isNotBlank() } ?: source,
                publishedMs = parseDate(tag(body, "published") ?: tag(body, "updated")),
                thumbnailUrl = thumbnail(body)
                    ?: videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" },
                durationSec = duration(body),
            )
            if (items.size >= limit) break
        }
        return items
    }
}
