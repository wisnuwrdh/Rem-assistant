package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.local.ChatDocumentProcessor

enum class MentionCommandKind {
    LISTENING_BOOK,
    PLAY_MUSIC,
    AMBIENT,
    TODO,
    HABIT,
    CUCI
}

data class MentionCommandSuggestion(
    val command: String,
    val description: String,
    val isMusic: Boolean = false,
    val kind: MentionCommandKind = if (isMusic) MentionCommandKind.PLAY_MUSIC else MentionCommandKind.LISTENING_BOOK
)

object ListeningCommandHelper {
    const val COMMAND_LISTENING_BOOK = "@listeningbook"
    const val COMMAND_PLAY_MUSIC = "@playmusic"
    const val COMMAND_AMBIENT = "@ambient"
    const val COMMAND_TODO = "@todo"
    const val COMMAND_HABIT = "@habit"
    const val COMMAND_CUCI = "@cuci"

    private val LISTENING_BOOK_REGEX = Regex("""(?i)(?:^|\s)@listeningbook(?:\s|$)""")
    private val PLAY_MUSIC_REGEX = Regex("""(?i)(?:^|\s)@playmusic(?:\s|$)""")
    private val AMBIENT_REGEX = Regex("""(?i)(?:^|\s)@ambient(?:\s|$)""")
    private val TODO_REGEX = Regex("""(?i)(?:^|\s)@todo(?:\s|$)""")
    private val HABIT_REGEX = Regex("""(?i)(?:^|\s)@habit(?:\s|$)""")
    private val CUCI_REGEX = Regex("""(?i)(?:^|\s)@cuci(?:\s|$)""")

    private val ALL_SUGGESTIONS = listOf(
        MentionCommandSuggestion(
            command = COMMAND_LISTENING_BOOK,
            description = "Bacakan dokumen PDF/MD offline (gratis, tanpa LLM)",
            isMusic = false,
            kind = MentionCommandKind.LISTENING_BOOK
        ),
        MentionCommandSuggestion(
            command = COMMAND_PLAY_MUSIC,
            description = "Putar musik lokal dari HP (gratis, tanpa LLM)",
            isMusic = true,
            kind = MentionCommandKind.PLAY_MUSIC
        ),
        MentionCommandSuggestion(
            command = COMMAND_AMBIENT,
            description = "Putar/stop suara alam (mis. @ambient hujan 30m)",
            kind = MentionCommandKind.AMBIENT
        ),
        MentionCommandSuggestion(
            command = COMMAND_TODO,
            description = "Tambah/centang to-do Daily OS (tanpa LLM)",
            kind = MentionCommandKind.TODO
        ),
        MentionCommandSuggestion(
            command = COMMAND_HABIT,
            description = "Centang habit hari ini di Daily OS (tanpa LLM)",
            kind = MentionCommandKind.HABIT
        ),
        MentionCommandSuggestion(
            command = COMMAND_CUCI,
            description = "Catat transaksi cepat CuciMoney+ (mis. @cuci 25k kopi)",
            kind = MentionCommandKind.CUCI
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

    fun isAmbientCommand(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return AMBIENT_REGEX.containsMatchIn(trimmed)
    }

    fun isTodoCommand(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return TODO_REGEX.containsMatchIn(trimmed)
    }

    fun isHabitCommand(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return HABIT_REGEX.containsMatchIn(trimmed)
    }

    fun isCuciCommand(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return CUCI_REGEX.containsMatchIn(trimmed)
    }

    fun isQuickActionMentionCommand(text: String): Boolean {
        return isAmbientCommand(text) ||
            isTodoCommand(text) ||
            isHabitCommand(text) ||
            isCuciCommand(text)
    }

    fun extractPlayMusicQuery(text: String): String {
        return text.trim()
            .replace(Regex("""(?i)@playmusic\b"""), " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    fun getMentionSuggestions(input: String): List<MentionCommandSuggestion> {
        val token = trailingMentionToken(input) ?: return emptyList()
        val lastWhitespace = input.indexOfLast { it.isWhitespace() }
        val prefix = if (lastWhitespace >= 0) input.substring(0, lastWhitespace).trim() else ""
        if (prefix.isNotEmpty() && hasAnyKnownCommand(prefix)) {
            return emptyList()
        }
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

    private fun hasAnyKnownCommand(text: String): Boolean {
        return isListeningBookCommand(text) ||
            isPlayMusicCommand(text) ||
            isQuickActionMentionCommand(text)
    }

    private fun trailingMentionToken(input: String): String? {
        if (input.isEmpty()) return null
        val lastWhitespace = input.indexOfLast { it.isWhitespace() }
        val token = input.substring(lastWhitespace + 1)
        return if (token.startsWith("@")) token else null
    }
}
