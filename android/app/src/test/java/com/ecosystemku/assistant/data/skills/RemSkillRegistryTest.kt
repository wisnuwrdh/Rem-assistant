package com.ecosystemku.assistant.data.skills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemSkillRegistryTest {

    @Test
    fun stripFrontmatterRemovesLeadingYamlBlockAndPreservesBody() {
        val raw = """
            ---
            name: digital-twin-interviewer
            description: Use when running Sesi Kenali Aku.
            ---

            # Digital Twin Interviewer

            ## Peran
            Gali aturan pengambilan keputusan pengguna.
        """.trimIndent()

        val stripped = RemSkillSelector.stripFrontmatter(raw)
        assertTrue(stripped.startsWith("# Digital Twin Interviewer"))
        assertTrue(!stripped.contains("name: digital-twin-interviewer"))
        assertTrue(stripped.contains("Gali aturan pengambilan keputusan pengguna."))
    }

    @Test
    fun stripFrontmatterLeavesMarkdownWithoutYamlUntouched() {
        val raw = "# Judul Biasa\nIsi panduan singkat."
        assertEquals(raw, RemSkillSelector.stripFrontmatter(raw))
    }

    @Test
    fun selectSkillIdPrioritizesKenaliAkuSession() {
        val id = RemSkillSelector.selectSkillId(
            userMessage = "Aku bingung soal kerja larut vs tidur cukup.",
            sessionTitle = "Sesi Kenali Aku",
            isKenaliAku = true
        )
        assertEquals("digital-twin-interviewer", id)
    }

    @Test
    fun selectSkillIdDetectsWeeklyLifeReviewBeforeSingleModuleSkills() {
        val id = RemSkillSelector.selectSkillId(
            userMessage = "Rem, tolong review minggu ini lintas semua modulku termasuk keuangan dan jurnal.",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false
        )
        assertEquals("weekly-life-review", id)
    }

    @Test
    fun selectSkillIdDetectsFinancialAdvisorOnlyForAnalysisOrWishlistDecision() {
        val adviceId = RemSkillSelector.selectSkillId(
            userMessage = "Cek keuangan buku Personal dong, kok uang cepat habis dan boleh beli wishlist keyboard gak?",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false
        )
        assertEquals("cucimoney-financial-advisor", adviceId)

        val simpleLogId = RemSkillSelector.selectSkillId(
            userMessage = "Catat beli kopi susu 25000 pakai BCA",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false
        )
        assertNull(simpleLogId)
    }

    @Test
    fun selectSkillIdDetectsKronikReflectionWithoutTriggeringOnSimpleJournalAdd() {
        val reflectId = RemSkillSelector.selectSkillId(
            userMessage = "Habis baca ulang Kronik kemarin aku overthinking dan merasa gagal total.",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false
        )
        assertEquals("kronik-reflection-therapist", reflectId)

        val simpleAddId = RemSkillSelector.selectSkillId(
            userMessage = "Catat ke Kronik hari ini lancar kerja dari pagi sampai sore",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false
        )
        assertNull(simpleAddId)
    }

    @Test
    fun selectSkillIdDetectsIdekuStrategistOnBacklogOrNewIdeaEvaluation() {
        val strategyId = RemSkillSelector.selectSkillId(
            userMessage = "Ideku menumpuk banget di IdeKu, bantu pilah harus fokus ke mana dan next step terkecilnya.",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false
        )
        assertEquals("ideku-execution-strategist", strategyId)

        val newIdeaId = RemSkillSelector.selectSkillId(
            userMessage = "Aku punya ide baru bikin tracker tidur pakai audio, layak gak?",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false
        )
        assertEquals("ideku-execution-strategist", newIdeaId)
    }

    @Test
    fun selectSkillIdReturnsNullForCasualChatAndDeviceCommands() {
        assertNull(
            RemSkillSelector.selectSkillId(
                userMessage = "Selamat malam Rem, hari ini dingin ya.",
                sessionTitle = "Obrolan Baru",
                isKenaliAku = false
            )
        )
        assertNull(
            RemSkillSelector.selectSkillId(
                userMessage = "Pasang alarm jam 05:30 besok pagi",
                sessionTitle = "Obrolan Baru",
                isKenaliAku = false
            )
        )
    }

    @Test
    fun selectSkillsCanCombineUpToTwoRelevantSkills() {
        val combined = RemSkillSelector.selectSkills(
            userMessage = "Tolong audit keuangan bulan ini, uang cepat habis dan aku jadi stres overthinking banget.",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            maxSkills = 2
        )
        assertEquals(2, combined.size)
        assertEquals("cucimoney-financial-advisor", combined[0])
        assertEquals("kronik-reflection-therapist", combined[1])
    }

    @Test
    fun selectSkillsKeepsDigitalTwinExclusiveInKenaliAku() {
        val exclusive = RemSkillSelector.selectSkills(
            userMessage = "Tolong audit keuangan dan review mingguan sekaligus curhat stres.",
            sessionTitle = "Sesi Kenali Aku",
            isKenaliAku = true,
            maxSkills = 2
        )
        assertEquals(listOf("digital-twin-interviewer"), exclusive)
    }

    @Test
    fun selectSkillsDynamicRespectsDisabledBuiltinsAndMatchesDescriptionFallback() {
        val disabledFinancial = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "cucimoney-financial-advisor",
            title = "CuciMoney Financial Advisor",
            description = "Audit keuangan dan wishlist.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = false
        )
        val externalCopywriting = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "copywriting-iklan",
            title = "Copywriting Iklan",
            description = "Menyusun headline landing page dan naskah promosi produk digital.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.EXTERNAL_SAF,
            enabled = true,
            triggersJson = "[]"
        )

        val matchedDisabled = RemSkillSelector.selectSkillsDynamic(
            userMessage = "Cek keuangan dan audit cashflow bulan ini",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = listOf(disabledFinancial, externalCopywriting)
        )
        assertTrue(matchedDisabled.none { it.id == "cucimoney-financial-advisor" })

        val matchedDesc = RemSkillSelector.selectSkillsDynamic(
            userMessage = "Tolong bantu buat naskah promosi landing page produk ini.",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = listOf(disabledFinancial, externalCopywriting)
        )
        assertEquals(listOf("copywriting-iklan"), matchedDesc.map { it.id })
    }

    @Test
    fun selectSkillsDynamicMaintainsMultiTurnStickinessForArchitectAndReleasesOnCancel() {
        val architect = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "rem-skill-architect",
            title = "Rem Skill Architect",
            description = "Pembuat skill Rem.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = true,
            triggersJson = """["buatkan skill"]"""
        )

        val followUp = RemSkillSelector.selectSkillsDynamic(
            userMessage = "Opsi pertama aja, gaya bahasanya santai tapi tegas.",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = listOf("rem-skill-architect"),
            candidates = listOf(architect)
        )
        assertEquals(listOf("rem-skill-architect"), followUp.map { it.id })

        val cancelled = RemSkillSelector.selectSkillsDynamic(
            userMessage = "Batal deh, gak jadi buat skill.",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = listOf("rem-skill-architect"),
            candidates = listOf(architect)
        )
        assertTrue(cancelled.isEmpty())
    }
}
