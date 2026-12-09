package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.local.ChatContextTraceItem
import com.ecosystemku.assistant.data.skills.RetrievedReferenceChunk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemOrchestratorStatusTest {

    @Test
    fun buildInitialTraceItemsEmitsOnceAndSkipsStickyAndRepeatedSources() {
        val refChunk = RetrievedReferenceChunk(
            skillId = "kontenku-strategist",
            skillTitle = "KontenKu Strategist",
            fileName = "hook-patterns.md",
            sectionTitle = "Curiosity Gap",
            content = "Mulai dengan kontras.",
            score = 0.8f
        )
        val weakFallbackChunk = RetrievedReferenceChunk(
            skillId = "kontenku-strategist",
            skillTitle = "KontenKu Strategist",
            fileName = "cta.md",
            sectionTitle = "Penutup",
            content = "Ajakan singkat.",
            score = 0.0f
        )

        // Turn 1: skill newly activated -> skill, ref, and pre-matched kronik appear
        val turn1 = RemChatOrchestrator.buildInitialTraceItems(
            BuiltPromptResult(
                systemPrompt = "",
                resolvedSkillIds = listOf("kontenku-strategist"),
                resolvedSkillTitles = listOf("KontenKu Strategist"),
                newlyActivatedSkillIds = listOf("kontenku-strategist"),
                retrievedReferences = listOf(refChunk),
                retrievedChunkCount = 1,
                preMatchedKronikTraces = listOf(
                    ChatContextTraceItem(kind = "kronik", label = "Evaluasi Konten", detail = "2026-12-07")
                ),
                previousAssistantTraceKeys = emptySet()
            )
        )
        assertEquals(3, turn1.size)

        // Turn 2: user replies -> skill is sticky (not newly activated), fallback ref has score 0f, kronik was already shown
        val prevKeys = turn1.map { "${it.kind}|${it.label.lowercase()}" }.toSet()
        val turn2 = RemChatOrchestrator.buildInitialTraceItems(
            BuiltPromptResult(
                systemPrompt = "",
                resolvedSkillIds = listOf("kontenku-strategist"),
                resolvedSkillTitles = listOf("KontenKu Strategist"),
                newlyActivatedSkillIds = emptyList(),
                retrievedReferences = listOf(weakFallbackChunk),
                retrievedChunkCount = 1,
                preMatchedKronikTraces = listOf(
                    ChatContextTraceItem(kind = "kronik", label = "Evaluasi Konten", detail = "2026-12-07")
                ),
                previousAssistantTraceKeys = prevKeys
            )
        )
        assertTrue(turn2.isEmpty())
    }

    @Test
    fun formatInitialContextStatusReflectsActiveSkillsAndPreMatchedKronik() {
        assertEquals(
            "Memakai skill KontenKu Strategist (2 ref)...",
            RemChatOrchestrator.formatInitialContextStatus(
                skillTitles = listOf("KontenKu Strategist"),
                refCount = 2,
                kronikTraces = emptyList()
            )
        )
        assertEquals(
            "Memakai skill Weekly Life Review...",
            RemChatOrchestrator.formatInitialContextStatus(
                skillTitles = listOf("Weekly Life Review"),
                refCount = 0,
                kronikTraces = emptyList()
            )
        )
        assertEquals(
            "Membaca jurnal Kronik: \"Refleksi Malam\"...",
            RemChatOrchestrator.formatInitialContextStatus(
                skillTitles = emptyList(),
                refCount = 0,
                kronikTraces = listOf(ChatContextTraceItem(kind = "kronik", label = "Refleksi Malam"))
            )
        )
        assertEquals(
            "",
            RemChatOrchestrator.formatInitialContextStatus(
                skillTitles = emptyList(),
                refCount = 0,
                kronikTraces = emptyList()
            )
        )
    }

    @Test
    fun formatSearchFoundStatusHighlightsSpecificTitlesAndSources() {
        val kronikHit = RemChatOrchestrator.formatSearchFoundStatus(
            listOf(
                ChatContextTraceItem(kind = "kronik", label = "Malam yang berat"),
                ChatContextTraceItem(kind = "kronik", label = "Evaluasi Kerja")
            )
        )
        assertEquals("Membaca Kronik: \"Malam yang berat\", \"Evaluasi Kerja\"...", kronikHit)

        val skillRefHit = RemChatOrchestrator.formatSearchFoundStatus(
            listOf(
                ChatContextTraceItem(kind = "skill", label = "KontenKu Strategist"),
                ChatContextTraceItem(kind = "ref", label = "hook-patterns.md")
            )
        )
        assertTrue(skillRefHit.contains("KontenKu Strategist"))
        assertTrue(skillRefHit.contains("hook-patterns.md"))

        val urlHit = RemChatOrchestrator.formatSearchFoundStatus(
            listOf(ChatContextTraceItem(kind = "url", label = "Panduan Kotlin Compose"))
        )
        assertEquals("Membaca halaman: Panduan Kotlin Compose...", urlHit)

        assertEquals("", RemChatOrchestrator.formatSearchFoundStatus(emptyList()))
    }

    @Test
    fun buildWriteFallbackReplyReturnsConfirmationWhenWriteAlreadyMutated() {
        val mutated = ActionDispatchResult(
            didMutateModuleAction = true,
            executedSummaries = listOf("CuciMoney+: Hasil (Rp 133.000)")
        )
        assertEquals(
            "Baik Tuan, sudah Rem proses: CuciMoney+: Hasil (Rp 133.000).",
            RemChatOrchestrator.buildWriteFallbackReply(mutated)
        )

        val ambiguous = ActionDispatchResult(
            ambiguousHints = listOf("Dompet Utama", "Dompet Tabungan")
        )
        assertTrue(
            RemChatOrchestrator.buildWriteFallbackReply(ambiguous)?.contains("Dompet Utama") == true
        )

        assertEquals(null, RemChatOrchestrator.buildWriteFallbackReply(ActionDispatchResult()))
    }
}

