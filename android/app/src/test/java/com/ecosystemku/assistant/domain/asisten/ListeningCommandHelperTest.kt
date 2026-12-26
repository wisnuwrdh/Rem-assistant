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

        assertTrue(ListeningCommandHelper.isAmbientCommand("@ambient hujan 30m"))
        assertTrue(ListeningCommandHelper.isAmbientCommand("@AMBIENT stop"))
        assertTrue(ListeningCommandHelper.isTodoCommand("@todo Beli galon"))
        assertTrue(ListeningCommandHelper.isHabitCommand("@habit Olahraga"))
        assertTrue(ListeningCommandHelper.isCuciCommand("@cuci 25k kopi"))
        assertTrue(ListeningCommandHelper.isQuickActionMentionCommand("@cuci 25k kopi"))
        assertFalse(ListeningCommandHelper.isQuickActionMentionCommand("@playmusic acak"))
        assertFalse(ListeningCommandHelper.isCuciCommand("bayar @cucimoney"))
    }

    @Test
    fun mentionSuggestionsAndCompletionWorkForAllCommands() {
        val atRoot = ListeningCommandHelper.getMentionSuggestions("@")
        assertEquals(6, atRoot.size)

        val playOnly = ListeningCommandHelper.getMentionSuggestions("@pl")
        assertEquals(1, playOnly.size)
        assertEquals(ListeningCommandHelper.COMMAND_PLAY_MUSIC, playOnly.first().command)

        val cuciOnly = ListeningCommandHelper.getMentionSuggestions("@cu")
        assertEquals(1, cuciOnly.size)
        assertEquals(ListeningCommandHelper.COMMAND_CUCI, cuciOnly.first().command)
        assertEquals(MentionCommandKind.CUCI, cuciOnly.first().kind)

        assertTrue(ListeningCommandHelper.shouldShowMentionSuggestion("@list"))
        assertTrue(ListeningCommandHelper.shouldShowMentionSuggestion("@am"))
        assertFalse(ListeningCommandHelper.shouldShowMentionSuggestion("@listeningbook"))
        assertFalse(ListeningCommandHelper.shouldShowMentionSuggestion("@playmusic"))
        assertFalse(ListeningCommandHelper.shouldShowMentionSuggestion("@cuci 25k kopi @"))
        assertFalse(ListeningCommandHelper.shouldShowMentionSuggestion("@cuci 25k kopi @seabank"))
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

    @Test
    fun resolvesListeningBookTargetFromPendingOrSessionDocuments() {
        assertEquals(
            "doc_2__baru.pdf",
            ListeningCommandHelper.resolveBookDocumentTarget(
                pendingAttachments = listOf("att_1.jpg", "doc_2__baru.pdf"),
                sessionAttachmentsReversed = listOf("doc_1__lama.md")
            )
        )
        assertEquals(
            "doc_1__lama.md",
            ListeningCommandHelper.resolveBookDocumentTarget(
                pendingAttachments = listOf("att_1.jpg"),
                sessionAttachmentsReversed = listOf("att_2.jpg", "doc_1__lama.md", "doc_0__lebih_lama.txt")
            )
        )
        assertEquals(
            null,
            ListeningCommandHelper.resolveBookDocumentTarget(
                pendingAttachments = emptyList(),
                sessionAttachmentsReversed = listOf("att_2.jpg")
            )
        )
    }
}
