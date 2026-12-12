package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockTest {
    @Test fun blocksKnownAdHostsAndSubdomains() {
        assertTrue(AdBlock.isBlockedHost("doubleclick.net"))
        assertTrue(AdBlock.isBlockedHost("ads.doubleclick.net"))
        assertTrue(AdBlock.isBlockedHost("www.google-analytics.com"))
        assertFalse(AdBlock.isBlockedHost("connect.facebook.net")) // v0.3.2: login/app-link infra
    }

    @Test fun doesNotBlockNormalHosts() {
        assertFalse(AdBlock.isBlockedHost("example.com"))
        assertFalse(AdBlock.isBlockedHost("notdoubleclick.net"))
        assertFalse(AdBlock.isBlockedHost("bbc.com"))
    }

    @Test fun hostExtraction() {
        assertEquals("example.com", AdBlock.hostOf("https://www.Example.com:8080/a?b=1"))
        assertEquals("video.twimg.com", AdBlock.hostOf("https://video.twimg.com/x.mp4"))
    }

    @Test fun shouldBlockRespectsToggleMainFrameAndAllowlist() {
        val ad = "https://ads.doubleclick.net/banner.js"
        val page = "https://news.example.com/article"
        assertTrue(AdBlock.shouldBlock(ad, page, enabled = true, allowlist = emptySet()))
        assertFalse(AdBlock.shouldBlock(ad, page, enabled = false, allowlist = emptySet()))
        assertFalse(
            AdBlock.shouldBlock(ad, page, enabled = true, emptySet(), isMainFrame = true),
        )
        assertFalse(
            AdBlock.shouldBlock(ad, page, enabled = true, setOf("example.com")),
        )
        // Same-host resources are never blocked.
        assertFalse(
            AdBlock.shouldBlock(
                "https://news.example.com/app.js", page, enabled = true, emptySet(),
            ),
        )
    }
}

class StoresTest {
    @Test fun historyCodecRoundTripWithEscapes() {
        val entries = listOf(
            HistoryEntry("https://a.com/?q=1\t2", "Title\nLine", 123L),
            HistoryEntry("https://b.com/", "B \\ site", 456L),
        )
        assertEquals(entries, StoreCodec.decodeHistory(StoreCodec.encodeHistory(entries)))
    }

    @Test fun bookmarkAndDialCodecRoundTrip() {
        val bms = listOf(Bookmark("https://a.com/", "A", 1L))
        assertEquals(bms, StoreCodec.decodeBookmarks(StoreCodec.encodeBookmarks(bms)))
        val dials = listOf(SpeedDial("https://a.com/", "A"))
        assertEquals(dials, StoreCodec.decodeDials(StoreCodec.encodeDials(dials)))
        val session = listOf("https://a.com/", "forge://home")
        assertEquals(session, StoreCodec.decodeSession(StoreCodec.encodeSession(session)))
    }

    @Test fun historyRulesDedupeCapAndSkipInternal() {
        var entries = emptyList<HistoryEntry>()
        entries = HistoryRules.add(entries, HistoryEntry("forge://home", "Home", 1L))
        assertTrue(entries.isEmpty())
        entries = HistoryRules.add(entries, HistoryEntry("https://a.com/", "A", 2L))
        entries = HistoryRules.add(entries, HistoryEntry("https://b.com/", "B", 3L))
        entries = HistoryRules.add(entries, HistoryEntry("https://a.com/", "A2", 4L))
        assertEquals(listOf("https://a.com/", "https://b.com/"), entries.map { it.url })
        assertEquals("A2", entries.first().title)
        assertEquals(1, HistoryRules.search(entries, "b.com").size)
    }

    @Test fun bookmarkToggleAndDialRules() {
        var bms = BookmarkRules.toggle(emptyList(), "https://a.com/", "A", 1L)
        assertTrue(BookmarkRules.isBookmarked(bms, "https://a.com/"))
        bms = BookmarkRules.toggle(bms, "https://a.com/", "A", 2L)
        assertTrue(bms.isEmpty())

        var dials = DialRules.add(DialRules.DEFAULTS, "https://new.example/", "")
        assertEquals(DialRules.DEFAULTS.size + 1, dials.size)
        dials = DialRules.add(dials, "https://new.example/", "Dup")
        assertEquals(DialRules.DEFAULTS.size + 1, dials.size)
        dials = DialRules.remove(dials, "https://new.example/")
        assertEquals(DialRules.DEFAULTS.size, dials.size)
    }
}

