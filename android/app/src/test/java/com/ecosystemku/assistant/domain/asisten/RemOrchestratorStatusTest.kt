package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.local.ChatContextTraceItem
import com.ecosystemku.assistant.data.network.SseTagParser
import com.ecosystemku.assistant.data.skills.RetrievedReferenceChunk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemOrchestratorStatusTest {

    @Test
    fun buildInitialTraceItemsEmitsOnceAndSkipsStickyAndRepeatedSources() {
        val refChunk = RetrievedReferenceChunk(
            skillId = "ideku-execution-strategist",
            skillTitle = "IdeKu Execution Strategist",
            fileName = "mvp-scope.md",
            sectionTitle = "Langkah Pertama",
            content = "Mulai dari eksperimen kecil.",
            score = 0.8f
        )
        val weakFallbackChunk = RetrievedReferenceChunk(
            skillId = "ideku-execution-strategist",
            skillTitle = "IdeKu Execution Strategist",
            fileName = "review.md",
            sectionTitle = "Penutup",
            content = "Evaluasi singkat.",
            score = 0.0f
        )

        // Turn 1: skill newly activated -> skill, ref, and pre-matched kronik appear
        val turn1 = RemChatOrchestrator.buildInitialTraceItems(
            BuiltPromptResult(
                systemPrompt = "",
                resolvedSkillIds = listOf("ideku-execution-strategist"),
                resolvedSkillTitles = listOf("IdeKu Execution Strategist"),
                newlyActivatedSkillIds = listOf("ideku-execution-strategist"),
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
                resolvedSkillIds = listOf("ideku-execution-strategist"),
                resolvedSkillTitles = listOf("IdeKu Execution Strategist"),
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
            "Memakai skill IdeKu Execution Strategist (2 ref)...",
            RemChatOrchestrator.formatInitialContextStatus(
                skillTitles = listOf("IdeKu Execution Strategist"),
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
                ChatContextTraceItem(kind = "skill", label = "IdeKu Execution Strategist"),
                ChatContextTraceItem(kind = "ref", label = "mvp-scope.md")
            )
        )
        assertTrue(skillRefHit.contains("IdeKu Execution Strategist"))
        assertTrue(skillRefHit.contains("mvp-scope.md"))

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
            "Baik Tuan, sudah Rem catat ya: CuciMoney+: Hasil (Rp 133.000).",
            RemChatOrchestrator.buildWriteFallbackReply(mutated)
        )

        val ambiguous = ActionDispatchResult(
            ambiguousHints = listOf("[id=acc_1] Dompet Utama", "[id=acc_2] Dompet Tabungan")
        )
        val ambiguousReply = RemChatOrchestrator.buildWriteFallbackReply(ambiguous).orEmpty()
        assertTrue(ambiguousReply.contains("Dompet Utama"))
        assertTrue(!ambiguousReply.contains("[id=acc_1]"))

        assertEquals(
            "Baik Tuan, langsung Rem putarkan Music Phonk ya.",
            RemChatOrchestrator.buildWriteFallbackReply(
                ActionDispatchResult(
                    didMutateModuleAction = true,
                    executedSummaries = listOf("Putar musik: Music Phonk")
                )
            )
        )
        assertEquals(
            "Baik Tuan, kostum sudah Rem ganti ke Maid.",
            RemChatOrchestrator.buildWriteFallbackReply(
                ActionDispatchResult(
                    didMutateModuleAction = true,
                    executedSummaries = listOf("Kostum · Maid")
                )
            )
        )
        assertEquals(
            "Baik Tuan, sudah Rem jalankan: Putar musik: Music Phonk; Partikel panggung: sakura.",
            RemChatOrchestrator.buildWriteFallbackReply(
                ActionDispatchResult(
                    didMutateModuleAction = true,
                    executedSummaries = listOf("Putar musik: Music Phonk", "Partikel panggung: sakura")
                )
            )
        )

        assertEquals(null, RemChatOrchestrator.buildWriteFallbackReply(ActionDispatchResult()))
    }

    @Test
    fun finalizeReplyAndSpeechKeepsPersonaAndIsolatesFalseTtsClaims() {
        val falseClaim = RemChatOrchestrator.finalizeReplyAndSpeech(
            replyText = "Sudah Rem catat kopi Rp25.000 ya, Tuan.",
            isTemporaryChat = false,
            blockedInTemporary = false,
            roundDispatch = ActionDispatchResult(),
            hadWriteIntent = false,
            didMutateModuleAction = false,
            hasChoices = false,
            hasAccumulatedSearch = false
        )
        assertTrue(!falseClaim.displayText.contains("Catatan sistem", ignoreCase = true))
        assertTrue(!falseClaim.displayText.contains("database", ignoreCase = true))
        assertTrue(falseClaim.speechOverride != null)
        assertTrue(!falseClaim.speechOverride!!.contains("Sudah Rem catat"))

        val notFound = RemChatOrchestrator.finalizeReplyAndSpeech(
            replyText = "Sudah Rem hapus catatannya.",
            isTemporaryChat = false,
            blockedInTemporary = false,
            roundDispatch = ActionDispatchResult(),
            hadWriteIntent = true,
            didMutateModuleAction = false,
            hasChoices = false,
            hasAccumulatedSearch = false
        )
        assertTrue(!notFound.displayText.contains("Catatan sistem", ignoreCase = true))
        assertTrue(!notFound.displayText.contains("database", ignoreCase = true))
        assertTrue(notFound.speechOverride?.contains("belum Rem temukan") == true)

        val tempWithReply = RemChatOrchestrator.finalizeReplyAndSpeech(
            replyText = "Kopi Rp25.000 ya.",
            isTemporaryChat = true,
            blockedInTemporary = true,
            roundDispatch = ActionDispatchResult(),
            hadWriteIntent = true,
            didMutateModuleAction = false,
            hasChoices = false,
            hasAccumulatedSearch = false
        )
        assertEquals(null, tempWithReply.speechOverride)
        assertTrue(tempWithReply.displayText.contains("Mode Temporary"))
    }

    @Test
    fun resolveAdaptiveTemperatureUsesPrecisionForDocsSearchAndFinanceAndWarmForChat() {
        assertEquals(
            0.35,
            RemChatOrchestrator.resolveAdaptiveTemperature(
                userMessage = "Tolong ringkas bagian kedua",
                hasSessionDocuments = true,
                hasAccumulatedSearch = false,
                isCorrectionOrWriteConfirm = false,
                isCallMode = false
            ),
            0.001
        )
        assertEquals(
            0.4,
            RemChatOrchestrator.resolveAdaptiveTemperature(
                userMessage = "Berapa total pengeluaran bulan ini di Personal?",
                hasSessionDocuments = false,
                hasAccumulatedSearch = false,
                isCorrectionOrWriteConfirm = false,
                isCallMode = false
            ),
            0.001
        )
        assertEquals(
            0.75,
            RemChatOrchestrator.resolveAdaptiveTemperature(
                userMessage = "Bantu bikin hook TikTok baru dong",
                hasSessionDocuments = false,
                hasAccumulatedSearch = false,
                isCorrectionOrWriteConfirm = false,
                isCallMode = false
            ),
            0.001
        )
        assertEquals(
            0.72,
            RemChatOrchestrator.resolveAdaptiveTemperature(
                userMessage = "Cek saldo Personal",
                hasSessionDocuments = false,
                hasAccumulatedSearch = true,
                isCorrectionOrWriteConfirm = false,
                isCallMode = true
            ),
            0.001
        )
    }

    @Test
    fun rawHistoryWindowMatchesSseWindow() {
        assertEquals(16, RemChatOrchestrator.RAW_HISTORY_WINDOW_SIZE)
    }

    @Test
    fun temporaryStageActionsAllowedWhileOtherWritesStayBlocked() {
        val stageOnly = SseTagParser.ParsedFinal(
            cleanText = "Baik Tuan, Rem ganti kostumnya.",
            expression = "smile",
            deviceActions = listOf(
                SseTagParser.DeviceChatAction.SetStageCostume("swimsuit"),
                SseTagParser.DeviceChatAction.SetStageParticle("sakura", "sedang"),
                SseTagParser.DeviceChatAction.SetStageHidden(false)
            )
        )
        assertFalse(RemChatOrchestrator.isWriteBlockedInTemporary(isReadOnlyTemporary = true, parsed = stageOnly))
        assertEquals(3, RemChatOrchestrator.filterTemporaryAllowedParsed(stageOnly).deviceActions.size)

        val mixedAlarm = stageOnly.copy(
            deviceActions = stageOnly.deviceActions + SseTagParser.DeviceChatAction.SetAlarm(7, 0, "Bangun")
        )
        assertTrue(RemChatOrchestrator.isWriteBlockedInTemporary(isReadOnlyTemporary = true, parsed = mixedAlarm))
        val filteredMixed = RemChatOrchestrator.filterTemporaryAllowedParsed(mixedAlarm)
        assertEquals(3, filteredMixed.deviceActions.size)
        assertTrue(filteredMixed.deviceActions.none { it is SseTagParser.DeviceChatAction.SetAlarm })

        val withMemory = stageOnly.copy(
            memoryActions = listOf(SseTagParser.MemoryChatAction.SetMemory("preferensi", "kopi", "hitam"))
        )
        assertTrue(RemChatOrchestrator.isWriteBlockedInTemporary(isReadOnlyTemporary = true, parsed = withMemory))
        assertTrue(RemChatOrchestrator.filterTemporaryAllowedParsed(withMemory).memoryActions.isEmpty())
    }
}

