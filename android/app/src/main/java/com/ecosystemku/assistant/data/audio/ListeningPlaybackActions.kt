package com.ecosystemku.assistant.data.audio

import android.content.Context
import com.ecosystemku.assistant.data.local.ChatAttachmentStorage

sealed interface MusicQueryResolution {
    data object NoLinkedFolder : MusicQueryResolution
    data class EmptyLibrary(val folderLabel: String) : MusicQueryResolution
    data class NotFound(
        val query: String,
        val folderLabel: String,
        val snapshot: MusicLibrarySnapshot
    ) : MusicQueryResolution
    data class Played(val source: PlaybackSource.AudioPlaylist) : MusicQueryResolution
}

sealed interface BookPlayResolution {
    data object PiperNotInstalled : BookPlayResolution
    data object UnreadableDocument : BookPlayResolution
    data class Played(val displayName: String) : BookPlayResolution
}

/**
 * Orkestrasi bersama untuk memutar musik lokal (`@playmusic` / `PLAY_MUSIC`) dan dokumen buku
 * (`@listeningbook`) agar dapat dipanggil konsisten dari layar chat utama maupun Assistant Overlay.
 */
object ListeningPlaybackActions {

    fun resolvePlaylistTitle(tracks: List<LocalMusicTrack>): String {
        val folders = tracks.mapNotNull { it.folderName.trim().takeIf(String::isNotEmpty) }.distinct()
        return if (folders.size == 1) folders.first() else "Musik Lokal"
    }

    suspend fun resolveAndPlayMusicByQuery(
        context: Context,
        rawQuery: String
    ): MusicQueryResolution {
        val app = context.applicationContext
        if (!LocalMusicRepository.hasLinkedMusicFolder(app)) {
            return MusicQueryResolution.NoLinkedFolder
        }
        val folderLabel = LocalMusicRepository.getLinkedMusicFolderLabel(app) ?: "Folder Musik"
        val snapshot = LocalMusicRepository.queryLibrary(app)
        val tracks = snapshot.tracks
        if (tracks.isEmpty()) {
            return MusicQueryResolution.EmptyLibrary(folderLabel)
        }
        val lookup = LocalMusicSearchHelpers.resolveTracks(tracks, rawQuery)
        if (lookup.primary == null) {
            return MusicQueryResolution.NotFound(
                query = rawQuery,
                folderLabel = folderLabel,
                snapshot = snapshot
            )
        }
        val source = PlaybackSource.AudioPlaylist(
            sourceId = "local_music",
            title = resolvePlaylistTitle(lookup.queue),
            tracks = lookup.queue,
            startIndex = lookup.startIndex,
            shuffleEnabled = lookup.isShuffle
        )
        RemMediaControllerHost.playMusic(app, source)
        return MusicQueryResolution.Played(source)
    }

    suspend fun resolveAndPlayDocument(
        context: Context,
        filename: String,
        isPiperInstalled: Boolean
    ): BookPlayResolution {
        if (!isPiperInstalled) {
            return BookPlayResolution.PiperNotInstalled
        }
        val app = context.applicationContext
        val prepared = ChatAttachmentStorage.readPreparedDocument(app, filename)
        if (prepared == null || prepared.chunks.isEmpty()) {
            return BookPlayResolution.UnreadableDocument
        }
        RemMediaControllerHost.playDocument(
            context = app,
            source = PlaybackSource.Document(
                storageFilename = prepared.storageFilename,
                title = prepared.displayName,
                extension = prepared.extension,
                chunks = prepared.chunks
            )
        )
        return BookPlayResolution.Played(prepared.displayName)
    }
}
