package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileCategoriesTest {
    private fun f(name: String, path: String, size: Long = 1000, mod: Long = 0) =
        ScannedFile(name, path, size, mod)

    @Test fun categoriesByPathAndKind() {
        assertEquals(FileCategory.PHOTOS,
            FileCategories.categoryOf(f("a.jpg", "/DCIM/a.jpg")))
        assertEquals(FileCategory.VIDEOS,
            FileCategories.categoryOf(f("a.mp4", "/Movies/a.mp4")))
        assertEquals(FileCategory.MUSIC,
            FileCategories.categoryOf(f("a.mp3", "/Music/a.mp3")))
        assertEquals(FileCategory.DOCUMENTS,
            FileCategories.categoryOf(f("a.pdf", "/Docs/a.pdf")))
        assertEquals(FileCategory.APPS,
            FileCategories.categoryOf(f("a.apk", "/Download/a.apk")))
        assertEquals(FileCategory.ZIPS,
            FileCategories.categoryOf(f("a.zip", "/Download/a.zip")))
        assertEquals(FileCategory.DOWNLOADS,
            FileCategories.categoryOf(f("a.bin", "/Download/a.bin")))
        // App folders win over kind.
        assertEquals(FileCategory.WHATSAPP, FileCategories.categoryOf(
            f("IMG.jpg", "/Android/media/com.whatsapp/WhatsApp/Media/IMG.jpg")))
        assertEquals(FileCategory.INSTAGRAM, FileCategories.categoryOf(
            f("v.mp4", "/Movies/Instagram/v.mp4")))
    }

    @Test fun statsCountAndSize() {
        val files = listOf(
            f("a.jpg", "/DCIM/a.jpg", 100), f("b.jpg", "/DCIM/b.jpg", 200),
            f("c.mp4", "/Movies/c.mp4", 500),
        )
        val stats = FileCategories.stats(files)
        val photos = stats.first { it.category == FileCategory.PHOTOS }
        assertEquals(2, photos.count); assertEquals(300L, photos.totalBytes)
        assertEquals(10, stats.size)
    }

    @Test fun junkCandidates() {
        val now = 200L * 24 * 3600 * 1000
        val files = listOf(
            f("big.bin", "/Download/big.bin", 60L * 1024 * 1024, now),
            f("vid.mp4", "/Movies/vid.mp4", 30L * 1024 * 1024, now),
            f("old.bin", "/Download/old.bin", 1000, 0),
            f("dup.jpg", "/DCIM/dup.jpg", 5000, now),
            f("dup.jpg", "/Pictures/dup.jpg", 5000, now),
            f("tiny.txt", "/Docs/tiny.txt", 10, now),
        )
        assertEquals(1, JunkClean.candidates(files, JunkKind.LARGE_FILES, now).size)
        assertEquals(1, JunkClean.candidates(files, JunkKind.LARGE_VIDEOS, now).size)
        assertTrue(JunkClean.candidates(files, JunkKind.OLD_DOWNLOADS, now)
            .any { it.name == "old.bin" })
        assertEquals(1, JunkClean.candidates(files, JunkKind.DUPLICATES, now).size)
        assertTrue(JunkClean.candidates(files, JunkKind.EMPTY_FOLDERS, now)
            .any { it.name == "tiny.txt" })
    }
}
