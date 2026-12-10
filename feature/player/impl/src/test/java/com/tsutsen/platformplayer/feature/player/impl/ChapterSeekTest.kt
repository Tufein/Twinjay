package com.tsutsen.platformplayer.feature.player.impl

import com.tsutsen.platformplayer.core.model.VideoChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterSeekTest {
    private val chapters =
        listOf(
            VideoChapter("Intro", 0, 30_000),
            VideoChapter("Setup", 30_000, 90_000),
            VideoChapter("Demo", 90_000, 150_000),
        )

    @Test fun forwardGoesToTheNextChapterStart() {
        assertEquals(30_000L, ChapterSeek.nextStart(chapters, 5_000))
        assertEquals(90_000L, ChapterSeek.nextStart(chapters, 45_000))
    }

    @Test fun forwardReturnsNullAtTheLastChapter() {
        assertNull(ChapterSeek.nextStart(chapters, 120_000))
    }

    @Test fun forwardIgnoresChaptersAtTheCurrentPosition() {
        // A seek that landed exactly on a boundary must not stay put.
        assertEquals(90_000L, ChapterSeek.nextStart(chapters, 30_000))
    }

    @Test fun backwardsRestartsTheCurrentChapter() {
        assertEquals(90_000L, ChapterSeek.previousStart(chapters, 120_000))
        assertEquals(30_000L, ChapterSeek.previousStart(chapters, 35_000))
    }

    @Test fun backwardsNearTheStartGoesToThePreviousChapter() {
        assertEquals(0L, ChapterSeek.previousStart(chapters, 31_000))
        assertEquals(30_000L, ChapterSeek.previousStart(chapters, 91_000))
    }

    @Test fun backwardsInTheFirstChapterRestartsIt() {
        assertEquals(0L, ChapterSeek.previousStart(chapters, 1_000))
        assertEquals(0L, ChapterSeek.previousStart(chapters, 20_000))
    }

    @Test fun backwardsBeforeTheFirstChapterGoesToTheFirstStart() {
        assertEquals(0L, ChapterSeek.previousStart(listOf(VideoChapter("Late", 10_000, 20_000)), 5_000))
    }

    @Test fun unsortedChaptersAreHandledInTimelineOrder() {
        val shuffled = chapters.reversed()
        assertEquals(30_000L, ChapterSeek.nextStart(shuffled, 5_000))
        assertEquals(0L, ChapterSeek.nextStart(shuffled, -1))
        assertEquals(0L, ChapterSeek.previousStart(shuffled, 31_000))
    }

    @Test fun emptyChapterListGivesNoTarget() {
        assertNull(ChapterSeek.nextStart(emptyList(), 5_000))
        assertNull(ChapterSeek.previousStart(emptyList(), 5_000))
    }
}
