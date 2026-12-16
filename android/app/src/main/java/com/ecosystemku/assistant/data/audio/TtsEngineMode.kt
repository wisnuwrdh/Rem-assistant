package com.ecosystemku.assistant.data.audio

import java.util.Locale

enum class TtsEngineMode(
    val key: String,
    val label: String,
    val description: String
) {
    AUTO(
        key = "auto",
        label = "Otomatis",
        description = "Memakai Cloud TTS (ElevenLabs → Fish Audio), otomatis beralih ke Piper Lokal jika offline/belum diatur, lalu klip bawaan Rem."
    ),
    ELEVENLABS(
        key = "elevenlabs",
        label = "ElevenLabs",
        description = "Suara natural ElevenLabs Cloud untuk Chat & Mode Telepon dengan dukungan multi-bahasa."
    ),
    FISH_AUDIO(
        key = "fish_audio",
        label = "Fish Audio",
        description = "Suara Fish Audio Cloud untuk Chat & Mode Telepon dengan dukungan multi-bahasa."
    ),
    LOCAL_PIPER(
        key = "local_piper",
        label = "Lokal (Piper)",
        description = "Mesin TTS offline lokal Piper (sherpa-onnx) tanpa koneksi internet menggunakan model yang diimpor."
    ),
    CLIPS_ONLY(
        key = "clips_only",
        label = "Klip Bawaan",
        description = "Hanya memutar klip suara karakter pendek (.mp3) bawaan Rem tanpa TTS cloud maupun lokal."
    );

    companion object {
        fun fromKey(raw: String?): TtsEngineMode {
            val clean = raw?.trim().orEmpty()
            if (clean.equals("supertonic", ignoreCase = true) ||
                clean.equals("android_tts", ignoreCase = true)
            ) {
                return AUTO
            }
            return entries.firstOrNull { it.key.equals(clean, ignoreCase = true) } ?: AUTO
        }
    }
}

enum class TtsProviderId(
    val key: String,
    val label: String
) {
    ELEVENLABS(key = "elevenlabs", label = "ElevenLabs"),
    FISH_AUDIO(key = "fish_audio", label = "Fish Audio");

    companion object {
        fun fromKey(raw: String?): TtsProviderId? =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }
    }
}

data class SpeechSegment(
    val text: String,
    val languageCode: String
)

object TtsLanguagePreset {
    const val AUTO = "auto"
    const val INDONESIAN = "id"
    const val JAPANESE = "ja"
    const val ENGLISH = "en"

    val QUICK_OPTIONS: List<Pair<String, String>> = listOf(
        AUTO to "Auto (Campuran)",
        INDONESIAN to "Indonesia (id)",
        JAPANESE to "Jepang (ja)",
        ENGLISH to "Inggris (en)"
    )

    fun normalizeCode(raw: String?, fallback: String = INDONESIAN): String {
        val clean = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return clean.ifBlank { fallback }
    }

    fun isQuickOption(code: String): Boolean {
        val norm = normalizeCode(code, "")
        return QUICK_OPTIONS.any { it.first == norm }
    }

