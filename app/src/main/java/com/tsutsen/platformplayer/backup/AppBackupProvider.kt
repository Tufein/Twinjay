package com.tsutsen.platformplayer.backup

import android.content.Context
import android.net.Uri
import androidx.core.app.ShareCompat
import androidx.core.content.FileProvider
import com.tsutsen.platformplayer.R
import com.tsutsen.platformplayer.Settings
import com.tsutsen.platformplayer.UIDialogs
import com.tsutsen.platformplayer.core.data.repository.PlaybackQueueRepository
import com.tsutsen.platformplayer.core.database.dao.HistoryDao
import com.tsutsen.platformplayer.core.database.dao.SavedVideoDao
import com.tsutsen.platformplayer.readBytes
import com.tsutsen.platformplayer.feature.settings.impl.BackupProvider
import com.tsutsen.platformplayer.feature.settings.impl.BackupSummary
import com.tsutsen.platformplayer.states.StateApp
import com.tsutsen.platformplayer.states.StateBackup
import com.tsutsen.platformplayer.states.StateSubscriptions
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Backup & restore" seam on top of the app's existing backup engine
 * ([StateBackup]): export writes the engine's zip via SAF, restore feeds a
 * picked zip back into the engine's import flow (which shows its own
 * selection + progress UI). [summary] computes the tile counts on demand —
 * a single IO pass, no background work.
 */
@Singleton
class AppBackupProvider
    @Inject
    constructor(
        private val savedVideoDao: SavedVideoDao,
        private val historyDao: HistoryDao,
        private val playbackQueueRepository: PlaybackQueueRepository,
    ) : BackupProvider {

    override suspend fun summary(): BackupSummary = withContext(Dispatchers.IO) {
        val subscriptions = StateSubscriptions.instance.getSubscriptions()
        val sources =
            subscriptions
                .mapNotNull { sub ->
                    runCatching {
                        Uri.parse(sub.channel.url).host?.substringAfterLast('.')
                    }.getOrNull()
                }
                .distinct()
                .size
        // The save-type lists (Watch Later, Liked, Disliked, Favourites)
        // live in Room, not in the legacy playlist stores.
        BackupSummary(
            subscriptions = subscriptions.size,
            sources = sources,
            savedVideos = savedVideoDao.countAll(),
            savedPlaylists = savedVideoDao.countTypesWithVideos(),
            customSettings = countCustomSettings(),
            sections = SECTION_COUNT,
        )
    }

    override fun exportBackup() {
        val activity = StateApp.instance.activity ?: return
        StateBackup.saveExternalBackup(activity)
    }

    override fun importBackup() {
        val activity = StateApp.instance.activity ?: return
        val context = StateApp.instance.contextOrNull ?: return
        StateApp.instance.requestFileReadAccess(activity, null, "application/zip") { doc ->
            val bytes = doc?.readBytes(context) ?: return@requestFileReadAccess
            StateBackup.importZipBytes(context, StateApp.instance.scope, bytes)
        }
    }

    override fun exportHistoryCsv() {
        val context = StateApp.instance.contextOrNull ?: return
        val activity = StateApp.instance.activity ?: return
        StateApp.instance.scope.launch(Dispatchers.IO) {
            try {
                val rows = historyDao.getAll()
                if (rows.isEmpty()) {
                    withContext(Dispatchers.Main) { UIDialogs.toast("No watch history to export") }
                    return@launch
                }
                val file = shareFile(context, "TwinJay-history-${today()}.csv", WatchHistoryCsv.build(rows))
                val uri = FileProvider.getUriForFile(context, context.resources.getString(R.string.authority), file)
                withContext(Dispatchers.Main) {
                    ShareCompat.IntentBuilder(activity)
                        .setType("text/csv")
                        .setSubject("TwinJay watch history")
                        .setStream(uri)
                        .setChooserTitle("Export watch history")
                        .startChooser()
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    UIDialogs.toast("Could not export the watch history: ${t.message}")
                }
            }
        }
    }

    override fun exportQueue() {
        val items = playbackQueueRepository.queue.value
        if (items.isEmpty()) {
            UIDialogs.toast("The queue is empty")
            return
        }
        val context = StateApp.instance.contextOrNull ?: return
        val activity = StateApp.instance.activity ?: return
        StateApp.instance.scope.launch(Dispatchers.IO) {
            try {
                val file = shareFile(context, "TwinJay-queue-${today()}.txt", QueueTransfer.exportText(items))
                val uri = FileProvider.getUriForFile(context, context.resources.getString(R.string.authority), file)
                withContext(Dispatchers.Main) {
                    ShareCompat.IntentBuilder(activity)
                        .setType("text/plain")
                        .setSubject("TwinJay queue")
                        .setStream(uri)
                        .setChooserTitle("Export queue")
                        .startChooser()
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    UIDialogs.toast("Could not export the queue: ${t.message}")
                }
            }
        }
    }

    override fun importQueue() {
        val activity = StateApp.instance.activity ?: return
        val context = StateApp.instance.contextOrNull ?: return
        StateApp.instance.requestFileReadAccess(activity, null, "text/plain") { doc ->
            if (doc == null) return@requestFileReadAccess
            StateApp.instance.scope.launch(Dispatchers.IO) {
                try {
                    val text = doc.readBytes(context)?.toString(Charsets.UTF_8) ?: ""
                    val items = QueueTransfer.importText(text)
                    withContext(Dispatchers.Main) {
                        if (items.isEmpty()) {
                            UIDialogs.toast("No videos found in that file")
                        } else {
                            playbackQueueRepository.addAll(items)
                            UIDialogs.toast(
                                if (items.size == 1) "1 video added to the queue" else "${items.size} videos added to the queue",
                            )
                        }
                    }
                } catch (t: Throwable) {
                    withContext(Dispatchers.Main) {
                        UIDialogs.toast("Could not import the queue: ${t.message}")
                    }
                }
            }
        }
    }

    private fun today(): String =
        java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)

    /** Writes [text] under the app cache and returns the file (shareable via FileProvider). */
    private fun shareFile(context: Context, name: String, text: String): File {
        val dir = File(context.cacheDir, "shares").apply { mkdirs() }
        return File(dir, name).apply { writeText(text) }
    }

    // How many leaf settings values differ from a fresh default Settings.
    // dualScreenVideoTabs is skipped: Settings.load() normalises it at
    // startup, so it would count as "custom" on every install.
    private fun countCustomSettings(): Int {
        val current =
            runCatching { Json.parseToJsonElement(Settings.instance.encode()).jsonObject }
                .getOrNull()
            ?: return 0
        val defaults =
            runCatching { Json.parseToJsonElement(Settings().encode()).jsonObject }.getOrNull()
                ?: return 0
        return diffLeaves(current, defaults)
    }

    private fun diffLeaves(current: JsonElement, defaults: JsonElement): Int =
        when {
            current is JsonObject && defaults is JsonObject ->
                current.keys.sumOf { key ->
                    if (key == "dualScreenVideoTabs") 0
                    else diffLeaves(current[key] ?: JsonNull, defaults[key] ?: JsonNull)
                }

            current == defaults -> 0
            else -> 1
        }

    private companion object {
        // Sections on the settings master page (Appearance, Content,
        // Playback, Gestures, Controller, Dual screen, Backup & restore,
        // About).
        private const val SECTION_COUNT = 8
    }
}
