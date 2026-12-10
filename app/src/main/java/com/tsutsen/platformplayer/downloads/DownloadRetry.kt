package com.tsutsen.platformplayer.downloads

import java.util.concurrent.TimeUnit

/**
 * Backoff for automatically retried downloads.
 *
 * A failed download stays queued and is retried after 1, 5, 15, 60, 180
 * and 360 minutes. After the last step it stays in [VideoDownload.State.ERROR]
 * for a manual retry: a permanently broken source should not restart every
 * few minutes forever. The schedule is persisted on the download
 * (`retryAttempts`/`nextRetryAt`), so restarting the app continues where it
 * left off instead of starting over.
 */
object DownloadRetry {
    private val DELAYS_MINUTES = listOf(1L, 5L, 15L, 60L, 180L, 360L)

    /** Longest wait in the schedule (6 hours). */
    val maxDelayMs: Long get() = TimeUnit.MINUTES.toMillis(DELAYS_MINUTES.last())

    /**
     * Wait before attempt number [attempts] (1-based: after the first
     * failure `attempts` is 1). Falls back to the last delay when called
     * beyond the schedule.
     */
    fun delayMs(attempts: Int): Long {
        val index = (attempts - 1).coerceIn(0, DELAYS_MINUTES.lastIndex)
        return TimeUnit.MINUTES.toMillis(DELAYS_MINUTES[index])
    }

    /** Epoch millis of the next attempt after a failure at [nowMs]. */
    fun nextAttemptAt(
        nowMs: Long,
        attempts: Int,
    ): Long = nowMs + delayMs(attempts)

    /** "5 minutes", "1 hour", "6 hours" for the UI and announcements. */
    fun describeDelay(attempts: Int): String {
        val minutes = TimeUnit.MILLISECONDS.toMinutes(delayMs(attempts))
        return when {
            minutes < 60 -> "$minutes ${if (minutes == 1L) "minute" else "minutes"}"
            minutes % 60 == 0L -> "${minutes / 60} ${if (minutes == 60L) "hour" else "hours"}"
            else -> "$minutes minutes"
        }
    }
}
