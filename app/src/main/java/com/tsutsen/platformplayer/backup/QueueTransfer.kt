package com.tsutsen.platformplayer.backup

import com.tsutsen.platformplayer.core.data.util.QueueStore
import com.tsutsen.platformplayer.core.model.ContentItem

/**
 * The playback queue as a portable text file ("Export queue" / "Import
 * queue" in Settings > Backup & restore).
 *
 * The body is the same URL-encoded line format the app uses to keep the
 * queue across restarts ([QueueStore]); a one-line header identifies the
 * file and its version. Import tolerates a missing header so a raw queue
 * dump still works.
 */
object QueueTransfer {
    const val HEADER = "# TwinJay queue v1"

    fun exportText(items: List<ContentItem>): String {
        val body = QueueStore.encode(items)
        return if (body.isEmpty()) HEADER else "$HEADER\n$body"
    }

    fun importText(text: String): List<ContentItem> =
        QueueStore.decode(
            text.removePrefix("\uFEFF")
                .lineSequence()
                .filterNot { it.trim() == HEADER }
                .joinToString("\n"),
        )
}
