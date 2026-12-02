package com.ecosystemku.assistant.data.audio

enum class TtsEngineMode(
    val key: String,
    val label: String,
    val description: String
) {
    AUTO(
        key = "auto",
        label = "Otomatis",
        description = "Urutan: Fish Audio (jika API Key terisi) → Supertonic 3 lokal (jika model terimpor) → Android TTS (id-ID) → klip bawaan."
    ),
    SUPERTONIC_LOCAL(
        key = "supertonic",
        label = "Supertonic 3 Lokal",
        description = "Suara neural 44.1kHz offline & gratis berbahasa Indonesia (perlu impor model ZIP/folder eksternal)."
    ),
    ANDROID_LOCAL(
        key = "android_tts",
        label = "Android TTS (id-ID)",
        description = "Mesin TextToSpeech bawaan perangkat berbahasa Indonesia, 100% gratis & offline tanpa unduhan tambahan."
    ),
    FISH_AUDIO(
        key = "fish_audio",
        label = "Fish Audio",
        description = "Suara online Fish Audio berbahasa Jepang ([JA]...[/JA]) dengan API Key."
    ),
    CLIPS_ONLY(
        key = "clips_only",
        label = "Klip Bawaan",
        description = "Hanya memutar klip suara karakter pendek (.mp3) bawaan."
    );

    companion object {
        fun fromKey(raw: String?): TtsEngineMode {
            return entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: AUTO
        }
    }
}

data class SupertonicTuningConfig(
    val steps: Int = DEFAULT_STEPS,
    val speed: Float = DEFAULT_SPEED,
    val pitch: Float = DEFAULT_PITCH,
    val blendVoice: String? = null,
    val blendRatio: Float = 0f
) {
    fun clamped(): SupertonicTuningConfig = copy(
        steps = steps.coerceIn(MIN_STEPS, MAX_STEPS),
        speed = speed.coerceIn(MIN_SPEED, MAX_SPEED),
        pitch = pitch.coerceIn(MIN_PITCH, MAX_PITCH),
        blendVoice = blendVoice?.trim()?.takeIf { it.isNotEmpty() },
        blendRatio = if (blendVoice.isNullOrBlank()) 0f else blendRatio.coerceIn(0f, MAX_BLEND_RATIO)
    )

    companion object {
        const val MIN_STEPS = 2
        const val MAX_STEPS = 12
        const val DEFAULT_STEPS = 8
        const val MIN_SPEED = 0.70f
        const val MAX_SPEED = 1.40f
        const val DEFAULT_SPEED = 0.96f
        const val MIN_PITCH = 0.85f
        const val MAX_PITCH = 1.20f
        const val DEFAULT_PITCH = 1.00f
        const val MAX_BLEND_RATIO = 0.80f
    }
}

data class SupertonicModelStatus(
    val isInstalled: Boolean = false,
    val availableVoices: List<String> = emptyList(),
    val selectedVoice: String = "F1",
    val totalSizeBytes: Long = 0L,
    val missingFiles: List<String> = emptyList(),
    val tuning: SupertonicTuningConfig = SupertonicTuningConfig()
)

object IndonesianTtsNormalizer {
    private val BOLD_REGEX = Regex("""\*\*(.*?)\*\*""")
    private val ITALIC_REGEX = Regex("""\*(.*?)\*""")
    private val UNDER_REGEX = Regex("""__(.*?)__""")
    private val CODE_REGEX = Regex("""`([^`]+)`""")
    private val HEADING_REGEX = Regex("""(?m)^#{1,6}\s+""")
    private val BULLET_REGEX = Regex("""\n[-*•]\s+""")
    private val CURRENCY_REGEX = Regex(
        """(?i)\b(?:rp\.?|idr)\s*([0-9][0-9.,]*)(?:\s*(miliar|m|jt|juta|rb|ribu|k)\b)?"""
    )
    private val TIME_REGEX = Regex("""(?i)(?:(jam|pukul)\s+)?(?<![0-9:])([01]?\d|2[0-3]):([0-5]\d)(?![0-9:])""")
    private val PERCENT_REGEX = Regex("""(\d+(?:[.,]\d+)?)\s*%""")

    fun normalize(raw: String): String {
        var text = raw
            .replace(BOLD_REGEX, "$1")
            .replace(ITALIC_REGEX, "$1")
            .replace(UNDER_REGEX, "$1")
            .replace(CODE_REGEX, "$1")
            .replace(HEADING_REGEX, "")
            .replace(BULLET_REGEX, ". ")
            .replace("→", " ke ")
            .replace("->", " ke ")
            .replace("—", ", ")
            .replace("–", ", ")

        text = CURRENCY_REGEX.replace(text) { m ->
            val rawNum = m.groupValues[1]
            val suffix = m.groupValues[2].lowercase()
            formatRupiahSpoken(rawNum, suffix)
        }

        text = TIME_REGEX.replace(text) { m ->
            val prefix = m.groupValues[1].lowercase().ifBlank { "jam" }
            val hour = m.groupValues[2].toIntOrNull() ?: return@replace m.value
            val minute = m.groupValues[3].toIntOrNull() ?: return@replace m.value
            if (minute == 0) "$prefix $hour" else "$prefix $hour lewat $minute"
        }

        text = PERCENT_REGEX.replace(text) { m ->
            val num = m.groupValues[1].replace(".", " koma ").replace(",", " koma ")
            "$num persen"
        }

        return text
            .replace(Regex("""\n+"""), ". ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    private fun formatRupiahSpoken(rawNum: String, suffix: String): String {
        if (suffix.isNotEmpty()) {
            val spokenUnit = when (suffix) {
                "miliar", "m" -> "miliar"
                "jt", "juta" -> "juta"
                "rb", "ribu", "k" -> "ribu"
                else -> ""
            }
            val cleanNum = rawNum
                .replace(Regex("""[.,]00$"""), "")
                .replace(".", " koma ")
                .replace(",", " koma ")
                .trim()
            return if (spokenUnit.isNotEmpty()) "$cleanNum $spokenUnit rupiah" else "$cleanNum rupiah"
        }

        val withoutCents = rawNum.replace(Regex("""[.,]00$"""), "")
        val digits = withoutCents.replace(Regex("""[^0-9]"""), "")
        val amount = digits.toLongOrNull() ?: return "$rawNum rupiah"
        return "${formatCompactAmountWords(amount)} rupiah"
    }

    private fun formatCompactAmountWords(amount: Long): String {
        if (amount <= 0L) return "0"
        val parts = mutableListOf<String>()
        var rem = amount

        if (rem >= 1_000_000_000L) {
            val b = rem / 1_000_000_000L
            parts.add("$b miliar")
            rem %= 1_000_000_000L
        }
        if (rem >= 1_000_000L) {
            val m = rem / 1_000_000L
            parts.add("$m juta")
            rem %= 1_000_000L
        }
        if (rem >= 1_000L) {
            val k = rem / 1_000L
            parts.add(if (k == 1L && parts.isEmpty()) "seribu" else "$k ribu")
            rem %= 1_000L
        }
        if (rem > 0L) {
            parts.add(rem.toString())
        }
        return parts.joinToString(" ")
    }
}
