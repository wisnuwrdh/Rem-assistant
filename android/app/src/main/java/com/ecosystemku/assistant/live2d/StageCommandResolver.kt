package com.ecosystemku.assistant.live2d

import com.ecosystemku.assistant.domain.asisten.TargetResolution
import java.util.Locale

data class StageParticleCommand(
    val effect: StageParticleEffect? = null,
    val density: StageParticleDensity? = null
)

object StageCommandResolver {

    private val VERB_PREFIXES = listOf(
        "ganti ke", "ubah ke", "pindah ke", "pakai", "ganti", "ubah"
    )
    private val NOUN_PREFIXES = listOf(
        "kostum", "baju", "pakaian", "outfit", "costume"
    )
    private val MULTI_SPACE = Regex("\\s+")
    private val NON_ALNUM = Regex("[^a-z0-9]+")

    private val BUILT_IN_ALIASES: Map<String, List<String>> = mapOf(
        CostumePrefsKeys.COSTUME_MAID_ID to listOf("pelayan", "seragam", "default", "standar", "biasa", "asli", "awal"),
        CostumePrefsKeys.COSTUME_SWIMSUIT_ID to listOf("renang", "bikini", "pantai", "swim")
    )

    private val DENSITY_MATCHERS: List<Pair<StageParticleDensity, List<String>>> = listOf(
        StageParticleDensity.LOW to listOf("tipis", "ringan", "sedikit", "pelan", "halus", "low", "light"),
        StageParticleDensity.HIGH to listOf("lebat", "deras", "banyak", "tebal", "kencang", "high", "heavy"),
        StageParticleDensity.MEDIUM to listOf("sedang", "normal", "biasa", "medium", "med")
    )

    private val EFFECT_MATCHERS: List<Pair<StageParticleEffect, List<String>>> = listOf(
        StageParticleEffect.NONE to listOf(
            "matikan", "mati", "nonaktifkan", "nonaktif", "hilangkan", "hapus", "tanpa", "berhenti", "bersihkan", "stop", "off", "none"
        ),
        StageParticleEffect.AUTUMN to listOf("daun gugur", "musim gugur", "gugur", "autumn", "maple"),
        StageParticleEffect.LEAVES to listOf("daun hijau", "leaves", "leaf", "daun", "hijau"),
        StageParticleEffect.SAKURA to listOf("sakura", "kelopak", "bunga"),
        StageParticleEffect.RAIN to listOf("gerimis", "hujan", "rain"),
        StageParticleEffect.SNOW to listOf("salju", "snow"),
        StageParticleEffect.BUBBLES to listOf("gelembung", "bubbles", "bubble", "sabun"),
        StageParticleEffect.FIREFLIES to listOf("kunang-kunang", "kunang kunang", "kunang", "fireflies", "firefly"),
        StageParticleEffect.EMBERS to listOf("bara hangat", "bara", "embers", "ember", "api"),
        StageParticleEffect.SPARKLES to listOf("bintang rem", "kelap-kelip", "gemerlap", "sparkles", "sparkle", "bintang"),
        StageParticleEffect.BOKEH to listOf("cahaya blur", "bokeh", "orb")
    )

    private val HIDE_KEYWORDS = listOf(
        "sembunyikan", "sembunyi", "hilangkan", "nonaktifkan", "nonaktif", "matikan", "tutup", "hide", "hidden", "off"
    )
    private val SHOW_KEYWORDS = listOf(
        "tampilkan", "tampil", "munculkan", "muncul", "aktifkan", "aktif", "lihatkan", "buka", "show", "visible", "unhide", "on"
    )
    private val NEGATION_KEYWORDS = listOf(
        "jangan", "tidak usah", "ga usah", "gak usah", "gk usah", "batal", "batalin"
    )

