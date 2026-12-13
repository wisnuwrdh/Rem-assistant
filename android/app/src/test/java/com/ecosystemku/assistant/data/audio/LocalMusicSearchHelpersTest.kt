package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMusicSearchHelpersTest {

    private val sampleTracks = listOf(
        LocalMusicTrack(1L, "content://audio/1", "Slumber Night Rains", "Nature Advisor", "Night Rain", 147_000L),
        LocalMusicTrack(2L, "content://audio/2", "Hujan Sore", "Senja Akustik", "Album Hujan", 210_000L),
        LocalMusicTrack(3L, "content://audio/3", "Lofi Study Beats", "Chillhop", "Focus", 180_000L)
    )

    @Test
    fun resolveTracksMatchesByTitleArtistAndShuffleKeywords() {
        val titleHit = LocalMusicSearchHelpers.resolveTracks(sampleTracks, "night rain")
        assertEquals("Slumber Night Rains", titleHit.primary?.title)
        assertEquals(0, titleHit.startIndex)

        val artistHit = LocalMusicSearchHelpers.resolveTracks(sampleTracks, "senja")
        assertEquals("Hujan Sore", artistHit.primary?.title)
        assertEquals(1, artistHit.startIndex)

        val shuffleHit = LocalMusicSearchHelpers.resolveTracks(sampleTracks, "acak")
        assertNotNull(shuffleHit.primary)
        assertTrue(shuffleHit.isShuffle)
        assertEquals(3, shuffleHit.queue.size)

        val miss = LocalMusicSearchHelpers.resolveTracks(sampleTracks, "metallica")
        assertNull(miss.primary)
        assertTrue(miss.queue.isEmpty())
    }
}
