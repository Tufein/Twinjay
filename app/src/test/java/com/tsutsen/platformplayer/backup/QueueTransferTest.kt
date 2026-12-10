package com.tsutsen.platformplayer.backup

import com.tsutsen.platformplayer.core.model.Author
import com.tsutsen.platformplayer.core.model.ContentItem
import com.tsutsen.platformplayer.core.model.ContentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueTransferTest {
    private fun item(n: Int) =
        ContentItem(
            id = "$n",
            url = "https://example.com/v/$n",
            title = "Video $n",
            author = Author("ch$n", "Channel $n", "https://example.com/c/$n", null),
            thumbnailUrl = null,
            contentType = ContentType.VIDEO,
            durationMs = n * 60_000L,
        )

    @Test fun exportStartsWithTheVersionHeader() {
        assertTrue(QueueTransfer.exportText(listOf(item(1))).startsWith(QueueTransfer.HEADER + "\n"))
    }

    @Test fun roundTripKeepsWhatTheQueueNeeds() {
        val items = listOf(item(1), item(2))
        val back = QueueTransfer.importText(QueueTransfer.exportText(items))
        assertEquals(items.map { it.url }, back.map { it.url })
        assertEquals(items.map { it.title }, back.map { it.title })
        assertEquals("Channel 2", back[1].author?.name)
        assertEquals(120_000L, back[1].durationMs)
    }

    @Test fun importAcceptsAFileWithoutHeader() {
        val raw = com.tsutsen.platformplayer.core.data.util.QueueStore.encode(listOf(item(3)))
        assertEquals(listOf("https://example.com/v/3"), QueueTransfer.importText(raw).map { it.url })
    }

    @Test fun importToleratesABomAndBlankLines() {
        val text = "\uFEFF" + QueueTransfer.HEADER + "\n\n" + QueueTransfer.exportText(listOf(item(4))).substringAfter("\n")
        assertEquals(listOf("https://example.com/v/4"), QueueTransfer.importText(text).map { it.url })
    }

    @Test fun emptyInputGivesNothing() {
        assertEquals(0, QueueTransfer.importText("").size)
        assertEquals(QueueTransfer.HEADER, QueueTransfer.exportText(emptyList()))
    }
}
