package com.ecosystemku.assistant.live2d

enum class StageParticleEffect(
    val id: String,
    val label: String
) {
    NONE("none", "Mati"),
    SAKURA("sakura", "Sakura"),
    LEAVES("leaves", "Daun Hijau"),
    AUTUMN("autumn", "Daun Gugur"),
    RAIN("rain", "Hujan"),
    SNOW("snow", "Salju"),
    BUBBLES("bubbles", "Gelembung"),
    FIREFLIES("fireflies", "Kunang-kunang"),
    EMBERS("embers", "Bara Hangat"),
    SPARKLES("sparkles", "Bintang Rem"),
    BOKEH("bokeh", "Bokeh");

    companion object {
        fun fromIdOrNull(id: String?): StageParticleEffect? {
            val clean = id?.trim()?.lowercase() ?: return null
            if (clean.isEmpty()) return null
            return entries.firstOrNull { it.id == clean }
        }

        fun fromIdOrDefault(id: String?): StageParticleEffect =
            fromIdOrNull(id) ?: NONE
    }
}

enum class StageParticleDensity(
    val id: String,
    val label: String
) {
    LOW("low", "Tipis"),
    MEDIUM("medium", "Sedang"),
    HIGH("high", "Lebat");

    companion object {
        fun fromIdOrDefault(id: String?): StageParticleDensity {
            val clean = id?.trim()?.lowercase() ?: return MEDIUM
            return entries.firstOrNull { it.id == clean } ?: MEDIUM
        }
    }
}
