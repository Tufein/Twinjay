package com.tsutsen.platformplayer.player

import com.tsutsen.platformplayer.core.data.player.SpeedBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedBookTest {
    @Test fun lookupReturnsASavedSpeed() {
        assertEquals(1.5f, SpeedBook.lookup(mapOf("u1" to 1.5f), "u1"))
        assertNull(SpeedBook.lookup(mapOf("u1" to 1.5f), "u2"))
        assertNull(SpeedBook.lookup(emptyMap(), null))
    }

    @Test fun lookupIgnoresOutOfRangeValues() {
        assertNull(SpeedBook.lookup(mapOf("u1" to 9f), "u1"))
        assertNull(SpeedBook.lookup(mapOf("u1" to 0.1f), "u1"))
    }

    @Test fun normalSpeedRemovesTheOverride() {
        val entries = mapOf("u1" to 1.5f, "u2" to 2f)
        assertEquals(mapOf("u2" to 2f), SpeedBook.updated(entries, "u1", 1f))
    }

    @Test fun updatingMovesTheEntryToTheNewestSlot() {
        val entries = linkedMapOf("u1" to 1.5f, "u2" to 2f)
        val updated = SpeedBook.updated(entries, "u1", 1.25f)
        assertEquals(listOf("u2", "u1"), updated.keys.toList())
        assertEquals(1.25f, updated["u1"])
    }

    @Test fun theOldestEntriesFallOffAtTheCap() {
        val entries = (1..SpeedBook.MAX_ENTRIES).associate { "u$it" to 1.5f }
        val updated = SpeedBook.updated(entries, "new", 2f)
        assertEquals(SpeedBook.MAX_ENTRIES, updated.size)
        assertEquals(2f, updated["new"])
        assertNull(updated["u1"])
        assertEquals(1.5f, updated["u2"])
    }

    @Test fun blankUrlsAndInvalidSpeedsAreIgnored() {
        val entries = mapOf("u1" to 1.5f)
        assertEquals(entries, SpeedBook.updated(entries, null, 2f))
        assertEquals(entries, SpeedBook.updated(entries, "", 2f))
        assertEquals(entries, SpeedBook.updated(entries, "u1", 10f))
    }

    @Test fun encodeAndDecodeRoundTripUrlsWithTabs() {
        val entries = linkedMapOf("https://example.com/v?a=1&b=2" to 1.25f, "https://example.com/x\ty" to 2f)
        val back = SpeedBook.decode(SpeedBook.encode(entries))
        assertEquals(entries, back)
    }

    @Test fun decodeSkipsDamagedLines() {
        val text = "not-a-line\nhttps://example.com/a\t1.5\n\t2\nhttps://example.com/b\tnope\n"
        assertEquals(mapOf("https://example.com/a" to 1.5f), SpeedBook.decode(text))
    }
}
