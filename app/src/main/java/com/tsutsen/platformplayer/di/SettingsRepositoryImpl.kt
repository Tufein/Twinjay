package com.tsutsen.platformplayer.di

import com.tsutsen.platformplayer.Settings
import com.tsutsen.platformplayer.core.data.repository.SettingsRepository
import com.tsutsen.platformplayer.core.datastore.model.AppPreferences
import com.tsutsen.platformplayer.core.datastore.model.AppearancePreferences
import com.tsutsen.platformplayer.core.datastore.model.ControllerPreferences
import com.tsutsen.platformplayer.core.datastore.model.CustomTheme
import com.tsutsen.platformplayer.core.datastore.model.PlayerGesturePreferences
import com.tsutsen.platformplayer.core.datastore.model.PlayerGestureSlotSet
import com.tsutsen.platformplayer.core.datastore.model.PlaybackPreferences
import com.tsutsen.platformplayer.core.datastore.model.SubtitlePreferences
import com.tsutsen.platformplayer.core.datastore.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SettingsRepository backed by the legacy [Settings] singleton (single source
 * of truth — 21 reader files read it directly, no migration). Each setter is
 * field access + [Settings.save], then a re-emit so the UI updates live.
 */
@Singleton
class SettingsRepositoryImpl
    @Inject
    constructor() : SettingsRepository {
        private val _preferences = MutableStateFlow(fromSettings())
        override val preferences: StateFlow<AppPreferences> = _preferences.asStateFlow()

        private fun fromSettings(): AppPreferences {
            val s = Settings.instance
            com.tsutsen.platformplayer.core.data.power.BatterySaver.lowPercent = s.batterySaverPercent
            com.tsutsen.platformplayer.core.data.util.TwinjayFlags.upNext = s.rearUpNext
            com.tsutsen.platformplayer.core.data.util.TwinjayFlags.normalizeVolume = s.normalizeVolume
            return AppPreferences(
                appearance =
                    AppearancePreferences(
                        themeMode =
                            runCatching { ThemeMode.valueOf(s.appearance.themeMode) }
                                .getOrDefault(ThemeMode.AUTO),
                        dynamicColor = s.appearance.dynamicColor,
                        uiRounding = s.appearance.uiRounding,
                        fontSizeScale = s.appearance.fontScalePercent / 100f,
                        pureBlack = s.appearance.pureBlack,
                        customThemes = s.appearance.customThemes,
                        activeThemeId = s.appearance.activeThemeId,
                    ),
                playback = PlaybackPreferences(autoPlay = s.playback.autoplay),
                subtitle =
                    SubtitlePreferences(
                        font = s.playback.subtitleFont,
                        size = s.playback.subtitleFontSize,
                        bottomPadding = s.playback.subtitleBottomPadding,
                        outline = s.playback.subtitleOutline,
                    ),
                defaultPlaybackSpeed = s.playback.defaultPlaybackSpeed,
                defaultSpeedup = s.playback.defaultSpeedup,
                speedupSensitivity = s.playback.speedupSensitivity,
                jumpStepSeconds = s.playback.jumpStepSeconds,
                controller =
                    ControllerPreferences(
                        enabled = s.controller.enabled,
                        mappings = s.controller.mappings,
                        seekBackSeconds = s.controller.seekBackSeconds,
                        seekForwardSeconds = s.controller.seekForwardSeconds,
                        chapterSkip = s.controller.chapterSkip,
                    ),
                playerGestures=
                    PlayerGesturePreferences(
                        fullscreen =
                            PlayerGestureSlotSet(
                                top = s.playerGestures.fullscreen.top,
                                bottomLeft = s.playerGestures.fullscreen.bottomLeft,
                                bottomCenter = s.playerGestures.fullscreen.bottomCenter,
                                bottomRight = s.playerGestures.fullscreen.bottomRight,
                            ),
                        normal =
                            PlayerGestureSlotSet(
                                top = s.playerGestures.normal.top,
                                bottomLeft = s.playerGestures.normal.bottomLeft,
                                bottomCenter = s.playerGestures.normal.bottomCenter,
                                bottomRight = s.playerGestures.normal.bottomRight,
                            ),
                    ),
                defaultVideoResolution = s.content.defaultVideoResolution,
                defaultDownloadResolution = s.content.defaultDownloadResolution,
                enableDeveloperOptions = s.advancedSettings,
                dualScreen = s.dualScreen,
                dualScreenPages = s.dualScreenPages,
                dualScreenVideoTabs = s.dualScreenVideoTabs,
                dualScreenVideoTabOrder = s.dualScreenVideoTabOrder,
                dualScreenPageOrder = s.dualScreenPageOrder,
                dualScreenTopCreatorsScope = s.dualScreenTopCreatorsScope,
                dualScreenDashPageOrder = s.dualScreenDashPageOrder,
                dualScreenFeedSources = s.dualScreenFeedSources,
                dualScreenSleepWhilePlaying = s.dualScreenSleepWhilePlaying,
                dualScreenSleepSeconds = s.dualScreenSleepSeconds,
                dualScreenSleepLevel = s.dualScreenSleepLevel,
                dualScreenLook = s.dualScreenLook,
                sponsorBlock = s.sponsorBlock,
                sponsorCategories = s.sponsorCategories,
                autoDownload = s.autoDownload,
                hiddenWords = s.hiddenWords,
                downloadOnlyCharging = s.downloadOnlyCharging,
                offlineMode = s.offlineMode,
                autoPresetByNetwork = s.autoPresetByNetwork,
                bigSleepClock = s.bigSleepClock,
                rearChannelInfo = s.rearChannelInfo,
                rearSwipeNav = s.rearSwipeNav,
                rearSubtitles = s.rearSubtitles,
                rearCouchMode = s.rearCouchMode,
                rearUpNext = s.rearUpNext,
                rearRecentChannels = s.rearRecentChannels,
                blankMainOnAudio = s.blankMainOnAudio,
                normalizeVolume = s.normalizeVolume,
                subtitleBackground = s.subtitleBackground,
                subtitleYellow = s.subtitleYellow,
                dailyGoalMinutes = s.dailyGoalMinutes,
                downloadCleanupDays = s.downloadCleanupDays,
                downloadFromHour = s.downloadFromHour,
                gestureSensitivity = s.gestureSensitivity,
                resumeRewindSeconds = s.resumeRewindSeconds,
                nightFromHour = s.nightFromHour,
                nightToHour = s.nightToHour,
                skipSilence = s.skipSilence,
                batterySaverPercent = s.batterySaverPercent,
                storageLimitGb = s.storageLimitGb,
                downloadToHour = s.downloadToHour,
                downloadShortestFirst = s.downloadShortestFirst,
                batterySaver = s.batterySaver,
                dualScreenLibrarySlots = s.dualScreenLibrarySlots,
                librarySectionOrder = s.librarySectionOrder,
                librarySectionsEnabled = s.librarySectionsEnabled,
                gridColumns = s.feed.gridColumns,
                homeHiddenSources = s.feed.hiddenSources,
                searchHistory = s.search.history,
                gettingStartedCompleted = s.gettingStartedCompleted,
                homeLoginPromptsDismissed = s.feed.loginPromptsDismissed,
                showRecommendedVideos = s.content.showRecommendedVideos,
                showComments = s.content.showComments,
                autoUpdatePlugins = s.plugins.autoUpdatePlugins,
            )
        }

        private fun emit() {
            _preferences.value = fromSettings()
        }

        override suspend fun updateAppearance(prefs: AppearancePreferences) {
            val s = Settings.instance
            s.appearance.themeMode = prefs.themeMode.name
            s.appearance.dynamicColor = prefs.dynamicColor
            s.appearance.uiRounding = prefs.uiRounding
            s.save()
            emit()
        }

        override suspend fun updatePlayback(prefs: PlaybackPreferences) {
            val s = Settings.instance
            s.playback.autoplay = prefs.autoPlay
            s.save()
            emit()
        }

        override suspend fun updateGeneral(
            key: String,
            value: Any,
        ) {
            val s = Settings.instance
            when (key) {
                "enableDeveloperOptions" -> s.advancedSettings = value as Boolean
                "dualScreen" -> s.dualScreen = value as Boolean
                "dualScreenSleepWhilePlaying" -> s.dualScreenSleepWhilePlaying = value as Boolean
                "dualScreenSleepSeconds" -> s.dualScreenSleepSeconds = (value as Number).toInt()
                "dualScreenSleepLevel" -> s.dualScreenSleepLevel = (value as Number).toInt()
                "dualScreenLook" -> s.dualScreenLook = value as String
                "fontScalePercent" -> s.appearance.fontScalePercent = (value as Number).toInt()
                "pureBlack" -> s.appearance.pureBlack = value as Boolean
                "sponsorBlock" -> s.sponsorBlock = value as Boolean
                "sponsorCategories" -> s.sponsorCategories = value as String
                "autoDownload" -> s.autoDownload = value as Boolean
                "hiddenWords" -> s.hiddenWords = value as String
                "downloadOnlyCharging" -> s.downloadOnlyCharging = value as Boolean
                "offlineMode" -> s.offlineMode = value as Boolean
                "autoPresetByNetwork" -> s.autoPresetByNetwork = value as Boolean
                "bigSleepClock" -> s.bigSleepClock = value as Boolean
                "rearChannelInfo" -> s.rearChannelInfo = value as Boolean
                "rearSwipeNav" -> s.rearSwipeNav = value as Boolean
                "rearSubtitles" -> s.rearSubtitles = value as Boolean
                "rearCouchMode" -> s.rearCouchMode = value as Boolean
                "rearUpNext" -> s.rearUpNext = value as Boolean
                "rearRecentChannels" -> s.rearRecentChannels = value as Boolean
                "blankMainOnAudio" -> s.blankMainOnAudio = value as Boolean
                "normalizeVolume" -> s.normalizeVolume = value as Boolean
                "subtitleBackground" -> s.subtitleBackground = value as Boolean
                "subtitleYellow" -> s.subtitleYellow = value as Boolean
                "dailyGoalMinutes" -> s.dailyGoalMinutes = (value as Number).toInt()
                "downloadCleanupDays" -> s.downloadCleanupDays = (value as Number).toInt()
                "nightFromHour" -> s.nightFromHour = (value as Number).toInt()
                "nightToHour" -> s.nightToHour = (value as Number).toInt()
                "resumeRewindSeconds" -> s.resumeRewindSeconds = (value as Number).toInt()
                "skipSilence" -> s.skipSilence = value as Boolean
                "batterySaverPercent" -> s.batterySaverPercent = (value as Number).toInt()
                "storageLimitGb" -> s.storageLimitGb = (value as Number).toInt()
                "gestureSensitivity" -> s.gestureSensitivity = (value as Number).toFloat()
                "downloadFromHour" -> s.downloadFromHour = (value as Number).toInt()
                "downloadToHour" -> s.downloadToHour = (value as Number).toInt()
                "downloadShortestFirst" -> s.downloadShortestFirst = value as Boolean
                "batterySaver" -> s.batterySaver = value as Boolean
                "dynamicColor" -> s.appearance.dynamicColor = value as Boolean
                "uiRounding" -> s.appearance.uiRounding = (value as Number).toInt()
                "gridColumns" -> s.feed.gridColumns = value as Int
                "homeHiddenSources" -> s.feed.hiddenSources = value as List<String>
                "homeLoginPromptsDismissed" -> s.feed.loginPromptsDismissed = value as List<String>
                "gettingStartedCompleted" -> s.gettingStartedCompleted = value as Boolean
                "searchHistory" -> s.search.history = value as List<String>
                "showRecommendedVideos" -> s.content.showRecommendedVideos = value as Boolean
                "showComments" -> s.content.showComments = value as Boolean
                "autoUpdatePlugins" -> s.plugins.autoUpdatePlugins = value as Boolean
                "subtitleFont" -> s.playback.subtitleFont = value as String
                "subtitleFontSize" -> s.playback.subtitleFontSize = (value as Number).toInt()
                "subtitleBottomPadding" -> s.playback.subtitleBottomPadding = (value as Number).toInt()
                "subtitleOutline" -> s.playback.subtitleOutline = (value as Number).toInt()
                "defaultPlaybackSpeed" -> s.playback.defaultPlaybackSpeed = value as Float
                "defaultSpeedup" -> s.playback.defaultSpeedup = value as Float
                "speedupSensitivity" -> s.playback.speedupSensitivity = value as Float
                "jumpStepSeconds" -> s.playback.jumpStepSeconds = (value as Number).toInt()
                "defaultVideoResolution" -> s.content.defaultVideoResolution = value as String
                "defaultDownloadResolution" -> s.content.defaultDownloadResolution = value as String
                else -> return
            }
            s.save()
            emit()
        }

        override suspend fun updateDualScreenPages(pages: List<String>) {
            val s = Settings.instance
            s.dualScreenPages = pages
            s.save()
            emit()
        }

        override suspend fun updateDualScreenVideoTabs(tabs: List<String>) {
            val s = Settings.instance
            s.dualScreenVideoTabs = tabs
            s.save()
            emit()
        }

        override suspend fun updateDualScreenLibrarySlots(slots: List<String>) {
            val s = Settings.instance
            s.dualScreenLibrarySlots = slots
            s.save()
            emit()
        }

        override suspend fun updateDualScreenVideoTabOrder(order: List<String>) {
            val s = Settings.instance
            s.dualScreenVideoTabOrder = order
            s.save()
            emit()
        }

        override suspend fun updateDualScreenPageOrder(order: List<String>) {
            val s = Settings.instance
            s.dualScreenPageOrder = order
            s.save()
            emit()
        }

        override suspend fun updateDualScreenTopCreatorsScope(scope: String) {
            val s = Settings.instance
            s.dualScreenTopCreatorsScope = scope
            s.save()
            emit()
        }

        override suspend fun updateDualScreenDashPageOrder(order: List<String>) {
            val s = Settings.instance
            s.dualScreenDashPageOrder = order
            s.save()
            emit()
        }

        override suspend fun updatePlayerGestures(
            fullscreen: PlayerGestureSlotSet,
            normal: PlayerGestureSlotSet,
        ) {
            val s = Settings.instance
            s.playerGestures =
                Settings.PlayerGesturePreferences(
                    fullscreen =
                        Settings.PlayerGestureSlotSet(
                            top = fullscreen.top,
                            bottomLeft = fullscreen.bottomLeft,
                            bottomCenter = fullscreen.bottomCenter,
                            bottomRight = fullscreen.bottomRight,
                        ),
                    normal =
                        Settings.PlayerGestureSlotSet(
                            top = normal.top,
                            bottomLeft = normal.bottomLeft,
                            bottomCenter = normal.bottomCenter,
                            bottomRight = normal.bottomRight,
                        ),
                )
            s.save()
            emit()
        }

        override suspend fun updateControllerSettings(prefs: ControllerPreferences) {
            val s = Settings.instance
            s.controller.enabled = prefs.enabled
            s.controller.mappings = prefs.mappings
            s.controller.seekBackSeconds = prefs.seekBackSeconds
            s.controller.seekForwardSeconds = prefs.seekForwardSeconds
            s.controller.chapterSkip = prefs.chapterSkip
            s.save()
            emit()
        }

        override suspend fun saveCustomTheme(theme: CustomTheme) {
        val s = Settings.instance
        s.appearance.customThemes = s.appearance.customThemes.filter { it.id != theme.id } + theme
        s.save()
        emit()
    }

    override suspend fun deleteCustomTheme(id: String) {
        val s = Settings.instance
        s.appearance.customThemes = s.appearance.customThemes.filterNot { it.id == id }
        if (s.appearance.activeThemeId == id) s.appearance.activeThemeId = null
        s.save()
        emit()
    }

    override suspend fun setActiveThemeId(id: String?) {
        val s = Settings.instance
        s.appearance.activeThemeId = id
        s.save()
        emit()
    }

    override suspend fun updateDualScreenFeedSources(ids: List<String>) {
            val s = Settings.instance
            s.dualScreenFeedSources = ids
            s.save()
            emit()
        }

        override suspend fun updateLibrarySectionOrder(order: List<String>) {
            val s = Settings.instance
            s.librarySectionOrder = order
            s.save()
            emit()
        }

        override suspend fun updateLibrarySectionsEnabled(ids: List<String>) {
            val s = Settings.instance
            s.librarySectionsEnabled = ids
            s.save()
            emit()
        }

        override fun exportSettingsText(): String = "TWINJAY-SETTINGS-1\n" + Settings.instance.encode()

        override fun exportSettingsCompressed(): String {
            val bytes = Settings.instance.encode().toByteArray(Charsets.UTF_8)
            val out = java.io.ByteArrayOutputStream()
            java.util.zip.GZIPOutputStream(out).use { it.write(bytes) }
            return "TWINJAY-SETTINGS-Z1:" + android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
        }

        override suspend fun importSettingsText(text: String): Boolean {
            val trimmed = text.trim()
            val json =
                when {
                    trimmed.startsWith("TWINJAY-SETTINGS-Z1:") ->
                        runCatching {
                            val raw = android.util.Base64.decode(trimmed.removePrefix("TWINJAY-SETTINGS-Z1:"), android.util.Base64.NO_WRAP)
                            java.util.zip.GZIPInputStream(raw.inputStream()).use { String(it.readBytes(), Charsets.UTF_8) }
                        }.getOrNull() ?: return false
                    trimmed.startsWith("TWINJAY-SETTINGS-1") -> trimmed.removePrefix("TWINJAY-SETTINGS-1").trim()
                    else -> return false
                }
            val before = Settings.instance
            Settings.replace(json)
            if (Settings.instance === before) return false
            Settings.instance.save()
            emit()
            return true
        }

        override suspend fun resetToDefaults() {
            val s = Settings.instance
            s.appearance.themeMode = "AUTO"
            s.appearance.dynamicColor = true
            s.appearance.uiRounding = 100
            s.advancedSettings = false
            s.dualScreen = false
            s.dualScreenPages = listOf("video", "library", "home")
            s.dualScreenVideoTabs =
                listOf("info", "controls", "comments", "chapters", "recommended", "queue")
            s.dualScreenVideoTabOrder =
                listOf("info", "controls", "comments", "chapters", "recommended", "queue")
            s.dualScreenPageOrder = listOf("controls", "video", "tabs")
            s.dualScreenTopCreatorsScope = "week"
            s.dualScreenDashPageOrder = listOf("stats", "top_creators", "continue")
            s.dualScreenFeedSources = emptyList()
            s.dualScreenSleepWhilePlaying = false
            s.dualScreenSleepSeconds = 20
            s.dualScreenSleepLevel = 0
            s.dualScreenLook = "same"
            s.sponsorBlock = false
            s.sponsorCategories = "sponsor,selfpromo,interaction,intro,outro"
            s.autoDownload = false
            s.hiddenWords = ""
            s.downloadOnlyCharging = false
            s.offlineMode = false
            s.autoPresetByNetwork = false
            s.bigSleepClock = false
            s.rearChannelInfo = false
            s.rearSwipeNav = false
            s.rearSubtitles = false
            s.rearCouchMode = false
            s.rearUpNext = false
            s.rearRecentChannels = false
            s.blankMainOnAudio = false
            s.normalizeVolume = false
            s.subtitleBackground = false
            s.subtitleYellow = false
            s.dailyGoalMinutes = 0
            s.downloadCleanupDays = 0
            s.downloadFromHour = 0
            s.gestureSensitivity = 1f
            s.resumeRewindSeconds = 5
            s.nightFromHour = 0
            s.nightToHour = 0
            s.skipSilence = false
            s.batterySaverPercent = 20
            s.storageLimitGb = 0
            s.downloadToHour = 0
            s.downloadShortestFirst = false
            s.batterySaver = false
            s.dualScreenLibrarySlots =
                listOf("watch_later", "liked", "favourite", "history")
            s.librarySectionOrder =
                listOf("watch_later", "liked", "disliked", "favourite", "history", "downloads", "playlists")
            s.librarySectionsEnabled =
                listOf("watch_later", "liked", "disliked", "favourite", "history", "downloads", "playlists")
            s.feed.gridColumns = 3
            s.content.showRecommendedVideos = true
            s.content.showComments = true
            s.playback.defaultPlaybackSpeed = 1f
            s.playback.defaultSpeedup = 2f
            s.playback.speedupSensitivity = 1f
            s.content.defaultVideoResolution = "1080p"
            s.content.defaultDownloadResolution = "1080p"
            s.playback.subtitleFont = "default"
            s.playback.subtitleFontSize = 16
            s.playback.subtitleBottomPadding = 20
            s.playback.subtitleOutline = 3
            s.save()
            emit()
        }
    }
