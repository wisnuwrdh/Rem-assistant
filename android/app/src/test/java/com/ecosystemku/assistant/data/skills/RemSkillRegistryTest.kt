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

    @Test
    fun selectSkillsDynamicMatchesStemmedTriggersSlugAndGreetingContinuation() {
        val seoSkill = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "seo",
            title = "SEO Artikel",
            description = "Optimasi kata kunci artikel blog.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.INTERNAL,
            enabled = true,
            triggersJson = """["buat copywriting","review konten"]"""
        )

        val stemmedTriggerHit = RemSkillSelector.selectSkillsDynamic(
            userMessage = "Tolong buatkan copywriting untuk landing page produk baru",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = listOf(seoSkill)
        )
        assertEquals(listOf("seo"), stemmedTriggerHit.map { it.id })

        val greetingWithSkill = RemSkillSelector.selectSkillsDynamic(
            userMessage = "Halo Rem, pakai skill seo dong",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = listOf(seoSkill)
        )
        assertEquals(listOf("seo"), greetingWithSkill.map { it.id })

        val greetingContinuation = RemSkillSelector.selectSkillsDynamic(
            userMessage = "Halo Rem, lanjut yang tadi",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = listOf("seo"),
            candidates = listOf(seoSkill)
        )
        assertEquals(listOf("seo"), greetingContinuation.map { it.id })
    }

    @Test
    fun selectSkillsDynamicBlocksMatchedAndStickySkillsWhenNegativeTriggerHits() {
        val copySkill = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "copywriting",
            title = "Copywriting",
            description = "Menulis iklan produk digital.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.INTERNAL,
            enabled = true,
            triggersJson = """["copywriting","iklan"]""",
            rawMarkdown = """
                ---
                name: Copywriting
                triggers: [copywriting, iklan]
                negative_triggers: [politik, judi]
                ---
                # Copywriting
                Fokus ke manfaat produk.
            """.trimIndent()
        )

        val blocked = RemSkillSelector.selectSkillsDynamic(
            userMessage = "Buatkan copywriting iklan kampanye politik ini",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = listOf("copywriting"),
            candidates = listOf(copySkill)
        )
        assertTrue(blocked.isEmpty())
    }

    @Test
    fun allocateSkillBodiesReallocatesUnusedBudgetBeforeTruncating() {
        val shortSkill = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "short-skill",
            title = "Short Skill",
            body = "Aturan pendek.",
            modulesJson = "[]"
        )
        val mediumBody = "Baris instruksi.\n".repeat(100).trim() // ~1700 chars (> 1300 half-share, < 2600 - short)
        val mediumSkill = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "medium-skill",
            title = "Medium Skill",
            body = mediumBody,
            modulesJson = "[]"
        )

        val allocated = RemSkillSelector.allocateSkillBodies(
            chosen = listOf(shortSkill, mediumSkill),
            maxTotalChars = 2600
        )
        assertEquals(2, allocated.size)
        assertEquals("Aturan pendek.", allocated[0].body)
        assertEquals(mediumBody, allocated[1].body)

        val hugeBody = (1..200).joinToString("\n") { "Aturan baris ke-$it yang cukup panjang." }
        val hugeSkill = mediumSkill.copy(id = "huge-skill", body = hugeBody)
        val truncated = RemSkillSelector.allocateSkillBodies(
            chosen = listOf(hugeSkill),
            maxTotalChars = 1000
        )
        assertEquals(1, truncated.size)
        assertTrue(truncated[0].body.contains("[SEARCH:skills|skill=huge-skill]"))
    }

    @Test
    fun selectSkillIdDetectsKontenkuStrategistForHookReelsTiktokRequest() {
        assertTrue(RemSkillSelector.SKILL_KONTENKU_STRATEGIST in RemSkillSelector.BUILTIN_IDS)
        assertEquals("KontenKu Strategist", RemSkillSelector.titleFor(RemSkillSelector.SKILL_KONTENKU_STRATEGIST))

        val id = RemSkillSelector.selectSkillId(
            userMessage = "Rem, buatin hook reels tiktok tentang atur gaji",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false
        )
        assertEquals(RemSkillSelector.SKILL_KONTENKU_STRATEGIST, id)
    }

    @Test
    fun selectSkillsDynamicSelectsKontenkuStrategistOverUnrelatedBuiltins() {
        val kontenSkill = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_KONTENKU_STRATEGIST,
            title = "KontenKu Strategist",
            description = "Strategi konten, Voice-to-Script, bedah insight, dan Brand IQ.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = true,
            triggersJson = """["buatin hook","skrip reels","skrip tiktok","kontenku","bedah insight"]""",
            modulesJson = """["kontenku","ideku","linkku","dailyos"]"""
        )
        val financialSkill = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_FINANCIAL_ADVISOR,
            title = "CuciMoney Financial Advisor",
            description = "Audit keuangan dan wishlist.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = true,
            triggersJson = """["audit keuangan","cek keuangan"]""",
            modulesJson = """["cuci","ideku"]"""
        )

        val selected = RemSkillSelector.selectSkillsDynamic(
            userMessage = "Rem, buatin hook reels tiktok tentang atur gaji",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = listOf(financialSkill, kontenSkill)
        )
        assertEquals(listOf(RemSkillSelector.SKILL_KONTENKU_STRATEGIST), selected.map { it.id })

        assertNull(
            RemSkillSelector.selectSkillId(
                userMessage = "lagi nonton video tiktok",
                sessionTitle = "Obrolan Baru",
                isKenaliAku = false
            )
        )
        assertTrue(
            RemSkillSelector.selectSkillsDynamic(
                userMessage = "lagi nonton video tiktok",
                sessionTitle = "Obrolan Baru",
                isKenaliAku = false,
                sessionActiveSkillIds = emptyList(),
                candidates = listOf(financialSkill, kontenSkill)
            ).isEmpty()
        )
        assertEquals(
            RemSkillSelector.SKILL_KONTENKU_STRATEGIST,
            RemSkillSelector.selectSkillId(
                userMessage = "cari ide tiktok minggu depan",
                sessionTitle = "Obrolan Baru",
                isKenaliAku = false
            )
        )
    }
}

