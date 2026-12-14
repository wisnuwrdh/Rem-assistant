package com.ecosystemku.assistant.data.audio

import android.content.SharedPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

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
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(storageFilename.toByteArray(Charsets.UTF_8))
        val hex16 = buildString(16) {
            for (i in 0 until 8) {
                val b = digest[i].toInt() and 0xFF
                append("0123456789abcdef"[b ushr 4])
                append("0123456789abcdef"[b and 0x0F])
            }
        }
        return "listeningbook_bm_$hex16"
    }

    internal fun legacyPrefKeyFor(storageFilename: String): String {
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

    private val lock = Any()
    private var cachedIndex: MutableSet<String>? = null

    private fun indexLocked(): MutableSet<String> {
        val existing = cachedIndex
        if (existing != null) return existing
        val loaded = (prefs.getStringSet(KEY_INDEX, emptySet()) ?: emptySet()).toMutableSet()
        cachedIndex = loaded
        return loaded
    }

    fun save(storageFilename: String, bookmark: BookBookmark) {
        if (storageFilename.isBlank()) return
        val key = BookBookmarkCodec.prefKeyFor(storageFilename)
        val editor = prefs.edit().putString(key, BookBookmarkCodec.encode(bookmark))
        synchronized(lock) {
            val index = indexLocked()
            if (index.add(storageFilename)) {
                editor.putStringSet(KEY_INDEX, index.toSet())
            }
        }
        editor.apply()
    }

    fun load(storageFilename: String): BookBookmark? {
        if (storageFilename.isBlank()) return null
        val primary = prefs.getString(BookBookmarkCodec.prefKeyFor(storageFilename), null)
        if (!primary.isNullOrBlank()) {
            return BookBookmarkCodec.decode(primary)
        }
        val legacy = prefs.getString(BookBookmarkCodec.legacyPrefKeyFor(storageFilename), null)
        return BookBookmarkCodec.decode(legacy)
    }

    fun remove(storageFilename: String) {
        if (storageFilename.isBlank()) return
        val editor = prefs.edit()
            .remove(BookBookmarkCodec.prefKeyFor(storageFilename))
            .remove(BookBookmarkCodec.legacyPrefKeyFor(storageFilename))
        synchronized(lock) {
            val index = indexLocked()
            if (index.remove(storageFilename)) {
                editor.putStringSet(KEY_INDEX, index.toSet())
            }
        }
        editor.apply()
    }

    fun pruneMissing(existingFilenames: Set<String>) {
        synchronized(lock) {
            val index = indexLocked()
            if (index.isEmpty()) return
            val (kept, removed) = BookBookmarkCodec.pruneIndex(index, existingFilenames)
            if (removed.isEmpty()) return
            index.clear()
            index.addAll(kept)
            val editor = prefs.edit().putStringSet(KEY_INDEX, kept)
            removed.forEach { filename ->
                editor.remove(BookBookmarkCodec.prefKeyFor(filename))
                editor.remove(BookBookmarkCodec.legacyPrefKeyFor(filename))
            }
            editor.apply()
        }
    }
}