    fun resolveCostume(
        query: String,
        availableCostumes: List<CostumeOption>
    ): TargetResolution<CostumeOption> {
        if (availableCostumes.isEmpty()) return TargetResolution.NotFound
        val rawClean = normalizeCostumeText(query)
        if (rawClean.isEmpty()) return TargetResolution.NotFound

        val afterVerbs = stripPrefixes(rawClean, VERB_PREFIXES)
        if (afterVerbs.isEmpty()) return TargetResolution.NotFound

        // 1. Exact id or displayName match (checks both raw and verb-stripped so "pakai baju tidur" hits "Baju Tidur")
        val afterVerbsSlug = afterVerbs.replace(' ', '_')
        val exact = availableCostumes.firstOrNull { opt ->
            val optId = opt.id.lowercase(Locale.ROOT)
            val optName = normalizeCostumeText(opt.displayName)
            optId == rawClean.replace(' ', '_') ||
                optId == afterVerbsSlug ||
                optName == rawClean ||
                optName == afterVerbs
        }
        if (exact != null) return TargetResolution.Found(exact)

        val stripped = stripPrefixes(afterVerbs, NOUN_PREFIXES)
        if (stripped.isEmpty()) return TargetResolution.NotFound

        val strippedExact = availableCostumes.firstOrNull { opt ->
            val optId = opt.id.lowercase(Locale.ROOT)
            val optName = normalizeCostumeText(opt.displayName)
            optId == stripped.replace(' ', '_') || optName == stripped
        }
        if (strippedExact != null) return TargetResolution.Found(strippedExact)

        // 2. Substring match (require length >= 3 or whole-word match for 2-char queries)
        val subMatches = availableCostumes.filter { opt ->
            val optName = normalizeCostumeText(opt.displayName)
            val optIdWords = opt.id.lowercase(Locale.ROOT).replace(NON_ALNUM, " ").trim()
            if (stripped.length >= 3) {
                optName.contains(stripped) || optIdWords.contains(stripped)
            } else if (stripped.length >= 2) {
                containsTerm(optName, stripped) || containsTerm(optIdWords, stripped)
            } else {
                false
            }
        }
        if (subMatches.size == 1) return TargetResolution.Found(subMatches.first())
        if (subMatches.size > 1) return TargetResolution.Ambiguous(subMatches)

        // 3. Token-subset match (runs before built-in aliases so custom "Seragam Pelayan Kafe" wins for "kafe pelayan")
        val qTokens = stripped.split(' ').filter { it.length >= 2 }.toSet()
        if (qTokens.isNotEmpty()) {
            val tokenMatches = availableCostumes.filter { opt ->
                val optTokens = (normalizeCostumeText(opt.displayName) + " " + opt.id.lowercase(Locale.ROOT).replace(NON_ALNUM, " "))
                    .split(' ')
                    .filter { it.isNotEmpty() }
                    .toSet()
                qTokens.all { qt -> optTokens.any { it.contains(qt) } }
            }
            if (tokenMatches.size == 1) return TargetResolution.Found(tokenMatches.first())
            if (tokenMatches.size > 1) return TargetResolution.Ambiguous(tokenMatches)
        }

        // 4. Built-in alias match (collect all matching built-in IDs to detect ambiguity)
        val aliasMatches = BUILT_IN_ALIASES.entries.mapNotNull { (builtInId, aliases) ->
            if (aliases.any { containsTerm(stripped, it) }) {
                availableCostumes.firstOrNull { it.id == builtInId }
            } else null
        }
        if (aliasMatches.size == 1) return TargetResolution.Found(aliasMatches.first())
        if (aliasMatches.size > 1) return TargetResolution.Ambiguous(aliasMatches)

        return TargetResolution.NotFound
    }

    fun resolveParticle(
        effectQuery: String,
        densityQuery: String? = null
    ): StageParticleCommand {
        val normEffect = normalizeCompounds(normalizeText(effectQuery))
        val normDensity = normalizeText(densityQuery.orEmpty())

        val matchedEffect = matchEffect(normEffect)
        val explicitDensity = matchDensity(normDensity)
        val inferredDensity = if (matchedEffect == StageParticleEffect.NONE) {
            null
        } else {
            explicitDensity ?: matchDensity(normEffect)
        }

        return StageParticleCommand(
            effect = matchedEffect,
            density = inferredDensity
        )
    }

    /**
     * Mengembalikan `true` jika panggung harus disembunyikan, `false` jika ditampilkan,
     * atau `null` jika perintah tidak dikenali / ambigu / mengandung negasi.
     */
    fun resolveStageHidden(query: String): Boolean? {
        val norm = normalizeCompounds(normalizeText(query))
        if (norm.isEmpty()) return null
        if (NEGATION_KEYWORDS.any { containsTerm(norm, it) }) return null
        val wantsHide = HIDE_KEYWORDS.any { containsTerm(norm, it) }
        val wantsShow = SHOW_KEYWORDS.any { containsTerm(norm, it) }
        return when {
            wantsHide && !wantsShow -> true
            wantsShow && !wantsHide -> false
            else -> null
        }
    }

    private fun matchDensity(norm: String): StageParticleDensity? {
        if (norm.isEmpty()) return null
        for ((density, terms) in DENSITY_MATCHERS) {
            if (terms.any { containsTerm(norm, it) }) return density
        }
        return null
    }

    private fun matchEffect(norm: String): StageParticleEffect? {
        if (norm.isEmpty()) return null
        for ((effect, terms) in EFFECT_MATCHERS) {
            if (terms.any { containsTerm(norm, it) }) return effect
        }
        return null
    }

    private fun normalizeText(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(MULTI_SPACE, " ")

    private fun normalizeCostumeText(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(NON_ALNUM, " ").replace(MULTI_SPACE, " ").trim()

    private fun normalizeCompounds(raw: String): String =
        raw.replace("non-aktifkan", "nonaktifkan").replace("non-aktif", "nonaktif")

    private fun stripPrefixes(input: String, prefixes: List<String>): String {
        var current = input.trim()
        var changed = true
        while (changed && current.isNotEmpty()) {
            changed = false
            for (prefix in prefixes) {
                if (current == prefix) {
                    return ""
                }
                if (current.startsWith("$prefix ")) {
                    current = current.removePrefix("$prefix ").trim()
                    changed = true
                    break
                }
            }
        }
        return current
    }

    private fun containsTerm(text: String, term: String): Boolean {
        val pattern = Regex("(^|[^a-z0-9])${Regex.escape(term)}([^a-z0-9]|$)")
        return pattern.containsMatchIn(text)
    }
}
