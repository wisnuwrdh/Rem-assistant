package com.ecosystemku.assistant.domain.asisten

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningCommandHelperTest {

    @Test
    fun detectsListeningBookCommandWithoutRequiringLlm() {
        assertTrue(ListeningCommandHelper.isListeningBookCommand("@listeningbook"))
        assertTrue(ListeningCommandHelper.isListeningBookCommand("  @ListeningBook bacakan buku ini  "))
        assertTrue(ListeningCommandHelper.isListeningBookCommand("tolong @listeningbook"))

        assertFalse(ListeningCommandHelper.isListeningBookCommand("@listening"))
        assertFalse(ListeningCommandHelper.isListeningBookCommand("tolong bacakan dokumen ini"))
        assertFalse(ListeningCommandHelper.isListeningBookCommand(""))
    }

    @Test
    fun mentionSuggestionAndCompletionWorkCleanly() {
        assertTrue(ListeningCommandHelper.shouldShowMentionSuggestion("@"))
        assertTrue(ListeningCommandHelper.shouldShowMentionSuggestion("@list"))
        assertTrue(ListeningCommandHelper.shouldShowMentionSuggestion("rem @listen"))
        assertFalse(ListeningCommandHelper.shouldShowMentionSuggestion("@listeningbook"))
        assertFalse(ListeningCommandHelper.shouldShowMentionSuggestion("@listeningbook "))
        assertFalse(ListeningCommandHelper.shouldShowMentionSuggestion("halo"))

        assertEquals(
            "@listeningbook ",
            ListeningCommandHelper.applyListeningBookMention("@li")
        )
        assertEquals(
            "rem @listeningbook ",
            ListeningCommandHelper.applyListeningBookMention("rem @")
        )
    }
}
