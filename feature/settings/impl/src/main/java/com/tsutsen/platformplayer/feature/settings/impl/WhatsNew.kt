package com.tsutsen.platformplayer.feature.settings.impl

import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** "What's new" notes shown once after an update. Add an entry per release. */
object WhatsNew {
    private const val FILE = "whats_new"
    private const val KEY = "last_seen_version"

    private val notes: Map<String, String> =
        mapOf(
            "0.27.0-thor.1" to
                "- Second screen: sleep timer buttons (Off / 15 / 30 / 60 and +15)",
            "0.26.0-thor.1" to
                "- Playback speed is remembered per video; 1× forgets it\n" +
                "- Channel speed stays the default for other videos\n" +
                "- Controller: bind buttons for previous/next chapter\n" +
                "- Second screen: save the queue as a playlist\n" +
                "- Diagnostics: Retry all failed downloads",
            "0.25.0-thor.1" to
                "- Backup & restore: export the queue to a file, import it on another device\n" +
                "- Diagnostics: queued and failed downloads with a Retry now button",
            "0.24.0-thor.1" to
                "- Chapter skip on the L1/R1 shoulder buttons (videos with chapters)\n" +
                "- Second screen queue: shuffle upcoming and clear the queue\n" +
                "- Export the watch history as CSV\n" +
                "- Failed downloads retry automatically with a growing wait",
            "0.23.0-thor.1" to
                "- The queue is kept after a restart\n" +
                "- Queue: shuffle upcoming videos, or save it as a playlist\n" +
                "- Sleep timer: +15 min while it runs",
            "0.21.0-thor.1" to
                "- Queue: \"Play next\" puts a video directly after the current one\n" +
                "- Sleep timer fades out over the last 20 seconds",
            "0.20.0-thor.1" to
                "- Stats overlay: lowest buffer and dropped frames\n" +
                "- Diagnostics: cleanup suggestion for downloads older than 30 days\n" +
                "- Diagnostics: why a source failed, and a safer screen swap\n" +
                "- Layout profile follows the network preset; widget gets play/pause and next\n" +
                "- Keep a playlist offline; daily settings backup; buffering adapts to mobile data\n" +
                "- Search everything (Settings) and an optional Search page on the second screen\n" +
                "- Undo a broken source update from Diagnostics",
            "0.19.0-thor.1" to
                "- Couch mode, up next countdown and recent channels on the second screen\n" +
                "- Even volume, subtitle options, daily watch goal, bookmarks\n" +
                "- Saved library filters, subtitle search in downloads, channel trends\n" +
                "- Settings as QR code, home screen widget, biggest downloads",
            "0.18.0-thor.1" to
                "- Second screen: channel info, swipe to change video, big subtitles, layout profiles\n" +
                "- Skip intro per channel, playlist order, tags, saved searches\n" +
                "- Download quality per channel, share settings as text",
            "0.17.0-thor.1" to
                "- New in-app update screen: download with progress and install without leaving TwinJay\n" +
                "- Night mode: warm tint between chosen hours",
            "0.16.0-thor.1" to
                "- Step back a few seconds after a long pause\n" +
                "- Skip silence\n" +
                "- Battery saver level and download size limit\n" +
                "- Pause a channel for 7 days\n" +
                "- Remove duplicates in Watch Later\n" +
                "- Send bug report in one tap (Diagnostics)",
            "0.15.0-thor.1" to
                "- Gesture sensitivity (Settings > Playback)\n" +
                "- Downloads only between chosen hours, shortest first\n" +
                "- History filters: today, this week, this month\n" +
                "- Subtitle and audio track remembered per channel\n" +
                "- Battery graph in Diagnostics\n" +
                "- Backup also holds quiet channels and channel settings",
            "0.14.0-thor.1" to
                "- Second-screen preset follows the network (Settings > Dual screen)\n" +
                "- Big clock on the dimmed second screen",
            "0.13.0-thor.1" to
                "- Swap the two screens (Settings > Dual screen)\n" +
                "- Choose which SponsorBlock parts to skip\n" +
                "- Merge playlists\n" +
                "- Download space per channel in Diagnostics",
            "0.12.0-thor.1" to
                "- Group chips in the subscriptions feed\n" +
                "- Quiet channels and offline mode\n" +
                "- Speed buttons on the second screen\n" +
                "- Time budget in library lists (10/20/40 min)\n" +
                "- Diagnostics page in Settings",
            "0.11.0-thor.1" to
                "- Subscription groups (Settings)\n" +
                "- Import playlists by link (Settings)\n" +
                "- Picture-in-picture buttons: back, play/pause, forward",
            "0.10.0-thor.1" to
                "- Options sheet: sleep timer, repeat a part (A-B), audio only\n" +
                "- Playback speed is remembered per channel\n" +
                "- Search in your history and other lists\n" +
                "- Hide videos by word (Settings > Playback)\n" +
                "- Presets for the second screen (Settings > Dual screen)\n" +
                "- Old downloads can be deleted automatically\n" +
                "- Playback problems show a Share log button",
        )

    fun notesFor(version: String): String? = notes[version]

    /** Decides what to show: nothing on a first install or when already seen. */
    fun pending(lastSeen: String?, installed: String): String? =
        if (lastSeen == null || lastSeen == installed) null else notesFor(installed)

    fun lastSeen(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)

    fun markSeen(context: Context, version: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, version).apply()
    }
}

@Composable
fun WhatsNewHost() {
    val context = LocalContext.current
    val installed = UpdatePrompt.installedVersion(context)
    var text by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(installed) {
        text = WhatsNew.pending(WhatsNew.lastSeen(context), installed)
        WhatsNew.markSeen(context, installed)
    }
    text?.let { notes ->
        AlertDialog(
            onDismissRequest = { text = null },
            title = { Text("What's new in $installed") },
            text = { Text(notes) },
            confirmButton = { TextButton(onClick = { text = null }) { Text("OK") } },
        )
    }
}
