package com.xeus.music

import android.content.SharedPreferences

/** Small local playlist repository. Stores media IDs, not copies of media files. */
class PlaylistStore(private val preferences: SharedPreferences) {
    fun names(): Set<String> = preferences.getStringSet(KEY, emptySet()).orEmpty().toSet()

    fun tracks(name: String): Set<Long> =
        preferences.getStringSet(trackKey(name), emptySet()).orEmpty()
            .mapNotNull { it.toLongOrNull() }.toSet()

    fun create(name: String): Boolean {
        val clean = name.trim()
        if (clean.isBlank() || clean in names()) return false
        preferences.edit().putStringSet(KEY, names() + clean).apply()
        return true
    }

    fun rename(oldName: String, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isBlank() || clean in names() || oldName !in names()) return false
        val ids = tracks(oldName)
        preferences.edit().remove(trackKey(oldName))
            .putStringSet(KEY, names() - oldName + clean)
            .putStringSet(trackKey(clean), ids.map(Long::toString).toSet()).apply()
        return true
    }

    fun delete(name: String) {
        preferences.edit().remove(trackKey(name)).putStringSet(KEY, names() - name).apply()
    }

    fun add(name: String, mediaId: Long) {
        if (name !in names()) return
        preferences.edit().putStringSet(trackKey(name), tracks(name).map(Long::toString).toSet() + mediaId.toString()).apply()
    }

    fun remove(name: String, mediaId: Long) {
        preferences.edit().putStringSet(trackKey(name), tracks(name).map(Long::toString).toSet() - mediaId.toString()).apply()
    }

    private fun trackKey(name: String) = "playlist_tracks_$name"
    companion object { private const val KEY = "playlist_names" }
}
