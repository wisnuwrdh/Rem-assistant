package com.ecosystemku.assistant.domain.asisten

object ListeningCommandHelper {
    const val COMMAND_LISTENING_BOOK = "@listeningbook"
    private val COMMAND_REGEX = Regex("""(?i)(?:^|\s)@listeningbook(?:\s|$)""")

    fun isListeningBookCommand(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return COMMAND_REGEX.containsMatchIn(trimmed)
    }

    fun shouldShowMentionSuggestion(input: String): Boolean {
        val token = trailingMentionToken(input) ?: return false
        return COMMAND_LISTENING_BOOK.startsWith(token, ignoreCase = true) &&
            !token.equals(COMMAND_LISTENING_BOOK, ignoreCase = true)
    }

    fun applyListeningBookMention(input: String): String {
        val token = trailingMentionToken(input)
        if (token == null) {
            return if (input.isBlank()) "$COMMAND_LISTENING_BOOK " else "${input.trimEnd()} $COMMAND_LISTENING_BOOK "
        }
        val idx = input.lastIndexOf(token)
        val prefix = if (idx >= 0) input.substring(0, idx) else ""
        return "${prefix}$COMMAND_LISTENING_BOOK "
    }

    private fun trailingMentionToken(input: String): String? {
        if (input.isEmpty()) return null
        val lastWhitespace = input.indexOfLast { it.isWhitespace() }
        val token = input.substring(lastWhitespace + 1)
        return if (token.startsWith("@")) token else null
    }
}
