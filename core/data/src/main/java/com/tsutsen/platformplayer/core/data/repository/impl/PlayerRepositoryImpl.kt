package com.tsutsen.platformplayer.core.data.repository.impl

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.tsutsen.platformplayer.core.data.BuildConfig
import com.tsutsen.platformplayer.core.data.player.SleepExtend
import com.tsutsen.platformplayer.core.data.player.SleepFade
import com.tsutsen.platformplayer.core.data.repository.CastingRepository
import com.tsutsen.platformplayer.core.data.repository.CommentRepository
import com.tsutsen.platformplayer.core.data.repository.ContentExtrasRepository
import com.tsutsen.platformplayer.core.data.repository.PlayerRepository
import com.tsutsen.platformplayer.core.data.repository.ResolutionResult
import com.tsutsen.platformplayer.core.data.repository.SettingsRepository
import com.tsutsen.platformplayer.core.data.repository.SubtitleSource
import com.tsutsen.platformplayer.core.data.repository.VideoAudioTrack
import com.tsutsen.platformplayer.core.data.repository.VideoDetails
import com.tsutsen.platformplayer.core.data.repository.VideoStreamOption
import com.tsutsen.platformplayer.core.data.repository.VideoUrlResolver
import com.tsutsen.platformplayer.core.data.service.PlayerService
import com.tsutsen.platformplayer.core.database.dao.HistoryDao
import com.tsutsen.platformplayer.core.model.AudioTrackInfo
import com.tsutsen.platformplayer.core.model.Author
import com.tsutsen.platformplayer.core.model.Card
import com.tsutsen.platformplayer.core.model.CommentItem
import com.tsutsen.platformplayer.core.model.ContentItem
import com.tsutsen.platformplayer.core.model.PlayerState
import com.tsutsen.platformplayer.core.model.VideoChapter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Singleton

/**
 * PlayerRepository implementation with actual ExoPlayer usage.
 * Resolves content URLs to streaming URLs via engine plugins.
 */
