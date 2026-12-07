package com.ecosystemku.assistant.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SseTagParserKontenTest {

    @Test
    fun kontenDraftStatusScheduleHookLearningAndReviewTagsAreParsedAndStripped() {
        val raw = """
            Siap Tuan, draf dan catatan KontenKu sudah Rem proses.
            [KONTEN:ADD_DRAFT|Tips Gaji Pertama|TikTok|Video|Finansial Pemula|TOFU|Jangan tunggu kaya dulu|Isi langkah 50/30/20|Simpan biar gak lupa|2026-12-10]
            [KONTEN:EDIT_DRAFT|Tips Gaji Pertama|Tips Gaji Anti Boncos||Isi revisi baru|||MOFU]
            [KONTEN:SET_STATUS|Tips Gaji Anti Boncos|READY]
            [KONTEN:SCHEDULE|Tips Gaji Anti Boncos|2026-12-15]
            [KONTEN:ADD_HOOK|pain-point|Kenapa gaji selalu habis tanggal 10?|https://example.com/ref|Hook relevan untuk pekerja muda]
            [KONTEN:LOG_LEARNING|Tips Gaji Anti Boncos|Hook pertanyaan bikin retention naik|Views 42K, Save 1.2K]
            [KONTEN:LOG_REVIEW|Hook pain-point; CTA singkat|Intro kepanjangan|Uji versi 25 detik|Minggu ini fokus konten TOFU]
            [EXPR:happy]
        """.trimIndent()

        val streamVisible = SseTagParser.visibleTextDuringStream(raw)
        assertEquals("Siap Tuan, draf dan catatan KontenKu sudah Rem proses.", streamVisible.trim())
        assertFalse(streamVisible.contains("[KONTEN:"))

        val parsed = SseTagParser.parseFinal(raw)
        assertEquals("Siap Tuan, draf dan catatan KontenKu sudah Rem proses.", parsed.cleanText)
        assertEquals("happy", parsed.expression)
        assertTrue(parsed.hasAnyWriteAction())
        assertEquals(7, parsed.kontenActions.size)

        val addDraft = parsed.kontenActions[0] as SseTagParser.KontenChatAction.AddDraft
        assertEquals("Tips Gaji Pertama", addDraft.title)
        assertEquals("TikTok", addDraft.platform)
        assertEquals("Video", addDraft.format)
        assertEquals("Finansial Pemula", addDraft.pillar)
        assertEquals("TOFU", addDraft.funnel)
        assertEquals("Jangan tunggu kaya dulu", addDraft.hook)
        assertEquals("Isi langkah 50/30/20", addDraft.body)
        assertEquals("Simpan biar gak lupa", addDraft.cta)
        assertEquals("2026-12-10", addDraft.scheduledDate)

        val editDraft = parsed.kontenActions[1] as SseTagParser.KontenChatAction.EditDraft
        assertEquals("Tips Gaji Pertama", editDraft.target)
        assertEquals("Tips Gaji Anti Boncos", editDraft.title)
        assertEquals("", editDraft.hook)
        assertEquals("Isi revisi baru", editDraft.body)
        assertEquals("MOFU", editDraft.funnel)

        val setStatus = parsed.kontenActions[2] as SseTagParser.KontenChatAction.SetStatus
        assertEquals("Tips Gaji Anti Boncos", setStatus.target)
        assertEquals("READY", setStatus.status)

        val schedule = parsed.kontenActions[3] as SseTagParser.KontenChatAction.Schedule
        assertEquals("Tips Gaji Anti Boncos", schedule.target)
        assertEquals("2026-12-15", schedule.scheduledDate)

        val addHook = parsed.kontenActions[4] as SseTagParser.KontenChatAction.AddHook
        assertEquals("PAIN_POINT", addHook.patternType)
        assertEquals("Kenapa gaji selalu habis tanggal 10?", addHook.hookText)
        assertEquals("https://example.com/ref", addHook.sourceUrl)
        assertEquals("Hook relevan untuk pekerja muda", addHook.notes)

        val logLearning = parsed.kontenActions[5] as SseTagParser.KontenChatAction.LogLearning
        assertEquals("Tips Gaji Anti Boncos", logLearning.target)
        assertEquals("Hook pertanyaan bikin retention naik", logLearning.learningNote)
        assertEquals("Views 42K, Save 1.2K", logLearning.actualNote)

        val logReview = parsed.kontenActions[6] as SseTagParser.KontenChatAction.LogReview
        assertEquals(listOf("Hook pain-point", "CTA singkat"), logReview.kept)
        assertEquals(listOf("Intro kepanjangan"), logReview.stopped)
        assertEquals(listOf("Uji versi 25 detik"), logReview.iterate)
        assertEquals("Minggu ini fokus konten TOFU", logReview.summary)
    }

    @Test
    fun kontenTagsValidateRequiredFieldsAndSanitizeUnsafeHookUrls() {
        assertTrue(SseTagParser.parseFinal("[KONTEN:ADD_DRAFT|]").kontenActions.isEmpty())
        assertTrue(SseTagParser.parseFinal("[KONTEN:EDIT_DRAFT|12||||||]").kontenActions.isEmpty())
        assertTrue(SseTagParser.parseFinal("[KONTEN:SET_STATUS|12|INVALID_STAGE]").kontenActions.isEmpty())
        assertTrue(SseTagParser.parseFinal("[KONTEN:SCHEDULE|12|bukan-tanggal]").kontenActions.isEmpty())
        assertTrue(SseTagParser.parseFinal("[KONTEN:LOG_LEARNING|12||]").kontenActions.isEmpty())
        assertTrue(SseTagParser.parseFinal("[KONTEN:LOG_REVIEW||||]").kontenActions.isEmpty())

        val clearSchedule = SseTagParser.parseFinal("[KONTEN:SCHEDULE|12|-]")
        val sch = clearSchedule.kontenActions.single() as SseTagParser.KontenChatAction.Schedule
        assertEquals("__CLEAR__", sch.scheduledDate)

        val hookUnsafeUrl = SseTagParser.parseFinal("[KONTEN:ADD_HOOK|curiosity|Rahasia hemat|javascript:alert(1)|catatan]")
        val hook = hookUnsafeUrl.kontenActions.single() as SseTagParser.KontenChatAction.AddHook
        assertEquals("CURIOSITY", hook.patternType)
        assertEquals("", hook.sourceUrl)
    }

    @Test
    fun openKontenKuAndSearchKontenScopeAreParsedAndGuardedProperly() {
        val parsed = SseTagParser.parseFinal("Membuka KontenKu ya. [OPEN:kontenku] [SEARCH:konten|gaji] [EXPR:smile]")
        assertEquals("Membuka KontenKu ya.", parsed.cleanText)
        assertEquals("kontenku", parsed.openApp)
        assertEquals("konten", parsed.searchActions.single().scope)
        assertEquals("gaji", parsed.searchActions.single().query)

        assertTrue(SseTagParser.shouldAllowOpenApp("Buka KontenKu sekarang", "kontenku"))
        assertTrue(SseTagParser.shouldAllowOpenApp("Pindah ke dapur konten dong", "kontenku"))
        assertFalse(SseTagParser.shouldAllowOpenApp("Buka konten TikTok kemarin dong", "kontenku"))
        assertFalse(SseTagParser.shouldAllowOpenApp("Buatin hook konten TikTok soal gaji", "kontenku"))
        assertFalse(SseTagParser.shouldAllowOpenApp("Jangan buka kontenku, bahas di sini saja", "kontenku"))
    }
}
