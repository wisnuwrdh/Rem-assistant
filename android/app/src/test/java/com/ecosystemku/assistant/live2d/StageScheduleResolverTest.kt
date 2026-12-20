package com.ecosystemku.assistant.live2d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StageScheduleResolverTest {

    @Test
    fun defaultConfig_hasFourOrderedSlotsWithSpecTimes() {
        val cfg = StageScheduleConfig()
        assertFalse(cfg.wallpaperScheduleEnabled)
        assertFalse(cfg.costumeScheduleEnabled)
        assertEquals(4, cfg.slots.size)
        assertEquals(
            listOf("morning", "noon", "afternoon", "night"),
            cfg.slots.map { it.slotId }
        )
        assertEquals(
            listOf(5 * 60, 11 * 60, 15 * 60, 18 * 60 + 30),
            cfg.slots.map { it.startMinuteOfDay }
        )
    }

    @Test
    fun resolveActiveSlotOccurrence_handlesRegularBoundaries() {
        val cfg = StageScheduleConfig()
        val date = LocalDate.of(2026, 12, 20)

        assertEquals(
            StageTimeSlot.MORNING,
            StageScheduleResolver.resolveActiveSlotOccurrence(date, 5 * 60, cfg).slotEnum
        )
        assertEquals(
            StageTimeSlot.MORNING,
            StageScheduleResolver.resolveActiveSlotOccurrence(date, 10 * 60 + 59, cfg).slotEnum
        )
        assertEquals(
            StageTimeSlot.NOON,
            StageScheduleResolver.resolveActiveSlotOccurrence(date, 11 * 60, cfg).slotEnum
        )
        assertEquals(
            StageTimeSlot.NOON,
            StageScheduleResolver.resolveActiveSlotOccurrence(date, 14 * 60 + 59, cfg).slotEnum
        )
        assertEquals(
            StageTimeSlot.AFTERNOON,
            StageScheduleResolver.resolveActiveSlotOccurrence(date, 15 * 60, cfg).slotEnum
        )
        assertEquals(
            StageTimeSlot.AFTERNOON,
            StageScheduleResolver.resolveActiveSlotOccurrence(date, 18 * 60 + 29, cfg).slotEnum
        )
        assertEquals(
            StageTimeSlot.NIGHT,
            StageScheduleResolver.resolveActiveSlotOccurrence(date, 18 * 60 + 30, cfg).slotEnum
        )
        assertEquals(
            StageTimeSlot.NIGHT,
            StageScheduleResolver.resolveActiveSlotOccurrence(date, 23 * 60 + 59, cfg).slotEnum
        )
    }

    @Test
    fun resolveActiveSlotOccurrence_wrapsAroundMidnightUsingPreviousCycleDate() {
        val cfg = StageScheduleConfig()
        val lateNight = StageScheduleResolver.resolveActiveSlotOccurrence(
            nowDate = LocalDate.of(2026, 12, 19),
            nowMinuteOfDay = 23 * 60 + 30,
            config = cfg
        )
        val afterMidnight = StageScheduleResolver.resolveActiveSlotOccurrence(
            nowDate = LocalDate.of(2026, 12, 20),
            nowMinuteOfDay = 2 * 60,
            config = cfg
        )

        assertEquals(StageTimeSlot.NIGHT, afterMidnight.slotEnum)
        assertEquals(LocalDate.of(2026, 12, 19), afterMidnight.cycleDate)
        assertEquals("2026-12-19|night", afterMidnight.cycleKey)
        assertEquals(lateNight.cycleKey, afterMidnight.cycleKey)
    }

    @Test
    fun resolveActiveSlotOccurrence_sortsUnsortedCustomSlotTimes() {
        val cfg = StageScheduleConfig(
            slots = listOf(
                StageScheduleSlotConfig("morning", startMinuteOfDay = 20 * 60),
                StageScheduleSlotConfig("noon", startMinuteOfDay = 12 * 60),
                StageScheduleSlotConfig("afternoon", startMinuteOfDay = 15 * 60),
                StageScheduleSlotConfig("night", startMinuteOfDay = 6 * 60)
            )
        )
        val date = LocalDate.of(2026, 12, 20)

        assertEquals(
            StageTimeSlot.NIGHT,
            StageScheduleResolver.resolveActiveSlotOccurrence(date, 7 * 60, cfg).slotEnum
        )
        assertEquals(
            StageTimeSlot.MORNING,
            StageScheduleResolver.resolveActiveSlotOccurrence(date, 20 * 60 + 30, cfg).slotEnum
        )
    }

    @Test
    fun resolveActiveSlotOccurrence_handlesDuplicateStartTimesDeterministically() {
        val cfg = StageScheduleConfig(
            slots = listOf(
                StageScheduleSlotConfig("morning", startMinuteOfDay = 12 * 60),
                StageScheduleSlotConfig("noon", startMinuteOfDay = 12 * 60),
                StageScheduleSlotConfig("afternoon", startMinuteOfDay = 15 * 60),
                StageScheduleSlotConfig("night", startMinuteOfDay = 18 * 60 + 30)
            )
        )
        val date = LocalDate.of(2026, 12, 20)

        val first = StageScheduleResolver.resolveActiveSlotOccurrence(date, 12 * 60, cfg)
        val second = StageScheduleResolver.resolveActiveSlotOccurrence(date, 12 * 60, cfg)
        assertEquals(first, second)
        assertEquals(StageTimeSlot.NOON, first.slotEnum)
    }

    @Test
    fun codecDecode_fallsBackOnCorruptOrPartialJson() {
        val empty = StageScheduleCodec.decode("")
        assertEquals(4, empty.slots.size)
        assertFalse(empty.wallpaperScheduleEnabled)

        val corrupt = StageScheduleCodec.decode("{bad")
        assertEquals(4, corrupt.slots.size)
        assertFalse(corrupt.costumeScheduleEnabled)

        val partial = StageScheduleCodec.decode(
            """{"wallpaperScheduleEnabled":true,"slots":[{"slotId":"morning","startMinuteOfDay":2000,"wallpaperFile":"  "}]}"""
        )
        assertTrue(partial.wallpaperScheduleEnabled)
        assertEquals(4, partial.slots.size)
        val morning = partial.slots.first { it.slotId == "morning" }
        assertEquals(1439, morning.startMinuteOfDay)
        assertNull(morning.wallpaperFile)
        assertEquals(11 * 60, partial.slots.first { it.slotId == "noon" }.startMinuteOfDay)
    }

    @Test
    fun codecRoundTrip_preservesCustomValues() {
        val original = StageScheduleConfig(
            wallpaperScheduleEnabled = true,
            costumeScheduleEnabled = true,
            slots = listOf(
                StageScheduleSlotConfig("morning", 6 * 60, "slot_morning_1.jpg", "maid"),
                StageScheduleSlotConfig("noon", 12 * 60, null, "custom_kimono"),
                StageScheduleSlotConfig("afternoon", 16 * 60, "slot_afternoon_1.jpg", "swimsuit"),
                StageScheduleSlotConfig("night", 19 * 60, "slot_night_1.jpg", null)
            )
        )
        val encoded = StageScheduleCodec.encode(original)
        val decoded = StageScheduleCodec.decode(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun shouldApplyScheduledChange_respectsEnabledAndLastAppliedKey() {
        assertFalse(
            StageScheduleResolver.shouldApplyScheduledChange(
                enabled = false,
                cycleKey = "2026-12-20|morning",
                lastAppliedKey = null
            )
        )
        assertFalse(
            StageScheduleResolver.shouldApplyScheduledChange(
                enabled = true,
                cycleKey = "2026-12-20|morning",
                lastAppliedKey = "2026-12-20|morning"
            )
        )
        assertTrue(
            StageScheduleResolver.shouldApplyScheduledChange(
                enabled = true,
                cycleKey = "2026-12-20|noon",
                lastAppliedKey = "2026-12-20|morning"
            )
        )
        assertTrue(
            StageScheduleResolver.shouldApplyScheduledChange(
                enabled = true,
                cycleKey = "2026-12-20|morning",
                lastAppliedKey = null
            )
        )
    }

    @Test
    fun sanitizeDeletedCostume_clearsMatchingIdOnly() {
        val cfg = StageScheduleConfig(
            wallpaperScheduleEnabled = true,
            costumeScheduleEnabled = true,
            slots = listOf(
                StageScheduleSlotConfig("morning", 5 * 60, "a.jpg", "custom_1"),
                StageScheduleSlotConfig("noon", 11 * 60, null, "swimsuit"),
                StageScheduleSlotConfig("afternoon", 15 * 60, null, "custom_1"),
                StageScheduleSlotConfig("night", 18 * 60 + 30, null, "custom_2")
            )
        )
        val sanitized = StageScheduleResolver.sanitizeDeletedCostume(cfg, "custom_1")
        assertTrue(sanitized.wallpaperScheduleEnabled)
        assertTrue(sanitized.costumeScheduleEnabled)
        assertNull(sanitized.slots.first { it.slotId == "morning" }.costumeId)
        assertEquals("swimsuit", sanitized.slots.first { it.slotId == "noon" }.costumeId)
        assertNull(sanitized.slots.first { it.slotId == "afternoon" }.costumeId)
        assertEquals("custom_2", sanitized.slots.first { it.slotId == "night" }.costumeId)
    }

    @Test
    fun resolveEffectiveCostumeId_fallsBackToManualThenMaid() {
        val available = setOf("maid", "swimsuit", "custom_1")
        assertEquals(
            "custom_1",
            StageScheduleResolver.resolveEffectiveCostumeId("custom_1", "swimsuit", available)
        )
        assertEquals(
            "swimsuit",
            StageScheduleResolver.resolveEffectiveCostumeId("deleted_id", "swimsuit", available)
        )
        assertEquals(
            "maid",
            StageScheduleResolver.resolveEffectiveCostumeId("deleted_id", "also_deleted", available)
        )
        assertEquals(
            "swimsuit",
            StageScheduleResolver.resolveEffectiveCostumeId(null, "swimsuit", available)
        )
    }

    @Test
    fun resolveEffectiveWallpaperFile_fallsBackWhenFileMissing() {
        val existing = setOf("manual.jpg", "slot_morning.jpg")
        assertEquals(
            "slot_morning.jpg",
            StageScheduleResolver.resolveEffectiveWallpaperFile("slot_morning.jpg", "manual.jpg", existing)
        )
        assertEquals(
            "manual.jpg",
            StageScheduleResolver.resolveEffectiveWallpaperFile("missing.jpg", "manual.jpg", existing)
        )
        assertEquals(
            "manual.jpg",
            StageScheduleResolver.resolveEffectiveWallpaperFile(null, "manual.jpg", existing)
        )
        assertNull(
            StageScheduleResolver.resolveEffectiveWallpaperFile("missing.jpg", "also_missing.jpg", existing)
        )
    }

    @Test
    fun referencedWallpaperFiles_includesManualAndAllNonBlankSlotFiles() {
        val cfg = StageScheduleConfig(
            slots = listOf(
                StageScheduleSlotConfig("morning", 5 * 60, "slot_morning.jpg"),
                StageScheduleSlotConfig("noon", 11 * 60, "  "),
                StageScheduleSlotConfig("afternoon", 15 * 60, "slot_morning.jpg"),
                StageScheduleSlotConfig("night", 18 * 60 + 30, "slot_night.jpg")
            )
        )
        assertEquals(
            setOf("manual.jpg", "slot_morning.jpg", "slot_night.jpg"),
            StageScheduleResolver.referencedWallpaperFiles(cfg, "manual.jpg")
        )
    }

    @Test
    fun formatAndParseMinuteOfDay_roundTrips() {
        assertEquals("05:00", StageScheduleResolver.formatMinuteOfDay(5 * 60))
        assertEquals("18:30", StageScheduleResolver.formatMinuteOfDay(18 * 60 + 30))
        assertEquals("23:59", StageScheduleResolver.formatMinuteOfDay(25 * 60))
        assertEquals(1110, StageScheduleResolver.parseMinuteOfDay("18:30", 0))
        assertEquals(300, StageScheduleResolver.parseMinuteOfDay("invalid", 300))
        assertEquals(300, StageScheduleResolver.parseMinuteOfDay("25:99", 300))
    }
}
