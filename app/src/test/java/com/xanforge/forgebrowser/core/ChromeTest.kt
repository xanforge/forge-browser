package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChromeTest {

    private val now = System.currentTimeMillis()

    // --- Omnibox ---
    @Test fun omniboxRanksBookmarkHostPrefixFirst() {
        val s = Omnibox.suggestions(
            "you",
            history = listOf(HistoryEntry("https://example.com/youtube-tips", "Tips", now)),
            bookmarks = listOf(Bookmark("https://www.youtube.com/", "YouTube", now)),
            dials = emptyList(),
            settings = AppSettingsModel(),
        )
        assertEquals("https://www.youtube.com/", s.first().url)
        assertEquals(SuggestionKind.BOOKMARK, s.first().kind)
        assertEquals(SuggestionKind.SEARCH, s.last().kind)
    }

    @Test fun omniboxEmptyQueryNoSuggestions() {
        assertTrue(Omnibox.suggestions(" ", emptyList(), emptyList(), emptyList(), AppSettingsModel()).isEmpty())
    }

    @Test fun omniboxDomainGetsGoRow() {
        val s = Omnibox.suggestions("bbc.com", emptyList(), emptyList(), emptyList(), AppSettingsModel())
        assertEquals("https://bbc.com", s.last().url)
    }

    @Test fun remoteSuggestionsParsed() {
        val parsed = Omnibox.parseRemoteSuggestions(
            "[\"forge\",[\"forge browser\",\"forge of empires\",\"forged\"]]",
        )
        assertEquals(listOf("forge browser", "forge of empires", "forged"), parsed)
    }

    // --- URL safety ---
    @Test fun legitHttpsIsClean() {
        assertEquals(UrlRisk.NONE, UrlSafety.assess("https://www.youtube.com/watch?v=x").risk)
        assertEquals(UrlRisk.NONE, UrlSafety.assess("https://accounts.google.com/signin").risk)
        assertEquals(UrlRisk.NONE, UrlSafety.assess("https://www.gtbank.com/").risk)
    }

    @Test fun atTrickIsDangerous() {
        val v = UrlSafety.assess("https://google.com@evil.example/login")
        assertEquals(UrlRisk.DANGEROUS, v.risk)
    }

    @Test fun brandOnWrongDomainIsDangerous() {
        assertEquals(
            UrlRisk.DANGEROUS,
            UrlSafety.assess("https://paypal-secure-login.example.com/").risk,
        )
        assertEquals(
            UrlRisk.DANGEROUS,
            UrlSafety.assess("https://opay-verify.example.net/").risk,
        )
    }

    @Test fun httpAndIpAndPunycodeSuspicious() {
        assertEquals(UrlRisk.SUSPICIOUS, UrlSafety.assess("http://example.com/").risk)
        assertEquals(UrlRisk.SUSPICIOUS, UrlSafety.assess("https://192.168.1.1/admin").risk)
        assertEquals(UrlRisk.SUSPICIOUS, UrlSafety.assess("https://xn--ggle-55da.example/").risk)
    }

    @Test fun lockIcons() {
        assertEquals("🔒", UrlSafety.lockIcon("https://example.com/"))
        assertEquals("⚠", UrlSafety.lockIcon("http://example.com/"))
        assertEquals("⛔", UrlSafety.lockIcon("https://google.com@evil.example/"))
    }

    // --- Site settings ---
    @Test fun siteSettingsRoundTripAndDefaultDropped() {
        val item = SiteSettings("example.com", javaScript = false, desktop = true)
        val encoded = SiteSettingsRules.encode(listOf(item))
        assertEquals(listOf(item), SiteSettingsRules.decode(encoded))
        assertTrue(SiteSettingsRules.upsert(listOf(item), SiteSettings("example.com")).isEmpty())
        assertEquals(
            item,
            SiteSettingsRules.forHost(listOf(item), "www.example.com"),
        )
    }

    // --- Reading list ---
    @Test fun readingListAddDedupeReadRemoveRoundTrip() {
        var items = ReadingListRules.add(emptyList(), "https://a.com/x", "A", now)
        items = ReadingListRules.add(items, "https://a.com/x", "A again", now)
        assertEquals(1, items.size)
        items = ReadingListRules.markRead(items, "https://a.com/x")
        assertTrue(items.first().read)
        assertEquals(items, ReadingListRules.decode(ReadingListRules.encode(items)))
        assertTrue(ReadingListRules.remove(items, "https://a.com/x").isEmpty())
        assertTrue(
            ReadingListRules.add(items, AppSettingsModel.HOME_URL, "home", now) == items,
        )
    }

    // --- Closed tabs / clear ranges / scheduling ---
    @Test fun closedTabStackCapsAndSkipsHome() {
        var stack = emptyList<ClosedTab>()
        repeat(20) { stack = ClosedTabRules.push(stack, ClosedTab("https://s$it.com/", "S$it", now)) }
        assertEquals(ClosedTabRules.MAX, stack.size)
        assertEquals("https://s19.com/", stack.first().url)
        assertEquals(
            stack,
            ClosedTabRules.push(stack, ClosedTab(AppSettingsModel.HOME_URL, "home", now)),
        )
    }

    @Test fun clearRangesKeepOlderHistory() {
        val entries = listOf(
            HistoryEntry("https://new.com/", "new", now - 60_000),
            HistoryEntry("https://day.com/", "day", now - 5 * 3_600_000),
            HistoryEntry("https://old.com/", "old", now - 3 * 86_400_000),
        )
        assertEquals(
            listOf("https://day.com/", "https://old.com/"),
            ClearDataRules.historyAfterClear(entries, ClearRange.LAST_HOUR, now).map { it.url },
        )
        assertEquals(
            listOf("https://old.com/"),
            ClearDataRules.historyAfterClear(entries, ClearRange.LAST_DAY, now).map { it.url },
        )
        assertTrue(ClearDataRules.historyAfterClear(entries, ClearRange.ALL_TIME, now).isEmpty())
    }

    @Test fun downloadSchedulingPolicy() {
        assertTrue(downloadMayStart(DownloadWhen.WIFI_ONLY, NetworkType.WIFI, false))
        assertFalse(downloadMayStart(DownloadWhen.WIFI_ONLY, NetworkType.MOBILE, false))
        assertTrue(downloadMayStart(DownloadWhen.NOW, NetworkType.MOBILE, false))
        assertFalse(downloadMayStart(DownloadWhen.NOW, NetworkType.MOBILE, true))
        assertFalse(downloadMayStart(DownloadWhen.NOW, NetworkType.NONE, false))
    }

    // --- QR ---
    @Test fun qrMatrixShapeAndFinders() {
        val m = QrCode.encode("https://github.com/xanforge/forge-browser")!!
        assertEquals(m.size, m[0].size)
        assertTrue(m.size >= 21 && (m.size - 17) % 4 == 0)
        // Finder pattern corners: dark border, light ring, dark core.
        assertTrue(m[0][0]); assertTrue(m[0][6]); assertFalse(m[1][1])
        assertTrue(m[3][3])
        assertTrue(m[0][m.size - 1]); assertTrue(m[m.size - 1][0])
        // Dark module.
        assertTrue(m[m.size - 8][8])
    }

    @Test fun qrLongUrlAndCapacity() {
        val long = "https://example.com/" + "a".repeat(150)
        assertNotNull(QrCode.encode(long))
        assertNull(QrCode.encode("x".repeat(QrCode.maxBytes() + 50)))
    }

    // --- Clear browsing data picker ---
    @Test fun clearDefaultsAreSafeThree() {
        assertEquals(
            setOf(ClearCategory.HISTORY, ClearCategory.COOKIES, ClearCategory.CACHE),
            ClearDataRules.defaultSelection(),
        )
        // Destructive extras must never be pre-ticked.
        assertFalse(ClearCategory.BOOKMARKS.defaultChecked)
        assertFalse(ClearCategory.DOWNLOADS.defaultChecked)
    }

    @Test fun clearSummaryNamesExactlyWhatClears() {
        assertEquals("Nothing selected",
            ClearDataRules.summary(emptySet(), ClearRange.ALL_TIME))
        val text = ClearDataRules.summary(
            setOf(ClearCategory.HISTORY), ClearRange.LAST_DAY)
        assertTrue(text.contains("browsing history"))
        assertFalse(text.contains("cookies"))
    }
}
