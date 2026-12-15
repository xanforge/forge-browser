package com.xanforge.forgebrowser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryPolicyTest {

    @Test
    fun `network and server failures are retryable`() {
        assertTrue(RetryPolicy.isRetryable("Unable to resolve host"))
        assertTrue(RetryPolicy.isRetryable("timeout"))
        assertTrue(RetryPolicy.isRetryable("HTTP 500"))
        assertTrue(RetryPolicy.isRetryable("HTTP 503 fetching segment"))
        assertTrue(RetryPolicy.isRetryable("HTTP 429"))
        assertTrue(RetryPolicy.isRetryable("HTTP 408"))
        assertTrue(RetryPolicy.isRetryable("Incomplete download: 10 of 99 bytes"))
        assertTrue(RetryPolicy.isRetryable(null))
    }

    @Test
    fun `permanent failures are not retryable`() {
        assertFalse(RetryPolicy.isRetryable("HTTP 404"))
        assertFalse(RetryPolicy.isRetryable("HTTP 403"))
        assertFalse(RetryPolicy.isRetryable("HTTP 410"))
        assertFalse(RetryPolicy.isRetryable("Encrypted HLS stream — cannot download"))
        assertFalse(RetryPolicy.isRetryable("No segments in HLS playlist (live stream?)"))
    }

    @Test
    fun `backoff grows then exhausts`() {
        assertEquals(5_000L, RetryPolicy.backoffMs(0))
        assertEquals(15_000L, RetryPolicy.backoffMs(1))
        assertEquals(45_000L, RetryPolicy.backoffMs(2))
        assertNull(RetryPolicy.backoffMs(3))
    }

    @Test
    fun `auto retry caps at max`() {
        assertTrue(RetryPolicy.shouldAutoRetry("HTTP 500", 0))
        assertTrue(RetryPolicy.shouldAutoRetry("HTTP 500", 2))
        assertFalse(RetryPolicy.shouldAutoRetry("HTTP 500", 3))
        assertFalse(RetryPolicy.shouldAutoRetry("HTTP 404", 0))
    }

    @Test
    fun `truncated transfer is not complete`() {
        assertFalse(RetryPolicy.isComplete(10L, 99L))
        assertTrue(RetryPolicy.isComplete(99L, 99L))
        assertTrue(RetryPolicy.isComplete(100L, 99L))
        assertTrue(RetryPolicy.isComplete(10L, -1L))
        assertTrue(RetryPolicy.isComplete(0L, 0L))
    }
}
