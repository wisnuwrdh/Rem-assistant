package com.ecosystemku.assistant.domain.asisten

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningCommandHelperTest {

    @Test
    fun detectsListeningBookAndPlayMusicCommandsWithoutLlm() {
        assertTrue(ListeningCommandHelper.isListeningBookCommand("@listeningbook"))
        assertTrue(ListeningCommandHelper.isListeningBookCommand("  @ListeningBook bacakan buku ini  "))
        assertTrue(ListeningCommandHelper.isListeningBookCommand("tolong @listeningbook"))
        assertFalse(ListeningCommandHelper.isListeningBookCommand("@listening"))
        assertFalse(ListeningCommandHelper.isListeningBookCommand(""))

        assertTrue(ListeningCommandHelper.isPlayMusicCommand("@playmusic"))
        assertTrue(ListeningCommandHelper.isPlayMusicCommand("@PlayMusic night rain"))
        assertEquals("night rain", ListeningCommandHelper.extractPlayMusicQuery("@playmusic night rain"))
        assertEquals("", ListeningCommandHelper.extractPlayMusicQuery("  @playmusic  "))
    }

    @Test
    fun mentionSuggestionsAndCompletionWorkForBothCommands() {
        val atRoot = ListeningCommandHelper.getMentionSuggestions("@")
        assertEquals(2, atRoot.size)

        val playOnly = ListeningCommandHelper.getMentionSuggestions("@pl")
        assertEquals(1, playOnly.size)
        assertEquals(ListeningCommandHelper.COMMAND_PLAY_MUSIC, playOnly.first().command)

        assertTrue(ListeningCommandHelper.shouldShowMentionSuggestion("@list"))
        assertFalse(ListeningCommandHelper.shouldShowMentionSuggestion("@listeningbook"))
        assertFalse(ListeningCommandHelper.shouldShowMentionSuggestion("@playmusic"))
        assertFalse(ListeningCommandHelper.shouldShowMentionSuggestion("halo"))

        assertEquals(
            "@listeningbook ",
            ListeningCommandHelper.applyListeningBookMention("@li")
        )
        assertEquals(
            "rem @playmusic ",
            ListeningCommandHelper.applyCommandMention("rem @pl", ListeningCommandHelper.COMMAND_PLAY_MUSIC)
        )
    }
}
