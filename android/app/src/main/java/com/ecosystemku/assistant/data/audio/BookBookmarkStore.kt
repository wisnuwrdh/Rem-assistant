package com.ecosystemku.assistant.data.audio

import android.content.SharedPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BookBookmark(
    val chunkIndex: Int = 0,
    val sentenceIndex: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val updatedAtMs: Long = 0L
)

object BookBookmarkCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(bookmark: BookBookmark): String = json.encodeToString(bookmark)

    fun decode(raw: String?): BookBookmark? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<BookBookmark>(raw) }.getOrNull()
    }

    fun prefKeyFor(storageFilename: String): String {
        val safeHash = storageFilename.hashCode().toUInt().toString(16)
        return "listeningbook_bm_$safeHash"
    }

    fun pruneIndex(indexedFilenames: Set<String>, existingFilenames: Set<String>): Pair<Set<String>, Set<String>> {
        val kept = indexedFilenames.intersect(existingFilenames)
        val removed = indexedFilenames - existingFilenames
        return kept to removed
    }
}

class BookBookmarkStore(private val prefs: SharedPreferences) {
    companion object {
        private const val KEY_INDEX = "listeningbook_bm_index"
    }

    fun save(storageFilename: String, bookmark: BookBookmark) {
        if (storageFilename.isBlank()) return
        val key = BookBookmarkCodec.prefKeyFor(storageFilename)
        val index = (prefs.getStringSet(KEY_INDEX, emptySet()) ?: emptySet()).toMutableSet()
        index.add(storageFilename)
        prefs.edit()
            .putString(key, BookBookmarkCodec.encode(bookmark))
            .putStringSet(KEY_INDEX, index)
            .apply()
    }

    fun load(storageFilename: String): BookBookmark? {
        if (storageFilename.isBlank()) return null
        return BookBookmarkCodec.decode(prefs.getString(BookBookmarkCodec.prefKeyFor(storageFilename), null))
    }

    fun remove(storageFilename: String) {
        if (storageFilename.isBlank()) return
        val key = BookBookmarkCodec.prefKeyFor(storageFilename)
        val index = (prefs.getStringSet(KEY_INDEX, emptySet()) ?: emptySet()).toMutableSet()
        index.remove(storageFilename)
        prefs.edit()
            .remove(key)
            .putStringSet(KEY_INDEX, index)
            .apply()
    }

    fun pruneMissing(existingFilenames: Set<String>) {
        val index = prefs.getStringSet(KEY_INDEX, emptySet()) ?: emptySet()
        if (index.isEmpty()) return
        val (kept, removed) = BookBookmarkCodec.pruneIndex(index, existingFilenames)
        if (removed.isEmpty()) return
        val editor = prefs.edit().putStringSet(KEY_INDEX, kept)
        removed.forEach { filename ->
            editor.remove(BookBookmarkCodec.prefKeyFor(filename))
        }
        editor.apply()
    }
}
