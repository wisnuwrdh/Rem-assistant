package com.ecosystemku.assistant.domain.asisten

import java.util.Locale
import kotlin.random.Random

/**
 * Konteks respons chat untuk memilih klip suara bawaan Rem yang paling sesuai
 * sekaligus menjaga rotasi anti-repeat agar pemutaran tidak terasa monoton.
 */
data class ChatVoiceClipContext(
    val userMessage: String,
    val replyText: String = "",
    val expression: String? = null,
    val didRealizeWishlist: Boolean = false,
    val didMutateAction: Boolean = false,
    val didWarn: Boolean = false,
    val didOpenApp: Boolean = false,
    val hasChoices: Boolean = false,
    val isFirstTurn: Boolean = false,
    val isReturnAfterGap: Boolean = false,
    val hourOfDay: Int = 12
)

object RemVoiceClipSelector {
    const val TOTAL_BUNDLED_CLIPS = 124
    const val CHAT_HISTORY_LIMIT = 5
    const val STAGE_HISTORY_LIMIT = 3

    val ACK_CLIPS = listOf("ack_1.mp3", "ack_3.mp3", "ack_4.mp3", "ack_5.mp3")
    val ACTION_DONE_CLIPS = listOf(
        "action_done_1.mp3",
        "action_done_2.mp3",
        "action_done_3.mp3",
        "action_done_4.mp3",
        "action_done_5.mp3"
    )
    val ACTION_WISHLIST_CLIPS = listOf("action_wishlist_1.mp3", "action_wishlist_2.mp3")
    val ACTION_WARN_CLIPS = listOf("action_warn_1.mp3", "action_warn_2.mp3")
    val CHOICES_CLIPS = listOf("chat_choices_1.mp3", "chat_choices_2.mp3", "chat_choices_3.mp3")

    val GREET_MORNING_CLIPS = listOf("greet_morning.mp3", "greet_morning_2.mp3")
    val GREET_AFTERNOON_CLIPS = listOf("greet_afternoon.mp3", "greet_afternoon_2.mp3")
    val GREET_NIGHT_CLIPS = listOf("greet_night.mp3", "greet_night_2.mp3")
    val GREET_RETURN_CLIPS = listOf("greet_return_1.mp3", "greet_return_2.mp3", "greet_return_3.mp3")
    val THANKS_CLIPS = listOf("thanks_1.mp3", "thanks_2.mp3")
    val GOODNIGHT_CLIPS = listOf("goodnight_1.mp3", "goodnight_2.mp3")

    val EXPLAIN_CLIPS = listOf(
        "chat_explain_1.mp3",
        "chat_explain_2.mp3",
        "chat_explain_3.mp3",
        "chat_explain_4.mp3",
        "chat_explain_5.mp3",
        "chat_explain_6.mp3"
    )
    val SMILE_CLIPS = listOf(
        "chat_smile_1.mp3",
        "chat_smile_2.mp3",
        "chat_smile_3.mp3",
        "chat_smile_4.mp3",
        "chat_smile_5.mp3",
        "chat_smile_6.mp3"
    )
    val NEUTRAL_CLIPS = listOf("chat_neutral_1.mp3", "chat_neutral_2.mp3")
    val SAD_CLIPS = listOf("chat_sad_1.mp3", "chat_sad_2.mp3", "chat_sad_3.mp3", "chat_sad_4.mp3")
    val CRY_CLIPS = listOf("chat_cry_1.mp3", "chat_cry_2.mp3", "chat_cry_3.mp3")
    val UPSET_CLIPS = listOf("chat_upset_1.mp3", "chat_upset_2.mp3", "chat_upset_3.mp3", "chat_upset_4.mp3")
    val ENCOURAGE_CLIPS = listOf("chat_encourage_1.mp3", "chat_encourage_2.mp3", "chat_encourage_3.mp3", "chat_encourage_4.mp3")
    val HAPPY_CLIPS = listOf("chat_happy_1.mp3", "chat_happy_2.mp3", "chat_happy_3.mp3", "chat_happy_4.mp3")
    val APPEAL_CLIPS = listOf("chat_appeal_1.mp3", "chat_appeal_2.mp3", "chat_appeal_3.mp3")
    val PROUD_CLIPS = listOf("chat_proud_1.mp3", "chat_proud_2.mp3", "chat_proud_3.mp3", "chat_proud_4.mp3")
    val SERIOUS_CLIPS = listOf("chat_serious_1.mp3", "chat_serious_2.mp3", "chat_serious_3.mp3")
    val ANGRY_CLIPS = listOf("chat_angry_1.mp3", "chat_angry_2.mp3", "chat_angry_3.mp3", "chat_angry_4.mp3")
    val DOUBT_CLIPS = listOf("chat_doubt_1.mp3", "chat_doubt_2.mp3", "chat_doubt_3.mp3", "chat_doubt_4.mp3")
    val PUZZLE_CLIPS = listOf("chat_puzzle_1.mp3", "chat_puzzle_2.mp3", "chat_puzzle_3.mp3")
    val SURPRISE_CLIPS = listOf("chat_surprise_1.mp3", "chat_surprise_2.mp3", "chat_surprise_3.mp3")
    val SHAME_CLIPS = listOf("chat_shame_1.mp3", "chat_shame_2.mp3", "chat_shame_3.mp3", "chat_shame_4.mp3")
    val NERVOUS_CLIPS = listOf("chat_nervous_1.mp3", "chat_nervous_2.mp3", "chat_nervous_3.mp3", "chat_nervous_4.mp3")
    val SLEEPY_CLIPS = listOf("chat_sleepy_1.mp3", "chat_sleepy_2.mp3")

