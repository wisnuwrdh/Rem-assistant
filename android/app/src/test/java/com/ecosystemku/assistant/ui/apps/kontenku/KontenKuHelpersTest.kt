package com.ecosystemku.assistant.ui.apps.kontenku

import com.ecosystemku.assistant.data.local.ContentItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KontenKuHelpersTest {

    @Test
    fun enumFromKeyFallsBackSafelyOnUnknownValues() {
        assertEquals(ContentStage.IDEA, ContentStage.fromKey("invalid_stage"))
        assertEquals(ContentStage.IDEA, ContentStage.fromKey(null))
        assertEquals(ContentStage.READY, ContentStage.fromKey("ready"))
        assertEquals(ContentStage.PUBLISHED, ContentStage.fromKey(" Published "))
        assertEquals(ContentFunnel.TOFU, ContentFunnel.fromKey(""))
        assertEquals(ContentFunnel.BOFU, ContentFunnel.fromKey("bofu"))
        assertEquals(HookPattern.OTHER, HookPattern.fromKey("unknown"))
        assertEquals(HookPattern.PAIN_POINT, HookPattern.fromKey("pain-point"))
        assertEquals(HookPattern.STORY, HookPattern.fromKey("Story/Result"))
    }

    @Test
    fun weeklyFunnelCountsIgnoresUnscheduledAndOutOfRangeItems() {
        val items = listOf(
            ContentItemEntity(id = 1, title = "A", funnel = "TOFU", scheduledDate = "2026-12-07"),
            ContentItemEntity(id = 2, title = "B", funnel = "BOFU", scheduledDate = "2026-12-13"),
            ContentItemEntity(id = 3, title = "C", funnel = "MOFU", scheduledDate = ""),
            ContentItemEntity(id = 4, title = "D", funnel = "MOFU", scheduledDate = "2026-12-14"),
            ContentItemEntity(id = 5, title = "E", funnel = "unknown_funnel", scheduledDate = "2026-12-08")
        )
        val counts = KontenKuHelpers.weeklyFunnelCounts(items, weekStartDate = "2026-12-07")
        assertEquals(2, counts[ContentFunnel.TOFU])
        assertEquals(0, counts[ContentFunnel.MOFU])
        assertEquals(1, counts[ContentFunnel.BOFU])
    }

    @Test
    fun weeklyPillarCountsGroupsScheduledItemsInWeekAndIgnoresBlankPillars() {
        val items = listOf(
            ContentItemEntity(id = 1, title = "A", pillar = "Edukasi", scheduledDate = "2026-12-07"),
            ContentItemEntity(id = 2, title = "B", pillar = " Edukasi ", scheduledDate = "2026-12-10"),
            ContentItemEntity(id = 3, title = "C", pillar = "Story", scheduledDate = "2026-12-13"),
            ContentItemEntity(id = 4, title = "D", pillar = "", scheduledDate = "2026-12-09"),
            ContentItemEntity(id = 5, title = "E", pillar = "Story", scheduledDate = "2026-12-06")
        )
        val counts = KontenKuHelpers.weeklyPillarCounts(items, weekStartDate = "2026-12-07")
        assertEquals(2, counts["Edukasi"])
        assertEquals(1, counts["Story"])
        assertEquals(2, counts.size)
    }

    @Test
    fun weekRangeDatesReturnsSevenDaysOrEmptyOnInvalidDate() {
        assertEquals(
            listOf(
                "2026-12-07",
                "2026-12-08",
                "2026-12-09",
                "2026-12-10",
                "2026-12-11",
                "2026-12-12",
                "2026-12-13"
            ),
            KontenKuHelpers.weekRangeDates("2026-12-07")
        )
        assertTrue(KontenKuHelpers.weekRangeDates("not-a-date").isEmpty())
        assertTrue(KontenKuHelpers.weekRangeDates("").isEmpty())
    }

    @Test
    fun jsonCodecsRoundTripAndIgnoreUnknownOrMalformedInputs() {
        val pillars = listOf(" Edukasi ", "Story", "Edukasi", "")
        val encodedPillars = KontenKuHelpers.encodePillars(pillars)
        assertEquals(listOf("Edukasi", "Story"), KontenKuHelpers.decodePillars(encodedPillars))
        assertTrue(KontenKuHelpers.decodePillars("{invalid").isEmpty())

        val personas = listOf(
            ContentPersonaDto(
                id = "p1",
                name = "Freelancer Muda",
                ageRange = "22-28",
                painPoints = listOf("Susah konsisten", "Bingung ide"),
                favoriteWords = "sat set"
            )
        )
        assertEquals(personas, KontenKuHelpers.decodePersonas(KontenKuHelpers.encodePersonas(personas)))
        val personaWithExtra = """[{"id":"p2","name":"Kreator","extraField":123}]"""
        val decodedExtra = KontenKuHelpers.decodePersonas(personaWithExtra)
        assertEquals(1, decodedExtra.size)
        assertEquals("Kreator", decodedExtra.first().name)
        assertTrue(KontenKuHelpers.decodePersonas("not-json").isEmpty())

        val ctas = listOf(ContentCtaTemplateDto(id = "c1", label = "Cek Bio", funnel = "BOFU", text = "Klik link di bio!"))
        assertEquals(ctas, KontenKuHelpers.decodeCtas(KontenKuHelpers.encodeCtas(ctas)))
        assertTrue(KontenKuHelpers.decodeCtas(null).isEmpty())

        val reviews = listOf(
            ContentReviewEntryDto(
                date = "2026-12-07",
                kept = listOf("Hook pertanyaan"),
                stopped = listOf("Intro terlalu lama"),
                iterate = listOf("Tambah teks besar"),
                summary = "Retention naik 12%"
            )
        )
        assertEquals(reviews, KontenKuHelpers.decodeReviews(KontenKuHelpers.encodeReviews(reviews)))
        assertTrue(KontenKuHelpers.decodeReviews("[]").isEmpty())
    }
}
