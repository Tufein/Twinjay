package com.tsutsen.platformplayer.core.data.repository.impl

import com.tsutsen.platformplayer.core.data.player.PlaybackQueueOrder
import com.tsutsen.platformplayer.core.data.repository.PlaybackQueueRepository
import com.tsutsen.platformplayer.core.data.repository.PlayerRepository
import android.content.Context
import android.util.Log
import com.tsutsen.platformplayer.core.data.player.QueueShuffle
import com.tsutsen.platformplayer.core.data.util.QueueStore
import dagger.hilt.android.qualifiers.ApplicationContext
import com.tsutsen.platformplayer.core.model.ContentItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackQueueRepositoryImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val playerRepository: PlayerRepository,
    ) : PlaybackQueueRepository {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        private val _queue = MutableStateFlow<List<ContentItem>>(emptyList())
        private var lastPrefetchedUrl: String? = null
        override val queue: StateFlow<List<ContentItem>> = _queue.asStateFlow()

        init {
            // The queue survives an app restart: restore it before anything
            // can change it, then write every change back.
            runCatching { QueueStore.load(context) }
                .onSuccess { _queue.value = it }
                .onFailure { Log.w(TAG, "Could not restore the queue", it) }
            scope.launch {
                _queue.collect { items ->
                    runCatching { QueueStore.save(context, items) }
                        .onFailure { Log.w(TAG, "Could not save the queue", it) }
                }
            }
            scope.launch {
                playerRepository.playerState.collect { state ->
                    val current = state.currentVideo ?: return@collect
                    if (!state.isCompleted) {
                        declinedUrl = null
                        if (upNextJob?.isActive == true) {
                            upNextJob?.cancel()
                            _upNext.value = null
                        }
                    }
                    if (state.isCompleted) {
                        // Auto-advance: when the current video ends, play
                        // the next queued item.
                        advance()
                        return@collect
                    }
                    // The current video is always the FIRST queue item, even
                    // when it was started from outside the queue (feed tap,
                    // recommendation, search...). Keeps the queue from ever
                    // reading as empty while something is playing.
                    val q = _queue.value
                    val idx = q.indexOfFirst { it.url == current.url }
                    if (idx != 0) {
                        _queue.value =
                            if (idx >= 0)
                                listOf(current) + q.filter { it.url != current.url }
                            else listOf(current) + q
                    }
                    // Resolve the next queued video ahead of time so
                    // auto-advance / "next" starts without a plugin round trip.
                    _queue.value.getOrNull(1)?.url?.let { next ->
                        if (next != lastPrefetchedUrl) {
                            lastPrefetchedUrl = next
                            playerRepository.prefetch(next)
                        }
                    }
                }
            }
        }

        private val _upNext = MutableStateFlow<PlaybackQueueRepository.UpNext?>(null)
        override val upNext: StateFlow<PlaybackQueueRepository.UpNext?> = _upNext.asStateFlow()
        private var upNextJob: Job? = null
        private var declinedUrl: String? = null

        override fun cancelUpNext() {
            declinedUrl = playerRepository.playerState.value.currentVideo?.url
            upNextJob?.cancel()
            upNextJob = null
            _upNext.value = null
        }

        private fun advance() {
            if (!com.tsutsen.platformplayer.core.data.util.TwinjayFlags.upNext) {
                Log.i(TAG, "Auto-advancing queue")
                playNext()
                return
            }
            val currentUrl = playerRepository.playerState.value.currentVideo?.url
            if (currentUrl != null && currentUrl == declinedUrl) return
            if (upNextJob?.isActive == true) return
            val next = _queue.value.filterNot { it.url == currentUrl }.firstOrNull() ?: return
            upNextJob =
                scope.launch {
                    for (s in UP_NEXT_SECONDS downTo 1) {
                        _upNext.value = PlaybackQueueRepository.UpNext(next.title, s)
                        delay(1000)
                    }
                    _upNext.value = null
                    playNext()
                }
        }

        private fun play(item: ContentItem) {
            scope.launch { playerRepository.play(item.url, item) }
        }

        override fun add(item: ContentItem) {
            // Re-adding an already-queued item moves it to the end.
            // Adding never auto-plays — only auto-advance does.
            _queue.value = _queue.value.filterNot { it.url == item.url } + item
        }

        override fun addAll(items: List<ContentItem>) {
            items.forEach { add(it) }
        }

        override fun addNext(item: ContentItem) {
            val currentUrl = playerRepository.playerState.value.currentVideo?.url
            if (item.url == currentUrl) return
            _queue.value = PlaybackQueueOrder.insertNext(_queue.value, currentUrl, item)
        }

        override fun playAt(index: Int) {
            val item = _queue.value.getOrNull(index) ?: return
            val currentUrl = playerRepository.playerState.value.currentVideo?.url
            if (item.url == currentUrl) {
                // Tapping the already-playing video just (re)starts it —
                // no reordering.
                play(item)
                return
            }
            // Tap-to-play: the tapped video takes over as the first queued
            // item and the previously playing video is evicted (replaced,
            // not re-added).
            _queue.value =
                listOf(item) +
                    _queue.value.filter {
                        it.url != item.url && it.url != currentUrl
                    }
            play(item)
        }

        override fun playNext() {
            val currentUrl = playerRepository.playerState.value.currentVideo?.url
            // The finished / superseded video drops out of the queue, then
            // the first remaining item plays.
            val remaining = _queue.value.filterNot { it.url == currentUrl }
            val next = remaining.firstOrNull() ?: return
            _queue.value = remaining
            play(next)
        }

        override fun removeAt(index: Int) {
            val q = _queue.value
            if (index in q.indices) _queue.value = q.filterIndexed { i, _ -> i != index }
        }

        override fun remove(url: String) {
            _queue.value = _queue.value.filterNot { it.url == url }
        }

        override fun move(from: Int, to: Int) {
            val q = _queue.value.toMutableList()
            if (from !in q.indices || to !in q.indices) return
            // The now-playing item stays put: nothing can move in front of
            // it, and it itself can't be moved.
            val currentIndex =
                q.indexOfFirst { it.url == playerRepository.playerState.value.currentVideo?.url }
            if (currentIndex >= 0 && (from == currentIndex || to <= currentIndex)) return
            val item = q.removeAt(from)
            q.add(to, item)
            _queue.value = q
        }

        override fun shuffleUpcoming() {
            val currentUrl = playerRepository.playerState.value.currentVideo?.url
            _queue.value = QueueShuffle.shuffleUpcoming(_queue.value, currentUrl)
        }

        override fun clear() {
            _queue.value = emptyList()
        }

        override fun clearUpcoming() {
            val currentUrl = playerRepository.playerState.value.currentVideo?.url
            _queue.value = com.tsutsen.platformplayer.core.data.player.QueueClear.keepCurrent(_queue.value, currentUrl)
        }

        companion object {
            private const val TAG = "PlaybackQueue"
            private const val UP_NEXT_SECONDS = 8
        }
    }