class SettingsModelTest {
    @Test fun resolveInputUsesChosenEngine() {
        val ddg = AppSettingsModel()
        assertEquals(AppSettingsModel.HOME_URL, ddg.resolveInput(""))
        assertEquals("https://example.com", ddg.resolveInput("example.com"))
        assertTrue(ddg.resolveInput("hello world").startsWith("https://duckduckgo.com/?q="))
        val google = AppSettingsModel(searchEngine = SearchEngine.GOOGLE)
        assertTrue(google.resolveInput("hello").startsWith("https://www.google.com/search?q="))
        assertEquals("https://x.com/a", google.resolveInput("https://x.com/a"))
    }

    @Test fun allowlistToggle() {
        val s = AppSettingsModel().withAllowlistToggled("www.Example.com")
        assertEquals(setOf("example.com"), s.adBlockAllowlist)
        assertTrue(s.withAllowlistToggled("example.com").adBlockAllowlist.isEmpty())
    }

    @Test fun defaultsAreSensible() {
        val s = AppSettingsModel()
        assertTrue(s.adBlockEnabled)
        assertTrue(s.javaScriptEnabled)
        assertTrue(s.cookiesEnabled)
        assertTrue(s.popupsBlocked)
        assertFalse(s.desktopMode)
        assertEquals(AppTheme.FORGE_DARK, s.theme)
    }
}

class MediaFilesTest {
    @Test fun statusFiltering() {
        assertTrue(StatusFiles.isStatusMedia("IMG-20261212-WA0001.jpg", 1000L))
        assertTrue(StatusFiles.isStatusMedia("VID-20261212-WA0001.mp4", 1000L))
        assertFalse(StatusFiles.isStatusMedia(".nomedia", 100L))
        assertFalse(StatusFiles.isStatusMedia("notes.txt", 100L))
        assertFalse(StatusFiles.isStatusMedia("IMG.jpg", 0L))
        val items = listOf(
            StatusItem("a.jpg", 10L, 100L, FileKind.IMAGE),
            StatusItem("b.mp4", 10L, 300L, FileKind.VIDEO),
            StatusItem("c.txt", 10L, 400L, FileKind.DOCUMENT),
        )
        assertEquals(listOf("b.mp4", "a.jpg"), StatusFiles.filterAndSort(items).map { it.name })
    }

    @Test fun fileKindsAndMime() {
        assertEquals(FileKind.VIDEO, FileKinds.kindOf("clip.MP4"))
        assertEquals(FileKind.AUDIO, FileKinds.kindOf("song.mp3"))
        assertEquals(FileKind.IMAGE, FileKinds.kindOf("x", "image/png"))
        assertEquals("video/mp4", FileKinds.mimeFor("a.mp4"))
        assertEquals("*/*", FileKinds.mimeFor("a.unknownext"))
    }

    @Test fun fileSorting() {
        val entries = listOf(
            FileEntry("b.mp4", 200L, 100L),
            FileEntry("a.mp4", 100L, 300L),
            FileEntry("folder", 0L, 50L, isDirectory = true),
        )
        assertEquals(
            listOf("folder", "a.mp4", "b.mp4"),
            FileSorting.sort(entries, FileSort.NEWEST).map { it.name },
        )
        assertEquals(
            listOf("folder", "a.mp4", "b.mp4"),
            FileSorting.sort(entries, FileSort.NAME).map { it.name },
        )
        assertEquals(
            listOf("folder", "b.mp4", "a.mp4"),
            FileSorting.sort(entries, FileSort.SIZE).map { it.name },
        )
    }

    @Test fun readerCleaningAndStats() {
        val cleaned = ReaderText.clean("  Hello   world  \n\n\nShort\nA longer paragraph here.")
        assertEquals("Hello world\n\nShort\n\nA longer paragraph here.", cleaned)
        assertEquals(3, ReaderText.wordCount("one two  three"))
        assertEquals(1, ReaderText.readingMinutes("one two three"))
    }

    @Test fun rssParsing() {
        val xml = """
            <rss><channel>
            <item><title><![CDATA[Big &amp; News]]></title><link>https://a.com/1</link></item>
            <item><title>Second</title><link>https://a.com/2</link></item>
            <item><title>No link</title></item>
            </channel></rss>
        """.trimIndent()
        val headlines = RssParser.parse(xml)
        assertEquals(2, headlines.size)
        assertEquals("Big & News", headlines[0].title)
        assertEquals("https://a.com/2", headlines[1].link)
        assertTrue(RssParser.parse("not xml").isEmpty())
    }
}
