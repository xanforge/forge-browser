package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileNamesTest {

    @Test
    fun `sanitize strips paths and illegal characters`() {
        assertEquals("passwd", FileNames.sanitize("../../etc/passwd"))
        assertEquals("a_b_c.mp4", FileNames.sanitize("a:b*c.mp4"))
        assertEquals("download", FileNames.sanitize("   "))
        assertEquals("download", FileNames.sanitize(null))
        assertEquals("hidden", FileNames.sanitize(".hidden"))
    }

    @Test
    fun `sanitize bounds length but keeps extension`() {
        val long = "x".repeat(200) + ".mp4"
        val clean = FileNames.sanitize(long)
        assertEquals(120, clean.length)
        assertEquals(".mp4", clean.substring(clean.length - 4))
    }

    @Test
    fun `fromUrl decodes and falls back`() {
        assertEquals(
            "my song.mp3",
            FileNames.fromUrl("https://example.com/files/my%20song.mp3?dl=1"),
        )
        assertEquals(
            "video.mp4",
            FileNames.fromUrl("https://example.com/watch?v=abc", fallback = "video.mp4"),
        )
        assertEquals(
            "download.pdf",
            FileNames.fromUrl("https://example.com/", extensionHint = "pdf"),
        )
    }

    @Test
    fun `content disposition parsing`() {
        assertEquals(
            "report.pdf",
            FileNames.fromContentDisposition("attachment; filename=\"report.pdf\""),
        )
        assertEquals(
            "my file.mp4",
            FileNames.fromContentDisposition("attachment; filename*=UTF-8''my%20file.mp4"),
        )
        assertNull(FileNames.fromContentDisposition(null))
        assertNull(FileNames.fromContentDisposition("inline"))
    }

    @Test
    fun `unique names avoid collisions case-insensitively`() {
        val existing = listOf("song.mp3", "Song (1).mp3")
        assertEquals("song (2).mp3", FileNames.unique("song.mp3", existing))
        assertEquals("new.mp3", FileNames.unique("new.mp3", existing))
        assertEquals("archive (1)", FileNames.unique("archive", listOf("archive")))
    }
}
