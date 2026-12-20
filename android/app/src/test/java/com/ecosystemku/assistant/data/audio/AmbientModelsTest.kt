package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientModelsTest {

    @Test
    fun codecDecode_fallsBackOnCorruptOrEmptyJson() {
        val empty = AmbientStateCodec.decode("")
        assertTrue(empty.volumes.isEmpty())
        assertTrue(empty.customMixes.isEmpty())
        assertEquals(0, empty.lastTimerMinutes)

        val corrupt = AmbientStateCodec.decode("{invalid")
        assertTrue(corrupt.volumes.isEmpty())
        assertEquals(0, corrupt.lastTimerMinutes)
    }

    @Test
    fun codecRoundTrip_clampsVolumesAndFiltersUnknownChannels() {
        val raw = AmbientPersistedState(
            volumes = mapOf(
                "rain" to 1.8f,
                "wind" to 0.0f,
                "unknown_channel" to 0.7f,
                "birds" to Float.NaN,
                "waves" to -0.3f
            ),
            customMixes = listOf(
                AmbientMixPreset("m1", "  Tidur Nyenyak  ", mapOf("rain" to 0.6f, "bogus" to 0.5f)),
                AmbientMixPreset("m2", "Empty Mix", mapOf("rain" to 0f)),
                AmbientMixPreset("m3", "BuiltIn Fake", mapOf("rain" to 0.5f), isBuiltIn = true)
            ),
            lastTimerMinutes = 99
        )
        val decoded = AmbientStateCodec.decode(AmbientStateCodec.encode(raw))
        assertEquals(mapOf("rain" to 1f), decoded.volumes)
        assertEquals(1, decoded.customMixes.size)
        assertEquals("Tidur Nyenyak", decoded.customMixes[0].name)
        assertEquals(mapOf("rain" to 0.6f), decoded.customMixes[0].volumes)
        assertFalse(decoded.customMixes[0].isBuiltIn)
        assertEquals(0, decoded.lastTimerMinutes)
    }

    @Test
    fun fadeMultiplier_rampsLinearlyDuringLast15Seconds() {
        assertEquals(1f, AmbientFadeHelper.fadeMultiplier(false, 0), 0.001f)
        assertEquals(1f, AmbientFadeHelper.fadeMultiplier(true, 60), 0.001f)
        assertEquals(1f, AmbientFadeHelper.fadeMultiplier(true, 15), 0.001f)
        assertEquals(0.5f, AmbientFadeHelper.fadeMultiplier(true, 7) + (0.5f / 15f), 0.001f)
        assertEquals(0f, AmbientFadeHelper.fadeMultiplier(true, 0), 0.001f)
        assertEquals(0f, AmbientFadeHelper.fadeMultiplier(true, -5), 0.001f)
    }

    @Test
    fun duckAndEffectiveGain_handleCallModeAndSpeaking() {
        assertEquals(1f, AmbientFadeHelper.duckMultiplier(false, false), 0.001f)
        assertEquals(0.30f, AmbientFadeHelper.duckMultiplier(false, true), 0.001f)
        assertEquals(0f, AmbientFadeHelper.duckMultiplier(true, false), 0.001f)
        assertEquals(0f, AmbientFadeHelper.duckMultiplier(true, true), 0.001f)

        val duckedFade = AmbientFadeHelper.effectiveGain(
            timerEnabled = true,
            remainingSeconds = 10,
            isCallModeActive = false,
            isSpeaking = true
        )
        assertEquals((10f / 15f) * 0.30f, duckedFade, 0.001f)
    }

    @Test
    fun formatRemaining_formatsMmSs() {
        assertEquals("00:00", AmbientFadeHelper.formatRemaining(-3))
        assertEquals("00:15", AmbientFadeHelper.formatRemaining(15))
        assertEquals("29:59", AmbientFadeHelper.formatRemaining(29 * 60 + 59))
    }

    @Test
    fun builtInPresets_onlyReferenceValidChannels() {
        assertTrue(AmbientPresets.BUILT_IN.isNotEmpty())
        AmbientPresets.BUILT_IN.forEach { preset ->
            assertTrue(preset.volumes.isNotEmpty())
            preset.volumes.forEach { (id, vol) ->
                assertTrue("Unknown channel: $id", id in AmbientChannel.validIds)
                assertTrue("Invalid volume for $id: $vol", vol in 0.01f..1f)
            }
        }
    }
}
