package com.ecosystemku.assistant.live2d

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

object StageSchedulePrefsKeys {
    const val PREF_SCHEDULE_JSON = "asisten_stage_schedule_json"
    const val PREF_WP_LAST_KEY = "asisten_stage_schedule_wp_last_key"
    const val PREF_COSTUME_LAST_KEY = "asisten_stage_schedule_costume_last_key"
}

enum class StageTimeSlot(
    val id: String,
    val label: String,
    val defaultHour: Int,
    val defaultMinute: Int
) {
    MORNING("morning", "Pagi", 5, 0),
    NOON("noon", "Siang", 11, 0),
    AFTERNOON("afternoon", "Sore", 15, 0),
    NIGHT("night", "Malam", 18, 30);

    val defaultMinuteOfDay: Int
        get() = defaultHour * 60 + defaultMinute

    companion object {
        fun fromId(id: String?): StageTimeSlot? =
            entries.firstOrNull { it.id == id?.trim() }
    }
}

@Serializable
data class StageScheduleSlotConfig(
    val slotId: String,
    val startMinuteOfDay: Int,
    val wallpaperFile: String? = null,
    val costumeId: String? = null
)

@Serializable
data class StageScheduleConfig(
    val wallpaperScheduleEnabled: Boolean = false,
    val costumeScheduleEnabled: Boolean = false,
    val slots: List<StageScheduleSlotConfig> = defaultSlots()
) {
    companion object {
        fun defaultSlots(): List<StageScheduleSlotConfig> =
            StageTimeSlot.entries.map { slot ->
                StageScheduleSlotConfig(
                    slotId = slot.id,
                    startMinuteOfDay = slot.defaultMinuteOfDay
                )
            }
    }
}

data class ResolvedSlotOccurrence(
    val slot: StageScheduleSlotConfig,
    val slotEnum: StageTimeSlot,
    val cycleDate: LocalDate,
    val cycleKey: String
)

object StageScheduleCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun decode(rawJson: String?): StageScheduleConfig {
        if (rawJson.isNullOrBlank()) return StageScheduleConfig()
        val parsed = runCatching {
            json.decodeFromString<StageScheduleConfig>(rawJson)
        }.getOrNull() ?: return StageScheduleConfig()
        return normalize(parsed)
    }

    fun encode(config: StageScheduleConfig): String =
        json.encodeToString(normalize(config))

    fun normalize(config: StageScheduleConfig): StageScheduleConfig {
        val byId = config.slots
            .mapNotNull { slot ->
                val enumSlot = StageTimeSlot.fromId(slot.slotId) ?: return@mapNotNull null
                enumSlot.id to slot
            }
            .toMap()

        val normalizedSlots = StageTimeSlot.entries.map { enumSlot ->
            val raw = byId[enumSlot.id]
            StageScheduleSlotConfig(
                slotId = enumSlot.id,
                startMinuteOfDay = (raw?.startMinuteOfDay ?: enumSlot.defaultMinuteOfDay).coerceIn(0, 1439),
                wallpaperFile = raw?.wallpaperFile?.trim()?.takeIf { it.isNotEmpty() },
                costumeId = raw?.costumeId?.trim()?.takeIf { it.isNotEmpty() }
            )
        }

        return config.copy(slots = normalizedSlots)
    }
}
