package com.ecosystemku.assistant.data.audio

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object AmbientPrefsKeys {
    const val PREF_AMBIENT_STATE_JSON = "asisten_ambient_state_json"
    const val PREF_AMBIENT_CUSTOM_FILE = "asisten_ambient_custom_music_file"
    const val PREF_AMBIENT_CUSTOM_LABEL = "asisten_ambient_custom_music_label"
    const val CUSTOM_MUSIC_DIR = "ambient_custom"
}

enum class AmbientChannelKind {
    BUNDLED_ASSET,
    PROCEDURAL_BROWN_NOISE,
    PROCEDURAL_PINK_NOISE,
    PROCEDURAL_WHITE_NOISE,
    PROCEDURAL_SOFT_FAN,
    PROCEDURAL_CLOCK_TICK,
    CUSTOM_FILE
}

enum class AmbientChannel(
    val id: String,
    val label: String,
    val subtitle: String,
    val assetPath: String? = null,
    val kind: AmbientChannelKind = AmbientChannelKind.BUNDLED_ASSET
) {
    RAIN("rain", "Hujan", "Rintik hujan lembut", "ambient/rain.ogg"),
    RAIN_WINDOW("rain_window", "Hujan Jendela", "Rintik hujan di kaca", "ambient/rain-window.mp3"),
    STORM("storm", "Petir", "Gemuruh jauh", "ambient/storm.ogg"),
    WAVES("waves", "Ombak", "Debur pantai tenang", "ambient/waves.ogg"),
    STREAM("stream", "Sungai", "Aliran sungai tenang", "ambient/stream.ogg"),
    BOAT("boat", "Perahu", "Riak air & kayu perahu", "ambient/boat.ogg"),
    WIND("wind", "Angin", "Hembusan sepoi", "ambient/wind.ogg"),
    SNOW_WIND("snow_wind", "Angin Salju", "Hembusan dingin musim salju", "ambient/snow-wind.mp3"),
    BIRDS("birds", "Burung", "Kicau pagi hutan", "ambient/birds.ogg"),
    CRICKETS("crickets", "Jangkrik", "Suasana malam", "ambient/summer-night.ogg"),
    FROGS("frogs", "Katak Malam", "Suara katak di tepi kolam", "ambient/frogs.mp3"),
    FURIN("furin", "Lonceng Angin", "Denting fūrin musim panas", "ambient/furin.mp3"),
    FIREPLACE("fireplace", "Api Unggun", "Gemeretak hangat", "ambient/fireplace.ogg"),
    COFFEE_SHOP("coffee_shop", "Kafe", "Suasana fokus hangat", "ambient/coffee-shop.ogg"),
    CITY("city", "Kota", "Suasana kota tenang", "ambient/city.ogg"),
    TRAIN("train", "Kereta", "Laju kereta berirama", "ambient/train.ogg"),
    KEYBOARD("keyboard", "Ketikan", "Ketikan mekanikal fokus", "ambient/keyboard.mp3"),
    BROWN_NOISE("brown_noise", "Soft Noise", "Dengung rendah fokus", null, AmbientChannelKind.PROCEDURAL_BROWN_NOISE),
    PINK_NOISE("pink_noise", "Pink Noise", "Noise lembut meredam bising", null, AmbientChannelKind.PROCEDURAL_PINK_NOISE),
    WHITE_NOISE("white_noise", "White Noise", "Noise netral untuk fokus", null, AmbientChannelKind.PROCEDURAL_WHITE_NOISE),
    SOFT_FAN("soft_fan", "Kipas Angin", "Hembusan kipas ruangan", null, AmbientChannelKind.PROCEDURAL_SOFT_FAN),
    CLOCK_TICK("clock_tick", "Detak Jam", "Irama pendulum perpustakaan", null, AmbientChannelKind.PROCEDURAL_CLOCK_TICK),
    CUSTOM_MUSIC("custom_music", "Musik Ambient", "Impor MP3/OGG (mis. Lyria 3)", null, AmbientChannelKind.CUSTOM_FILE);

    val isProcedural: Boolean
        get() = kind == AmbientChannelKind.PROCEDURAL_BROWN_NOISE ||
            kind == AmbientChannelKind.PROCEDURAL_PINK_NOISE ||
            kind == AmbientChannelKind.PROCEDURAL_WHITE_NOISE ||
            kind == AmbientChannelKind.PROCEDURAL_SOFT_FAN ||
            kind == AmbientChannelKind.PROCEDURAL_CLOCK_TICK

    companion object {
        val validIds: Set<String> = entries.map { it.id }.toSet()

        fun fromId(id: String?): AmbientChannel? =
            entries.firstOrNull { it.id == id?.trim() }
    }
}

@Serializable
data class AmbientMixPreset(
    val id: String,
    val name: String,
    val volumes: Map<String, Float> = emptyMap(),
    val isBuiltIn: Boolean = false
)

@Serializable
data class AmbientPersistedState(
    val volumes: Map<String, Float> = emptyMap(),
    val customMixes: List<AmbientMixPreset> = emptyList(),
    val lastTimerMinutes: Int = 0
)

data class AmbientUiState(
    val isPlaying: Boolean = false,
    val volumes: Map<String, Float> = emptyMap(),
    val customMixes: List<AmbientMixPreset> = emptyList(),
    val timerMinutes: Int = 0,
    val remainingSeconds: Int = 0,
    val customMusicFile: String? = null,
    val customMusicLabel: String? = null,
    val activeLabel: String? = null
) {
    val hasActiveVolume: Boolean
        get() = volumes.values.any { it > 0.005f }

    val activeChannelCount: Int
        get() = volumes.values.count { it > 0.005f }
}

