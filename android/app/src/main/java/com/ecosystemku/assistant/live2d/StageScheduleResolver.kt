package com.ecosystemku.assistant.live2d

import java.time.LocalDate
import java.util.Locale

object StageScheduleResolver {

    fun resolveActiveSlotOccurrence(
        nowDate: LocalDate,
        nowMinuteOfDay: Int,
        config: StageScheduleConfig
    ): ResolvedSlotOccurrence {
        val clampedMinute = nowMinuteOfDay.coerceIn(0, 1439)
        val normalized = StageScheduleCodec.normalize(config)
        val sorted = normalized.slots.sortedWith(
            compareBy(
                { it.startMinuteOfDay },
                { StageTimeSlot.fromId(it.slotId)?.ordinal ?: Int.MAX_VALUE }
            )
        )
        val matched = sorted.lastOrNull { it.startMinuteOfDay <= clampedMinute }
        val chosen = matched ?: sorted.last()
        val cycleDate = if (matched != null) nowDate else nowDate.minusDays(1)
        val slotEnum = StageTimeSlot.fromId(chosen.slotId) ?: StageTimeSlot.MORNING
        return ResolvedSlotOccurrence(
            slot = chosen,
            slotEnum = slotEnum,
            cycleDate = cycleDate,
            cycleKey = "$cycleDate|${slotEnum.id}"
        )
    }

    fun resolveEffectiveWallpaperFile(
        slotWallpaper: String?,
        manualWallpaper: String?,
        existingFiles: Set<String>
    ): String? {
        val cleanSlot = slotWallpaper?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanSlot != null && cleanSlot in existingFiles) return cleanSlot
        val cleanManual = manualWallpaper?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanManual != null && cleanManual in existingFiles) return cleanManual
        return null
    }

    fun resolveEffectiveCostumeId(
        slotCostumeId: String?,
        manualCostumeId: String,
        availableIds: Set<String>
    ): String {
        val cleanSlot = slotCostumeId?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanSlot != null && cleanSlot in availableIds) return cleanSlot
        val cleanManual = manualCostumeId.trim()
        if (cleanManual.isNotEmpty() && cleanManual in availableIds) return cleanManual
        return CostumePrefsKeys.COSTUME_MAID_ID
    }

    fun resolveEffectiveParticleEffect(
        slotEffect: String?,
        manualEffect: String
    ): String {
        StageParticleEffect.fromIdOrNull(slotEffect)?.let { return it.id }
        return StageParticleEffect.fromIdOrDefault(manualEffect).id
    }

    fun shouldApplyScheduledChange(
        enabled: Boolean,
        cycleKey: String,
        lastAppliedKey: String?
    ): Boolean = enabled && cycleKey != lastAppliedKey

    fun sanitizeDeletedCostume(
        config: StageScheduleConfig,
        deletedCostumeId: String
    ): StageScheduleConfig {
        val target = deletedCostumeId.trim()
        if (target.isEmpty()) return config
        val normalized = StageScheduleCodec.normalize(config)
        val updatedSlots = normalized.slots.map { slot ->
            if (slot.costumeId == target) slot.copy(costumeId = null) else slot
        }
        return normalized.copy(slots = updatedSlots)
    }

    fun referencedWallpaperFiles(
        config: StageScheduleConfig,
        manualWallpaperFile: String?
    ): Set<String> = buildSet {
        manualWallpaperFile?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
        StageScheduleCodec.normalize(config).slots.forEach { slot ->
            slot.wallpaperFile?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
        }
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1439)
        val hour = clamped / 60
        val minute = clamped % 60
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    fun parseMinuteOfDay(hhMm: String, fallbackMinuteOfDay: Int): Int {
        val parts = hhMm.trim().split(":")
        if (parts.size != 2) return fallbackMinuteOfDay.coerceIn(0, 1439)
        val hour = parts[0].toIntOrNull() ?: return fallbackMinuteOfDay.coerceIn(0, 1439)
        val minute = parts[1].toIntOrNull() ?: return fallbackMinuteOfDay.coerceIn(0, 1439)
        if (hour !in 0..23 || minute !in 0..59) return fallbackMinuteOfDay.coerceIn(0, 1439)
        return hour * 60 + minute
    }
}
