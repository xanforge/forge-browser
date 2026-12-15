package com.xanforge.forgebrowser.core

/**
 * Automatic download retry policy (pure Kotlin, unit-testable).
 *
 * Flaky mobile data is the norm for Forge's users, so a dropped
 * connection should not mean a dead download: retryable failures
 * requeue automatically with exponential backoff, resuming from the
 * partial file via HTTP Range. Permanent failures (404, 403, …)
 * fail immediately instead of burning data on hopeless retries.
 */
object RetryPolicy {

    /** Automatic retries after the first attempt. */
    const val MAX_AUTO_RETRIES: Int = 3

    private val BACKOFF_MS = longArrayOf(5_000L, 15_000L, 45_000L)

    /**
     * True when [errorMessage] describes a failure worth retrying:
     * network drops, timeouts, HTTP 408/429/5xx, and truncated
     * (incomplete) transfers. Other HTTP statuses are permanent.
     */
    fun isRetryable(errorMessage: String?): Boolean {
        val msg = errorMessage?.trim().orEmpty()
        if (msg.isEmpty()) return true
        val http = Regex("""HTTP (\d{3})""").find(msg)?.groupValues?.get(1)?.toIntOrNull()
        if (http != null) {
            return http == 408 || http == 429 || http in 500..599
        }
        val lower = msg.lowercase()
        if (lower.contains("encrypted") || lower.contains("no segments") ||
            lower.contains("no hls variants")
        ) {
            return false
        }
        return true
    }

    /** Delay before retry number [retryIndex] (0-based), or null when exhausted. */
    fun backoffMs(retryIndex: Int): Long? =
        BACKOFF_MS.getOrNull(retryIndex)

    /** True when another automatic retry is allowed. */
    fun shouldAutoRetry(errorMessage: String?, retriesSoFar: Int): Boolean =
        retriesSoFar < MAX_AUTO_RETRIES && isRetryable(errorMessage)

    /**
     * Integrity verdict for a finished stream: when the server told us
     * the total size, receiving fewer bytes means the transfer was
     * truncated and must NOT be marked completed.
     */
    fun isComplete(downloadedBytes: Long, totalBytes: Long): Boolean =
        totalBytes <= 0L || downloadedBytes >= totalBytes
}
