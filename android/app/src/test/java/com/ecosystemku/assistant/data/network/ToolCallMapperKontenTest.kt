package com.ecosystemku.assistant.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCallMapperKontenTest {

    @Test
    fun readOnlyToolsRemainStrictlySearchArchiveAndReadUrlWhileAllToolsIncludeManageKonten() {
        val readOnlyNames = RemToolDefinitions.READ_ONLY_TOOLS.map { it.function.name }
        assertEquals(listOf("search_archive", "read_url"), readOnlyNames)
        assertFalse("manage_konten" in readOnlyNames)

        val allNames = RemToolDefinitions.ALL_TOOLS.map { it.function.name }
        assertTrue("manage_konten" in allNames)

        val searchSchema = RemToolDefinitions.ALL_TOOLS
            .first { it.function.name == "search_archive" }
            .function.parameters.toString()
        assertTrue(searchSchema.contains("\"konten\""))
    }

    @Test
    fun mapToolCallsMapsAllManageKontenActionsAndPreservesUiTagsOnMerge() {
        val calls = listOf(
            LlmToolCallDto(
                id = "k_add",
                function = LlmToolCallFunctionDto(
                    name = "manage_konten",
                    arguments = """
                        {
                          "action": "add_draft",
                          "title": "Cara Atur Gaji",
                          "platform": "Instagram",
                          "format": "Reels",
                          "pillar": "Finansial",
                          "funnel": "TOFU",
                          "hook": "Gaji habis sebelum tanggal 15?",
                          "body": "Pakai 3 pos utama.",
                          "cta": "Save postingan ini",
                          "scheduled_date": "2026-12-18"
                        }
                    """.trimIndent()
                )
            ),
            LlmToolCallDto(
                id = "k_edit",
                function = LlmToolCallFunctionDto(
                    name = "manage_konten",
                    arguments = """{"action":"edit_draft","target":"Cara Atur Gaji","cta":"Follow untuk part 2","funnel":"mofu"}"""
                )
            ),
            LlmToolCallDto(
                id = "k_status",
                function = LlmToolCallFunctionDto(
                    name = "manage_konten",
                    arguments = """{"action":"set_status","target":"Cara Atur Gaji","status":"SCRIPTING"}"""
                )
            ),
            LlmToolCallDto(
                id = "k_sched",
                function = LlmToolCallFunctionDto(
                    name = "manage_konten",
                    arguments = """{"action":"schedule","target":"Cara Atur Gaji","scheduled_date":"2026-12-20"}"""
                )
            ),
            LlmToolCallDto(
                id = "k_hook",
                function = LlmToolCallFunctionDto(
                    name = "manage_konten",
                    arguments = """{"action":"add_hook","pattern":"CONTRARIAN","hook_text":"Jangan nabung dulu sebelum punya pos darurat","source_url":"example.com/thread","notes":"Bagus untuk X"}"""
                )
            ),
            LlmToolCallDto(
                id = "k_learn",
                function = LlmToolCallFunctionDto(
                    name = "manage_konten",
                    arguments = """{"action":"log_learning","target":"Cara Atur Gaji","learning_note":"CTA save efektif","actual_note":"3.4% save rate"}"""
                )
            ),
            LlmToolCallDto(
                id = "k_review",
                function = LlmToolCallFunctionDto(
                    name = "manage_konten",
                    arguments = """{"action":"log_review","kept":["Hook singkat","Visual jelas"],"stopped":"Intro lambat","iterate":["Uji durasi 30s"],"summary":"Konsisten 3 konten per minggu"}"""
                )
            ),
            LlmToolCallDto(
                id = "k_bad",
                function = LlmToolCallFunctionDto(
                    name = "manage_konten",
                    arguments = "{broken"
                )
            )
        )

        val mapped = ToolCallMapper.mapToolCalls(calls)
        assertEquals(7, mapped.kontenActions.size)

        val add = mapped.kontenActions[0] as SseTagParser.KontenChatAction.AddDraft
        assertEquals("Cara Atur Gaji", add.title)
        assertEquals("Instagram", add.platform)
        assertEquals("Reels", add.format)
        assertEquals("2026-12-18", add.scheduledDate)

        val edit = mapped.kontenActions[1] as SseTagParser.KontenChatAction.EditDraft
        assertEquals("Follow untuk part 2", edit.cta)
        assertEquals("MOFU", edit.funnel)

        val status = mapped.kontenActions[2] as SseTagParser.KontenChatAction.SetStatus
        assertEquals("SCRIPTING", status.status)

        val sched = mapped.kontenActions[3] as SseTagParser.KontenChatAction.Schedule
        assertEquals("2026-12-20", sched.scheduledDate)

        val hook = mapped.kontenActions[4] as SseTagParser.KontenChatAction.AddHook
        assertEquals("CONTRARIAN", hook.patternType)
        assertEquals("https://example.com/thread", hook.sourceUrl)

        val learn = mapped.kontenActions[5] as SseTagParser.KontenChatAction.LogLearning
        assertEquals("CTA save efektif", learn.learningNote)
        assertEquals("3.4% save rate", learn.actualNote)

        val review = mapped.kontenActions[6] as SseTagParser.KontenChatAction.LogReview
        assertEquals(listOf("Hook singkat", "Visual jelas"), review.kept)
        assertEquals(listOf("Intro lambat"), review.stopped)
        assertEquals(listOf("Uji durasi 30s"), review.iterate)
        assertEquals("Konsisten 3 konten per minggu", review.summary)

        val base = SseTagParser.parseFinal("Draf sudah disimpan ya Tuan. [CHOICES:single|Buka Dapur Konten|Lanjut] [EXPR:proud]")
        val merged = ToolCallMapper.mergeIntoParsedFinal(base, mapped)
        assertEquals("proud", merged.expression)
        assertEquals(listOf("Buka Dapur Konten", "Lanjut"), merged.choices?.items)
        assertEquals(7, merged.kontenActions.size)
        assertTrue(merged.hasAnyWriteAction())
    }
}
