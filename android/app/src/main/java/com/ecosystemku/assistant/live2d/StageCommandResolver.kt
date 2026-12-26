package com.ecosystemku.assistant.live2d

import com.ecosystemku.assistant.domain.asisten.TargetResolution
import java.util.Locale

data class StageParticleCommand(
    val effect: StageParticleEffect? = null,
    val density: StageParticleDensity? = null
)

object StageCommandResolver {

    private val COSTUME_PREFIXES = listOf(
        "ganti ke ", "ubah ke ", "pindah ke ", "pakai ", "ganti ",
        "kostum ", "baju ", "pakaian ", "outfit ", "costume ", "ke "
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
            "matikan", "mati", "nonaktif", "hilangkan", "hapus", "tanpa", "berhenti", "bersihkan", "stop", "off", "none"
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
        "tampilkan", "tampil", "munculkan", "muncul", "aktifkan", "aktif", "lihatkan", "buka", "show", "visible", "on"
    )

    fun resolveCostume(
        query: String,
        availableCostumes: List<CostumeOption>
    ): TargetResolution<CostumeOption> {
        if (availableCostumes.isEmpty()) return TargetResolution.NotFound
        val rawNorm = normalizeText(query)
        if (rawNorm.isEmpty()) return TargetResolution.NotFound

        val stripped = stripCostumePrefixes(rawNorm)
        val slug = stripped.replace(NON_ALNUM, "_").trim('_')

        // 1. Exact id or displayName match
        val exact = availableCostumes.firstOrNull { opt ->
            val optId = opt.id.lowercase(Locale.ROOT)
            val optName = normalizeText(opt.displayName)
            optId == rawNorm || optId == stripped || optId == slug || optName == rawNorm || optName == stripped
        }
        if (exact != null) return TargetResolution.Found(exact)

        // 2. Substring match on displayName or id words
        val subMatches = availableCostumes.filter { opt ->
            val optName = normalizeText(opt.displayName)
            val optIdWords = opt.id.lowercase(Locale.ROOT).replace('_', ' ')
            stripped.isNotEmpty() && (optName.contains(stripped) || optIdWords.contains(stripped))
        }
        if (subMatches.size == 1) return TargetResolution.Found(subMatches.first())
        if (subMatches.size > 1) return TargetResolution.Ambiguous(subMatches)

        // 3. Built-in alias match (only if query didn't match any costume name directly)
        for ((builtInId, aliases) in BUILT_IN_ALIASES) {
            if (aliases.any { containsTerm(stripped, it) }) {
                val match = availableCostumes.firstOrNull { it.id == builtInId }
                if (match != null) return TargetResolution.Found(match)
            }
        }

        // 4. Token-subset match
        val qTokens = stripped.split(' ').filter { it.length >= 2 }.toSet()
        if (qTokens.isNotEmpty()) {
            val tokenMatches = availableCostumes.filter { opt ->
                val optTokens = (normalizeText(opt.displayName) + " " + opt.id.replace('_', ' '))
                    .split(' ')
                    .filter { it.isNotEmpty() }
                    .toSet()
                qTokens.all { qt -> optTokens.any { it.contains(qt) } }
            }
            if (tokenMatches.size == 1) return TargetResolution.Found(tokenMatches.first())
            if (tokenMatches.size > 1) return TargetResolution.Ambiguous(tokenMatches)
        }

        return TargetResolution.NotFound
    }

    fun resolveParticle(
        effectQuery: String,
        densityQuery: String? = null
    ): StageParticleCommand {
        val normEffect = normalizeText(effectQuery)
        val normDensity = normalizeText(densityQuery.orEmpty())

        val explicitDensity = matchDensity(normDensity)
        val inferredDensity = explicitDensity ?: matchDensity(normEffect)
        val matchedEffect = matchEffect(normEffect)

        return StageParticleCommand(
            effect = matchedEffect,
            density = inferredDensity
        )
    }

    /**
     * Mengembalikan `true` jika panggung harus disembunyikan, `false` jika ditampilkan,
     * atau `null` jika perintah tidak dikenali.
     */
    fun resolveStageHidden(query: String): Boolean? {
        val norm = normalizeText(query)
        if (norm.isEmpty()) return null
        if (HIDE_KEYWORDS.any { containsTerm(norm, it) }) return true
        if (SHOW_KEYWORDS.any { containsTerm(norm, it) }) return false
        return null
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

    private fun stripCostumePrefixes(input: String): String {
        var current = input
        var changed = true
        while (changed) {
            changed = false
            for (prefix in COSTUME_PREFIXES) {
                if (current.startsWith(prefix)) {
                    current = current.removePrefix(prefix).trim()
                    changed = true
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