    private val GOODNIGHT_REGEX = Regex(
        """\b(selamat tidur|tidur dulu|mau tidur|good\s?night|oyasumi|oyasuminasai)\b"""
    )
    private val THANKS_REGEX = Regex(
        """\b(terima\s?kasih|makasih|thanks|thank\s?you|thx|arigatou|nuhun|suwun)\b"""
    )
    private val MORNING_REGEX = Regex("""\b(selamat pagi|ohayou?|good morning)\b|^pagi[!?. ]*$""")
    private val AFTERNOON_REGEX = Regex(
        """\b(selamat siang|selamat sore|konnichiwa|good afternoon)\b|^(siang|sore)[!?. ]*$"""
    )
    private val NIGHT_REGEX = Regex("""\b(selamat malam|konbanwa|good evening)\b|^malam[!?. ]*$""")
    private val SIMPLE_GREETING_REGEX = Regex("""^(?:(?:hai|halo|hello|hi|p|permisi)(?:\s+rem)?|rem)[!?. ]*$""")
    private val SHORT_ACK_REGEX = Regex("""^(?:oke|ok|siap|baik|lanjut|ya|iya|gas|sip)(?:\s+rem)?[!?. ]*$""")
    private val ENCOURAGE_REPLY_REGEX = Regex(
        """\b(semangat|pasti bisa|jangan menyerah|pelan-pelan|rem percaya|rem dukung|rem temani|bisa melewati|jangan berkecil hati)\b"""
    )
    private val STRONG_EMOTIONAL_EXPRS = setOf(
        "sad", "cry", "upset", "angry", "shame", "nervous", "surprise"
    )

