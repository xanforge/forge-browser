package com.xanforge.forgebrowser.core

/**
 * Pure-Kotlin download model. No Android imports, so this logic is unit
 * testable on any JVM and reusable by a future desktop build.
 */

enum class DownloadState {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isTerminal: Boolean
        get() = this == COMPLETED || this == CANCELLED

    val isActive: Boolean
        get() = this == QUEUED || this == DOWNLOADING || this == PAUSED
}

/** Legal state transitions. Anything not listed here is a bug, not a feature. */
private val LEGAL_TRANSITIONS: Map<DownloadState, Set<DownloadState>> = mapOf(
    DownloadState.QUEUED to setOf(DownloadState.DOWNLOADING, DownloadState.PAUSED, DownloadState.CANCELLED),
    DownloadState.DOWNLOADING to setOf(
        DownloadState.PAUSED,
        DownloadState.COMPLETED,
        DownloadState.FAILED,
        DownloadState.CANCELLED,
    ),
    DownloadState.PAUSED to setOf(DownloadState.QUEUED, DownloadState.CANCELLED),
    DownloadState.FAILED to setOf(DownloadState.QUEUED, DownloadState.CANCELLED),
    DownloadState.COMPLETED to emptySet(),
    DownloadState.CANCELLED to emptySet(),
)

data class DownloadTask(
    val id: String,
    val url: String,
    val fileName: String,
    /** Total size in bytes, or -1 when the server did not tell us. */
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val state: DownloadState = DownloadState.QUEUED,
    val createdAtMs: Long = 0L,
    val errorMessage: String? = null,
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(url.isNotBlank()) { "url must not be blank" }
        require(downloadedBytes >= 0L) { "downloadedBytes must not be negative" }
        require(totalBytes >= -1L) { "totalBytes must be -1 (unknown) or >= 0" }
    }

    /** 0..100, or null when total size is unknown. */
    val progressPercent: Int?
        get() = when {
            state == DownloadState.COMPLETED -> 100
            totalBytes <= 0L -> null
            else -> ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        }

    val remainingBytes: Long?
        get() = if (totalBytes < 0L) null else (totalBytes - downloadedBytes).coerceAtLeast(0L)

    fun canTransitionTo(next: DownloadState): Boolean =
        next == state || LEGAL_TRANSITIONS[state].orEmpty().contains(next)

    /**
     * Returns a copy in [next] state.
     * @throws IllegalStateException on an illegal transition.
     */
    fun transitionTo(next: DownloadState, errorMessage: String? = null): DownloadTask {
        check(canTransitionTo(next)) { "Illegal download transition: $state -> $next (task $id)" }
        return copy(
            state = next,
            errorMessage = if (next == DownloadState.FAILED) errorMessage else null,
            downloadedBytes = if (next == DownloadState.COMPLETED && totalBytes > 0L) {
                totalBytes
            } else {
                downloadedBytes
            },
        )
    }

    fun withProgress(downloaded: Long, total: Long = totalBytes): DownloadTask =
        copy(
            downloadedBytes = downloaded.coerceAtLeast(0L),
            totalBytes = if (total >= 0L) total else totalBytes,
        )
}

/**
 * HTTP range/resume decisions, kept pure so the network-drop recovery path
 * can be tested without a server.
 */
object ResumePolicy {

    /** Range header value for resuming at [downloadedBytes], or null for a fresh request. */
    fun rangeHeader(downloadedBytes: Long): String? =
        if (downloadedBytes > 0L) "bytes=$downloadedBytes-" else null

    enum class ResumeDecision {
        /** Server honoured the range (206): append to the partial file. */
        APPEND,

        /** Server ignored the range (200) or sent something unusable: start over. */
        RESTART,

        /** Nothing downloaded yet: this is a fresh download. */
        FRESH,
    }

    /**
     * Decide what to do with a response to a (possibly ranged) request.
     *
     * @param downloadedBytes bytes already on disk
     * @param httpStatus response status code
     * @param contentRangeStart start offset parsed from Content-Range, if present
     */
    fun decide(downloadedBytes: Long, httpStatus: Int, contentRangeStart: Long?): ResumeDecision = when {
        downloadedBytes <= 0L -> ResumeDecision.FRESH
        httpStatus == 206 && contentRangeStart == downloadedBytes -> ResumeDecision.APPEND
        // 416 = range not satisfiable: the partial file is at/past the end of
        // the resource. Restarting is the safe, honest option for the MVP.
        else -> ResumeDecision.RESTART
    }

    /** Parse the start offset out of a Content-Range header like "bytes 500-999/1000". */
    fun parseContentRangeStart(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val match = Regex("""bytes\s+(\d+)-""").find(header.trim()) ?: return null
        return match.groupValues[1].toLongOrNull()
    }
}
