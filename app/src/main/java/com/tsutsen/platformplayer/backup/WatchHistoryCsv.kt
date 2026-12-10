package com.tsutsen.platformplayer.backup

import com.tsutsen.platformplayer.core.database.entity.HistoryEntity
import java.time.Instant

/**
 * Watch history as CSV (Settings > Backup & restore > "Export history").
 *
 * The file is meant for a spreadsheet: UTF-8 with a BOM (Excel opens it
 * correctly on Windows), CRLF line endings, and seconds/percentages as
 * decimal numbers. It pairs with the existing Takeout import: one row per
 * video, newest first, with both the watch time and the video's real
 * posted date when known.
 */
object WatchHistoryCsv {
    private const val BOM = "\uFEFF"
    private const val CRLF = "\r\n"

    private val COLUMNS =
        listOf(
            "title",
            "channel",
            "channel_url",
            "video_url",
            "watched_at",
            "posted_at",
            "position_seconds",
            "duration_seconds",
            "watched_seconds",
            "percent_watched",
        )

    fun build(rows: List<HistoryEntity>): String {
        val out = StringBuilder(BOM)
        out.append(COLUMNS.joinToString(",")).append(CRLF)
        rows.sortedByDescending { it.watchedAt }.forEach { row ->
            val duration = row.totalDurationMs.coerceAtLeast(0)
            val watched = if (row.watchedMs > 0) row.watchedMs else row.lastPositionMs
            val percent =
                if (duration > 0) {
                    (watched.coerceAtMost(duration) * 1000L / duration).coerceIn(0, 1000) / 10.0
                } else {
                    null
                }
            val values =
                listOf(
                    row.title,
                    row.author.orEmpty(),
                    row.authorUrl.orEmpty(),
                    row.contentUrl,
                    isoTime(row.watchedAt),
                    row.postedAt.takeIf { it > 0 }?.let(::isoTime).orEmpty(),
                    seconds(row.lastPositionMs),
                    seconds(duration),
                    seconds(watched),
                    percent?.toString().orEmpty(),
                )
            out.append(values.joinToString(",") { escape(it) }).append(CRLF)
        }
        return out.toString()
    }

    /** `12345 ms` → `12.3` (one decimal, no trailing `.0`). */
    private fun seconds(ms: Long): String {
        val tenths = (ms.coerceAtLeast(0) + 50L) / 100L
        return if (tenths % 10L == 0L) (tenths / 10L).toString() else "${tenths / 10L}.${tenths % 10L}"
    }

    private fun isoTime(epochMs: Long): String =
        runCatching { Instant.ofEpochMilli(epochMs).toString() }.getOrDefault("")

    private fun escape(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
}
