package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadQueueTest {

    private fun task(id: String, url: String = "https://example.com/$id.mp4", createdAt: Long = 0L) =
        DownloadTask(id = id, url = url, fileName = "$id.mp4", createdAtMs = createdAt)

    @Test
    fun `duplicate active url is not enqueued twice`() {
        val queue = DownloadQueue()
        val first = queue.enqueue(task("a", url = "https://example.com/song.mp3"))
        val second = queue.enqueue(task("b", url = "https://example.com/song.mp3"))
        assertEquals(first.id, second.id)
        assertEquals(1, queue.all().size)
    }

    @Test
    fun `concurrency cap and oldest first`() {
        val queue = DownloadQueue(maxConcurrent = 2)
        queue.enqueue(task("c", createdAt = 30L))
        queue.enqueue(task("a", createdAt = 10L))
        queue.enqueue(task("b", createdAt = 20L))
        val start = queue.nextToStart(NetworkType.WIFI)
        assertEquals(listOf("a", "b"), start.map { it.id })

        // One slot taken: only one more may start.
        queue.update(start[0].transitionTo(DownloadState.DOWNLOADING))
        assertEquals(listOf("b"), queue.nextToStart(NetworkType.WIFI).map { it.id })
    }

    @Test
    fun `wifi only policy blocks mobile and none`() {
        val queue = DownloadQueue(wifiOnly = true)
        queue.enqueue(task("a"))
        assertTrue(queue.nextToStart(NetworkType.MOBILE).isEmpty())
        assertTrue(queue.nextToStart(NetworkType.NONE).isEmpty())
        assertEquals(1, queue.nextToStart(NetworkType.WIFI).size)
    }

    @Test
    fun `network drop pauses in-flight instead of failing`() {
        val queue = DownloadQueue(wifiOnly = true)
        val a = queue.enqueue(task("a"))
        queue.update(a.transitionTo(DownloadState.DOWNLOADING).withProgress(123L))
        val paused = queue.pauseAllForNetwork(NetworkType.MOBILE)
        assertEquals(1, paused.size)
        assertEquals(DownloadState.PAUSED, queue.get("a")!!.state)
        assertEquals(123L, queue.get("a")!!.downloadedBytes)
        // Back on Wi-Fi: nothing pauses.
        assertTrue(queue.pauseAllForNetwork(NetworkType.WIFI).isEmpty())
    }
}
