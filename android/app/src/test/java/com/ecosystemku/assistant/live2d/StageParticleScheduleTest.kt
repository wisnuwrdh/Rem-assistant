package com.ecosystemku.assistant.live2d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StageParticleScheduleTest {

    @Test
    fun particleEnums_fallbackSafelyOnUnknownIds() {
        assertEquals(StageParticleEffect.SAKURA, StageParticleEffect.fromIdOrDefault("sakura"))
        assertEquals(StageParticleEffect.FIREFLIES, StageParticleEffect.fromIdOrDefault("FIREFLIES"))
        assertEquals(StageParticleEffect.NONE, StageParticleEffect.fromIdOrDefault("unknown_fx"))
        assertNull(StageParticleEffect.fromIdOrNull("unknown_fx"))
        assertNull(StageParticleEffect.fromIdOrNull("  "))

        assertEquals(StageParticleDensity.LOW, StageParticleDensity.fromIdOrDefault("low"))
        assertEquals(StageParticleDensity.HIGH, StageParticleDensity.fromIdOrDefault("HIGH"))
        assertEquals(StageParticleDensity.MEDIUM, StageParticleDensity.fromIdOrDefault("weird"))
    }

    @Test
    fun codecDecode_acceptsLegacyJsonWithoutParticleFields() {
        val legacyJson = """
            {
              "wallpaperScheduleEnabled": true,
              "costumeScheduleEnabled": false,
              "slots": [
                {"slotId": "morning", "startMinuteOfDay": 360, "wallpaperFile": "a.jpg", "costumeId": "maid"}
              ]
            }
        """.trimIndent()
        val decoded = StageScheduleCodec.decode(legacyJson)
        assertTrue(decoded.wallpaperScheduleEnabled)
        assertFalse(decoded.costumeScheduleEnabled)
        assertFalse(decoded.particleScheduleEnabled)
        assertEquals(4, decoded.slots.size)
        assertNull(decoded.slots.first { it.slotId == "morning" }.particleEffect)
        assertEquals("a.jpg", decoded.slots.first { it.slotId == "morning" }.wallpaperFile)
    }

    @Test
    fun codecNormalize_clearsBlankOrUnknownParticleId() {
        val cfg = StageScheduleConfig(
            particleScheduleEnabled = true,
            slots = listOf(
                StageScheduleSlotConfig("morning", 5 * 60, particleEffect = "sakura"),
                StageScheduleSlotConfig("noon", 11 * 60, particleEffect = "  "),
                StageScheduleSlotConfig("afternoon", 15 * 60, particleEffect = "meteor_invalid"),
                StageScheduleSlotConfig("night", 18 * 60 + 30, particleEffect = "FIREFLIES")
            )
        )
        val normalized = StageScheduleCodec.normalize(cfg)
        assertEquals("sakura", normalized.slots.first { it.slotId == "morning" }.particleEffect)
        assertNull(normalized.slots.first { it.slotId == "noon" }.particleEffect)
        assertNull(normalized.slots.first { it.slotId == "afternoon" }.particleEffect)
        assertEquals("fireflies", normalized.slots.first { it.slotId == "night" }.particleEffect)
    }

    @Test
    fun resolveEffectiveParticleEffect_prefersValidSlotThenManualThenNone() {
        assertEquals(
            "snow",
            StageScheduleResolver.resolveEffectiveParticleEffect("snow", "sakura")
        )
        assertEquals(
            "sakura",
            StageScheduleResolver.resolveEffectiveParticleEffect(null, "sakura")
        )
        assertEquals(
            "sakura",
            StageScheduleResolver.resolveEffectiveParticleEffect("invalid_fx", "sakura")
        )
        assertEquals(
            "none",
            StageScheduleResolver.resolveEffectiveParticleEffect("invalid_fx", "also_invalid")
        )
    }

    @Test
    fun codecRoundTrip_preservesParticleScheduleAndSlotEffects() {
        val original = StageScheduleConfig(
            wallpaperScheduleEnabled = false,
            costumeScheduleEnabled = true,
            particleScheduleEnabled = true,
            slots = listOf(
                StageScheduleSlotConfig("morning", 5 * 60, null, "maid", "sakura"),
                StageScheduleSlotConfig("noon", 11 * 60, null, null, "none"),
                StageScheduleSlotConfig("afternoon", 15 * 60, null, "swimsuit", "autumn"),
                StageScheduleSlotConfig("night", 18 * 60 + 30, null, null, "fireflies")
            )
        )
        val decoded = StageScheduleCodec.decode(StageScheduleCodec.encode(original))
        assertEquals(original, decoded)
    }
}
