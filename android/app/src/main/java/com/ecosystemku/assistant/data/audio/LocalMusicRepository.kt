package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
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
    val albumArtUri: String? = null,
    val folderName: String = ""
)

data class MusicLookupResult(
    val primary: LocalMusicTrack?,
    val queue: List<LocalMusicTrack>,
    val startIndex: Int,
    val isShuffle: Boolean = false
)

object LocalMusicSearchHelpers {
    private val SHUFFLE_KEYWORDS = setOf("acak", "random", "shuffle", "bebas", "terserah", "apa saja", "apa aja")

    val ALLOWED_MUSIC_EXTENSIONS = setOf("mp3", "flac", "wav", "aac", "ogg", "opus", "m4a")
    private val EXCLUDED_RECORDING_MIME_TYPES = setOf(
        "audio/amr",
        "audio/amr-wb",
        "audio/3gpp",
        "audio/3gpp2"
    )
    const val MIN_MUSIC_DURATION_MS = 5_000L

    fun isAllowedMusicFile(displayName: String, mimeType: String? = null): Boolean {
        val trimmedName = displayName.trim()
        if (trimmedName.isEmpty() || trimmedName.startsWith(".")) return false
        val ext = trimmedName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext.isNotEmpty() && ext != trimmedName.lowercase(Locale.ROOT)) {
            return ext in ALLOWED_MUSIC_EXTENSIONS
        }
        val mime = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return mime.startsWith("audio/") && mime !in EXCLUDED_RECORDING_MIME_TYPES
    }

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
        val folder = track.folderName.lowercase(Locale.ROOT)

        var score = when {
            title == q -> 100
            artist == q -> 85
            folder.isNotEmpty() && folder == q -> 80
            title.startsWith(q) -> 75
            title.contains(q) -> 60
            folder.isNotEmpty() && folder.contains(q) -> 55
            artist.contains(q) -> 50
            album.contains(q) -> 35
            else -> 0
        }
        if (score == 0) {
            val tokens = q.split(Regex("""\s+""")).filter { it.length >= 2 }
            if (tokens.isNotEmpty()) {
                val combined = "$title $artist $album $folder"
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
    private const val PREFS_NAME = "music_library_prefs"
    private const val PREF_TREE_URI = "music_saf_tree_uri"
    private const val PREF_TREE_LABEL = "music_saf_tree_label"
    private const val CACHE_TTL_MS = 5 * 60_000L
    private const val MAX_SCAN_DEPTH = 6

    private data class SafChild(
        val documentId: String,
        val displayName: String,
        val mimeType: String,
        val isDirectory: Boolean
    )

    private data class ExtractedAudioMeta(
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long
    )

    private val cacheLock = Any()
    private var cachedTreeUri: String? = null
    private var cachedTracks: List<LocalMusicTrack> = emptyList()
    private var cachedAtMs: Long = 0L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLinkedMusicTreeUri(context: Context): Uri? {
        val raw = prefs(context).getString(PREF_TREE_URI, null)?.trim().orEmpty()
        return if (raw.isNotEmpty()) runCatching { Uri.parse(raw) }.getOrNull() else null
    }

    fun getLinkedMusicFolderLabel(context: Context): String? {
        if (!hasLinkedMusicFolder(context)) return null
        val saved = prefs(context).getString(PREF_TREE_LABEL, null)?.trim()
        if (!saved.isNullOrEmpty()) return saved
        return getLinkedMusicTreeUri(context)?.let(::resolveTreeLabel)
    }

    fun hasLinkedMusicFolder(context: Context): Boolean {
        val treeUri = getLinkedMusicTreeUri(context) ?: return false
        val hasPersistedGrant = runCatching {
            context.applicationContext.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == treeUri && perm.isReadPermission
            }
        }.getOrDefault(false)
        if (!hasPersistedGrant) {
            clearLinkedMusicFolder(context)
            return false
        }
        return true
    }

    fun saveLinkedMusicFolder(context: Context, treeUri: Uri): String {
        val appCtx = context.applicationContext
        runCatching {
            appCtx.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val label = resolveTreeLabel(treeUri)
        prefs(appCtx).edit()
            .putString(PREF_TREE_URI, treeUri.toString())
            .putString(PREF_TREE_LABEL, label)
            .apply()
        invalidateCache()
        return label
    }

    fun clearLinkedMusicFolder(context: Context) {
        val appCtx = context.applicationContext
        prefs(appCtx).edit()
            .remove(PREF_TREE_URI)
            .remove(PREF_TREE_LABEL)
            .apply()
        invalidateCache()
    }

    fun invalidateCache() {
        synchronized(cacheLock) {
            cachedTreeUri = null
            cachedTracks = emptyList()
            cachedAtMs = 0L
        }
    }

    suspend fun queryTracks(
        context: Context,
        limit: Int = 500,
        forceRefresh: Boolean = false
    ): List<LocalMusicTrack> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val treeUri = getLinkedMusicTreeUri(appCtx) ?: return@withContext emptyList()
        if (!hasLinkedMusicFolder(appCtx)) return@withContext emptyList()

        val treeStr = treeUri.toString()
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            synchronized(cacheLock) {
                if (cachedTreeUri == treeStr &&
                    cachedTracks.isNotEmpty() &&
                    (now - cachedAtMs) < CACHE_TTL_MS
                ) {
                    return@withContext cachedTracks.take(limit)
                }
            }
        }

        val results = mutableListOf<LocalMusicTrack>()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext emptyList()

        val queue = ArrayDeque<Triple<String, String, Int>>()
        val visitedDirs = HashSet<String>()
        queue.add(Triple(rootDocId, "", 0))
        visitedDirs.add(rootDocId)

        try {
            while (queue.isNotEmpty() && results.size < limit) {
                val (parentDocId, currentFolder, depth) = queue.removeFirst()
                val children = querySafChildren(appCtx, treeUri, parentDocId)
                for (child in children) {
                    if (results.size >= limit) break
                    if (child.displayName.startsWith(".")) continue
                    if (child.isDirectory) {
                        if (depth < MAX_SCAN_DEPTH && visitedDirs.add(child.documentId)) {
                            val nextFolder = if (currentFolder.isEmpty()) {
                                child.displayName
                            } else {
                                "$currentFolder / ${child.displayName}"
                            }
                            queue.add(Triple(child.documentId, nextFolder, depth + 1))
                        }
                        continue
                    }

                    if (!LocalMusicSearchHelpers.isAllowedMusicFile(child.displayName, child.mimeType)) {
                        continue
                    }
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.documentId)
                    val meta = extractAudioMetadata(
                        context = appCtx,
                        uri = docUri,
                        fallbackDisplayName = child.displayName,
                        fallbackArtist = "Artis Tidak Diketahui"
                    )
                    if (meta.durationMs in 1L until LocalMusicSearchHelpers.MIN_MUSIC_DURATION_MS) {
                        continue
                    }
                    results.add(
                        LocalMusicTrack(
                            id = child.documentId.hashCode().toLong(),
                            contentUri = docUri.toString(),
                            title = meta.title,
                            artist = meta.artist,
                            album = meta.album,
                            durationMs = meta.durationMs,
                            albumArtUri = null,
                            folderName = currentFolder
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            clearLinkedMusicFolder(appCtx)
            return@withContext emptyList()
        }

        val sorted = results.sortedWith(
            compareBy<LocalMusicTrack> { it.folderName.lowercase(Locale.ROOT) }
                .thenBy { it.title.lowercase(Locale.ROOT) }
        )
        synchronized(cacheLock) {
            cachedTreeUri = treeStr
            cachedTracks = sorted
            cachedAtMs = System.currentTimeMillis()
        }
        sorted.take(limit)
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
                val meta = extractAudioMetadata(
                    context = context,
                    uri = uri,
                    fallbackDisplayName = displayName ?: "Audio ${idx + 1}",
                    fallbackArtist = "Audio Lokal"
                )
                LocalMusicTrack(
                    id = -(idx + 1L),
                    contentUri = uri.toString(),
                    title = meta.title,
                    artist = meta.artist,
                    album = meta.album,
                    durationMs = meta.durationMs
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

    private fun querySafChildren(context: Context, treeUri: Uri, parentDocId: String): List<SafChild> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val out = mutableListOf<SafChild>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val docId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else ""
                val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                if (docId.isNotBlank() && name.isNotBlank()) {
                    out.add(
                        SafChild(
                            documentId = docId,
                            displayName = name,
                            mimeType = mime,
                            isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR
                        )
                    )
                }
            }
        }
        return out
    }

    private fun extractAudioMetadata(
        context: Context,
        uri: Uri,
        fallbackDisplayName: String?,
        fallbackArtist: String
    ): ExtractedAudioMeta {
        var metaTitle: String? = null
        var metaArtist: String? = null
        var metaAlbum: String? = null
        var metaDur = 0L
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                metaDur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally {
                runCatching { retriever.release() }
            }
        }

        val cleanDisplayTitle = fallbackDisplayName
            ?.substringBeforeLast('.')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "Tanpa Judul"
        val resolvedTitle = metaTitle?.trim().takeUnless { it.isNullOrBlank() } ?: cleanDisplayTitle
        val rawArtist = metaArtist?.trim().orEmpty()
        val resolvedArtist = if (rawArtist.isBlank() || rawArtist.equals("<unknown>", ignoreCase = true)) {
            fallbackArtist
        } else {
            rawArtist
        }
        val rawAlbum = metaAlbum?.trim().orEmpty()
        val resolvedAlbum = if (rawAlbum.equals("<unknown>", ignoreCase = true)) "" else rawAlbum

        return ExtractedAudioMeta(
            title = resolvedTitle,
            artist = resolvedArtist,
            album = resolvedAlbum,
            durationMs = metaDur.coerceAtLeast(0L)
        )
    }

    private fun resolveTreeLabel(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        return docId.substringAfter(':', docId).trim('/').ifBlank { "Folder Musik" }
    }
}
