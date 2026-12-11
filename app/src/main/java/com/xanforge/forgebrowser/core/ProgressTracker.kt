package com.xanforge.forgebrowser.core

/**
 * Rolling-window speed / ETA estimation for one download.
 *
 * Speed is measured over the last [windowMs] so a brief network stall
 * shows up honestly instead of being averaged away since the start.
 */
class ProgressTracker(private val windowMs: Long = 5_000L) {

    private data class Sample(val atMs: Long, val bytes: Long)

    private val samples = ArrayDeque<Sample>()

    fun record(downloadedBytes: Long, atMs: Long) {
        // Ignore out-of-order or backwards samples (e.g. after a restart the
        // caller should reset() first).
        val last = samples.lastOrNull()
        if (last != null && (atMs < last.atMs || downloadedBytes < last.bytes)) return
        samples.addLast(Sample(atMs, downloadedBytes))
        while (samples.size > 2 && atMs - samples.first().atMs > windowMs) {
            samples.removeFirst()
        }
    }

    fun reset() = samples.clear()

    /** Bytes per second over the window, or null with too little data. */
    fun speedBytesPerSec(): Double? {
        if (samples.size < 2) return null
        val first = samples.first()
        val last = samples.last()
        val dtMs = last.atMs - first.atMs
        if (dtMs <= 0L) return null
        val delta = last.bytes - first.bytes
        if (delta < 0L) return null
        return delta * 1000.0 / dtMs
    }

    /** Seconds remaining, or null when speed/total are unknown or stalled. */
    fun etaSeconds(downloadedBytes: Long, totalBytes: Long): Long? {
        if (totalBytes <= 0L) return null
        val remaining = totalBytes - downloadedBytes
        if (remaining <= 0L) return 0L
        val speed = speedBytesPerSec() ?: return null
        if (speed <= 0.0) return null
        return (remaining / speed).toLong()
    }
}

/** Human-readable byte counts: "0 B", "512 KB", "1.4 MB", "2.0 GB". */
fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "unknown"
    if (bytes < 1024L) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = "B"
    for (u in units) {
        value /= 1024.0
        unit = u
        if (value < 1024.0) break
    }
    return if (value >= 100.0) "${value.toInt()} $unit" else String.format("%.1f %s", value, unit)
}

/** Human-readable duration: "45s", "3m 20s", "1h 05m". */
fun formatEta(seconds: Long?): String {
    if (seconds == null) return "--"
    if (seconds < 60L) return "${seconds}s"
    if (seconds < 3600L) return "${seconds / 60}m ${seconds % 60}s"
    return "${seconds / 3600}h ${(seconds % 3600) / 60}m"
}
