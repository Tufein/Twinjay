package com.tsutsen.platformplayer.downloads

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadRetryTest {
    @Test fun delaysGrowAndAreCapped() {
        assertEquals(60_000L, DownloadRetry.delayMs(1))
        assertEquals(5 * 60_000L, DownloadRetry.delayMs(2))
        assertEquals(15 * 60_000L, DownloadRetry.delayMs(3))
        assertEquals(60 * 60_000L, DownloadRetry.delayMs(4))
        assertEquals(6 * 60 * 60_000L, DownloadRetry.delayMs(6))
        // Beyond the schedule the last delay is reused instead of overflowing.
        assertEquals(6 * 60 * 60_000L, DownloadRetry.delayMs(99))
        assertEquals(6 * 60 * 60_000L, DownloadRetry.maxDelayMs)
    }

    @Test fun nextAttemptUsesTheMatchingDelay() {
        assertEquals(1_060_000L, DownloadRetry.nextAttemptAt(1_000_000L, 1))
        assertEquals(1_300_000L, DownloadRetry.nextAttemptAt(1_000_000L, 2))
    }

    @Test fun describeReadsNaturally() {
        assertEquals("1 minute", DownloadRetry.describeDelay(1))
        assertEquals("5 minutes", DownloadRetry.describeDelay(2))
        assertEquals("1 hour", DownloadRetry.describeDelay(4))
        assertEquals("6 hours", DownloadRetry.describeDelay(6))
    }
}