    fun displayLabel(code: String): String {
        val norm = normalizeCode(code)
        return QUICK_OPTIONS.firstOrNull { it.first == norm }?.second ?: "Kustom ($norm)"
    }
}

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

    private val UPPERCASE_ACRONYM_PRONUNCIATIONS = mapOf(
        "AI" to "e ai",
        "API" to "e pi ai",
        "CPU" to "si pi yu",
        "GPU" to "ji pi yu",
        "HP" to "ha pe",
        "LLM" to "el el em",
        "OS" to "o es",
        "PC" to "pi si",
        "PDF" to "pi di ef",
        "RAM" to "ram",
        "STT" to "es ti ti",
        "TTS" to "ti ti es",
        "TWS" to "ti dabel yu es",
        "UI" to "yu ai",
        "URL" to "yu ar el",
        "UX" to "yu eks"
    )

    private val FOREIGN_WORD_PRONUNCIATIONS = mapOf(
        "account" to "akaun",
        "android" to "android",
        "app" to "ep",
        "apps" to "eps",
        "backup" to "bekap",
        "balance" to "belens",
        "bilingual" to "bailinggual",
        "bluetooth" to "blutut",
        "brainstorming" to "breinstorming",
        "branch" to "brenc",
        "budget" to "bajet",
        "bug" to "bag",
        "burnout" to "bernaut",
        "cache" to "kes",
        "cafe" to "kafe",
        "call" to "kol",
        "cancel" to "kensel",
        "cashflow" to "kesflou",
        "chat" to "cet",
        "chatgpt" to "cet ji pi ti",
        "claude" to "klod",
        "click" to "klik",
        "cloud" to "klaud",
        "coffee" to "kofi",
        "commit" to "komit",
        "content" to "konten",
        "cool" to "kul",
        "dashboard" to "desbord",
        "database" to "databes",
        "deadline" to "dedlain",
        "deepseek" to "dip sik",
        "deploy" to "diploi",
        "design" to "disain",
        "discord" to "diskord",
        "docker" to "doker",
        "download" to "daunlod",
        "draft" to "draf",
        "earphone" to "irfon",
        "elevenlabs" to "ilevenlebs",
        "email" to "imel",
        "error" to "eror",
        "expense" to "ekspens",
        "failover" to "feilover",
        "feature" to "ficer",
        "feedback" to "fidbek",
        "file" to "fail",
        "focus" to "fokus",
        "gemini" to "jeminai",
        "github" to "git hab",
        "good" to "gud",
        "google" to "gugel",
        "guide" to "gaid",
        "habit" to "hebit",
        "headset" to "hedset",
        "healing" to "hiling",
        "hook" to "huk",
        "income" to "inkam",
        "insight" to "insait",
        "ipad" to "aiped",
        "iphone" to "aifon",
        "javascript" to "java skrip",
        "layout" to "leiaut",
        "light" to "lait",
        "link" to "ling",
        "linkedin" to "lingk in",
        "llama" to "lama",
        "loading" to "loding",
        "local" to "lokal",
        "login" to "log in",
        "logout" to "log aut",
        "macbook" to "mekbuk",
        "meeting" to "miting",
        "merge" to "merj",
        "mic" to "maik",
        "microphone" to "maikrofon",
        "mindset" to "maindset",
        "mute" to "myut",
        "native" to "neitif",
        "nice" to "nais",
        "note" to "nout",
        "notes" to "nouts",
        "notion" to "nosyen",
        "offline" to "oflain",
        "okay" to "oke",
        "online" to "onlain",
        "onnx" to "on eks",
        "openai" to "open e ai",
        "overthinking" to "overtingking",
        "pause" to "pos",
        "piper" to "paiper",
        "play" to "plei",
        "playlist" to "pleilist",
        "please" to "plis",
        "podcast" to "podkes",
        "preview" to "privyu",
        "profile" to "profail",
        "project" to "projek",
        "prompt" to "prom",
        "publish" to "pablis",
        "python" to "paiton",
        "qwen" to "kyuwen",
        "react" to "riek",
        "ready" to "redi",
        "release" to "rilis",
        "reminder" to "rimainder",
        "repeat" to "ripit",
        "restore" to "ristor",
        "review" to "rivyu",
        "roadmap" to "rodmep",
        "save" to "seif",
        "schedule" to "skejul",
        "script" to "skrip",
        "scroll" to "skrol",
        "search" to "serc",
        "setting" to "seting",
        "settings" to "setings",
        "setup" to "setap",
        "share" to "syer",
        "sherpa" to "syerpa",
        "shuffle" to "syafel",
        "sleep" to "slip",
        "sorry" to "sori",
        "speaker" to "spiker",
        "spotify" to "spotifai",
        "streaming" to "striming",
        "summary" to "sameri",
        "swipe" to "swaip",
        "tap" to "tep",
        "thank" to "teng",
        "thanks" to "tengs",
        "theme" to "tim",
        "timeline" to "taimlain",
        "timeout" to "taimaut",
        "timer" to "taimer",
        "tool" to "tul",
        "tools" to "tuls",
        "touch" to "tac",
        "trading" to "treding",
        "typescript" to "taip skrip",
        "update" to "apdet",
        "upgrade" to "apgred",
        "upload" to "aplod",
        "user" to "yuser",
        "voice" to "vois",
        "weekend" to "wikend",
        "whatsapp" to "wotsap",
        "wifi" to "waifai",
        "windows" to "windous",
        "wishlist" to "wislist",
        "workflow" to "werkflou",
        "youtube" to "yutub",
        "zoom" to "zum"
    )

    private val ACRONYM_REGEX = Regex(
        """\b(${UPPERCASE_ACRONYM_PRONUNCIATIONS.keys.joinToString("|") { Regex.escape(it) }})\b"""
    )
    private val FOREIGN_WORD_REGEX = Regex(
        """\b(${FOREIGN_WORD_PRONUNCIATIONS.keys.joinToString("|") { Regex.escape(it) }})\b""",
        RegexOption.IGNORE_CASE
    )

    fun applyForeignPronunciationHints(input: String): String {
        if (input.isBlank()) return input
        val withAcronyms = ACRONYM_REGEX.replace(input) { m ->
            UPPERCASE_ACRONYM_PRONUNCIATIONS[m.value] ?: m.value
        }
        return FOREIGN_WORD_REGEX.replace(withAcronyms) { m ->
            FOREIGN_WORD_PRONUNCIATIONS[m.value.lowercase(Locale.ROOT)] ?: m.value
        }
    }

    fun stripMarkdown(raw: String): String = raw
        .replace(BOLD_REGEX, "$1")
        .replace(ITALIC_REGEX, "$1")
        .replace(UNDER_REGEX, "$1")
        .replace(CODE_REGEX, "$1")
        .replace(HEADING_REGEX, "")
        .replace(BULLET_REGEX, ". ")
        .replace("—", ", ")
        .replace("–", ", ")
        .replace(NEWLINE_REGEX, " ")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()

    fun normalizeForLanguage(
        raw: String,
        languageCode: String,
        applyForeignPronunciation: Boolean = false
    ): String {
        val lang = TtsLanguagePreset.normalizeCode(languageCode)
        return if (lang == TtsLanguagePreset.INDONESIAN) {
            normalize(raw, applyForeignPronunciation = applyForeignPronunciation)
        } else {
            stripEmojisAndNonSpeechSymbols(stripMarkdown(raw))
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }
    }

    fun normalize(
        raw: String,
        applyForeignPronunciation: Boolean = false
    ): String {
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

        if (applyForeignPronunciation) {
            text = applyForeignPronunciationHints(text)
        }

        return stripEmojisAndNonSpeechSymbols(text)
            .replace(NEWLINE_REGEX, ". ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun stripEmojisAndNonSpeechSymbols(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val cp = input.codePointAt(i)
            val charCount = Character.charCount(cp)
            val type = Character.getType(cp)
            val isSurrogatePairOrNonBmp = charCount > 1 || cp > 0xFFFF || Character.isSurrogate(input[i])
            val isNonSpeech = isSurrogatePairOrNonBmp ||
                type == Character.OTHER_SYMBOL.toInt() ||
                type == Character.FORMAT.toInt() ||
                cp == 0xFE0E ||
                cp == 0xFE0F ||
                cp == 0x20E3
            if (!isNonSpeech) {
                sb.appendCodePoint(cp)
            }
            i += charCount
        }
        return sb.toString()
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
