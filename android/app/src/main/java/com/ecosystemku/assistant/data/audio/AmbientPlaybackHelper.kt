package com.ecosystemku.assistant.data.audio

import java.util.Locale

data class AmbientCommandPlan(
    val label: String,
    val volumes: Map<String, Float>,
    val isResumeOnly: Boolean = false
)

object AmbientPlaybackHelper {

    const val MAX_TIMER_MINUTES = 480 // 8 jam

    private val CHANNEL_ALIASES: Map<String, AmbientChannel> = buildMap {
        AmbientChannel.entries.forEach { ch ->
            put(ch.id.lowercase(Locale.ROOT), ch)
            put(ch.id.replace('_', ' ').lowercase(Locale.ROOT), ch)
            put(ch.label.lowercase(Locale.ROOT), ch)
        }
        // Sinonim Bahasa Indonesia & Inggris
        put("rain", AmbientChannel.RAIN)
        put("gerimis", AmbientChannel.RAIN)
        put("hujan deras", AmbientChannel.RAIN)
        put("rain window", AmbientChannel.RAIN_WINDOW)
        put("rain on window", AmbientChannel.RAIN_WINDOW)
        put("hujan kaca", AmbientChannel.RAIN_WINDOW)
        put("hujan atap", AmbientChannel.RAIN_WINDOW)
        put("hujan di jendela", AmbientChannel.RAIN_WINDOW)
        put("hujan di kaca", AmbientChannel.RAIN_WINDOW)
        put("thunder", AmbientChannel.STORM)
        put("thunderstorm", AmbientChannel.STORM)
        put("guntur", AmbientChannel.STORM)
        put("badai", AmbientChannel.STORM)
        put("ocean", AmbientChannel.WAVES)
        put("sea", AmbientChannel.WAVES)
        put("pantai", AmbientChannel.WAVES)
        put("laut", AmbientChannel.WAVES)
        put("river", AmbientChannel.STREAM)
        put("brook", AmbientChannel.STREAM)
        put("aliran air", AmbientChannel.STREAM)
        put("air mengalir", AmbientChannel.STREAM)
        put("kapal", AmbientChannel.BOAT)
        put("breeze", AmbientChannel.WIND)
        put("blizzard", AmbientChannel.SNOW_WIND)
        put("snow", AmbientChannel.SNOW_WIND)
        put("salju", AmbientChannel.SNOW_WIND)
        put("badai salju", AmbientChannel.SNOW_WIND)
        put("bird", AmbientChannel.BIRDS)
        put("kicau", AmbientChannel.BIRDS)
        put("hutan", AmbientChannel.BIRDS)
        put("forest", AmbientChannel.BIRDS)
        put("cricket", AmbientChannel.CRICKETS)
        put("summer night", AmbientChannel.CRICKETS)
        put("malam musim panas", AmbientChannel.CRICKETS)
        put("frog", AmbientChannel.FROGS)
        put("katak", AmbientChannel.FROGS)
        put("kodok", AmbientChannel.FROGS)
        put("wind chime", AmbientChannel.FURIN)
        put("wind chimes", AmbientChannel.FURIN)
        put("windchime", AmbientChannel.FURIN)
        put("chime", AmbientChannel.FURIN)
        put("furin", AmbientChannel.FURIN)
        put("fūrin", AmbientChannel.FURIN)
        put("lonceng", AmbientChannel.FURIN)
        put("fire", AmbientChannel.FIREPLACE)
        put("campfire", AmbientChannel.FIREPLACE)
        put("perapian", AmbientChannel.FIREPLACE)
        put("api", AmbientChannel.FIREPLACE)
        put("cafe", AmbientChannel.COFFEE_SHOP)
        put("coffee", AmbientChannel.COFFEE_SHOP)
        put("coffee shop", AmbientChannel.COFFEE_SHOP)
        put("kopi", AmbientChannel.COFFEE_SHOP)
        put("kedai kopi", AmbientChannel.COFFEE_SHOP)
        put("kota malam", AmbientChannel.CITY)
        put("perkotaan", AmbientChannel.CITY)
        put("kereta api", AmbientChannel.TRAIN)
        put("typing", AmbientChannel.KEYBOARD)
        put("ketik", AmbientChannel.KEYBOARD)
        put("keyboard mekanikal", AmbientChannel.KEYBOARD)
        put("mechanical keyboard", AmbientChannel.KEYBOARD)
        put("brown", AmbientChannel.BROWN_NOISE)
        put("soft noise", AmbientChannel.BROWN_NOISE)
        put("pink", AmbientChannel.PINK_NOISE)
        put("white", AmbientChannel.WHITE_NOISE)
        put("fan", AmbientChannel.SOFT_FAN)
        put("kipas", AmbientChannel.SOFT_FAN)
        put("clock", AmbientChannel.CLOCK_TICK)
        put("pendulum", AmbientChannel.CLOCK_TICK)
        put("jam", AmbientChannel.CLOCK_TICK)
        put("detak", AmbientChannel.CLOCK_TICK)
        put("musik", AmbientChannel.CUSTOM_MUSIC)
        put("musik ambient", AmbientChannel.CUSTOM_MUSIC)
        put("custom", AmbientChannel.CUSTOM_MUSIC)
        put("custom music", AmbientChannel.CUSTOM_MUSIC)
    }