    fun resolveCandidatePool(ctx: ChatVoiceClipContext): List<String> {
        if (ctx.didRealizeWishlist) return ACTION_WISHLIST_CLIPS
        if (ctx.didWarn) return ACTION_WARN_CLIPS
        if (ctx.didMutateAction) return ACTION_DONE_CLIPS

        val lowerUser = ctx.userMessage.trim().lowercase(Locale.ROOT)
        if (GOODNIGHT_REGEX.containsMatchIn(lowerUser)) return GOODNIGHT_CLIPS
        if (THANKS_REGEX.containsMatchIn(lowerUser)) return THANKS_CLIPS
        if (MORNING_REGEX.containsMatchIn(lowerUser)) return GREET_MORNING_CLIPS
        if (AFTERNOON_REGEX.containsMatchIn(lowerUser)) return GREET_AFTERNOON_CLIPS
        if (NIGHT_REGEX.containsMatchIn(lowerUser)) return GREET_NIGHT_CLIPS
        if (ctx.isFirstTurn && SIMPLE_GREETING_REGEX.containsMatchIn(lowerUser)) {
            return if (ctx.isReturnAfterGap) GREET_RETURN_CLIPS else greetingPoolForHour(ctx.hourOfDay)
        }
        if (ctx.didOpenApp || SHORT_ACK_REGEX.containsMatchIn(lowerUser)) return ACK_CLIPS

        val exprNorm = ctx.expression?.trim()?.lowercase(Locale.ROOT)
        if (ctx.hasChoices && exprNorm !in STRONG_EMOTIONAL_EXPRS) {
            return CHOICES_CLIPS
        }

        val lowerReply = ctx.replyText.trim().lowercase(Locale.ROOT)
        if (exprNorm !in STRONG_EMOTIONAL_EXPRS && ENCOURAGE_REPLY_REGEX.containsMatchIn(lowerReply)) {
            return ENCOURAGE_CLIPS
        }

        return when (exprNorm) {
            "happy" -> HAPPY_CLIPS
            "appeal" -> APPEAL_CLIPS
            "proud" -> PROUD_CLIPS
            "angry" -> ANGRY_CLIPS
            "serious" -> SERIOUS_CLIPS
            "sad" -> SAD_CLIPS
            "cry" -> CRY_CLIPS
            "upset" -> UPSET_CLIPS
            "surprise" -> SURPRISE_CLIPS
            "doubt" -> DOUBT_CLIPS
            "puzzle" -> PUZZLE_CLIPS
            "shame" -> SHAME_CLIPS
            "nervous" -> NERVOUS_CLIPS
            "nod" -> ACK_CLIPS
            "bow" -> THANKS_CLIPS
            "sleepy" -> SLEEPY_CLIPS
            "wave" -> if (ctx.isReturnAfterGap) GREET_RETURN_CLIPS else greetingPoolForHour(ctx.hourOfDay)
            "explain" -> EXPLAIN_CLIPS
            "smile", "navi" -> SMILE_CLIPS
            else -> if (ctx.replyText.length >= 240) EXPLAIN_CLIPS else NEUTRAL_CLIPS + SMILE_CLIPS
        }
    }

    fun greetingPoolForHour(hour: Int): List<String> = when (hour) {
        in 4..10 -> GREET_MORNING_CLIPS
        in 11..17 -> GREET_AFTERNOON_CLIPS
        else -> GREET_NIGHT_CLIPS
    }

    /**
     * Memilih satu item dari [pool] sambil menghindari item di [recentKeys].
     * Jika seluruh isi [pool] sudah pernah muncul di [recentKeys], fallback memilih
     * item yang paling lama tidak muncul (dan tidak sama dengan item terakhir).
     */
    fun <T> pickWithoutRecentRepeat(
        pool: List<T>,
        recentKeys: ArrayDeque<String>,
        maxHistory: Int,
        random: Random = Random.Default,
        keyOf: (T) -> String
    ): T {
        require(pool.isNotEmpty()) { "Pool klip tidak boleh kosong" }
        if (pool.size == 1) {
            recordRecentKey(recentKeys, keyOf(pool.first()), maxHistory)
            return pool.first()
        }

        val recentSet = recentKeys.toSet()
        val fresh = pool.filter { keyOf(it) !in recentSet }
        val chosen = if (fresh.isNotEmpty()) {
            fresh[random.nextInt(fresh.size)]
        } else {
            val lastKey = recentKeys.lastOrNull()
            val nonImmediate = pool.filter { keyOf(it) != lastKey }
            val candidates = nonImmediate.ifEmpty { pool }
            // Prioritaskan kandidat yang muncul paling awal (paling lama) di riwayat.
            candidates.minByOrNull { item ->
                val idx = recentKeys.indexOfLast { it == keyOf(item) }
                if (idx < 0) -1 else idx
            } ?: candidates[random.nextInt(candidates.size)]
        }

        recordRecentKey(recentKeys, keyOf(chosen), maxHistory)
        return chosen
    }

    private fun recordRecentKey(recentKeys: ArrayDeque<String>, key: String, maxHistory: Int) {
        if (maxHistory <= 0) return
        recentKeys.addLast(key)
        while (recentKeys.size > maxHistory) {
            recentKeys.removeFirst()
        }
    }
}
