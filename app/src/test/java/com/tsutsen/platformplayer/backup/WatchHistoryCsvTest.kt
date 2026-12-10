package com.tsutsen.platformplayer.backup

import com.tsutsen.platformplayer.core.database.entity.HistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchHistoryCsvTest {
    private fun row(
        url: String = "https://example.com/v/1",
        title: String = "A video",
        author: String? = "Channel",
        watchedAt: Long = 1_700_000_000_000,
        postedAt: Long = 0,
        positionMs: Long = 60_000,
        durationMs: Long = 120_000,
        watchedMs: Long = 30_000,
    ) = HistoryEntity(
        contentUrl = url,
        title = title,
        author = author,
        thumbnailUrl = null,
        lastPositionMs = positionMs,
        totalDurationMs = durationMs,
        watchedMs = watchedMs,
        watchedAt = watchedAt,
        postedAt = postedAt,
    )

    @Test fun writesAHeaderAndOneRowPerVideo() {
        val csv = WatchHistoryCsv.build(listOf(row()))
        val lines = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("title,channel,channel_url,video_url"))
        assertEquals(
            "A video,Channel,,https://example.com/v/1,2023-11-14T22:13:20Z,,60,120,30,25.0",
            lines[1],
        )
    }

    @Test fun newestFirst() {
        val older = row(url = "https://example.com/old", watchedAt = 1_000)
        val newer = row(url = "https://example.com/new", watchedAt = 2_000)
        val csv = WatchHistoryCsv.build(listOf(older, newer))
        val lines = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertTrue(lines[1].contains("/new"))
        assertTrue(lines[2].contains("/old"))
    }

    @Test fun quotesCommasAndQuotes() {
        val csv = WatchHistoryCsv.build(listOf(row(title = "Hello, \"world\"")))
        assertTrue(csv.contains("\"Hello, \"\"world\"\"\""))
    }

    @Test fun postedDateIsIncludedWhenKnown() {
        val csv = WatchHistoryCsv.build(listOf(row(postedAt = 1_600_000_000_000)))
        assertTrue(csv.contains("2020-09-13T12:26:40Z"))
    }

    @Test fun unknownDurationLeavesPercentEmpty() {
        val csv = WatchHistoryCsv.build(listOf(row(durationMs = 0)))
        val line = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")[1]
        assertTrue(line.endsWith(","))
    }

    @Test fun emptyHistoryStillWritesTheHeader() {
        val csv = WatchHistoryCsv.build(emptyList())
        assertEquals(1, csv.removePrefix("\uFEFF").trimEnd().split("\r\n").size)
    }
}