@Singleton
class PlayerRepositoryImpl(
    @ApplicationContext private val context: Context,
) : PlayerRepository {
    private var urlResolver: VideoUrlResolver? = null

    fun setUrlResolver(resolver: VideoUrlResolver?) {
        this.urlResolver = resolver
    }

    override fun prefetch(url: String) {
        if (url.isBlank() || url == _playerState.value.currentVideo?.url) return
        try {
            urlResolver?.prefetch(url)
        } catch (e: Throwable) {
            Log.w(TAG, "Prefetch failed for $url", e)
        }
    }

    // Wired by the DI module after construction (same pattern as urlResolver).
    // Present on every build that has a cast subsystem (fcast sender SDK).
    private var castingRepository: CastingRepository? = null

    fun setCastingRepository(repository: CastingRepository?) {
        this.castingRepository = repository
    }

    // Wired by the DI module after construction (same pattern as urlResolver).
    private var commentRepository: CommentRepository? = null
    private var contentExtrasRepository: ContentExtrasRepository? = null
    private var settingsRepository: SettingsRepository? = null
    private var historyDao: HistoryDao? = null

    fun setHistoryDao(dao: HistoryDao?) {
        this.historyDao = dao
    }

    fun setExtrasRepositories(
        commentRepository: CommentRepository,
        contentExtrasRepository: ContentExtrasRepository,
        settingsRepository: SettingsRepository,
    ) {
        this.commentRepository = commentRepository
        this.contentExtrasRepository = contentExtrasRepository
        this.settingsRepository = settingsRepository
    }

    // Generation counter guarding the extras fetches: each play() bumps it,
    // and a fetch only publishes if its generation is still current — so an
    // in-flight fetch for the previous video can never overwrite the new
    // video's extras (the "comments from the previous video" bug).
    private val playGeneration =
        java.util.concurrent.atomic
            .AtomicInteger(0)
    private val extrasScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // Per-video extras caches for the session: replaying a video (tab
    // re-entry, re-tap, notification tap, next→previous) applies the cached
    // extras instantly instead of refetching comments/recommendations/
    // chapters over the network. Bounded LRU, ~50 videos each.
    private val commentsCache = ExtrasCache<List<CommentItem>>()
    private val recommendationsCache = ExtrasCache<List<Card>>()
    private val chaptersCache = ExtrasCache<List<VideoChapter>>()

    private val TAG = "PlayerRepositoryImpl"

    private val _playerState = MutableStateFlow(PlayerState())
    override val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    override val exoPlayer: ExoPlayer? get() = _exoPlayer
    private var _exoPlayer: ExoPlayer? = null
    private val _loopMode = MutableStateFlow(PlayerRepository.LOOP_OFF)
    override val loopMode: kotlinx.coroutines.flow.StateFlow<Int> = _loopMode.asStateFlow()
    private var loopOnceArmed = false

    // Holds the connection to PlayerService open while playback is active.
    // The bind is what makes the service create its MediaSession — a bare
    // start never does (onGetSession is only called on connect).
    private var mediaController: MediaController? = null

    // User-selected track preferences (UI labels). Applied to the ExoPlayer
    // via [applyTrackSelectionParameters] and re-applied to each new player.
    private var selectedQuality: String = "Auto"
    private var selectedSubtitle: String = "Off"
    // Preferred audio track (UI label); null = engine default heuristics.
    private var preferredAudioTrack: String? = null

    /** Last concretely selected track — used by [toggleSubtitles] when re-enabling. */
    private var lastExplicitSubtitle: String? = null
    private var pendingResumePosition: Long = 0

    // Collects the cast receiver's position/duration while [PlayerState.isCasting].
    private var castTrackingJob: kotlinx.coroutines.Job? = null

    private fun startCastTracking() {
        castTrackingJob?.cancel()
        val repo = castingRepository
        if (repo == null) return
        repo.setMediaEndedListener {
            _playerState.update { it.copy(isPlaying = false, isCompleted = true) }
        }
        castTrackingJob =
            extrasScope.launch {
                launch {
                    repo.currentTimeMs.collect { pos ->
                        if (_playerState.value.isCasting) {
                            _playerState.update { it.copy(currentPositionMs = pos) }
                        }
                    }
                }
                launch {
                    repo.durationMs.collect { dur ->
                        if (_playerState.value.isCasting && dur > 0) {
                            _playerState.update { it.copy(durationMs = dur) }
                        }
                    }
                }
            }
    }

    // The primary source + engine-provided subtitle tracks for the video
    // currently loaded. Subtitles are applied as an extra media source
    // (SAB streams carry no text tracks of their own).
    private var currentPrimarySource: MediaSource? = null
    private var currentSubtitles: List<SubtitleSource> = emptyList()

    // Unmuxed (separate video + audio URL) streams: the selectable audio
    // tracks come from the resolver, not ExoPlayer's track groups (the
    // merged progressive source exposes only one group). Swapping a track
    // rebuilds the merged media source around the chosen audio URL.
    private var currentAudioTracks: List<VideoAudioTrack> = emptyList()
    private var currentVideoStreams: List<VideoStreamOption> = emptyList()
    private var currentVideoStreamUrl: String? = null

    private val playerListener =
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                Log.i(TAG, "Playback state changed: $playbackState")
                val duration = _exoPlayer?.duration ?: 0L
                _playerState.update {
                    it.copy(
                        isLoading = playbackState == Player.STATE_BUFFERING,
                        isCompleted = playbackState == Player.STATE_ENDED,
                        durationMs = duration,
                    )
                }
                if (playbackState == Player.STATE_READY) {
                    com.tsutsen.platformplayer.core.data.log.StartupTimings.finish()
                }
                // Apply a pending resume position once playback is ready, unless
                // it would land in the last 5% (i.e. the video was finished).
                if (playbackState == Player.STATE_READY && pendingResumePosition > 0) {
                    val pos = pendingResumePosition
                    pendingResumePosition = 0
                    if (duration <= 0 || pos < duration * 0.95) {
                        _exoPlayer?.seekTo(pos)
                    }
                }
                // Per-channel intro skip, for videos that start from the beginning.
                if (playbackState == Player.STATE_READY && introArmed) {
                    introArmed = false
                    val v = _playerState.value.currentVideo
                    val secs =
                        com.tsutsen.platformplayer.core.data.util.ChannelIntroStore.get(
                            context,
                            com.tsutsen.platformplayer.core.data.util.ChannelIntroStore.key(v?.author?.url, v?.author?.id),
                        )
                    if (secs > 0 && (duration <= 0 || secs * 1000L < duration / 2)) {
                        _exoPlayer?.seekTo(secs * 1000L)
                    }
                }
                // LOOP_ONCE: replay the video exactly one more time, then stop.
                if (playbackState == Player.STATE_ENDED && loopOnceArmed) {
                    loopOnceArmed = false
                    _exoPlayer?.let {
                        it.seekTo(0)
                        it.playWhenReady = true
                    }
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                applyVolumeNormalization(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                Log.i(TAG, "isPlaying changed: $isPlaying")
                _playerState.update { it.copy(isPlaying = isPlaying) }
            }

            // media3 1.x routes decoded cues here (the player's internal
            // TextOutput forwards to listeners) - no TextOutput plumbing needed.
            override fun onCues(cueGroup: CueGroup) {
                val text =
                    cueGroup.cues
                        .mapNotNull { cue -> cue.text?.toString() }
                        .joinToString("\n")
                _playerState.update {
                    if (it.subtitleText == text) it else it.copy(subtitleText = text)
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                // Don't update position here - let the position ticker handle it
                // This avoids race conditions with seekTo() and scrubbing
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                _playerState.update { it.copy(playingHeight = videoSize.height) }
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                _playerState.update { it.copy(playbackSpeed = playbackParameters.speed) }
            }

            override fun onTracksChanged(tracks: Tracks) {
                // Unmuxed streams expose exactly one merged audio group; the
                // options were seeded from the resolver instead.
                val unmuxedAudio = currentAudioTracks.isNotEmpty()
                val heights = mutableListOf<Int>()
                val languages = mutableListOf<String>()
                val audioTracks: MutableList<AudioTrackInfo> =
                    if (unmuxedAudio) _playerState.value.audioTracks.toMutableList()
                    else mutableListOf()
                var selectedAudio: String? = null
                for (group in tracks.groups) {
                    when (group.mediaTrackGroup.type) {
                        C.TRACK_TYPE_VIDEO -> {
                            for (i in 0 until group.length) {
                                val height = group.getTrackFormat(i).height
                                if (height > 0) heights.add(height)
                            }
                        }

                        C.TRACK_TYPE_TEXT -> {
                            for (i in 0 until group.length) {
                                val language = group.getTrackFormat(i).language
                                if (!language.isNullOrBlank()) languages.add(language)
                            }
                        }

                        C.TRACK_TYPE_AUDIO -> {
                            if (unmuxedAudio) {
                                selectedAudio = _playerState.value.selectedAudioTrack
                            } else {
                                for (i in 0 until group.length) {
                                    val format = group.getTrackFormat(i)
                                    // "und" (undetermined) is not a language: it
                                    // labels the chip "und" and selection by it is
                                    // a no-op.
                                    val language =
                                        format.language
                                            ?.takeIf { it != "und" && it != "undetermined" }
                                    // Chip key = language, else label. Tracks
                                    // sharing a key are the same choice at
                                    // different bitrates (SAB groups them in one
                                    // TrackGroup) — one chip per key. Tracks with
                                    // neither cannot be targeted via
                                    // TrackSelectionParameters — skip them.
                                    val key = language ?: format.label
                                    if (key.isNullOrBlank()) continue
                                    if (group.isTrackSelected(i) && selectedAudio == null) {
                                        selectedAudio = key
                                    }
                                    if (audioTracks.none { it.label == key }) {
                                        audioTracks.add(
                                            AudioTrackInfo(
                                                id = "${group.mediaTrackGroup.id}:$i",
                                                label = key,
                                                language = language,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // Unmuxed streams report only the one loaded file; the real
                // options were seeded from the resolver.
                val qualities =
                    if (currentVideoStreams.isNotEmpty()) _playerState.value.videoQualities
                    else heights.distinct().sortedDescending()
                // Engine-provided subtitle tracks first (SAB streams carry
                // no text tracks), then player-reported text tracks (DASH).
                val subtitles = (currentSubtitles.map { it.name } + languages).distinct()
                _playerState.update {
                    if (it.videoQualities == qualities &&
                        it.subtitleLanguages == subtitles &&
                        it.audioTracks == audioTracks &&
                        it.selectedAudioTrack == selectedAudio.orEmpty()
                    ) {
                        it
                    } else {
                        it.copy(
                            videoQualities = qualities,
                            subtitleLanguages = subtitles,
                            audioTracks = audioTracks,
                            selectedAudioTrack = selectedAudio.orEmpty(),
                        )
                    }
                }
            }


            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                Log.e(TAG, "Player error: ${error.errorCodeName}, message: ${error.message}", error)
                _playerState.update { it.copy(error = error.message ?: "Unknown error") }
            }

            override fun onLoadingChanged(isLoading: Boolean) {
                Log.i(TAG, "Loading changed: $isLoading")
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                Log.i(TAG, "Playback suppression reason changed: $playbackSuppressionReason")
            }

            override fun onIsLoadingChanged(isLoading: Boolean) {
                Log.i(TAG, "isLoading changed: $isLoading")
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int,
            ) {
                Log.i(TAG, "MediaItem transitioned: ${mediaItem?.mediaId}, reason: $reason")
            }

            override fun onEvents(
                player: Player,
                events: Player.Events,
            ) {
                // Gated: this fires on every ExoPlayer event batch on the main
                // thread, and the string interpolation alone is not free.
                if (BuildConfig.DEBUG) {
                    Log.i(TAG, "Player events: $events")
                }
            }
        }

    // Position ticker: single source of truth for currentPositionMs
    private val positionScope = kotlinx.coroutines.CoroutineScope(Dispatchers.Main + Job())
    private var positionTickerJob: Job? = null

    private val stallReporter = PlaybackStallReporter(context)

    // SponsorBlock: segments of the current video and the ones already skipped.
    @Volatile private var sponsorSegments: List<com.tsutsen.platformplayer.core.data.sponsorblock.SponsorSegment> = emptyList()
    private val sponsorSkipped = mutableSetOf<com.tsutsen.platformplayer.core.data.sponsorblock.SponsorSegment>()

    private fun skipSponsorIfNeeded(player: ExoPlayer, position: Long) {
        val segments = sponsorSegments
        if (segments.isEmpty() || !player.isPlaying) return
        val hit =
            com.tsutsen.platformplayer.core.data.sponsorblock.SponsorBlock
                .skipTarget(segments, position, sponsorSkipped) ?: return
        sponsorSkipped += hit
        player.seekTo(hit.endMs)
        android.widget.Toast.makeText(context, "Skipped ${hit.category}", android.widget.Toast.LENGTH_SHORT).show()
    }

    private var sleepJob: Job? = null
    @Volatile private var sleepEndsAtMs = 0L
    @Volatile private var audioOnly = false

    private fun repeatAbIfNeeded(player: ExoPlayer, position: Long) {
        val s = _playerState.value
        if (s.abStartMs >= 0 && s.abEndMs > s.abStartMs && position >= s.abEndMs) {
            player.seekTo(s.abStartMs)
        }
    }

    override fun markAbPoint(isStart: Boolean) {
        val position = _exoPlayer?.currentPosition ?: return
        _playerState.update {
            when {
                isStart -> it.copy(abStartMs = position, abEndMs = if (it.abEndMs > position) it.abEndMs else -1L)
                it.abStartMs in 0 until position -> it.copy(abEndMs = position)
                else -> it
            }
        }
    }

    override fun clearAbRepeat() {
        _playerState.update { it.copy(abStartMs = -1L, abEndMs = -1L) }
    }

    override fun extendSleepTimer(minutes: Int) {
        val remaining = if (sleepJob?.isActive == true) sleepEndsAtMs - android.os.SystemClock.elapsedRealtime() else 0L
        setSleepTimer(SleepExtend.totalMinutes(remaining, minutes))
    }

    override fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        sleepJob = null
        sleepEndsAtMs = if (minutes > 0) android.os.SystemClock.elapsedRealtime() + minutes * 60_000L else 0L
        // A canceled fade must never leave the player silent: ExoPlayer's own
        // volume normally stays at 1 (the device volume is the only volume).
        _exoPlayer?.volume = 1f
        _exoPlayer?.pauseAtEndOfMediaItems = minutes < 0
        _playerState.update {
            it.copy(
                sleepTimerLabel =
                    when {
                        minutes < 0 -> "End of video"
                        minutes > 0 -> "$minutes min"
                        else -> ""
                    },
            )
        }
        if (minutes > 0) {
            sleepJob =
                positionScope.launch {
                    try {
                        // Fade the last stretch out instead of cutting the
                        // sound off at the chosen time.
                        val totalMs = minutes * 60_000L
                        kotlinx.coroutines.delay((totalMs - SleepFade.DURATION_MS).coerceAtLeast(0L))
                        val player = _exoPlayer
                        if (player != null) {
                            var elapsed = 0L
                            while (elapsed < SleepFade.DURATION_MS) {
                                player.volume = SleepFade.volumeAt(elapsed)
                                kotlinx.coroutines.delay(SleepFade.STEP_MS)
                                elapsed += SleepFade.STEP_MS
                            }
                            player.volume = 0f
                            player.playWhenReady = false
                        }
                    } finally {
                        _exoPlayer?.volume = 1f
                    }
                    _playerState.update { it.copy(isPlaying = false, sleepTimerLabel = "") }
                }
        }
    }

    override fun setAudioOnly(enabled: Boolean) {
        audioOnly = enabled
        _playerState.update { it.copy(audioOnly = enabled) }
        applyTrackSelectionParameters()
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob =
            positionScope.launch {
                while (true) {
                    val player = _exoPlayer
                    if (player != null) {
                        val position = player.currentPosition
                        _playerState.update { it.copy(currentPositionMs = position) }
                        stallReporter.onTick(player)
                        skipSponsorIfNeeded(player, position)
                        repeatAbIfNeeded(player, position)
                    }
                    kotlinx.coroutines.delay(100) // 10fps for smooth UI
                }
            }
    }

    private val analyticsListener =
        object : AnalyticsListener {
            override fun onLoadError(
                eventTime: AnalyticsListener.EventTime,
                loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
                error: java.io.IOException,
                wasCanceled: Boolean,
            ) {
                val trackType =
                    when (mediaLoadData.trackType) {
                        C.TRACK_TYPE_VIDEO -> "VIDEO"
                        C.TRACK_TYPE_AUDIO -> "AUDIO"
                        C.TRACK_TYPE_TEXT -> "TEXT"
                        C.TRACK_TYPE_METADATA -> "METADATA"
                        C.TRACK_TYPE_UNKNOWN -> "UNKNOWN"
                        else -> "OTHER"
                    }
                Log.e(TAG, "LoadError track=$trackType uri=${loadEventInfo.uri} wasCanceled=$wasCanceled", error)
            }

            override fun onLoadCompleted(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
            ) {
                Log.i(TAG, "LoadCompleted track=${mediaLoadData.trackType} bytes=${loadEventInfo.bytesLoaded}")
            }

            override fun onDroppedVideoFrames(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long,
            ) {
                Log.w(TAG, "Dropped $droppedFrames video frames")
            }
        }

    override suspend fun play(
        videoId: String,
        initial: com.tsutsen.platformplayer.core.model.ContentItem?,
    ) {
        // Stop the current video IMMEDIATELY — otherwise it keeps playing
        // (audio included) until the new MediaSource is resolved and prepared,
        // which can take seconds of network I/O. prepare() below starts the
        // new one. Harmless on an idle player (e.g. cast-only sessions).
        withContext(Dispatchers.Main) { _exoPlayer?.stop() }
        com.tsutsen.platformplayer.core.data.log.StartupTimings.begin(videoId)

        // Resume: look up where this video was last watched (applied once the
        // player is READY, see onPlaybackStateChanged).
        pendingResumePosition =
            withContext(Dispatchers.IO) {
                historyDao?.getByUrl(videoId)?.lastPositionMs ?: 0L
            }

        introArmed = pendingResumePosition <= 0

        // Publish loading state IMMEDIATELY, before any network/resolve/ExoPlayer work.
        // This is what lets the UI show a spinner right away instead of a blank gap.
        // Also set currentVideo to a placeholder so PlayerScreen gets composed immediately.
        _playerState.update {
            it.copy(
                isLoading = true,
                error = null,
                // A new video starts without the previous one's extras.
                comments = emptyList(),
                recommendations = emptyList(),
                chapters = emptyList(),
                currentVideo =
                    initial
                        ?: ContentItem(
                            id = videoId,
                            url = videoId,
                            title = "Loading...",
                            author = null,
                            thumbnailUrl = null,
                            contentType = com.tsutsen.platformplayer.core.model.ContentType.VIDEO,
                        ),
            )
        }

        // Fetch the video's extras (comments / recommendations / chapters)
        // here — in the ONE place every play path goes through (main screen,
        // companion screen, notification taps, …) — instead of in
        // PlayerViewModel, which the companion's play path never touches.
        val generation = playGeneration.incrementAndGet()
        val prefs = settingsRepository?.preferences?.value

        // A new video starts at the user's default resolution. selectedQuality
        // is a persistent field, so reset it here (the one place every play
        // path goes through) before the track selection is applied below.
        prefs?.defaultVideoResolution?.let { res ->
            selectedQuality = res
            _playerState.update { it.copy(selectedQuality = res) }
        }

        try {
            Log.i(TAG, "========================================")
            Log.i(TAG, "play() called with videoId: $videoId")
            Log.i(TAG, "videoId length: ${videoId.length}")
            Log.i(TAG, "Is streaming URL: ${isStreamingUrl(videoId)}")
            Log.i(TAG, "Is empty: ${videoId.isEmpty()}")
            Log.i(TAG, "========================================")

            // Resolve content URL to MediaSource + video details OFF the main thread.
            // resolveWithDetails() ultimately calls into VideoUrlResolver, which may do
            // network I/O — running that under Dispatchers.Main would freeze the whole
            // UI thread (no frames, no spinner) for the entire resolve, which is exactly
            // what was causing the "tap -> nothing -> screen already loaded" gap.
            val resolution =
                withContext(Dispatchers.IO) {
                    if (!isStreamingUrl(videoId)) {
                        Log.i(TAG, "Content URL detected, resolving to MediaSource + details...")
                        resolveWithDetails(videoId, pendingResumePosition)
                    } else {
                        Log.i(TAG, "Streaming URL detected, creating MediaSource from URL...")
                        ResolutionResult(createMediaSourceFromUrl(videoId), null)
                    }
                }

            com.tsutsen.platformplayer.core.data.log.StartupTimings.mark("resolved")

            // The player was closed (or superseded) while resolution was in
            // flight — abort before touching ExoPlayer, or this play would
            // resurrect the released player (recreate + prepare + start).
            if (generation != playGeneration.get()) {
                Log.i(TAG, "play() aborted: superseded during resolution ($videoId)")
                return
            }

            sponsorSegments = emptyList()
            sponsorSkipped.clear()
            _playerState.update { it.copy(sponsorRanges = emptyList(), abStartMs = -1L, abEndMs = -1L) }
            if (prefs?.sponsorBlock == true) {
                val sbId = com.tsutsen.platformplayer.core.data.sponsorblock.SponsorBlock.videoId(videoId)
                if (sbId != null) {
                    extrasScope.launch(Dispatchers.IO) {
                        val wanted = prefs?.sponsorCategories.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                        val found =
                            com.tsutsen.platformplayer.core.data.sponsorblock.SponsorBlock.fetch(sbId)
                                .filter { it.category in wanted }
                        if (generation == playGeneration.get()) {
                            sponsorSegments = found
                            val ranges = found.map { it.startMs..it.endMs }
                            _playerState.update { it.copy(sponsorRanges = ranges) }
                        }
                    }
                }
            }

            // Source resolution gets priority over optional plugin calls.
            // Recommendations share the engine client pool with video details.
            if (prefs != null) {
                extrasScope.launch {
                    if (prefs.showComments) {
                        launch(Dispatchers.IO) {
                            try {
                                val comments =
                                    commentsCache.get(videoId)
                                        ?: commentRepository?.getComments(videoId)
                                        ?: emptyList()
                                commentsCache.put(videoId, comments)
                                if (generation == playGeneration.get()) {
                                    _playerState.update { it.copy(comments = comments) }
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to fetch comments for $videoId", e)
                            }
                        }
                    }
                    if (prefs.showRecommendedVideos) {
                        launch(Dispatchers.IO) {
                            try {
                                val recs =
                                    recommendationsCache.get(videoId)
                                        ?: contentExtrasRepository?.getRecommendations(videoId)
                                        ?: emptyList()
                                recommendationsCache.put(videoId, recs)
                                if (generation == playGeneration.get()) {
                                    _playerState.update { it.copy(recommendations = recs) }
                                    // The top recommendations are the likeliest next
                                    // taps: resolve them now so they start instantly.
                                    recs
                                        .filterIsInstance<com.tsutsen.platformplayer.core.model.VideoCard>()
                                        .filter { !it.isLive }
                                        .take(PREFETCH_RECOMMENDATIONS)
                                        .forEach { prefetch(it.url) }
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to fetch recommendations for $videoId", e)
                            }
                        }
                    }
                    launch(Dispatchers.IO) {
                        try {
                            val chapters =
                                chaptersCache.get(videoId)
                                    ?: contentExtrasRepository?.getChapters(videoId)
                                    ?: emptyList()
                            chaptersCache.put(videoId, chapters)
                            if (generation == playGeneration.get() && chapters.isNotEmpty()) {
                                _playerState.update { it.copy(chapters = chapters) }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to fetch chapters for $videoId", e)
                        }
                    }
                }
            }

            // Cast path: the resolver already handed this video to a receiver.
            // No local ExoPlayer work is needed — position and duration arrive
            // from the cast state flows instead of the position ticker.
            if (resolution.casted) {
                Log.i(TAG, "Video handed to the cast receiver; skipping local playback")
                _playerState.update {
                    it.copy(
                        isCasting = true,
                        castDeviceName =
                            castingRepository
                                ?.state
                                ?.value
                                ?.activeDevice
                                ?.name,
                        isLoading = false,
                        isPlaying = true,
                        isCompleted = false,
                        error = null,
                    )
                }
                startCastTracking()
                return
            }

            Log.i(TAG, "MediaSource to use: ${resolution.mediaSource?.javaClass?.simpleName}")

            // Only the ExoPlayer instance itself must be touched from the main thread.
            withContext(Dispatchers.Main) {
                if (_exoPlayer == null) {
                    Log.i(TAG, "Creating new ExoPlayer instance")
                    val buffer = com.tsutsen.platformplayer.core.data.player.BufferProfile.current(context)
                    Log.i(TAG, "Buffer profile: $buffer")
                    _exoPlayer =
                        ExoPlayer
                            .Builder(context)
                            .setLoadControl(
                                DefaultLoadControl.Builder()
                                    // Resume only after 5 s is buffered (media3 default). A 1.5 s
                                    // threshold made a connection slower than the stream
                                    // play a few seconds, stall, and repeat.
                                    .setBufferDurationsMs(buffer.minMs, buffer.maxMs, buffer.startMs, buffer.resumeMs)
                                    .setPrioritizeTimeOverSizeThresholds(true)
                                    .build(),
                            )
                            .setHandleAudioBecomingNoisy(true)
                            .build()
                    _exoPlayer?.addListener(playerListener)
                    _exoPlayer?.addAnalyticsListener(analyticsListener)
                    // The device volume is the only volume (see setVolume).
                    _exoPlayer?.volume = 1f
                    ensureVolumeSync()
                    // media3 1.x disables legacy text decoding by default, so
                    // the raw VTT subtitle sources we attach can't be decoded
                    // without opting back in.
                    _exoPlayer?.let { player ->
                        for (i in 0 until player.rendererCount) {
                            if (player.getRendererType(i) == C.TRACK_TYPE_TEXT) {
                                (player.getRenderer(i) as? TextRenderer)
                                    ?.experimentalSetLegacyDecodingEnabled(true)
                            }
                        }
                    }
                    startPositionTicker()
                } else {
                    Log.i(TAG, "Using existing ExoPlayer instance")
                }

                if (resolution.mediaSource == null) {
                    Log.e(TAG, "Failed to create MediaSource, cannot play video")
                    _playerState.update { it.copy(isLoading = false, error = "Failed to resolve video source") }
                    return@withContext
                }

                // Attach title/artist/artwork so the system media notification
                // can show them (media3 builds the notification from the
                // player's MediaItem metadata).
                resolution.videoDetails?.let { details ->
                    val metadata =
                        MediaMetadata
                            .Builder()
                            .setTitle(details.title)
                            .apply { details.authorName?.let { setArtist(it) } }
                            .apply { details.thumbnailUrl?.let { setArtworkUri(Uri.parse(it)) } }
                            .build()
                    val updated =
                        resolution.mediaSource.mediaItem
                            .buildUpon()
                            .setMediaMetadata(metadata)
                            .build()
                    resolution.mediaSource.updateMediaItem(updated)
                }

                currentPrimarySource = resolution.mediaSource
                currentSubtitles = resolution.videoDetails?.subtitles ?: emptyList()
                currentAudioTracks = resolution.videoDetails?.audioTracks ?: emptyList()
                currentVideoStreams = resolution.videoDetails?.videoStreams ?: emptyList()
                currentVideoStreamUrl = resolution.videoDetails?.videoStreamUrl
                // Per-channel subtitle / audio choice, when the channel has one saved.
                run {
                    val chKey = channelSpeedKey(resolution.videoDetails?.let { mapVideoDetailsToContentItem(it) } ?: initial)
                    ChannelTrackStore.get(context, chKey, "sub")?.let { saved ->
                        if (saved == "Off" || currentSubtitles.any { it.name == saved }) selectedSubtitle = saved
                    }
                    ChannelTrackStore.get(context, chKey, "audio")?.let { saved ->
                        if (currentAudioTracks.any { it.label == saved }) preferredAudioTrack = saved
                    }
                }
                // Unmuxed streams: the loaded file IS the quality — seed the
                // options and highlight the actually-loaded resolution
                // (overrides the prefs default, which ABR-only streams use).
                val activeHeight =
                    currentVideoStreams.firstOrNull { it.url == currentVideoStreamUrl }?.height
                        ?: currentVideoStreams.firstOrNull()?.height
                val unmuxedQuality = activeHeight?.let { "${it}p" }
                if (unmuxedQuality != null) selectedQuality = unmuxedQuality
                _playerState.update {
                    it.copy(
                        subtitleLanguages = currentSubtitles.map { subtitle -> subtitle.name },
                        subtitleText = "",
                        audioTracks = currentAudioTracks.map { track ->
                            AudioTrackInfo(track.id, track.label, track.language)
                        },
                        selectedAudioTrack =
                            resolution.videoDetails?.activeAudioTrack.orEmpty(),
                        videoQualities =
                            if (currentVideoStreams.isEmpty()) {
                                it.videoQualities
                            } else {
                                currentVideoStreams.map { option -> option.height }
                                    .distinct()
                                    .sortedDescending()
                            },
                        selectedQuality = unmuxedQuality ?: it.selectedQuality,
                    )
                }

                val subtitleSource = buildSubtitleMediaSource()
                val mediaSource =
                    if (subtitleSource != null) {
                        MergingMediaSource(true, resolution.mediaSource, subtitleSource)
                    } else {
                        resolution.mediaSource
                    }

                Log.i(TAG, "Setting MediaSource on ExoPlayer (subtitle=$selectedSubtitle)...")
                _exoPlayer?.setMediaSource(mediaSource)
                Log.i(TAG, "Preparing ExoPlayer...")
                _exoPlayer?.prepare()
                Log.i(TAG, "Setting playWhenReady to true...")
                _exoPlayer?.playWhenReady = true
                // Per-channel speed: a saved speed applies; leaving such a
                // channel puts the speed back to normal.
                _exoPlayer?.setSkipSilenceEnabled(settingsRepository?.preferences?.value?.skipSilence == true)
                val speedVideo = resolution.videoDetails?.let { mapVideoDetailsToContentItem(it) } ?: initial
                // A speed set for this exact video wins; otherwise the
                // channel's default applies.
                val savedSpeed =
                    VideoSpeedStore.get(context, speedVideo?.url)
                        ?: ChannelSpeedStore.get(context, channelSpeedKey(speedVideo))
                if (savedSpeed != null) {
                    _exoPlayer?.playbackParameters = androidx.media3.common.PlaybackParameters(savedSpeed)
                    speedFromStore = true
                } else if (speedFromStore) {
                    _exoPlayer?.playbackParameters = androidx.media3.common.PlaybackParameters(1f)
                    speedFromStore = false
                }
                // Re-arm the once-replay for the new video and re-apply the
                // repeat mode (repeatMode normally persists across prepares).
                loopOnceArmed = _loopMode.value == PlayerRepository.LOOP_ONCE
                _exoPlayer?.repeatMode =
                    if (_loopMode.value == PlayerRepository.LOOP_INFINITE) {
                        Player.REPEAT_MODE_ONE
                    } else {
                        Player.REPEAT_MODE_OFF
                    }
                // Re-apply the user's track preferences to a (possibly new)
                // player so quality/subtitle choices persist across videos.
                applyTrackSelectionParameters()

                // Register playback with the system: media notification,
                // lock-screen controls, media buttons (media3 session service).
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, PlayerService::class.java),
                )
                if (mediaController == null) {
                    val future =
                        MediaController
                            .Builder(
                                context,
                                SessionToken(
                                    context,
                                    ComponentName(context, PlayerService::class.java),
                                ),
                            ).buildAsync()
                    future.addListener(
                        {
                            try {
                                mediaController = future.get()
                            } catch (t: Throwable) {
                                Log.w(TAG, "MediaController connection failed", t)
                            }
                        },
                        ContextCompat.getMainExecutor(context),
                    )
                }

                Log.i(TAG, "Updating player state with video details...")
                Log.i(TAG, "Resolution has videoDetails: ${resolution.videoDetails != null}")
                if (resolution.videoDetails != null) {
                    Log.i(
                        TAG,
                        "VideoDetails from resolver: title=${resolution.videoDetails.title}, author=${resolution.videoDetails.authorName}",
                    )
                }
                val currentVideo =
                    resolution.videoDetails?.let { details ->
                        Log.i(TAG, "Mapping video details to ContentItem...")
                        mapVideoDetailsToContentItem(details)
                    } ?: run {
                        Log.w(TAG, "No video details, using stub ContentItem")
                        ContentItem(
                            id = videoId,
                            url = videoId,
                            title = "Loading...",
                            author = null,
                            thumbnailUrl = null,
                            contentType = com.tsutsen.platformplayer.core.model.ContentType.VIDEO,
                        )
                    }

                Log.i(TAG, "Current video title: ${currentVideo.title}")
                Log.i(TAG, "Current video author: ${currentVideo.author?.name}")
                Log.i(TAG, "Current video thumbnail: ${currentVideo.thumbnailUrl}")
                rememberForWidget(currentVideo)

                _playerState.update {
                    it.copy(
                        isPlaying = true,
                        currentVideo = currentVideo,
                    )
                }

                Log.i(TAG, "========================================")
                Log.i(TAG, "play() completed successfully")
                Log.i(TAG, "========================================")
            }
        } catch (e: Exception) {
            Log.e(TAG, "========================================")
            Log.e(TAG, "Failed to play video: $videoId", e)
            Log.e(TAG, "========================================")
            _playerState.update { it.copy(isLoading = false, error = e.message ?: "Failed to play video") }
        }
    }

    private suspend fun resolveWithDetails(
        contentUrl: String,
        resumePositionMs: Long = 0,
    ): ResolutionResult =
        try {
            Log.i(TAG, "Resolving MediaSource + details for content URL: $contentUrl")
            Log.i(TAG, "urlResolver is null: ${urlResolver == null}")
            val resolver = urlResolver
            if (resolver != null) {
                Log.i(TAG, "Calling resolver.resolve()...")
                val resolution = resolver.resolve(contentUrl, resumePositionMs)
                Log.i(TAG, "Resolved MediaSource: ${resolution.mediaSource?.javaClass?.simpleName}")
                Log.i(TAG, "Video details available: ${resolution.videoDetails != null}")
                if (resolution.videoDetails != null) {
                    Log.i(TAG, "VideoDetails title: ${resolution.videoDetails.title}")
                }
                resolution
            } else {
                Log.w(TAG, "WARNING: VideoUrlResolver not provided, creating MediaSource from URL")
                ResolutionResult(createMediaSourceFromUrl(contentUrl), null)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resolve, creating from URL: $contentUrl", e)
            ResolutionResult(createMediaSourceFromUrl(contentUrl), null)
        }

    private fun isStreamingUrl(url: String): Boolean =
        url.contains(".mpd") || url.contains(".m3u8") || url.contains("dash") || url.contains("hls")

    /**
     * Map VideoDetails to ContentItem for display in the player UI.
     */
    private fun mapVideoDetailsToContentItem(details: VideoDetails): ContentItem =
        ContentItem(
            id = details.id,
            url = details.url,
            title = details.title,
            author =
                details.authorName?.let {
                    Author(
                        id = details.id,
                        name = it,
                        url = details.authorUrl,
                        thumbnailUrl = details.authorThumbnailUrl,
                        subscriberCount = details.authorSubscriberCount,
                    )
                },
            thumbnailUrl = details.thumbnailUrl,
            contentType =
                if (details.isLive) com.tsutsen.platformplayer.core.model.ContentType.LIVE
                else com.tsutsen.platformplayer.core.model.ContentType.VIDEO,
            publishedAt = details.publishedAtMs,
            durationMs = details.durationMs,
            viewCount = details.viewCount,
            description = details.description,
            likeCount = details.likeCount,
            dislikeCount = details.dislikeCount,
            sourceIconUrl = details.sourceIconUrl,
        )

    private fun createHttpDataSourceFactory(): DefaultHttpDataSource.Factory =
        DefaultHttpDataSource
            .Factory()
            .setUserAgent("Bluejay/1.0")
            .setAllowCrossProtocolRedirects(true)

    private fun createMediaSourceFromUrl(url: String): MediaSource {
        Log.i(TAG, "createMediaSourceFromUrl() called with URL: $url")
        Log.i(TAG, "URL contains .mpd: ${url.contains(".mpd")}")
        Log.i(TAG, "URL contains .m3u8: ${url.contains(".m3u8")}")
        Log.i(TAG, "URL contains 'dash': ${url.contains("dash")}")
        Log.i(TAG, "URL contains 'hls': ${url.contains("hls")}")

        val httpDataSourceFactory = createHttpDataSourceFactory()

        return when {
            url.contains(".mpd") || url.contains("dash") -> {
                Log.i(TAG, "Creating DASH MediaSource for URL: $url")
                DashMediaSource
                    .Factory(httpDataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.parse(url)))
            }

            url.contains(".m3u8") || url.contains("hls") -> {
                Log.i(TAG, "Creating HLS MediaSource for URL: $url")
                HlsMediaSource
                    .Factory(httpDataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.parse(url)))
            }

            else -> {
                // Check if this is a progressive streaming URL that needs DASH conversion
                Log.i(TAG, "Checking if URL is progressive streaming...")
                // For now, try progressive media source
                Log.i(TAG, "Creating Progressive MediaSource for URL: $url")
                ProgressiveMediaSource
                    .Factory(httpDataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.parse(url)))
            }
        }
    }

    @Volatile private var pausedAtMs = 0L

    override suspend fun pause() {
        pausedAtMs = System.currentTimeMillis()
        if (_playerState.value.isCasting) {
            castingRepository?.pause()
            _playerState.update { it.copy(isPlaying = false) }
            return
        }
        withContext(Dispatchers.Main) {
            _exoPlayer?.playWhenReady = false
        }
        _playerState.update { it.copy(isPlaying = false) }
    }

    override suspend fun resume() {
        if (_playerState.value.isCasting) {
            castingRepository?.resume()
            _playerState.update { it.copy(isPlaying = true) }
            return
        }
        val rewind = (settingsRepository?.preferences?.value?.resumeRewindSeconds ?: 0) * 1000L
        val longPause = pausedAtMs > 0 && System.currentTimeMillis() - pausedAtMs > 120_000L
        pausedAtMs = 0L
        withContext(Dispatchers.Main) {
            val p = _exoPlayer
            if (p != null && rewind > 0 && longPause && !p.isCurrentMediaItemLive) {
                p.seekTo((p.currentPosition - rewind).coerceAtLeast(0L))
            }
            p?.playWhenReady = true
        }
        _playerState.update { it.copy(isPlaying = true) }
    }

    override suspend fun seekTo(positionMs: Long) {
        if (_playerState.value.isCasting) {
            castingRepository?.seekTo(positionMs)
            return
        }
        withContext(Dispatchers.Main) {
            _exoPlayer?.seekTo(positionMs)
        }
        // Don't update currentPositionMs here - let the position ticker handle it
        // This ensures the UI always shows the actual player position
    }

    override fun setLoopMode(mode: Int) {
        _loopMode.value = mode
        // ExoPlayer's API is thread-safe; no dispatch needed.
        _exoPlayer?.let { player ->
            if (mode == PlayerRepository.LOOP_INFINITE) {
                loopOnceArmed = false
                player.repeatMode = Player.REPEAT_MODE_ONE
            } else {
                loopOnceArmed = mode == PlayerRepository.LOOP_ONCE
                player.repeatMode = Player.REPEAT_MODE_OFF
            }
        }
    }

    /**
     * One volume only: the device's media volume (the same one the Thor's
     * hardware keys, the gestures and the second-screen slider move). The
     * ExoPlayer's own volume stays at 1, so the in-app level can never drift
     * from the level on the device.
     */
    override suspend fun setVolume(volume: Float) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
            am.setStreamVolume(
                android.media.AudioManager.STREAM_MUSIC,
                (volume.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max),
                0,
            )
        }
        syncSystemVolume()
        ensureVolumeSync()
    }

    private var volumeObserver: android.database.ContentObserver? = null

    private fun readSystemVolume(): Float? =
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
            if (max > 0) am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat() / max else null
        }.getOrNull()

    /** Copies the device volume into the player state (hardware keys included). */
    private fun syncSystemVolume() {
        val v = readSystemVolume() ?: return
        _playerState.update { if (it.volume == v) it else it.copy(volume = v) }
    }

    /** Follows volume changes made with the hardware keys or the system panel. */
    private fun ensureVolumeSync() {
        if (volumeObserver != null) return
        runCatching {
            val observer =
                object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        syncSystemVolume()
                    }
                }
            context.contentResolver.registerContentObserver(android.provider.Settings.System.CONTENT_URI, true, observer)
            volumeObserver = observer
        }
        syncSystemVolume()
    }

    override suspend fun setBrightness(brightness: Float) {
        // Brightness is controlled by the activity/window, not ExoPlayer directly
        _playerState.update { it.copy(brightness = brightness) }
    }

    override suspend fun setPlaybackSpeed(speed: Float) {
        if (_playerState.value.isCasting) {
            val supported = castingRepository?.setSpeed(speed) ?: true
            if (supported) {
                _playerState.update { it.copy(playbackSpeed = speed) }
            }
            return
        }
        withContext(Dispatchers.Main) {
            _exoPlayer?.playbackParameters = _exoPlayer?.playbackParameters?.withSpeed(speed)
                ?: androidx.media3.common.PlaybackParameters(speed)
        }
        _playerState.update { it.copy(playbackSpeed = speed) }
        speedFromStore = false
        val video = _playerState.value.currentVideo
        VideoSpeedStore.put(context, video?.url, speed)
        ChannelSpeedStore.put(context, channelSpeedKey(video), speed)
    }

    @Volatile private var speedFromStore = false

    private var introArmed = false

    /** Keeps the last video for the home screen widget and asks it to redraw. */
    private fun rememberForWidget(video: ContentItem) {
        if (video.title == "Loading...") return
        runCatching {
            context.getSharedPreferences("widget_continue", android.content.Context.MODE_PRIVATE)
                .edit()
                .putString("title", video.title)
                .putString("author", video.author?.name ?: "")
                .apply()
            val component = ComponentName(context, "com.tsutsen.platformplayer.widget.ContinueWidget")
            val manager = android.appwidget.AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                context.sendBroadcast(
                    Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                        .setComponent(component)
                        .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
                )
            }
        }
    }

    private var loudnessEnhancer: android.media.audiofx.LoudnessEnhancer? = null
    private var limiterEffect: android.media.audiofx.AudioEffect? = null

    /** Even volume: a small boost plus a limiter so loud videos do not clip. Effect depends on the video. */
    private fun applyVolumeNormalization(sessionId: Int) {
        runCatching { loudnessEnhancer?.release() }
        runCatching { limiterEffect?.release() }
        loudnessEnhancer = null
        limiterEffect = null
        if (!com.tsutsen.platformplayer.core.data.util.TwinjayFlags.normalizeVolume || sessionId <= 0) return
        runCatching {
            loudnessEnhancer =
                android.media.audiofx.LoudnessEnhancer(sessionId).apply {
                    setTargetGain(400)
                    enabled = true
                }
        }
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            runCatching {
                val config =
                    android.media.audiofx.DynamicsProcessing.Config.Builder(
                        android.media.audiofx.DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                        2, false, 0, false, 0, false, 0, true,
                    ).build()
                val dp = android.media.audiofx.DynamicsProcessing(0, sessionId, config)
                for (ch in 0..1) {
                    dp.setLimiterByChannelIndex(
                        ch,
                        android.media.audiofx.DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -2f, 0f),
                    )
                }
                dp.enabled = true
                limiterEffect = dp
            }
        }
    }

    private fun channelSpeedKey(video: ContentItem?): String? = video?.author?.url ?: video?.author?.id

    override suspend fun setVideoQuality(quality: String) {
        // Unmuxed streams: a resolution is a URL swap, not an ABR band.
        if (currentVideoStreams.isNotEmpty()) {
            val height = quality.removeSuffix("p").toIntOrNull()
            val option =
                if (height == null) currentVideoStreams.firstOrNull() // "Auto" = best
                else currentVideoStreams.firstOrNull { it.height == height }
            selectedQuality = quality
            _playerState.update { it.copy(selectedQuality = quality) }
            if (option != null && option.url != currentVideoStreamUrl) {
                rebuildUnmuxedSource(videoUrl = option.url)
            }
            return
        }
        selectedQuality = quality
        applyTrackSelectionParameters()
        _playerState.update { it.copy(selectedQuality = quality) }
    }

    override suspend fun setSubtitle(selection: String) {
        if (selection != "Off" && selection != "Auto") {
            lastExplicitSubtitle = selection
        }
        selectedSubtitle = selection
        ChannelTrackStore.put(context, channelSpeedKey(_playerState.value.currentVideo), "sub", selection)
        applyTrackSelectionParameters()
        _playerState.update { it.copy(selectedSubtitle = selection) }
        applySubtitleSource()
    }

    override suspend fun setAudioTrack(selection: String) {
        ChannelTrackStore.put(context, channelSpeedKey(_playerState.value.currentVideo), "audio", selection)
        // Unmuxed streams: the track list came from the resolver, so a
        // selection swaps the audio URL and rebuilds the merged source.
        val track = currentAudioTracks.firstOrNull { it.label == selection }
        if (track != null) {
            if (selection != _playerState.value.selectedAudioTrack) {
                preferredAudioTrack = selection
                rebuildUnmuxedSource(audioLabel = selection)
            }
            return
        }
        preferredAudioTrack = selection
        applyTrackSelectionParameters()
    }

    /**
     * Rebuilds the player's merged media source around the given video
     * URL / audio track (defaults: whatever is currently loaded), keeping
     * the current position. Unmuxed streams only — progressive files have
     * no in-stream track selection.
     */
    private suspend fun rebuildUnmuxedSource(
        videoUrl: String? = null,
        audioLabel: String? = null,
    ) {
        val swapped =
            withContext(Dispatchers.Main) {
                val player = _exoPlayer ?: return@withContext null
                val vUrl = videoUrl ?: currentVideoStreamUrl ?: return@withContext null
                val audio =
                    audioLabel?.let { label -> currentAudioTracks.firstOrNull { it.label == label } }
                        ?: currentAudioTracks.firstOrNull() ?: return@withContext null
                val positionBefore = player.currentPosition
                val wasReady = player.playWhenReady
                val videoSource =
                    ProgressiveMediaSource
                        .Factory(createHttpDataSourceFactory())
                        .createMediaSource(MediaItem.fromUri(Uri.parse(vUrl)))
                val audioSource =
                    ProgressiveMediaSource
                        .Factory(createHttpDataSourceFactory())
                        .createMediaSource(MediaItem.fromUri(Uri.parse(audio.url)))
                val base = MergingMediaSource(true, videoSource, audioSource)
                // Subtitle toggles rebuild from the primary source — point it
                // at the new merge so the choices survive.
                currentPrimarySource = base
                val subtitleSource = buildSubtitleMediaSource()
                player.setMediaSource(
                    if (subtitleSource != null) MergingMediaSource(true, base, subtitleSource)
                    else base,
                )
                player.prepare()
                player.playWhenReady = wasReady
                if (positionBefore > 0) player.seekTo(positionBefore)
                vUrl to audio.label
            }
        if (swapped != null) {
            currentVideoStreamUrl = swapped.first
            _playerState.update { it.copy(selectedAudioTrack = swapped.second) }
        }
    }

    override suspend fun toggleSubtitles() {
        val current = selectedSubtitle
        if (current != "Off" && current != "Auto") {
            setSubtitle("Off")
            return
        }
        val target = lastExplicitSubtitle ?: currentSubtitles.firstOrNull()?.name
        if (target != null) setSubtitle(target)
    }

    /**
     * Rebuilds the player's media source with (or without) the subtitle
     * source matching [selectedSubtitle], keeping the current position.
     */
    private suspend fun applySubtitleSource() {
        withContext(Dispatchers.Main) {
            val player = _exoPlayer ?: return@withContext
            val primary = currentPrimarySource ?: return@withContext
            val positionBefore = player.currentPosition
            val wasReady = player.playWhenReady
            val subtitleSource = buildSubtitleMediaSource()
            player.setMediaSource(
                if (subtitleSource != null) MergingMediaSource(true, primary, subtitleSource) else primary,
            )
            player.prepare()
            player.playWhenReady = wasReady
            if (positionBefore > 0) player.seekTo(positionBefore)
        }
    }

    /**
     * Builds a [SingleSampleMediaSource] for the currently selected
     * subtitle, or null when no subtitle is selected ("Auto"/"Off"),
     * the selection doesn't match a track of the current video, the
     * format is unsupported, or resolving the content fails.
     */
    private suspend fun buildSubtitleMediaSource(): MediaSource? {
        val subtitle = currentSubtitles.firstOrNull { it.name == selectedSubtitle } ?: return null
        val format = subtitle.format?.lowercase() ?: return null
        if (format !in SUPPORTED_SUBTITLE_FORMATS) return null
        val uri = runCatching { subtitle.contentUri() }.getOrNull() ?: return null
        return SingleSampleMediaSource
            .Factory(DefaultDataSource.Factory(context, createHttpDataSourceFactory()))
            .createMediaSource(
                MediaItem.SubtitleConfiguration
                    .Builder(uri)
                    .setMimeType(subtitle.format)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build(),
                C.TIME_UNSET,
            )
    }

    /**
     * Rebuilds the player's track selection parameters from the user's
     * quality/subtitle preferences.
     *
     * Quality: "NNNp" caps the maximum video height (media3 picks the
     * highest track at or below it); "Auto" clears the cap.
     * Subtitles: "Off" ignores all text tracks, a language code prefers
     * that language, "Auto" leaves selection to the default heuristics.
     */
    private fun applyTrackSelectionParameters() {
        val player = _exoPlayer ?: return
        val builder = TrackSelectionParameters.Builder()
        builder.setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
        val height = selectedQuality.removeSuffix("p").toIntOrNull()
        if (height != null && height > 0) {
            // Constrain a narrow band around the selected height so the exact
            // quality is forced. A max-only cap would leave lower tracks
            // "acceptable" and SABR's sticky ABR would keep the current (lower)
            // format instead of stepping up. "NNNp" => [NNN-10, NNN+10]; Auto => unconstrained.
            //
            // maxWidth MUST be a real large value (9999), not -1: media3's
            // isWithinMaxConstraints checks `format.width <= maxVideoWidth`, so -1 makes
            // EVERY video track fail the max constraint. Combined with the in-band high-res
            // track being ineligible, that sends media3 down the "outside min & max ->
            // prefer lower quality" path and it collapses to 144p. Grayjay uses 9999.
            builder.setMinVideoSize(0, height - 10)
            builder.setMaxVideoSize(9999, height + 10)
        } else if (settingsRepository?.preferences?.value?.batterySaver == true &&
            com.tsutsen.platformplayer.core.data.power.BatterySaver.isLow(context)
        ) {
            // Battery saver: "Auto" never goes above 720p on a low battery.
            builder.setMaxVideoSize(9999, com.tsutsen.platformplayer.core.data.power.BatterySaver.MAX_HEIGHT)
        }
        when (selectedSubtitle) {
            "Off" -> {
                builder.setIgnoredTextSelectionFlags(
                    C.SELECTION_FLAG_AUTOSELECT or C.SELECTION_FLAG_FORCED or C.SELECTION_FLAG_DEFAULT,
                )
            }

            "Auto" -> {
                Unit
            }

            else -> {
                builder.setPreferredTextLanguages(selectedSubtitle)
            }
        }
        // Audio: select by language when the track carries one, by label
        // otherwise. ponytail: two tracks sharing a language resolve to the
        // first one — per-track group/track forcing (removed from the
        // Player API in media3 1.9) if that ever matters.
        preferredAudioTrack?.let { label ->
            val track = _playerState.value.audioTracks.firstOrNull { it.label == label }
            if (track != null) {
                val language = track.language
                if (language != null) {
                    builder.setPreferredAudioLanguages(language)
                } else {
                    builder.setPreferredAudioLabels(track.label)
                }
            }
        }
        player.setTrackSelectionParameters(builder.build())
    }

    override suspend fun toggleFullscreen() {
        _playerState.update { currentState ->
            if (currentState.isFullscreen) {
                // Exit fullscreen
                currentState.copy(isFullscreen = false, isMinimized = false)
            } else {
                // Enter fullscreen (exit mini mode if active)
                currentState.copy(isFullscreen = true, isMinimized = false)
            }
        }
    }

    override suspend fun minimize() {
        _playerState.update { it.copy(isMinimized = true, isFullscreen = false) }
    }

    override suspend fun exitFullscreen() {
        _playerState.update { it.copy(isFullscreen = false) }
    }

    override suspend fun exitMiniPlayer() {
        _playerState.update { it.copy(isMinimized = false, isFullscreen = false) }
    }

    override fun setVideoExtras(
        comments: List<CommentItem>,
        recommendations: List<Card>,
    ) {
        _playerState.update { it.copy(comments = comments, recommendations = recommendations) }
    }

    override suspend fun close() {
        // Invalidate any in-flight play() so it cannot resurrect the player
        // after its resolution completes (close-during-load).
        playGeneration.incrementAndGet()
        // Leaving the player stops the cast session — the receiver keeps
        // playing only while the player is on screen.
        if (_playerState.value.isCasting) {
            castingRepository?.disconnect()
        }
        castTrackingJob?.cancel()
        castTrackingJob = null
        positionTickerJob?.cancel()
        positionTickerJob = null
        mediaController?.release()
        mediaController = null
        context.stopService(Intent(context, PlayerService::class.java))
        _exoPlayer?.release()
        _exoPlayer = null
        currentPrimarySource = null
        currentSubtitles = emptyList()
        _playerState.update {
            PlayerState(
                isPlaying = false,
                isMinimized = false,
                isFullscreen = false,
                currentVideo = null,
                currentPositionMs = 0L,
                durationMs = 0L,
                volume = 1f,
                brightness = 1f,
                playbackSpeed = 1f,
            )
        }
    }

    private companion object {
        // Formats ExoPlayer's text renderer can display (mirrors Grayjay).
        val SUPPORTED_SUBTITLE_FORMATS = setOf("text/vtt", "application/x-subrip")

        // How many recommendations to resolve ahead of a tap.
        const val PREFETCH_RECOMMENDATIONS = 2
    }
}

/**
 * Small thread-safe LRU cache keyed by video URL.
 */
private class ExtrasCache<V>(
    private val capacity: Int = 50,
) {
    private val map = LinkedHashMap<String, V>(16, 0.75f, true)

    @Synchronized
    fun get(key: String): V? = map[key]

    @Synchronized
    fun put(
        key: String,
        value: V,
    ) {
        map[key] = value
        while (map.size > capacity) {
            val eldest = map.keys.first()
            map.remove(eldest)
        }
    }
}
