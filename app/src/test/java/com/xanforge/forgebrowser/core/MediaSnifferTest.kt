package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSnifferTest {

    @Test
    fun `classifies known extensions ignoring query strings`() {
        assertEquals(MediaType.VIDEO, MediaSniffer.classify("https://x.com/a.MP4?token=1")!!.type)
        assertEquals(MediaType.AUDIO, MediaSniffer.classify("https://x.com/a.m4a")!!.type)
        assertEquals(MediaType.STREAM_HLS, MediaSniffer.classify("https://x.com/live.m3u8")!!.type)
        assertEquals(MediaType.DOCUMENT, MediaSniffer.classify("https://x.com/a.pdf")!!.type)
        assertEquals(MediaType.APP, MediaSniffer.classify("https://x.com/a.apk")!!.type)
        assertNull(MediaSniffer.classify("https://x.com/page.html"))
        assertNull(MediaSniffer.classify("https://x.com/noextension"))
    }

    @Test
    fun `detect dedupes and ranks video first`() {
        val found = MediaSniffer.detect(
            listOf(
                "https://x.com/pic.jpg",
                "https://x.com/movie.mp4#t=10",
                "https://x.com/movie.mp4",
                "https://x.com/song.mp3",
                "blob:https://x.com/1234",
                "https://x.com/index.html",
            ),
        )
        assertEquals(3, found.size)
        assertEquals(MediaType.VIDEO, found[0].type)
        assertEquals(MediaType.AUDIO, found[1].type)
        assertEquals(MediaType.IMAGE, found[2].type)
    }

    @Test
    fun `extracts from html and resolves relative urls`() {
        val html = """
            <video src="/media/clip.mp4"></video>
            <a href="files/notes.pdf">notes</a>
            <img src="//cdn.example.com/banner.png">
            <audio src="https://cdn.example.com/track.ogg"></audio>
            <a href="/about">about</a>
        """.trimIndent()
        val found = MediaSniffer.extractFromHtml(html, "https://example.com/watch/page.html")
        val urls = found.map { it.url }
        assertTrue(urls.contains("https://example.com/media/clip.mp4"))
        assertTrue(urls.contains("https://example.com/watch/files/notes.pdf"))
        assertTrue(urls.contains("https://cdn.example.com/banner.png"))
        assertTrue(urls.contains("https://cdn.example.com/track.ogg"))
        assertEquals(MediaType.VIDEO, found[0].type)
    }
}

class ProgressTrackerTest {

    @Test
    fun `speed and eta from samples`() {
        val tracker = ProgressTracker(windowMs = 10_000L)
        tracker.record(0L, 0L)
        tracker.record(1000L, 1000L)
        tracker.record(2000L, 2000L)
        assertEquals(1000.0, tracker.speedBytesPerSec()!!, 0.001)
        assertEquals(8L, tracker.etaSeconds(downloadedBytes = 2000L, totalBytes = 10_000L))
    }

    @Test
    fun `eta unknown when stalled or total unknown`() {
        val tracker = ProgressTracker()
        tracker.record(500L, 0L)
        tracker.record(500L, 1000L)
        assertNull(tracker.etaSeconds(500L, 10_000L))
        assertNull(tracker.etaSeconds(500L, -1L))
        assertEquals(0L, tracker.etaSeconds(10_000L, 10_000L))
    }

    @Test
    fun `formatting`() {
        assertEquals("0 B", formatBytes(0L))
        assertEquals("1.0 KB", formatBytes(1024L))
        assertEquals("1.5 MB", formatBytes(1572864L))
        assertEquals("unknown", formatBytes(-1L))
        assertEquals("45s", formatEta(45L))
        assertEquals("3m 20s", formatEta(200L))
        assertEquals("--", formatEta(null))
    }
}
