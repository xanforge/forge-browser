package com.xanforge.forgebrowser.core

/**
 * Pure-Kotlin models + line-based serialisation for history, bookmarks,
 * speed-dial shortcuts and session restore. The Android layer persists
 * these strings to private files; keeping the format here makes it
 * unit-testable without Android. Fields are tab-separated with escaping.
 */

data class HistoryEntry(val url: String, val title: String, val visitedAtMs: Long)

data class Bookmark(val url: String, val title: String, val addedAtMs: Long)

data class SpeedDial(val url: String, val title: String)

object StoreCodec {
    fun escape(s: String): String =
        s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "")

    fun unescape(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    't' -> out.append('\t')
                    'n' -> out.append('\n')
                    '\\' -> out.append('\\')
                    else -> out.append(s[i + 1])
                }
                i += 2
            } else {
                out.append(s[i]); i++
            }
        }
        return out.toString()
    }

    fun encodeHistory(entries: List<HistoryEntry>): String =
        entries.joinToString("\n") { "${escape(it.url)}\t${escape(it.title)}\t${it.visitedAtMs}" }

    fun decodeHistory(text: String): List<HistoryEntry> =
        text.lines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 3 || p[0].isBlank()) null
            else HistoryEntry(unescape(p[0]), unescape(p[1]), p[2].toLongOrNull() ?: 0L)
        }

    fun encodeBookmarks(items: List<Bookmark>): String =
        items.joinToString("\n") { "${escape(it.url)}\t${escape(it.title)}\t${it.addedAtMs}" }

    fun decodeBookmarks(text: String): List<Bookmark> =
        text.lines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 3 || p[0].isBlank()) null
            else Bookmark(unescape(p[0]), unescape(p[1]), p[2].toLongOrNull() ?: 0L)
        }

    fun encodeDials(items: List<SpeedDial>): String =
        items.joinToString("\n") { "${escape(it.url)}\t${escape(it.title)}" }

    fun decodeDials(text: String): List<SpeedDial> =
        text.lines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.isEmpty() || p[0].isBlank()) null
            else SpeedDial(unescape(p[0]), unescape(p.getOrElse(1) { p[0] }))
        }

    fun encodeSession(urls: List<String>): String = urls.joinToString("\n") { escape(it) }

    fun decodeSession(text: String): List<String> =
        text.lines().map { unescape(it) }.filter { it.isNotBlank() }
}

/** History rules: newest first, consecutive duplicates collapsed, capped. */
object HistoryRules {
    const val MAX_ENTRIES = 500

    fun add(entries: List<HistoryEntry>, entry: HistoryEntry): List<HistoryEntry> {
        if (entry.url.isBlank() || entry.url.startsWith("forge://") ||
            entry.url.startsWith("about:") || entry.url.startsWith("data:")
        ) return entries
        val deduped = entries.filterNot { it.url == entry.url }
        return (listOf(entry) + deduped).take(MAX_ENTRIES)
    }

    fun search(entries: List<HistoryEntry>, query: String): List<HistoryEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return entries
        return entries.filter {
            it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
        }
    }
}

object BookmarkRules {
    fun toggle(items: List<Bookmark>, url: String, title: String, nowMs: Long): List<Bookmark> =
        if (items.any { it.url == url }) items.filterNot { it.url == url }
        else listOf(Bookmark(url, title.ifBlank { url }, nowMs)) + items

    fun isBookmarked(items: List<Bookmark>, url: String): Boolean =
        items.any { it.url == url }
}

object DialRules {
    val DEFAULTS: List<SpeedDial> = listOf(
        SpeedDial("https://duckduckgo.com/", "DuckDuckGo"),
        SpeedDial("https://www.google.com/", "Google"),
        SpeedDial("https://m.youtube.com/", "YouTube"),
        SpeedDial("https://x.com/", "X"),
        SpeedDial("https://www.facebook.com/", "Facebook"),
        SpeedDial("https://www.tiktok.com/", "TikTok"),
        SpeedDial("https://www.instagram.com/", "Instagram"),
        SpeedDial("https://web.whatsapp.com/", "WhatsApp"),
        SpeedDial("https://en.wikipedia.org/", "Wikipedia"),
        SpeedDial("https://www.bbc.com/news", "BBC News"),
    )

    fun add(items: List<SpeedDial>, url: String, title: String): List<SpeedDial> {
        if (url.isBlank() || items.any { it.url == url }) return items
        return items + SpeedDial(url, title.ifBlank { AdBlock.hostOf(url) })
    }

    fun remove(items: List<SpeedDial>, url: String): List<SpeedDial> =
        items.filterNot { it.url == url }
}