    private val PRESET_ALIASES: List<Pair<String, String>> = listOf(
        "hujan malam" to "builtin_rain_night",
        "rain night" to "builtin_rain_night",
        "pagi hutan" to "builtin_forest_morning",
        "forest morning" to "builtin_forest_morning",
        "pantai tenang" to "builtin_calm_beach",
        "calm beach" to "builtin_calm_beach",
        "fokus kafe" to "builtin_focus_cafe",
        "focus cafe" to "builtin_focus_cafe",
        "kereta malam" to "builtin_night_train",
        "night train" to "builtin_night_train",
        "tepi sungai" to "builtin_riverside",
        "riverside" to "builtin_riverside",
        "perpustakaan tenang" to "builtin_quiet_library",
        "perpustakaan" to "builtin_quiet_library",
        "library" to "builtin_quiet_library",
        "quiet library" to "builtin_quiet_library",
        "musim panas jepang" to "builtin_japanese_summer",
        "japanese summer" to "builtin_japanese_summer",
        "malam salju" to "builtin_snowy_night",
        "snowy night" to "builtin_snowy_night"
    )

    private val COMBINED_DURATION_REGEX = Regex(
        """^\s*(\d+(?:[.,]\d+)?)\s*(?:h|hr|hrs|hour|hours|jam)\s*(?:(?:dan|and)\s*)?(\d+)\s*(?:m|min|mins|minute|minutes|menit)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val SINGLE_DURATION_REGEX = Regex(
        """^\s*(\d+(?:[.,]\d+)?)\s*(s|sec|secs|second|seconds|detik|m|min|mins|minute|minutes|menit|h|hr|hrs|hour|hours|jam)?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val INLINE_DURATION_REGEX = Regex(
        """(?i)(?:^|\s)(?:selama|for|durasi)?\s*(\d+(?:[.,]\d+)?\s*(?:jam|hour|hours|h|menit|min|mins|m|detik|sec|s)(?:\s+\d+\s*(?:menit|min|m))?)\s*$"""
    )

    fun parseDurationMinutes(raw: String?): Int? {
        val clean = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (clean.isEmpty()) return null
        if (clean in setOf("0", "mati", "off", "nonstop", "unlimited", "tanpa batas", "selamanya", "none", "-")) {
            return 0
        }
        val normalized = clean.replace(Regex("""^(selama|for|durasi)\s+"""), "").trim()

        COMBINED_DURATION_REGEX.matchEntire(normalized)?.let { m ->
            val hours = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            val mins = m.groupValues[2].toIntOrNull() ?: return null
            val total = (hours * 60.0 + mins).toInt()
            return if (total <= 0) 0 else total.coerceIn(1, MAX_TIMER_MINUTES)
        }

        SINGLE_DURATION_REGEX.matchEntire(normalized)?.let { m ->
            val value = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            if (value <= 0.0) return 0
            val unit = m.groupValues[2].lowercase(Locale.ROOT)
            val minutes = when (unit) {
                "h", "hr", "hrs", "hour", "hours", "jam" -> kotlin.math.round(value * 60.0).toInt()
                "s", "sec", "secs", "second", "seconds", "detik" -> kotlin.math.ceil(value / 60.0).toInt()
                else -> kotlin.math.round(value).toInt()
            }
            return minutes.coerceIn(1, MAX_TIMER_MINUTES)
        }
        return null
    }

    /**
     * Jika LLM memasukkan durasi di ujung query (mis. "hujan malam 2 jam"),
     * pisahkan menjadi query bersih + durasi menit.
     */
    fun splitQueryAndDuration(rawQuery: String, explicitDurationRaw: String? = null): Pair<String, Int?> {
        val explicit = parseDurationMinutes(explicitDurationRaw)
        val trimmed = rawQuery.trim()
        if (explicit != null) {
            return trimmed to explicit
        }
        val m = INLINE_DURATION_REGEX.find(trimmed)
        if (m != null) {
            val parsed = parseDurationMinutes(m.groupValues[1])
            if (parsed != null) {
                val stripped = trimmed.removeRange(m.range).trim().trimEnd(',', ';', '|', '-')
                return stripped to parsed
            }
        }
        // Handle query that is purely a duration (e.g. "[DEVICE:AMBIENT|2 jam]")
        val pureDuration = parseDurationMinutes(trimmed)
        if (pureDuration != null) {
            return "" to pureDuration
        }
        return trimmed to null
    }

    fun resolveCommand(
        rawQuery: String,
        customMixes: List<AmbientMixPreset>,
        currentVolumes: Map<String, Float>,
        randomSeed: Int = (System.currentTimeMillis() and 0x7FFF).toInt()
    ): AmbientCommandPlan? {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
            .replace(Regex("""^(putar|nyalakan|nyalain|mainkan|hidupkan|set|play)\s+"""), "")
            .replace(Regex("""^(suara\s+alam|ambient|suara)\s+"""), "")
            .trim()

        if (q.isEmpty() || q in setOf("lanjut", "lanjutkan", "resume", "nyala", "aktif")) {
            val sanitized = AmbientStateCodec.sanitizeVolumes(currentVolumes)
            if (sanitized.isNotEmpty()) {
                return AmbientCommandPlan(label = "Suara Alam", volumes = sanitized, isResumeOnly = true)
            }
            val fallback = AmbientPresets.BUILT_IN.first()
            return AmbientCommandPlan(label = fallback.name, volumes = fallback.volumes)
        }

        if (q in setOf("acak", "random", "bebas", "terserah")) {
            val all = AmbientPresets.BUILT_IN + customMixes
            val pick = all[kotlin.math.abs(randomSeed) % all.size]
            return AmbientCommandPlan(label = pick.name, volumes = pick.volumes)
        }

        // 1. Exact match custom mix
        customMixes.firstOrNull { it.name.trim().lowercase(Locale.ROOT) == q }?.let { mix ->
            val clean = AmbientStateCodec.sanitizeVolumes(mix.volumes)
            if (clean.isNotEmpty()) return AmbientCommandPlan(label = mix.name, volumes = clean)
        }

        // 2. Exact match built-in preset name/id/alias
        val presetId = PRESET_ALIASES.firstOrNull { it.first == q }?.second
        AmbientPresets.BUILT_IN.firstOrNull {
            it.id.lowercase(Locale.ROOT) == q ||
                it.name.lowercase(Locale.ROOT) == q ||
                (presetId != null && it.id == presetId)
        }?.let { preset ->
            return AmbientCommandPlan(label = preset.name, volumes = preset.volumes)
        }

        // 3. Parse multi-channel mix (separated by +, comma, semicolon, or " dan "/" and ")
        val parts = q.split(Regex("""\s*(?:\+|,|;|\bdan\b|\band\b)\s*"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val resolvedChannels = linkedMapOf<String, Float>()
        val resolvedLabels = mutableListOf<String>()
        for (part in parts) {
            val parsed = parseSingleChannelSpec(part) ?: continue
            resolvedChannels[parsed.first.id] = parsed.second
            if (parsed.first.label !in resolvedLabels) {
                resolvedLabels.add(parsed.first.label)
            }
        }
        if (resolvedChannels.isNotEmpty()) {
            val label = when {
                resolvedLabels.size == 1 -> resolvedLabels.first()
                resolvedLabels.size == 2 -> "${resolvedLabels[0]} + ${resolvedLabels[1]}"
                else -> "${resolvedLabels[0]} + ${resolvedLabels[1]} +${resolvedLabels.size - 2}"
            }
            return AmbientCommandPlan(label = label, volumes = resolvedChannels)
        }

        // 4. Fuzzy contains match on custom mixes & built-in presets
        customMixes.firstOrNull { mix ->
            val name = mix.name.trim().lowercase(Locale.ROOT)
            name.contains(q) || q.contains(name)
        }?.let { mix ->
            val clean = AmbientStateCodec.sanitizeVolumes(mix.volumes)
            if (clean.isNotEmpty()) return AmbientCommandPlan(label = mix.name, volumes = clean)
        }

        AmbientPresets.BUILT_IN.firstOrNull { preset ->
            val name = preset.name.lowercase(Locale.ROOT)
            name.contains(q) || q.contains(name)
        }?.let { preset ->
            return AmbientCommandPlan(label = preset.name, volumes = preset.volumes)
        }

        // 5. Substring match on channel aliases (longest alias first)
        val sortedAliases = CHANNEL_ALIASES.entries.sortedByDescending { it.key.length }
        val matched = linkedMapOf<String, Float>()
        val matchedLabels = mutableListOf<String>()
        var remaining = q
        for ((alias, ch) in sortedAliases) {
            if (alias.length < 3) continue
            val regex = Regex("""(?i)\b${Regex.escape(alias)}\b""")
            if (regex.containsMatchIn(remaining) && ch.id !in matched) {
                matched[ch.id] = 0.6f
                matchedLabels.add(ch.label)
                remaining = regex.replace(remaining, " ")
            }
        }
        if (matched.isNotEmpty()) {
            val label = matchedLabels.take(2).joinToString(" + ") +
                if (matchedLabels.size > 2) " +${matchedLabels.size - 2}" else ""
            return AmbientCommandPlan(label = label, volumes = matched)
        }

        return null
    }

    private fun parseSingleChannelSpec(raw: String): Pair<AmbientChannel, Float>? {
        val volRegex = Regex("""[:=]\s*(\d+(?:\.\d+)?)\s*(%?)\s*$|\s+(\d{1,3})\s*%$""")
        val volMatch = volRegex.find(raw)
        val volume = if (volMatch != null) {
            val numStr = volMatch.groupValues[1].ifBlank { volMatch.groupValues[3] }
            val hasPct = volMatch.groupValues[2] == "%" || volMatch.groupValues[3].isNotEmpty()
            val num = numStr.toFloatOrNull() ?: 0.6f
            val normalized = if (hasPct || num > 1.0f) num / 100f else num
            normalized.coerceIn(0.05f, 1f)
        } else {
            0.6f
        }
        val namePart = (if (volMatch != null) raw.removeRange(volMatch.range) else raw)
            .trim()
            .lowercase(Locale.ROOT)
        if (namePart.isEmpty()) return null
        val channel = CHANNEL_ALIASES[namePart]
            ?: AmbientChannel.entries.firstOrNull {
                it.label.lowercase(Locale.ROOT) == namePart || it.id == namePart
            }
            ?: return null
        return channel to volume
    }

    fun formatDurationId(minutes: Int): String {
        if (minutes <= 0) return "tanpa batas"
        val hours = minutes / 60
        val remMins = minutes % 60
        return when {
            hours > 0 && remMins > 0 -> "$hours jam $remMins menit"
            hours > 0 -> "$hours jam"
            else -> "$remMins menit"
        }
    }
}
