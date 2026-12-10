package com.tsutsen.platformplayer.core.data.player

/**
 * Per-video playback speed overrides ("remember this video's speed").
 *
 * The channel speed stays the default for new videos of that channel; a
 * video the user explicitly changed keeps its own speed. Entries are capped
 * so a long history of one-off adjustments cannot grow without bound; the
 * oldest entry is dropped first. A speed of exactly 1× removes the override
 * (normal speed needs no entry).
 */
object SpeedBook {
    const val MAX_ENTRIES = 300
    private val MIN = 0.25f
    private val MAX = 4f

    fun lookup(entries: Map<String, Float>, videoUrl: String?): Float? {
        if (videoUrl.isNullOrBlank()) return null
        val speed = entries[videoUrl] ?: return null
        return if (speed in MIN..MAX) speed else null
    }

    fun updated(
        entries: Map<String, Float>,
        videoUrl: String?,
        speed: Float,
    ): Map<String, Float> {
        if (videoUrl.isNullOrBlank() || speed !in MIN..MAX) return entries
        val next = LinkedHashMap(entries)
        next.remove(videoUrl)
        if (speed != 1f) next[videoUrl] = speed
        while (next.size > MAX_ENTRIES) next.remove(next.keys.first())
        return next
    }

    /** One `url<TAB>speed` line per entry, URL-encoded so URLs stay one line. */
    fun encode(entries: Map<String, Float>): String =
        entries.entries.joinToString("\n") { (url, speed) ->
            java.net.URLEncoder.encode(url, "UTF-8") + "\t" + speed
        }

    fun decode(text: String): Map<String, Float> {
        val out = LinkedHashMap<String, Float>()
        text.lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            val tab = line.indexOf('\t')
            if (tab <= 0) return@forEach
            val url = runCatching { java.net.URLDecoder.decode(line.substring(0, tab), "UTF-8") }.getOrNull() ?: return@forEach
            val speed = line.substring(tab + 1).toFloatOrNull() ?: return@forEach
            if (speed in MIN..MAX && url.isNotBlank()) out[url] = speed
        }
        return out
    }
}
