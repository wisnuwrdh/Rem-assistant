package com.ecosystemku.assistant.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleAiClientsParsingTest {

    @Test
    fun dailyOsParseCoachMemory_extractsJsonFromProseAndThinkBlock() {
        val raw = "<think>analyzing...</think>\nBerikut hasilnya:\n{\"patterns\":\"konsisten pagi\",\"weakSpots\":\"\",\"strengths\":\"streak\",\"coachInsight\":\"pertahankan\",\"confidence\":\"high\"}\nSemoga membantu!"
        val res = DailyOsAiClient.parseCoachMemoryResponse(raw) as DailyOsAiResult.Success
        assertEquals("konsisten pagi", res.data.patterns)
        assertEquals("-", res.data.weakSpots)
    }

    @Test
    fun dailyOsParseCoachMemory_rejectsMalformedNonObjectAndIncompleteJson() {
        val expected = "Data memory AI tidak lengkap."
        assertEquals(expected, (DailyOsAiClient.parseCoachMemoryResponse("bukan json") as DailyOsAiResult.Failure).message)
        assertEquals(expected, (DailyOsAiClient.parseCoachMemoryResponse("") as DailyOsAiResult.Failure).message)
        assertEquals(expected, (DailyOsAiClient.parseCoachMemoryResponse("""[{"patterns":"a","coachInsight":"b"}]""") as DailyOsAiResult.Failure).message)
        assertEquals(expected, (DailyOsAiClient.parseCoachMemoryResponse("""{"patterns":"konsisten","coachInsight":"  "}""") as DailyOsAiResult.Failure).message)
        assertEquals(expected, (DailyOsAiClient.parseCoachMemoryResponse("""{"patterns":null,"coachInsight":"ok"}""") as DailyOsAiResult.Failure).message)
    }

    @Test
    fun dailyOsParseSmartTodo_extractsArrayAndSingleObjectFromWrappedResponse() {
        val raw = "Oke ini tugasnya:\n[{\"judul\":\"Baca 10 halaman\",\"deadline\":\"2026-12-26\",\"priority\":\"hari ini\",\"subtasks\":[\"Siapkan buku\"]}]\nDone."
        val res = DailyOsAiClient.parseSmartTodoResponse(raw) as DailyOsAiResult.Success
        assertEquals(1, res.data.size)
        assertEquals("urgent", res.data[0].priority)
    }

    @Test
    fun dailyOsParseSmartTodo_handlesSingleObjectNullDeadlineAndRejectsMalformedJson() {
        val single = "<think>extract</think>\n{\"judul\":\"  Review PR  \",\"deadline\":null,\"priority\":\"minggu ini\",\"subtasks\":[\" s1 \",\"\",\"s2\",\"s3\",\"s4\"]}"
        val res = DailyOsAiClient.parseSmartTodoResponse(single) as DailyOsAiResult.Success
        assertEquals(1, res.data.size)
        assertEquals("Review PR", res.data[0].judul)
        assertEquals("", res.data[0].deadline)
        assertEquals("soon", res.data[0].priority)
        assertEquals(listOf("s1", "s2", "s3"), res.data[0].subtasks)

        val expected = "Format respons AI tidak valid."
        assertEquals(expected, (DailyOsAiClient.parseSmartTodoResponse("tidak ada json") as DailyOsAiResult.Failure).message)
        assertEquals(expected, (DailyOsAiClient.parseSmartTodoResponse("   ") as DailyOsAiResult.Failure).message)
        assertEquals(expected, (DailyOsAiClient.parseSmartTodoResponse("123") as DailyOsAiResult.Failure).message)
    }

    @Test
    fun dailyOsParseRecommendations_handlesWrappedJsonAndCapsAt5() {
        val items = (1..6).joinToString(",") { "{\"judul\":\"Task $it\",\"deadline\":null,\"priority\":\"soon\",\"alasan\":\"relevan\"}" }
        val res = DailyOsAiClient.parseRecommendationsResponse("<think>plan</think>\nRekomendasi:\n[$items]\nSelesai") as DailyOsAiResult.Success
        assertEquals(5, res.data.size)
        assertEquals("Task 1", res.data.first().judul)
    }

    @Test
    fun dailyOsParseRecommendations_handlesSingleObjectBlankFilterAndMalformedJson() {
        val single = "{\"judul\":\"Tulis outline\",\"deadline\":\"bukan-tanggal\",\"priority\":\"hari ini\",\"alasan\":\"  penting  \"}"
        val res = DailyOsAiClient.parseRecommendationsResponse(single) as DailyOsAiResult.Success
        assertEquals(1, res.data.size)
        assertEquals("", res.data[0].deadline)
        assertEquals("urgent", res.data[0].priority)
        assertEquals("penting", res.data[0].alasan)

        val withBlank = "[{\"judul\":\"  \",\"deadline\":null,\"priority\":\"soon\",\"alasan\":\"skip\"},{\"judul\":\"Valid\",\"deadline\":null,\"priority\":\"normal\",\"alasan\":\"ok\"}]"
        val filtered = DailyOsAiClient.parseRecommendationsResponse(withBlank) as DailyOsAiResult.Success
        assertEquals(1, filtered.data.size)
        assertEquals("Valid", filtered.data[0].judul)

        val expected = "Format respons AI tidak valid."
        assertEquals(expected, (DailyOsAiClient.parseRecommendationsResponse("bukan json") as DailyOsAiResult.Failure).message)
        assertEquals(expected, (DailyOsAiClient.parseRecommendationsResponse("123") as DailyOsAiResult.Failure).message)
    }

    @Test
    fun idekuCleanResponseText_stripsThinkBlockAndCodeFence() {
        val raw = "<think>reasoning</think>\n```markdown\n- Langkah 1\n```"
        assertEquals("- Langkah 1", IdekuAiClient.cleanResponseText(raw))
    }

    @Test
    fun idekuCleanResponseText_handlesOrphanThinkUnclosedFencePlainAndBlank() {
        assertEquals("- Langkah A", IdekuAiClient.cleanResponseText("draf lama</think>\n- Langkah A"))
        assertEquals("- Langkah B", IdekuAiClient.cleanResponseText("<think>plan</think>\n```markdown\n- Langkah B"))
        assertEquals("{\"a\":1}", IdekuAiClient.cleanResponseText("<think>plan</think>\n```json\n{\"a\":1}\n```"))
        assertEquals("markdown\n- Tetap ada", IdekuAiClient.cleanResponseText("markdown\n- Tetap ada"))
        assertEquals("Console.WriteLine();", IdekuAiClient.cleanResponseText("```c#\nConsole.WriteLine();\n```"))
        assertEquals("", IdekuAiClient.cleanResponseText("<think>reasoning</think>\n```markdown\n```"))
        assertEquals("", IdekuAiClient.cleanResponseText("<think>reasoning</think>\n   "))
    }

    @Test
    fun idekuCleanResponseText_preservesProseAroundInnerCodeBlocks() {
        val labeled = "Inti konsep:\n- Poin 1\n\n```bash\ngit init\n```\n\nLangkah lanjut:\n- Deploy"
        assertEquals(labeled, IdekuAiClient.cleanResponseText("<think>plan</think>\n$labeled"))

        val unlabeled = "Inti konsep:\n- Poin 1\n\n```\ncontoh mentah\n```\n\nLangkah lanjut:\n- Deploy"
        assertEquals(unlabeled, IdekuAiClient.cleanResponseText(unlabeled))
    }

    @Test
    fun idekuCleanResponseText_unwrapsOnlyOuterFenceWithNestedCodeBlock() {
        val inner = "Inti konsep:\n```bash\ngit init\n```\n\nLangkah lanjut:\n- Deploy"
        val wrapped = "<think>draft</think>\n```markdown\n$inner\n```"
        assertEquals(inner, IdekuAiClient.cleanResponseText(wrapped))

        val innerUnlabeled = "Contoh:\n```\nraw\n```\nSelesai"
        val fourBackticks = "````markdown\n$innerUnlabeled\n````"
        assertEquals(innerUnlabeled, IdekuAiClient.cleanResponseText(fourBackticks))
    }

    @Test
    fun idekuCleanResponseText_preservesMultipleSeparateFencedBlocks() {
        val multi = "```bash\ngit init\n```\n\nLalu jalankan:\n```python\nprint(1)\n```"
        assertEquals(multi, IdekuAiClient.cleanResponseText("<think>steps</think>\n$multi"))
    }

    @Test
    fun kronikParseMoodResponse_ignoresMoodWordInsideThinkBlock() {
        val raw = "<think>Bukan Lelah tapi lebih cocok Fokus</think>\nFokus."
        val res = KronikMoodClient.parseMoodResponse(raw) as KronikMoodDetectResult.Success
        assertEquals("Fokus", res.mood)
    }

    @Test
    fun kronikParseMoodResponse_handlesOrphanThinkPunctuationFenceAndUnknownMood() {
        val orphan = KronikMoodClient.parseMoodResponse("Mungkin Lelah</think>\nKabur") as KronikMoodDetectResult.Success
        assertEquals("Kabur", orphan.mood)

        val wrapped = KronikMoodClient.parseMoodResponse("**Semangat!**") as KronikMoodDetectResult.Success
        assertEquals("Semangat", wrapped.mood)

        val prose = KronikMoodClient.parseMoodResponse("Mood yang cocok adalah Stabil.") as KronikMoodDetectResult.Success
        assertEquals("Stabil", prose.mood)

        val fenced = KronikMoodClient.parseMoodResponse("<think>Kabur</think>\n```markdown\nLelah\n```") as KronikMoodDetectResult.Success
        assertEquals("Lelah", fenced.mood)

        val unknown = KronikMoodClient.parseMoodResponse("Bingung")
        assertTrue(unknown is KronikMoodDetectResult.Failure)
        assertEquals("Mood tidak terdeteksi, pilih manual ya", (unknown as KronikMoodDetectResult.Failure).message)

        val thinkOnly = KronikMoodClient.parseMoodResponse("<think>Lelah</think>\n   ")
        assertTrue(thinkOnly is KronikMoodDetectResult.Failure)
        assertEquals("Mood tidak terdeteksi, pilih manual ya", (thinkOnly as KronikMoodDetectResult.Failure).message)
    }

    @Test
    fun mapFailureMessage_mapsQuotaAndFallbackMessages() {
        val quotaMsg = "Kuota AI habis, coba beberapa saat lagi."
        assertEquals(quotaMsg, DailyOsAiClient.mapFailureMessage(IllegalStateException("quota"), "fallback"))
        assertEquals("custom", DailyOsAiClient.mapFailureMessage(IllegalStateException("custom"), "fallback"))
        assertEquals("fallback", DailyOsAiClient.mapFailureMessage(IllegalStateException(), "fallback"))

        assertEquals(quotaMsg, IdekuAiClient.mapFailureMessage(IllegalStateException("quota")))
        assertEquals("timeout", IdekuAiClient.mapFailureMessage(IllegalStateException("timeout")))
        assertEquals("Gagal menghubungi AI. Periksa koneksi internet.", IdekuAiClient.mapFailureMessage(IllegalStateException()))

        assertEquals(quotaMsg, KronikMoodClient.mapFailureMessage(IllegalStateException("quota")))
        assertEquals("network", KronikMoodClient.mapFailureMessage(IllegalStateException("network")))
        assertEquals("Gagal terhubung ke AI. Coba lagi.", KronikMoodClient.mapFailureMessage(IllegalStateException()))
    }
}
