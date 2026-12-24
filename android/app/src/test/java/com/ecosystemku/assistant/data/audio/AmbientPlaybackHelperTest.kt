package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientPlaybackHelperTest {

    @Test
    fun parseDurationMinutes_handlesMinutesHoursCombinedAndUnlimited() {
        assertEquals(25, AmbientPlaybackHelper.parseDurationMinutes("25m"))
        assertEquals(25, AmbientPlaybackHelper.parseDurationMinutes("25 menit"))
        assertEquals(60, AmbientPlaybackHelper.parseDurationMinutes("1h"))
        assertEquals(120, AmbientPlaybackHelper.parseDurationMinutes("2 jam"))
        assertEquals(90, AmbientPlaybackHelper.parseDurationMinutes("1.5 jam"))
        assertEquals(90, AmbientPlaybackHelper.parseDurationMinutes("1 jam 30 menit"))
        assertEquals(90, AmbientPlaybackHelper.parseDurationMinutes("1h30m"))
        assertEquals(2, AmbientPlaybackHelper.parseDurationMinutes("90s"))
        assertEquals(0, AmbientPlaybackHelper.parseDurationMinutes("0"))
        assertEquals(0, AmbientPlaybackHelper.parseDurationMinutes("tanpa batas"))
        assertEquals(AmbientPlaybackHelper.MAX_TIMER_MINUTES, AmbientPlaybackHelper.parseDurationMinutes("24 jam"))
        assertNull(AmbientPlaybackHelper.parseDurationMinutes(""))
    }

    @Test
    fun splitQueryAndDuration_extractsInlineOrPureDuration() {
        val (q1, d1) = AmbientPlaybackHelper.splitQueryAndDuration("hujan malam 2 jam")
        assertEquals("hujan malam", q1)
        assertEquals(120, d1)

        val (q2, d2) = AmbientPlaybackHelper.splitQueryAndDuration("kereta malam", "1h30m")
        assertEquals("kereta malam", q2)
        assertEquals(90, d2)

        val (q3, d3) = AmbientPlaybackHelper.splitQueryAndDuration("45 menit")
        assertEquals("", q3)
        assertEquals(45, d3)
    }

    @Test
    fun resolveCommand_matchesPresetsCustomMixesAndMultipleChannels() {
        val custom = AmbientMixPreset("c1", "Tidur Nyenyak", mapOf("rain_window" to 0.7f, "soft_fan" to 0.4f))

        val preset = AmbientPlaybackHelper.resolveCommand("kereta malam", listOf(custom), emptyMap())
        assertNotNull(preset)
        assertEquals("Kereta Malam", preset!!.label)

        val customMatch = AmbientPlaybackHelper.resolveCommand("tidur nyenyak", listOf(custom), emptyMap())
        assertNotNull(customMatch)
        assertEquals("Tidur Nyenyak", customMatch!!.label)

        val multi = AmbientPlaybackHelper.resolveCommand("sungai + burung 80%", emptyList(), emptyMap())
        assertNotNull(multi)
        assertEquals(0.6f, multi!!.volumes["stream"] ?: 0f, 0.01f)
        assertEquals(0.8f, multi.volumes["birds"] ?: 0f, 0.01f)

        val random = AmbientPlaybackHelper.resolveCommand("acak", listOf(custom), emptyMap(), randomSeed = 3)
        assertNotNull(random)
        assertTrue(random!!.volumes.isNotEmpty())

        assertNull(AmbientPlaybackHelper.resolveCommand("suara yang tidak ada xyz", emptyList(), emptyMap()))
    }
}
