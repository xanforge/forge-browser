package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadTaskTest {

    private fun task(
        state: DownloadState = DownloadState.QUEUED,
        total: Long = 1000L,
        downloaded: Long = 0L,
    ) = DownloadTask(
        id = "t1",
        url = "https://example.com/file.mp4",
        fileName = "file.mp4",
        totalBytes = total,
        downloadedBytes = downloaded,
        state = state,
    )

    @Test
    fun `legal lifecycle queued to completed`() {
        val done = task()
            .transitionTo(DownloadState.DOWNLOADING)
            .withProgress(1000L)
            .transitionTo(DownloadState.COMPLETED)
        assertEquals(DownloadState.COMPLETED, done.state)
        assertEquals(100, done.progressPercent)
    }

    @Test
    fun `pause and resume go through queued`() {
        val paused = task(DownloadState.DOWNLOADING, downloaded = 400L)
            .transitionTo(DownloadState.PAUSED)
        assertEquals(400L, paused.downloadedBytes)
        assertEquals(DownloadState.QUEUED, paused.transitionTo(DownloadState.QUEUED).state)
    }

    @Test
    fun `illegal transitions throw`() {
        assertThrows(IllegalStateException::class.java) {
            task(DownloadState.COMPLETED).transitionTo(DownloadState.DOWNLOADING)
        }
        assertThrows(IllegalStateException::class.java) {
            task(DownloadState.QUEUED).transitionTo(DownloadState.COMPLETED)
        }
        assertThrows(IllegalStateException::class.java) {
            task(DownloadState.CANCELLED).transitionTo(DownloadState.QUEUED)
        }
    }

    @Test
    fun `failed keeps error and can retry`() {
        val failed = task(DownloadState.DOWNLOADING)
            .transitionTo(DownloadState.FAILED, errorMessage = "network lost")
        assertEquals("network lost", failed.errorMessage)
        val retry = failed.transitionTo(DownloadState.QUEUED)
        assertNull(retry.errorMessage)
    }

    @Test
    fun `progress unknown when total unknown`() {
        assertNull(task(total = -1L, downloaded = 500L).progressPercent)
        assertEquals(25, task(total = 1000L, downloaded = 250L).progressPercent)
        assertTrue(task(total = 1000L, downloaded = 5000L).progressPercent == 100)
    }

    @Test
    fun `resume policy decisions`() {
        assertEquals(null, ResumePolicy.rangeHeader(0L))
        assertEquals("bytes=500-", ResumePolicy.rangeHeader(500L))
        assertEquals(
            ResumePolicy.ResumeDecision.FRESH,
            ResumePolicy.decide(0L, 200, null),
        )
        assertEquals(
            ResumePolicy.ResumeDecision.APPEND,
            ResumePolicy.decide(500L, 206, 500L),
        )
        // Server ignored the range: appending would corrupt the file.
        assertEquals(
            ResumePolicy.ResumeDecision.RESTART,
            ResumePolicy.decide(500L, 200, null),
        )
        // Range start does not match what we have on disk.
        assertEquals(
            ResumePolicy.ResumeDecision.RESTART,
            ResumePolicy.decide(500L, 206, 0L),
        )
        assertEquals(500L, ResumePolicy.parseContentRangeStart("bytes 500-999/1000"))
        assertNull(ResumePolicy.parseContentRangeStart(null))
        assertNull(ResumePolicy.parseContentRangeStart("garbage"))
    }
}
