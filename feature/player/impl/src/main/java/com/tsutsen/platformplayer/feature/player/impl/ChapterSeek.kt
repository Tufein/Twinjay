package com.tsutsen.platformplayer.feature.player.impl

import com.tsutsen.platformplayer.core.model.VideoChapter

/**
 * Target position for chapter-wise seeking on the controller shoulder
 * buttons (Settings > Controller > "Chapter skip on shoulders").
 *
 * The rules mirror what people expect from a video player:
 * - forward: the next chapter's start, or null when the video has no
 *   chapter after the current position (caller falls back to a plain seek);
 * - backwards: restart the current chapter when it has been playing for a
 *   moment, otherwise jump to the previous chapter's start. In the first
 *   chapter, restarting means seeking back to its start (usually 0).
 *
 * Chapters are sorted defensively: sources do not always deliver them in
 * timeline order.
 */
object ChapterSeek {
    /** Pressing back after this much of a chapter restarts it. */
    private const val RESTART_WINDOW_MS = 3_000L

    fun previousStart(
        chapters: List<VideoChapter>,
        positionMs: Long,
    ): Long? {
        if (chapters.isEmpty()) return null
        val sorted = chapters.sortedBy { it.startTimeMs }
        val currentIndex = sorted.indexOfLast { it.startTimeMs <= positionMs }
        if (currentIndex < 0) return 0L
        val current = sorted[currentIndex]
        if (positionMs - current.startTimeMs > RESTART_WINDOW_MS) return current.startTimeMs
        return sorted.getOrNull(currentIndex - 1)?.startTimeMs ?: current.startTimeMs
    }

    fun nextStart(
        chapters: List<VideoChapter>,
        positionMs: Long,
    ): Long? = chapters.sortedBy { it.startTimeMs }.firstOrNull { it.startTimeMs > positionMs }?.startTimeMs
}
