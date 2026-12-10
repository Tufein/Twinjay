package com.tsutsen.platformplayer.core.data.repository

import com.tsutsen.platformplayer.core.model.ContentItem
import kotlinx.coroutines.flow.StateFlow

/**
 * Playback queue: videos waiting to be played. The currently playing
 * video stays in the list (it renders as the now-playing card); it drops
 * out when it finishes or when another video takes over.
 */
interface PlaybackQueueRepository {
    /** Pending queue items, in play order. */
    val queue: StateFlow<List<ContentItem>>

    /**
     * Enqueue [item]. Adding never starts playback by itself — the item
     * waits its turn (auto-advance starts it when the current video ends).
     * Re-adding an already-queued item moves it to the end.
     */
    fun add(item: ContentItem)

    fun addAll(items: List<ContentItem>)

    /**
     * Insert [item] directly after the current video ("Play next"). An item
     * that is already queued moves up instead of being duplicated. With
     * nothing playing it becomes the first queued item.
     */
    fun addNext(item: ContentItem)

    /**
     * Plays the item at [index]. The tapped item moves to the front of
     * the queue and the previously playing video is evicted from it
     * (replaced, not re-added). Tapping the already-playing video just
     * (re)starts it.
     */
    fun playAt(index: Int)

    /** Evicts the currently playing video and plays the next queued one. */
    fun playNext()

    fun removeAt(index: Int)
    fun remove(url: String)
    fun move(from: Int, to: Int)
    fun clear()

    /**
     * Drops every pending item but keeps the video that is playing (if any).
     * This is the second screen's "Clear queue": playback continues, the
     * queue card just empties.
     */
    fun clearUpcoming()

    /** Puts everything after the current video in random order; what plays now stays put. */
    fun shuffleUpcoming()

    /** Set while an "up next" countdown runs before the next video starts. */
    val upNext: kotlinx.coroutines.flow.StateFlow<UpNext?>

    /** Stops the countdown; the next video is not started. */
    fun cancelUpNext()

    data class UpNext(
        val title: String,
        val seconds: Int,
    )
}