object AmbientPresets {
    const val MAX_TIMER_MINUTES: Int = AmbientPlaybackHelper.MAX_TIMER_MINUTES
    val TIMER_OPTIONS_MINUTES: List<Int> = listOf(0, 15, 30, 45, 60, 120)

    val BUILT_IN: List<AmbientMixPreset> = listOf(
        AmbientMixPreset(
            id = "builtin_rain_night",
            name = "Hujan Malam",
            volumes = mapOf(
                AmbientChannel.RAIN.id to 0.65f,
                AmbientChannel.STORM.id to 0.25f,
                AmbientChannel.CRICKETS.id to 0.20f
            ),
            isBuiltIn = true
        ),
        AmbientMixPreset(
            id = "builtin_forest_morning",
            name = "Pagi Hutan",
            volumes = mapOf(
                AmbientChannel.BIRDS.id to 0.55f,
                AmbientChannel.WIND.id to 0.30f
            ),
            isBuiltIn = true
        ),
        AmbientMixPreset(
            id = "builtin_calm_beach",
            name = "Pantai Tenang",
            volumes = mapOf(
                AmbientChannel.WAVES.id to 0.70f,
                AmbientChannel.WIND.id to 0.25f
            ),
            isBuiltIn = true
        ),
        AmbientMixPreset(
            id = "builtin_focus_cafe",
            name = "Fokus Kafe",
            volumes = mapOf(
                AmbientChannel.COFFEE_SHOP.id to 0.50f,
                AmbientChannel.RAIN.id to 0.35f,
                AmbientChannel.BROWN_NOISE.id to 0.20f
            ),
            isBuiltIn = true
        ),
        AmbientMixPreset(
            id = "builtin_night_train",
            name = "Kereta Malam",
            volumes = mapOf(
                AmbientChannel.TRAIN.id to 0.65f,
                AmbientChannel.RAIN_WINDOW.id to 0.45f,
                AmbientChannel.WIND.id to 0.15f
            ),
            isBuiltIn = true
        ),
        AmbientMixPreset(
            id = "builtin_riverside",
            name = "Tepi Sungai",
            volumes = mapOf(
                AmbientChannel.STREAM.id to 0.60f,
                AmbientChannel.BIRDS.id to 0.40f,
                AmbientChannel.WIND.id to 0.20f
            ),
            isBuiltIn = true
        ),
        AmbientMixPreset(
            id = "builtin_quiet_library",
            name = "Perpustakaan Tenang",
            volumes = mapOf(
                AmbientChannel.FIREPLACE.id to 0.40f,
                AmbientChannel.CLOCK_TICK.id to 0.25f,
                AmbientChannel.PINK_NOISE.id to 0.20f,
                AmbientChannel.RAIN_WINDOW.id to 0.30f
            ),
            isBuiltIn = true
        ),
        AmbientMixPreset(
            id = "builtin_japanese_summer",
            name = "Musim Panas Jepang",
            volumes = mapOf(
                AmbientChannel.CRICKETS.id to 0.45f,
                AmbientChannel.FURIN.id to 0.35f,
                AmbientChannel.WIND.id to 0.25f
            ),
            isBuiltIn = true
        ),
        AmbientMixPreset(
            id = "builtin_snowy_night",
            name = "Malam Salju",
            volumes = mapOf(
                AmbientChannel.SNOW_WIND.id to 0.55f,
                AmbientChannel.FIREPLACE.id to 0.45f,
                AmbientChannel.BROWN_NOISE.id to 0.15f
            ),
            isBuiltIn = true
        )
    )
}

object AmbientStateCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun decode(rawJson: String?): AmbientPersistedState {
        if (rawJson.isNullOrBlank()) return AmbientPersistedState()
        val parsed = runCatching {
            json.decodeFromString<AmbientPersistedState>(rawJson)
        }.getOrNull() ?: return AmbientPersistedState()
        return normalize(parsed)
    }

    fun encode(state: AmbientPersistedState): String =
        json.encodeToString(normalize(state))

    fun sanitizeVolumes(raw: Map<String, Float>): Map<String, Float> = buildMap {
        raw.forEach { (id, vol) ->
            if (id in AmbientChannel.validIds && vol.isFinite()) {
                val clamped = vol.coerceIn(0f, 1f)
                if (clamped > 0.005f) {
                    put(id, clamped)
                }
            }
        }
    }

    fun normalize(state: AmbientPersistedState): AmbientPersistedState {
        val cleanedMixes = state.customMixes
            .filter { it.id.isNotBlank() && it.name.isNotBlank() && !it.isBuiltIn }
            .distinctBy { it.id }
            .map { mix ->
                mix.copy(
                    name = mix.name.trim().take(40),
                    volumes = sanitizeVolumes(mix.volumes),
                    isBuiltIn = false
                )
            }
            .filter { it.volumes.isNotEmpty() }
        val cleanTimer = state.lastTimerMinutes.coerceIn(0, AmbientPresets.MAX_TIMER_MINUTES)
        return AmbientPersistedState(
            volumes = sanitizeVolumes(state.volumes),
            customMixes = cleanedMixes,
            lastTimerMinutes = cleanTimer
        )
    }
}
