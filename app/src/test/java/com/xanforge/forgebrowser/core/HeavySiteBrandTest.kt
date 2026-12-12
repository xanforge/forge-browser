package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeavySiteBrandTest {

    @Test
    fun `x tile url is heavy`() {
        assertTrue(HeavySite.isHeavy("https://x.com/"))
        assertTrue(HeavySite.isHeavy("https://www.x.com/home"))
        assertTrue(HeavySite.isHeavy("https://mobile.twitter.com/"))
        assertTrue(HeavySite.isHeavy("https://www.facebook.com/"))
        assertTrue(HeavySite.isHeavy("https://www.tiktok.com/"))
        assertTrue(HeavySite.isHeavy("https://web.whatsapp.com/"))
    }

    @Test
    fun `lookalikes and normal sites are not heavy`() {
        assertFalse(HeavySite.isHeavy("https://notx.com/"))
        assertFalse(HeavySite.isHeavy("https://x.com.evil.example/"))
        assertFalse(HeavySite.isHeavy("https://en.wikipedia.org/"))
        assertFalse(HeavySite.isHeavy("https://www.bbc.com/news"))
        assertFalse(HeavySite.isHeavy(""))
    }

    @Test
    fun `heavy sites defer injection and drop mutation observer`() {
        assertTrue(HeavySite.injectionDelayMs("https://x.com/") >= 3_000L)
        assertEquals(0L, HeavySite.injectionDelayMs("https://example.com/"))
        assertFalse(HeavySite.useMutationObserver("https://x.com/"))
        assertTrue(HeavySite.useMutationObserver("https://example.com/"))
        assertTrue(HeavySite.forceMobileUserAgent("https://x.com/"))
        assertTrue(
            HeavySite.scannerIntervalMs("https://x.com/") >
                HeavySite.scannerIntervalMs("https://example.com/"),
        )
    }

    @Test
    fun `default dials map to real brand marks`() {
        val expected = mapOf(
            "DuckDuckGo" to Brand.DUCKDUCKGO,
            "Google" to Brand.GOOGLE,
            "YouTube" to Brand.YOUTUBE,
            "X" to Brand.X,
            "Facebook" to Brand.FACEBOOK,
            "TikTok" to Brand.TIKTOK,
            "Instagram" to Brand.INSTAGRAM,
            "WhatsApp" to Brand.WHATSAPP,
            "Wikipedia" to Brand.WIKIPEDIA,
            "BBC News" to Brand.BBC,
        )
        for (dial in DialRules.DEFAULTS) {
            assertEquals(dial.title, expected[dial.title], BrandMark.forUrl(dial.url, dial.title))
        }
    }

    @Test
    fun `brand mapping handles subdomains and generic fallback`() {
        assertEquals(Brand.YOUTUBE, BrandMark.forUrl("https://m.youtube.com/"))
        assertEquals(Brand.WHATSAPP, BrandMark.forUrl("https://wa.me/234"))
        assertEquals(Brand.GENERIC, BrandMark.forUrl("https://example.com/"))
        assertEquals("E", BrandMark.fallbackLetter("https://example.com/", ""))
        assertEquals(
            BrandMark.genericColor("https://example.com/"),
            BrandMark.genericColor("https://www.example.com/page"),
        )
    }

    @Test
    fun `crash log format truncates and includes context`() {
        val text = CrashLogFormat.format(
            whenMs = 0L, where = "loadShortcut(https://x.com/)",
            threadName = "main", errorClass = "java.lang.OutOfMemoryError",
            message = "boom", stack = "x".repeat(20_000),
            versionName = "0.3.3", device = "Infinix SMART 8",
        )
        assertTrue(text.contains("loadShortcut"))
        assertTrue(text.contains("OutOfMemoryError"))
        assertTrue(text.length <= CrashLogFormat.MAX_CHARS + 20)
    }
}
