package com.ecosystemku.assistant.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KontenKuAiClientTest {

    @Test
    fun parseHookVariationsJsonParsesFencedMarkdownNormalizesPatternsAndSkipsBlanks() {
        val raw = """
            <think>menyusun 3 opsi hook</think>
            Berikut 3 variasi pembuka:
            ```json
            [
              {
                "pattern": "curiosity",
                "hookText": "Kenapa 80% konten kreator pemula berhenti di minggu ke-3?",
                "angleNote": "Pancing rasa penasaran dengan statistik"
              },
              {
                "pattern": "pain-point",
                "hookText": "Capek bikin konten 3 jam tapi views mentok 200?",
                "angleNote": "Sentuh frustrasi utama audiens"
              },
              {
                "pattern": "Story/Result",
                "hookText": "Dari 150 views ke 40K cuma ubah 3 detik pertama.",
                "angleNote": "Bukti hasil nyata"
              },
              {
                "pattern": "CONTRARIAN",
                "hookText": "   ",
                "angleNote": "Harus terfilter karena hook kosong"
              }
            ]
            ```
        """.trimIndent()

        val result = KontenKuAiClient.parseHookVariationsJson(raw)
        assertTrue(result.isSuccess)
        val hooks = result.getOrThrow()
        assertEquals(3, hooks.size)
        assertEquals("CURIOSITY", hooks[0].pattern)
        assertEquals("Kenapa 80% konten kreator pemula berhenti di minggu ke-3?", hooks[0].hookText)
        assertEquals("PAIN_POINT", hooks[1].pattern)
        assertEquals("STORY", hooks[2].pattern)
    }

    @Test
    fun parseHookVariationsJsonSupportsWrappedObjectAndRejectsMalformedOrEmptyPayloads() {
        val wrapped = """
            {"hooks":[{"pattern":"CONTRARIAN","hookText":"Posting tiap hari itu jebakan kalau tanpa riset.","angleNote":"Lawan mitos umum"}]}
        """.trimIndent()
        val wrappedResult = KontenKuAiClient.parseHookVariationsJson(wrapped)
        assertTrue(wrappedResult.isSuccess)
        assertEquals(1, wrappedResult.getOrThrow().size)
        assertEquals("CONTRARIAN", wrappedResult.getOrThrow().first().pattern)

        assertTrue(KontenKuAiClient.parseHookVariationsJson("bukan json sama sekali").isFailure)
        assertTrue(KontenKuAiClient.parseHookVariationsJson("[]").isFailure)
    }

    @Test
    fun parseRepurposeJsonHandlesFencedMarkdownAndAppliesFallbacks() {
        val raw = """
            Ini hasil adaptasinya:
            ```json
            {
              "platform": "",
              "format": " ",
              "title": "3 Kesalahan Budget Anak Kos",
              "hook": "Gaji habis sebelum tanggal 15? Cek 3 kebiasaan ini.",
              "body": "Slide 1: Masalah\nSlide 2: Solusi 50/30/20\nSlide 3: Checklist",
              "cta": "Save carousel ini buat gajian nanti!"
            }
            ```
        """.trimIndent()

        val result = KontenKuAiClient.parseRepurposeJson(
            raw = raw,
            fallbackPlatform = "Instagram",
            fallbackFormat = "Carousel"
        )
        assertTrue(result.isSuccess)
        val draft = result.getOrThrow()
        assertEquals("Instagram", draft.platform)
        assertEquals("Carousel", draft.format)
        assertEquals("3 Kesalahan Budget Anak Kos", draft.title)
        assertEquals("Gaji habis sebelum tanggal 15? Cek 3 kebiasaan ini.", draft.hook)
        assertTrue(draft.body.contains("Slide 2"))
        assertEquals("Save carousel ini buat gajian nanti!", draft.cta)
    }

    @Test
    fun parseRepurposeJsonRejectsMalformedOrEmptyContent() {
        assertTrue(KontenKuAiClient.parseRepurposeJson("{invalid json").isFailure)
        val emptyDraft = """{"platform":"Threads","format":"Post","title":"","hook":"","body":"  ","cta":"Follow"}"""
        assertTrue(KontenKuAiClient.parseRepurposeJson(emptyDraft).isFailure)
    }

    @Test
    fun parseSchedulePlanJsonParsesFencedJsonAndFiltersInvalidIdsAndOutOfWeekDates() {
        val raw = """
            ```json
            [
              {
                "itemId": 10,
                "scheduledDate": "2026-12-07",
                "reason": "Awal minggu cocok untuk konten TOFU"
              },
              {
                "itemId": 11,
                "scheduledDate": " 2026-12-13 ",
                "reason": "Penutup minggu dengan BOFU"
              },
              {
                "itemId": 10,
                "scheduledDate": "2026-12-09",
                "reason": "Duplikat itemId harus diabaikan"
              },
              {
                "itemId": 999,
                "scheduledDate": "2026-12-08",
                "reason": "itemId tidak ada di daftar unscheduled"
              },
              {
                "itemId": 12,
                "scheduledDate": "2026-12-06",
                "reason": "Tanggal sebelum weekStartDate"
              },
              {
                "itemId": 13,
                "scheduledDate": "2026-12-14",
                "reason": "Tanggal lewat dari 7 hari minggu ini"
              },
              {
                "itemId": 14,
                "scheduledDate": "besok",
                "reason": "Format tanggal tidak valid"
              }
            ]
            ```
        """.trimIndent()

        val result = KontenKuAiClient.parseSchedulePlanJson(
            raw = raw,
            validItemIds = setOf(10L, 11L, 12L, 13L, 14L),
            weekStartDate = "2026-12-07"
        )
        assertTrue(result.isSuccess)
        val plan = result.getOrThrow()
        assertEquals(2, plan.size)
        assertEquals(PlannedScheduleSuggestion(10L, "2026-12-07", "Awal minggu cocok untuk konten TOFU"), plan[0])
        assertEquals(PlannedScheduleSuggestion(11L, "2026-12-13", "Penutup minggu dengan BOFU"), plan[1])
    }

    @Test
    fun parseSchedulePlanJsonRejectsMalformedJsonInvalidWeekStartDateAndNonArrayObject() {
        assertTrue(
            KontenKuAiClient.parseSchedulePlanJson(
                raw = "not-json",
                validItemIds = setOf(1L),
                weekStartDate = "2026-12-07"
            ).isFailure
        )
        assertTrue(
            KontenKuAiClient.parseSchedulePlanJson(
                raw = """[{"itemId":1,"scheduledDate":"2026-12-07","reason":"ok"}]""",
                validItemIds = setOf(1L),
                weekStartDate = "invalid-date"
            ).isFailure
        )
        assertTrue(
            KontenKuAiClient.parseSchedulePlanJson(
                raw = """{"message":"tidak ada jadwal"}""",
                validItemIds = setOf(1L),
                weekStartDate = "2026-12-07"
            ).isFailure
        )
        assertTrue(
            KontenKuAiClient.parseSchedulePlanJson(
                raw = """[{"itemId":999,"scheduledDate":"2026-12-08","reason":"id salah"},{"itemId":1,"scheduledDate":"2026-12-20","reason":"di luar minggu"}]""",
                validItemIds = setOf(1L),
                weekStartDate = "2026-12-07"
            ).isFailure
        )
        val emptyArrayResult = KontenKuAiClient.parseSchedulePlanJson(
            raw = "[]",
            validItemIds = setOf(1L),
            weekStartDate = "2026-12-07"
        )
        assertTrue(emptyArrayResult.isSuccess)
        assertTrue(emptyArrayResult.getOrThrow().isEmpty())

        val stringIdAndTrailingBrackets = """
            Berikut [rencana]:
            [{"itemId":"10","scheduledDate":"2026-12-09","reason":"Pas tengah minggu"},{"itemId":11,"scheduledDate":"2026-12-10","reason":"Lanjut di tengah minggu"}]
            Catatan: [sesuaikan jam posting]
        """.trimIndent()
        val parsed = KontenKuAiClient.parseSchedulePlanJson(
            raw = stringIdAndTrailingBrackets,
            validItemIds = setOf(10L, 11L),
            weekStartDate = "2026-12-07"
        )
        assertTrue(parsed.isSuccess)
        assertEquals(
            listOf(
                PlannedScheduleSuggestion(10L, "2026-12-09", "Pas tengah minggu"),
                PlannedScheduleSuggestion(11L, "2026-12-10", "Lanjut di tengah minggu")
            ),
            parsed.getOrThrow()
        )
    }

    @Test
    fun parsePillarsJsonParsesFencedMarkdownDeduplicatesAndRejectsMalformed() {
        val raw = """
            Saran pilar untuk niche kamu:
            ```json
            [
              " Edukasi Finansial ",
              "Studi Kasus",
              "edukasi finansial",
              "",
              "   ",
              "Behind The Scenes"
            ]
            ```
        """.trimIndent()

        val result = KontenKuAiClient.parsePillarsJson(raw)
        assertTrue(result.isSuccess)
        assertEquals(
            listOf("Edukasi Finansial", "Studi Kasus", "Behind The Scenes"),
            result.getOrThrow()
        )

        val bracketedProse = """Berikut [saran]: ["Pilar A", "Pilar B"]"""
        val bracketedRes = KontenKuAiClient.parsePillarsJson(bracketedProse)
        assertTrue(bracketedRes.isSuccess)
        assertEquals(listOf("Pilar A", "Pilar B"), bracketedRes.getOrThrow())

        val wrapped = """{"pillars":["Tips Praktis","Cerita Founder"]}"""
        val wrappedRes = KontenKuAiClient.parsePillarsJson(wrapped)
        assertTrue(wrappedRes.isSuccess)
        assertEquals(listOf("Tips Praktis", "Cerita Founder"), wrappedRes.getOrThrow())

        assertTrue(KontenKuAiClient.parsePillarsJson("{bad").isFailure)
        assertTrue(KontenKuAiClient.parsePillarsJson("""["", "  "]""").isFailure)
    }
}
