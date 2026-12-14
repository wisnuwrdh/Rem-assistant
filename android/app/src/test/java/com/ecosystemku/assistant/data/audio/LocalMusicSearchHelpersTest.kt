package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMusicSearchHelpersTest {

    private val sampleTracks = listOf(
        LocalMusicTrack(1L, "content://audio/1", "Slumber Night Rains", "Nature Advisor", "Night Rain", 147_000L, folderName = "Music Relaxing"),
        LocalMusicTrack(2L, "content://audio/2", "Hujan Sore", "Senja Akustik", "Album Hujan", 210_000L, folderName = "Music Favorite"),
        LocalMusicTrack(3L, "content://audio/3", "Lofi Study Beats", "Chillhop", "Focus", 180_000L, folderName = "Music Phonk"),
        LocalMusicTrack(4L, "content://audio/4", "LARPTEKK", "ZXVABEAT", "", 132_000L, folderName = "Music Phonk")
    )

    @Test
    fun resolveTracksMatchesByTitleArtistFolderAndShuffleKeywords() {
        val titleHit = LocalMusicSearchHelpers.resolveTracks(sampleTracks, "night rain")
        assertEquals("Slumber Night Rains", titleHit.primary?.title)
        assertEquals(0, titleHit.startIndex)

        val artistHit = LocalMusicSearchHelpers.resolveTracks(sampleTracks, "senja")
        assertEquals("Hujan Sore", artistHit.primary?.title)
        assertEquals(1, artistHit.startIndex)

        val folderHit = LocalMusicSearchHelpers.resolveTracks(sampleTracks, "phonk")
        assertEquals("Music Phonk", folderHit.primary?.folderName)
        assertEquals(2, folderHit.queue.size)
        assertTrue(folderHit.queue.all { it.folderName == "Music Phonk" })
        assertFalse(folderHit.isShuffle)

        val folderShuffleHit = LocalMusicSearchHelpers.resolveTracks(sampleTracks, "acak music phonk")
        assertTrue(folderShuffleHit.isShuffle)
        assertEquals(2, folderShuffleHit.queue.size)
        assertTrue(folderShuffleHit.queue.all { it.folderName == "Music Phonk" })

        val shuffleHit = LocalMusicSearchHelpers.resolveTracks(sampleTracks, "acak")
        assertNotNull(shuffleHit.primary)
        assertTrue(shuffleHit.isShuffle)
        assertEquals(4, shuffleHit.queue.size)

        val miss = LocalMusicSearchHelpers.resolveTracks(sampleTracks, "metallica")
        assertNull(miss.primary)
        assertTrue(miss.queue.isEmpty())
    }

    @Test
    fun findRelaxingHintPrefersRelaxingFolder() {
        val snapshot = MusicLibrarySnapshot(
            tracks = sampleTracks,
            folders = listOf("Music Classic", "Music Favorite", "Music Phonk", "Music Relaxing")
        )
        assertEquals("Music Relaxing", LocalMusicSearchHelpers.findRelaxingHint(snapshot))
    }

    @Test
    fun isAllowedMusicFileAcceptsMusicFormatsAndRejectsVoiceRecordings() {
        assertTrue(LocalMusicSearchHelpers.isAllowedMusicFile("song.mp3", "audio/mpeg"))
        assertTrue(LocalMusicSearchHelpers.isAllowedMusicFile("track.FLAC", "audio/flac"))
        assertTrue(LocalMusicSearchHelpers.isAllowedMusicFile("chill.m4a", "audio/mp4"))
        assertTrue(LocalMusicSearchHelpers.isAllowedMusicFile("ambient.ogg", "audio/ogg"))
        assertTrue(LocalMusicSearchHelpers.isAllowedMusicFile("beat.opus", "audio/opus"))
        assertTrue(LocalMusicSearchHelpers.isAllowedMusicFile("piano.wav", "audio/wav"))
        assertTrue(LocalMusicSearchHelpers.isAllowedMusicFile("jazz.aac", "audio/aac"))

        assertFalse(LocalMusicSearchHelpers.isAllowedMusicFile("rekaman.amr", "audio/amr"))
        assertFalse(LocalMusicSearchHelpers.isAllowedMusicFile("voice_note.3gp", "audio/3gpp"))
        assertFalse(LocalMusicSearchHelpers.isAllowedMusicFile("call.awb", "audio/amr-wb"))
        assertFalse(LocalMusicSearchHelpers.isAllowedMusicFile("cover.jpg", "image/jpeg"))
        assertFalse(LocalMusicSearchHelpers.isAllowedMusicFile(".hidden_track.mp3", "audio/mpeg"))

        assertTrue(LocalMusicSearchHelpers.isAllowedMusicFile("no_ext_track", "audio/mpeg"))
        assertFalse(LocalMusicSearchHelpers.isAllowedMusicFile("no_ext_rec", "audio/amr"))
    }
}
