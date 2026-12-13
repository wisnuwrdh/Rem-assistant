package com.ecosystemku.assistant.data.audio

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class LocalMusicTrack(
    val id: Long,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val albumArtUri: String? = null
)

data class MusicLookupResult(
    val primary: LocalMusicTrack?,
    val queue: List<LocalMusicTrack>,
    val startIndex: Int,
    val isShuffle: Boolean = false
)

object LocalMusicSearchHelpers {
    private val SHUFFLE_KEYWORDS = setOf("acak", "random", "shuffle", "bebas", "terserah", "apa saja", "apa aja")

    fun isShuffleOrGenericQuery(rawQuery: String): Boolean {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        return q.isEmpty() || q in SHUFFLE_KEYWORDS
    }

    fun scoreMatch(track: LocalMusicTrack, rawQuery: String): Int {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return 0
        val title = track.title.lowercase(Locale.ROOT)
        val artist = track.artist.lowercase(Locale.ROOT)
        val album = track.album.lowercase(Locale.ROOT)

        var score = when {
            title == q -> 100
            artist == q -> 85
            title.startsWith(q) -> 75
            title.contains(q) -> 60
            artist.contains(q) -> 50
            album.contains(q) -> 35
            else -> 0
        }
        if (score == 0) {
            val tokens = q.split(Regex("""\s+""")).filter { it.length >= 2 }
            if (tokens.isNotEmpty()) {
                val combined = "$title $artist $album"
                val matchedTokens = tokens.count { combined.contains(it) }
                if (matchedTokens == tokens.size) {
                    score = 45
                } else if (matchedTokens > 0) {
                    score = matchedTokens * 15
                }
            }
        }
        return score
    }

    fun resolveTracks(tracks: List<LocalMusicTrack>, rawQuery: String): MusicLookupResult {
        if (tracks.isEmpty()) {
            return MusicLookupResult(primary = null, queue = emptyList(), startIndex = 0)
        }
        if (isShuffleOrGenericQuery(rawQuery)) {
            val shuffled = tracks.shuffled()
            return MusicLookupResult(
                primary = shuffled.first(),
                queue = shuffled,
                startIndex = 0,
                isShuffle = true
            )
        }
        val ranked = tracks
            .map { it to scoreMatch(it, rawQuery) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<LocalMusicTrack, Int>> { it.second }.thenBy { it.first.title })
        if (ranked.isEmpty()) {
            return MusicLookupResult(primary = null, queue = emptyList(), startIndex = 0)
        }
        val best = ranked.first().first
        val idxInAll = tracks.indexOfFirst { it.contentUri == best.contentUri }.coerceAtLeast(0)
        return MusicLookupResult(
            primary = best,
            queue = tracks,
            startIndex = idxInAll,
            isShuffle = false
        )
    }

    fun filterTracks(tracks: List<LocalMusicTrack>, query: String): List<LocalMusicTrack> {
        val q = query.trim()
        if (q.isEmpty()) return tracks
        return tracks
            .map { it to scoreMatch(it, q) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}

object LocalMusicRepository {
    fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun hasAudioPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(context, requiredAudioPermission()) ==
            PackageManager.PERMISSION_GRANTED
    }

    suspend fun queryTracks(context: Context, limit: Int = 300): List<LocalMusicTrack> = withContext(Dispatchers.IO) {
        if (!hasAudioPermission(context)) return@withContext emptyList()
        val results = mutableListOf<LocalMusicTrack>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.IS_MUSIC
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 5000"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

                while (cursor.moveToNext() && results.size < limit) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.trim().orEmpty().ifBlank { "Tanpa Judul" }
                    val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                    val artist = if (rawArtist.isBlank() || rawArtist.equals("<unknown>", ignoreCase = true)) {
                        "Artis Tidak Diketahui"
                    } else rawArtist
                    val rawAlbum = cursor.getString(albumCol)?.trim().orEmpty()
                    val album = if (rawAlbum.equals("<unknown>", ignoreCase = true)) "" else rawAlbum
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val albumId = cursor.getLong(albumIdCol)

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val artUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        ).toString()
                    } else null

                    results.add(
                        LocalMusicTrack(
                            id = id,
                            contentUri = contentUri,
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = durationMs,
                            albumArtUri = artUri
                        )
                    )
                }
            }
        }
        results
    }

    suspend fun tracksFromPickedUris(context: Context, uris: List<Uri>): List<LocalMusicTrack> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        uris.mapIndexedNotNull { idx, uri ->
            runCatching {
                var displayName: String? = null
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) displayName = c.getString(nameIdx)
                    }
                }
                val retriever = MediaMetadataRetriever()
                var metaTitle: String? = null
                var metaArtist: String? = null
                var metaAlbum: String? = null
                var metaDur = 0L
                runCatching {
                    retriever.setDataSource(context, uri)
                    metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    metaDur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                }
                runCatching { retriever.release() }

                val fallbackTitle = displayName
                    ?.substringBeforeLast('.')
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: "Audio ${idx + 1}"
                LocalMusicTrack(
                    id = -(idx + 1L),
                    contentUri = uri.toString(),
                    title = metaTitle?.trim().takeUnless { it.isNullOrBlank() } ?: fallbackTitle,
                    artist = metaArtist?.trim().takeUnless { it.isNullOrBlank() } ?: "Audio Lokal",
                    album = metaAlbum?.trim().orEmpty(),
                    durationMs = metaDur.coerceAtLeast(0L)
                )
            }.getOrNull()
        }
    }

    fun loadAlbumArtBytes(context: Context, track: LocalMusicTrack): ByteArray? {
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(track.contentUri))
                val pic = retriever.embeddedPicture
                if (pic != null && pic.isNotEmpty()) return pic
            } finally {
                runCatching { retriever.release() }
            }
        }
        val artUri = track.albumArtUri ?: return null
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(artUri))?.use { it.readBytes() }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}
