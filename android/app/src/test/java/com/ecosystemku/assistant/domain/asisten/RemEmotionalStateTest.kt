package com.ecosystemku.assistant.domain.asisten

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemEmotionalStateTest {

    @Test
    fun resolveAmbientMoodMapsRecentExpressionsAndFallsBackToLateNightSleepy() {
        assertEquals(
            AmbientMood.CONCERNED,
            RemEmotionalState.resolveAmbientMood("sad", ageMs = 60_000L, hourOfDay = 14)
        )
        assertEquals(
            AmbientMood.POUT,
            RemEmotionalState.resolveAmbientMood("angry", ageMs = 60_000L, hourOfDay = 14)
        )
        assertEquals(
            AmbientMood.POUT,
            RemEmotionalState.resolveAmbientMood("upset", ageMs = 60_000L, hourOfDay = 14)
        )
        assertEquals(
            AmbientMood.SHY,
            RemEmotionalState.resolveAmbientMood("shame", ageMs = 120_000L, hourOfDay = 10)
        )
        assertEquals(
            AmbientMood.WARM,
            RemEmotionalState.resolveAmbientMood("happy", ageMs = 30_000L, hourOfDay = 9)
        )
        assertEquals(
            AmbientMood.FOCUSED,
            RemEmotionalState.resolveAmbientMood("serious", ageMs = 30_000L, hourOfDay = 15)
        )
        // Kedaluwarsa siang hari -> kembali netral
        assertEquals(
            AmbientMood.NEUTRAL,
            RemEmotionalState.resolveAmbientMood("sad", ageMs = RemEmotionalState.AMBIENT_MOOD_MAX_AGE_MS + 1L, hourOfDay = 15)
        )
        // Larut malam tanpa ekspresi baru -> sleepy halus
        assertEquals(
            AmbientMood.SLEEPY,
            RemEmotionalState.resolveAmbientMood(null, ageMs = 0L, hourOfDay = 23)
        )
        assertEquals(
            AmbientMood.SLEEPY,
            RemEmotionalState.resolveAmbientMood("none", ageMs = 0L, hourOfDay = 2)
        )
    }

    @Test
    fun formatMoodCarryOverLineReturnsPromptOnlyForEmotionalRecentTurns() {
        val concerned = RemEmotionalState.formatMoodCarryOverLine("sad", ageMs = 120_000L)
        assertNotNull(concerned)
        assertTrue(concerned!!.contains("empatik"))

        val upset = RemEmotionalState.formatMoodCarryOverLine("upset", ageMs = 120_000L)
        assertNotNull(upset)
        assertTrue(upset!!.contains("ngambek") || upset.contains("cemberut"))

        val shy = RemEmotionalState.formatMoodCarryOverLine("shame", ageMs = 120_000L)
        assertNotNull(shy)
        assertTrue(shy!!.contains("salah tingkah"))

        assertNull(RemEmotionalState.formatMoodCarryOverLine("explain", ageMs = 10_000L))
        assertNull(RemEmotionalState.formatMoodCarryOverLine("none", ageMs = 10_000L))
        assertNull(RemEmotionalState.formatMoodCarryOverLine("sad", ageMs = RemEmotionalState.MOOD_CARRY_OVER_MAX_AGE_MS + 1L))
    }

    @Test
    fun resolveFamiliarityProgressesUnidirectionally() {
        val now = 100L * 24L * 60L * 60L * 1000L
        val dayMs = 24L * 60L * 60L * 1000L

        assertEquals(
            FamiliarityLevel.INITIAL,
            RemEmotionalState.resolveFamiliarity(
                totalUserMessages = 5,
                earliestUserMsgAtMs = now - dayMs,
                nowMs = now,
                hasDeepProfileContext = false
            )
        )
        assertEquals(
            FamiliarityLevel.FAMILIAR,
            RemEmotionalState.resolveFamiliarity(
                totalUserMessages = 25,
                earliestUserMsgAtMs = now - 2L * dayMs,
                nowMs = now,
                hasDeepProfileContext = false
            )
        )
        assertEquals(
            FamiliarityLevel.FAMILIAR,
            RemEmotionalState.resolveFamiliarity(
                totalUserMessages = 12,
                earliestUserMsgAtMs = now - 2L * dayMs,
                nowMs = now,
                hasDeepProfileContext = true
            )
        )
        assertEquals(
            FamiliarityLevel.CLOSE,
            RemEmotionalState.resolveFamiliarity(
                totalUserMessages = 65,
                earliestUserMsgAtMs = now - 35L * dayMs,
                nowMs = now,
                hasDeepProfileContext = false
            )
        )
        assertEquals(
            FamiliarityLevel.CLOSE,
            RemEmotionalState.resolveFamiliarity(
                totalUserMessages = 42,
                earliestUserMsgAtMs = now - 16L * dayMs,
                nowMs = now,
                hasDeepProfileContext = true
            )
        )
    }

    @Test
    fun formatMoodCarryOverIncludesDoubtAndAccountabilityNuance() {
        val doubt = RemEmotionalState.formatMoodCarryOverLine("doubt", ageMs = 60_000L)
        assertNotNull(doubt)
        assertTrue(doubt!!.contains("kritik jujur"))
        assertTrue(doubt.contains("cek arsip dulu"))

        val angry = RemEmotionalState.formatMoodCarryOverLine("angry", ageMs = 60_000L)
        assertNotNull(angry)
        assertTrue(angry!!.contains("melunak"))
        assertTrue(angry.contains("jangan ngotot"))

        val withinExtendedWindow = RemEmotionalState.formatMoodCarryOverLine("sad", ageMs = 30L * 60L * 1000L)
        assertNotNull(withinExtendedWindow)
    }

    @Test
    fun formatRelationshipDurationLineHandlesDaysMonthsYearsAndInvalidInputs() {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 1000L * dayMs

        assertNull(RemEmotionalState.formatRelationshipDurationLine(null, now))
        assertNull(RemEmotionalState.formatRelationshipDurationLine(0L, now))
        assertNull(RemEmotionalState.formatRelationshipDurationLine(now + dayMs, now))
        assertNull(RemEmotionalState.formatRelationshipDurationLine(now - 3_600_000L, now))

        assertTrue(RemEmotionalState.formatRelationshipDurationLine(now - 5L * dayMs, now)!!.contains("5 hari"))
        assertTrue(RemEmotionalState.formatRelationshipDurationLine(now - 75L * dayMs, now)!!.contains("2 bulan 15 hari"))
        assertTrue(RemEmotionalState.formatRelationshipDurationLine(now - 65L * dayMs, now)!!.contains("2 bulan"))
        assertTrue(RemEmotionalState.formatRelationshipDurationLine(now - 425L * dayMs, now)!!.contains("1 tahun 2 bulan"))
        assertTrue(RemEmotionalState.formatRelationshipDurationLine(now - 370L * dayMs, now)!!.contains("1 tahun"))
    }

    @Test
    fun formatLateNightLineAndFamiliarityDescriptionsMatchPartnershipTone() {
        assertNull(RemEmotionalState.formatLateNightLine(14))
        assertNotNull(RemEmotionalState.formatLateNightLine(23))
        assertNotNull(RemEmotionalState.formatLateNightLine(2))

        assertTrue(RemEmotionalState.formatFamiliarityLine(FamiliarityLevel.INITIAL).contains("Awal"))
        assertTrue(RemEmotionalState.formatFamiliarityLine(FamiliarityLevel.FAMILIAR).contains("menunda"))
        val close = RemEmotionalState.formatFamiliarityLine(FamiliarityLevel.CLOSE)
        assertTrue(close.contains("partner"))
        assertTrue(close.contains("berani jujur"))
        assertTrue(close.contains("merasa bersalah"))
    }
}
