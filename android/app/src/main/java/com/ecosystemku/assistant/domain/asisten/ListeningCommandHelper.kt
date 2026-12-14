package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.local.ChatDocumentProcessor

data class MentionCommandSuggestion(
    val command: String,
    val description: String,
    val isMusic: Boolean = false
)

object ListeningCommandHelper {
    const val COMMAND_LISTENING_BOOK = "@listeningbook"
    const val COMMAND_PLAY_MUSIC = "@playmusic"

    private val LISTENING_BOOK_REGEX = Regex("""(?i)(?:^|\s)@listeningbook(?:\s|$)""")
    private val PLAY_MUSIC_REGEX = Regex("""(?i)(?:^|\s)@playmusic(?:\s|$)""")

    private val ALL_SUGGESTIONS = listOf(
        MentionCommandSuggestion(
            command = COMMAND_LISTENING_BOOK,
            description = "Bacakan dokumen PDF/MD offline (gratis, tanpa LLM)",
            isMusic = false
        ),
        MentionCommandSuggestion(
            command = COMMAND_PLAY_MUSIC,
            description = "Putar musik lokal dari HP (gratis, tanpa LLM)",
            isMusic = true
        )
    )

    fun isListeningBookCommand(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return LISTENING_BOOK_REGEX.containsMatchIn(trimmed)
    }

    fun isPlayMusicCommand(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return PLAY_MUSIC_REGEX.containsMatchIn(trimmed)
    }

    fun extractPlayMusicQuery(text: String): String {
        return text.trim()
            .replace(Regex("""(?i)@playmusic\b"""), " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    fun getMentionSuggestions(input: String): List<MentionCommandSuggestion> {
        val token = trailingMentionToken(input) ?: return emptyList()
        return ALL_SUGGESTIONS.filter { item ->
            item.command.startsWith(token, ignoreCase = true) &&
                !token.equals(item.command, ignoreCase = true)
        }
    }

    fun shouldShowMentionSuggestion(input: String): Boolean =
        getMentionSuggestions(input).isNotEmpty()

    fun applyCommandMention(input: String, command: String): String {
        val token = trailingMentionToken(input)
        if (token == null) {
            return if (input.isBlank()) "$command " else "${input.trimEnd()} $command "
        }
        val idx = input.lastIndexOf(token)
        val prefix = if (idx >= 0) input.substring(0, idx) else ""
        return "${prefix}$command "
    }

    fun applyListeningBookMention(input: String): String =
        applyCommandMention(input, COMMAND_LISTENING_BOOK)

    fun resolveBookDocumentTarget(
        pendingAttachments: List<String>,
        sessionAttachmentsReversed: List<String>
    ): String? {
        return pendingAttachments.firstOrNull { ChatDocumentProcessor.isDocumentAttachment(it) }
            ?: sessionAttachmentsReversed.firstOrNull { ChatDocumentProcessor.isDocumentAttachment(it) }
    }

    private fun trailingMentionToken(input: String): String? {
        if (input.isEmpty()) return null
        val lastWhitespace = input.indexOfLast { it.isWhitespace() }
        val token = input.substring(lastWhitespace + 1)
        return if (token.startsWith("@")) token else null
    }
}
