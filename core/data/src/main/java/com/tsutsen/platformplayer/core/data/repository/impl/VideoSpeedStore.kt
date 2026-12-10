package com.tsutsen.platformplayer.core.data.repository.impl

import android.content.Context
import com.tsutsen.platformplayer.core.data.player.SpeedBook

/**
 * Persists [SpeedBook] in SharedPreferences. A corrupted or missing value
 * falls back to "no overrides" instead of breaking playback.
 */
internal object VideoSpeedStore {
    private const val FILE = "video_speed"
    private const val KEY = "entries"

    fun get(context: Context, videoUrl: String?): Float? =
        SpeedBook.lookup(load(context), videoUrl)

    fun put(context: Context, videoUrl: String?, speed: Float) {
        if (videoUrl.isNullOrBlank()) return
        val entries = load(context)
        val updated = SpeedBook.updated(entries, videoUrl, speed)
        if (updated == entries) return
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, SpeedBook.encode(updated))
            .apply()
    }

    private fun load(context: Context): Map<String, Float> {
        val text = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyMap()
        return SpeedBook.decode(text)
    }
}
