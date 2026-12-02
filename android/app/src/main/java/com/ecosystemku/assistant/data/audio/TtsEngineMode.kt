package com.ecosystemku.assistant.data.audio

enum class TtsEngineMode(
    val key: String,
    val label: String,
    val description: String
) {
    AUTO(
        key = "auto",
        label = "Otomatis",
        description = "Urutan: ElevenLabs (jika API Key & Voice ID terisi) → Fish Audio (jika API Key terisi) → Supertonic 3 lokal → Android TTS (id-ID) → klip bawaan."
    ),
    ELEVENLABS(
        key = "elevenlabs",
        label = "ElevenLabs",
        description = "Suara natural ElevenLabs berbahasa Indonesia (Chat & Mode Call) dengan API Key & Voice ID."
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
    private val URL_REGEX = Regex("""https?://[^\s)\]]+""", RegexOption.IGNORE_CASE)
    private val ABBREV_SD_REGEX = Regex("""(?i)\bs/d\b""")
    private val ABBREV_WORD_REGEX = Regex("""(?i)\b(yg|dgn|utk|dll|dsb|dst)\b""")
    private val CURRENCY_REGEX = Regex(
        """(?i)\b(?:rp\.?|idr)\s*([0-9][0-9.,]*)(?:\s*(miliar|m|jt|juta|rb|ribu|k)\b)?"""
    )
    private val ISO_DATE_REGEX = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")
    private val TIME_REGEX = Regex("""(?i)(?:(jam|pukul)\s+)?(?<![0-9:])([01]?\d|2[0-3]):([0-5]\d)(?![0-9:])""")
    private val PERCENT_REGEX = Regex("""(\d+(?:[.,]\d+)?)\s*%""")
    private val ORDINAL_REGEX = Regex("""(?i)\bke-(\d{1,6})\b""")
    private val THOUSANDS_REGEX = Regex("""\b\d{1,3}(?:\.\d{3})+\b""")
    private val DECIMAL_REGEX = Regex("""\b(\d+)[,.](\d{1,2})\b(?!\.)""")
    private val INTEGER_REGEX = Regex("""\b(\d{1,12})\b""")
    private val NEWLINE_REGEX = Regex("""\n+""")
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")
    private val TRAILING_CENTS_REGEX = Regex("""[.,]00$""")
    private val NON_DIGIT_REGEX = Regex("""[^0-9]""")

    private val SMALL_WORDS = arrayOf(
        "nol", "satu", "dua", "tiga", "empat", "lima",
        "enam", "tujuh", "delapan", "sembilan", "sepuluh", "sebelas"
    )
    private val MONTHS_ID = arrayOf(
        "", "januari", "februari", "maret", "april", "mei", "juni",
        "juli", "agustus", "september", "oktober", "november", "desember"
    )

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

        text = URL_REGEX.replace(text, "tautan")
        text = ABBREV_SD_REGEX.replace(text, "sampai dengan")
        text = ABBREV_WORD_REGEX.replace(text) { m ->
            when (m.groupValues[1].lowercase()) {
                "yg" -> "yang"
                "dgn" -> "dengan"
                "utk" -> "untuk"
                "dll" -> "dan lain-lain"
                "dsb" -> "dan sebagainya"
                "dst" -> "dan seterusnya"
                else -> m.value
            }
        }

        text = CURRENCY_REGEX.replace(text) { m ->
            val rawNum = m.groupValues[1]
            val suffix = m.groupValues[2].lowercase()
            formatRupiahSpoken(rawNum, suffix)
        }

        text = ISO_DATE_REGEX.replace(text) { m ->
            val year = m.groupValues[1].toLongOrNull() ?: return@replace m.value
            val month = m.groupValues[2].toIntOrNull() ?: return@replace m.value
            val day = m.groupValues[3].toIntOrNull() ?: return@replace m.value
            if (month !in 1..12 || day !in 1..31) return@replace m.value
            "${numberToWordsId(day.toLong())} ${MONTHS_ID[month]} ${numberToWordsId(year)}"
        }

        text = TIME_REGEX.replace(text) { m ->
            val prefix = m.groupValues[1].lowercase().ifBlank { "jam" }
            val hour = m.groupValues[2].toIntOrNull() ?: return@replace m.value
            val minute = m.groupValues[3].toIntOrNull() ?: return@replace m.value
            val hourWords = numberToWordsId(hour.toLong())
            if (minute == 0) "$prefix $hourWords" else "$prefix $hourWords lewat ${numberToWordsId(minute.toLong())}"
        }

        text = PERCENT_REGEX.replace(text) { m ->
            "${spokenDecimalString(m.groupValues[1])} persen"
        }

        text = ORDINAL_REGEX.replace(text) { m ->
            val n = m.groupValues[1].toLongOrNull() ?: return@replace m.value
            if (n == 1L) "pertama" else "ke${numberToWordsId(n)}"
        }

        text = THOUSANDS_REGEX.replace(text) { m ->
            val n = m.value.replace(".", "").toLongOrNull() ?: return@replace m.value
            numberToWordsId(n)
        }

        text = DECIMAL_REGEX.replace(text) { m ->
            val intPart = m.groupValues[1].toLongOrNull() ?: return@replace m.value
            val fracPart = digitsToWordByDigit(m.groupValues[2])
            "${numberToWordsId(intPart)} koma $fracPart"
        }

        text = INTEGER_REGEX.replace(text) { m ->
            val n = m.groupValues[1].toLongOrNull() ?: return@replace m.value
            numberToWordsId(n)
        }

        return text
            .replace(NEWLINE_REGEX, ". ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun numberToWordsId(value: Long): String {
        if (value < 0L) return "minus ${numberToWordsId(-value)}"
        if (value < 12L) return SMALL_WORDS[value.toInt()]
        if (value < 20L) return "${numberToWordsId(value - 10L)} belas"
        if (value < 100L) {
            val tens = numberToWordsId(value / 10L)
            val rem = value % 10L
            return if (rem == 0L) "$tens puluh" else "$tens puluh ${numberToWordsId(rem)}"
        }
        if (value < 200L) {
            val rem = value % 100L
            return if (rem == 0L) "seratus" else "seratus ${numberToWordsId(rem)}"
        }
        if (value < 1_000L) {
            val hundreds = numberToWordsId(value / 100L)
            val rem = value % 100L
            return if (rem == 0L) "$hundreds ratus" else "$hundreds ratus ${numberToWordsId(rem)}"
        }
        if (value < 2_000L) {
            val rem = value % 1_000L
            return if (rem == 0L) "seribu" else "seribu ${numberToWordsId(rem)}"
        }
        if (value < 1_000_000L) {
            val thousands = numberToWordsId(value / 1_000L)
            val rem = value % 1_000L
            return if (rem == 0L) "$thousands ribu" else "$thousands ribu ${numberToWordsId(rem)}"
        }
        if (value < 1_000_000_000L) {
            val millions = numberToWordsId(value / 1_000_000L)
            val rem = value % 1_000_000L
            return if (rem == 0L) "$millions juta" else "$millions juta ${numberToWordsId(rem)}"
        }
        if (value < 1_000_000_000_000L) {
            val billions = numberToWordsId(value / 1_000_000_000L)
            val rem = value % 1_000_000_000L
            return if (rem == 0L) "$billions miliar" else "$billions miliar ${numberToWordsId(rem)}"
        }
        val trillions = numberToWordsId(value / 1_000_000_000_000L)
        val rem = value % 1_000_000_000_000L
        return if (rem == 0L) "$trillions triliun" else "$trillions triliun ${numberToWordsId(rem)}"
    }

    private fun digitsToWordByDigit(digits: String): String {
        return digits.mapNotNull { ch ->
            ch.digitToIntOrNull()?.let { SMALL_WORDS[it] }
        }.joinToString(" ")
    }

    private fun spokenDecimalString(raw: String): String {
        val clean = raw.replace(TRAILING_CENTS_REGEX, "").trim()
        val sepIdx = clean.indexOfFirst { it == ',' || it == '.' }
        if (sepIdx >= 0 && clean.count { it == ',' || it == '.' } == 1 && clean.length - sepIdx - 1 in 1..2) {
            val intPart = clean.substring(0, sepIdx).toLongOrNull()
            val fracPart = clean.substring(sepIdx + 1)
            if (intPart != null && fracPart.all { it.isDigit() }) {
                return "${numberToWordsId(intPart)} koma ${digitsToWordByDigit(fracPart)}"
            }
        }
        val digits = clean.replace(NON_DIGIT_REGEX, "")
        val num = digits.toLongOrNull() ?: return clean
        return numberToWordsId(num)
    }

    private fun formatRupiahSpoken(rawNum: String, suffix: String): String {
        if (suffix.isNotEmpty()) {
            val spokenUnit = when (suffix) {
                "miliar", "m" -> "miliar"
                "jt", "juta" -> "juta"
                "rb", "ribu", "k" -> "ribu"
                else -> ""
            }
            val spokenNum = spokenDecimalString(rawNum)
            return if (spokenUnit.isNotEmpty()) "$spokenNum $spokenUnit rupiah" else "$spokenNum rupiah"
        }

        val withoutCents = rawNum.replace(TRAILING_CENTS_REGEX, "")
        val digits = withoutCents.replace(NON_DIGIT_REGEX, "")
        val amount = digits.toLongOrNull() ?: return "$rawNum rupiah"
        return "${numberToWordsId(amount)} rupiah"
    }
}
