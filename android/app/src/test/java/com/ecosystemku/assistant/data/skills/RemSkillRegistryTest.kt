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
        assertEquals(3400, RemSkillSelector.DEFAULT_MAX_TOTAL_CHARS)
        val truncated = RemSkillSelector.allocateSkillBodies(
            chosen = listOf(hugeSkill),
            maxTotalChars = 1000
        )
        assertEquals(1, truncated.size)
        assertTrue(truncated[0].body.contains("[SEARCH:skills|skill=huge-skill]"))
    }

    @Test
    fun selectSkillIdAndDynamicIgnoreSkillKeywordsInsideUrls() {
        val saveUrlPrompt = "Simpan link ini\n\nhttps://github.com/coreyhaines31/marketingskills/blob/main/skills/marketing-council/SKILL.md"
        assertNull(
            RemSkillSelector.selectSkillId(
                userMessage = saveUrlPrompt,
                sessionTitle = "Obrolan Baru",
                isKenaliAku = false
            )
        )

        val architect = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_ARCHITECT,
            title = "Rem Skill Architect",
            description = "Pembuat skill Rem.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = true,
            triggersJson = """["buatkan skill","simpan ke referensi"]"""
        )
        val selected = RemSkillSelector.selectSkillsDynamic(
            userMessage = saveUrlPrompt,
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = listOf(architect)
        )
        assertTrue(selected.isEmpty())

        val explicitCreateFromUrl = RemSkillSelector.selectSkillsDynamic(
            userMessage = "Buatkan skill dari link https://github.com/coreyhaines31/marketingskills/blob/main/skills/marketing-council/SKILL.md",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = listOf(architect)
        )
        assertEquals(listOf(RemSkillSelector.SKILL_ARCHITECT), explicitCreateFromUrl.map { it.id })
    }

    @Test
    fun selectSkillsDynamicReleasesStickyArchitectOnExplicitSkillOptOutAndKeepsUrlFollowUp() {
        val architect = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_ARCHITECT,
            title = "Rem Skill Architect",
            description = "Pembuat skill Rem.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = true,
            triggersJson = """["buatkan skill"]"""
        )

        assertTrue(RemSkillSelector.isExplicitSkillDismissal("Rem jngn pake skill apapun aku cume mau kamu simpan link itu"))
        assertTrue(RemSkillSelector.isExplicitSkillDismissal("Tolong tanpa skill dulu ya"))
        assertTrue(RemSkillSelector.isExplicitSkillDismissal("Batal buat skill"))
        assertTrue(!RemSkillSelector.isExplicitSkillDismissal("Buatkan skill baru"))

        val optOutResult = RemSkillSelector.selectSkillsDynamic(
            userMessage = "Rem jngn pake skill apapun aku cume mau kamu simpan link itu",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = listOf(RemSkillSelector.SKILL_ARCHITECT),
            candidates = listOf(architect)
        )
        assertTrue(optOutResult.isEmpty())

        val urlFollowUp = RemSkillSelector.selectSkillsDynamic(
            userMessage = "https://example.com/docs/guide",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = listOf(RemSkillSelector.SKILL_ARCHITECT),
            candidates = listOf(architect)
        )
        assertEquals(listOf(RemSkillSelector.SKILL_ARCHITECT), urlFollowUp.map { it.id })
    }

    @Test
    fun selectSkillsProgressivePreloadsOnlyExplicitPinnedAndActiveNonDecayedSkills() {
        val financial = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_FINANCIAL_ADVISOR,
            title = "CuciMoney Financial Advisor",
            description = "Audit keuangan dan keputusan wishlist.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = true,
            triggersJson = """["audit keuangan","cashflow"]""",
            modulesJson = """["cuci","ideku"]"""
        )
        val ideku = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_IDEKU_STRATEGIST,
            title = "IdeKu Execution Strategist",
            description = "Strategi eksekusi ide proyek.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = true,
            triggersJson = """["bedah ide"]""",
            modulesJson = """["ideku","dailyos"]"""
        )
        val candidates = listOf(financial, ideku)

        // General chat does not auto-inject via keyword guessing (LLM decides via load_skill)
        val autoGuess = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Cek cashflow bulan ini dong",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            pinnedSkillIds = emptySet(),
            idleTurns = 0,
            candidates = candidates
        )
        assertTrue(autoGuess.isEmpty())

        // Explicit mention pre-loads immediately
        val explicit = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Rem, pakai skill CuciMoney Financial Advisor buat cek bulan ini",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            pinnedSkillIds = emptySet(),
            idleTurns = 0,
            candidates = candidates
        )
        assertEquals(listOf(RemSkillSelector.SKILL_FINANCIAL_ADVISOR), explicit.map { it.id })

        // Pinned skill always pre-loads
        val pinned = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Halo Rem, apa kabar?",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            pinnedSkillIds = setOf(RemSkillSelector.SKILL_IDEKU_STRATEGIST),
            idleTurns = 5,
            candidates = candidates
        )
        assertEquals(listOf(RemSkillSelector.SKILL_IDEKU_STRATEGIST), pinned.map { it.id })

        // Active auto-loaded skill survives 1 neutral turn, decays at >= 2 or on domain shift
        val activeSticky = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Terus langkah pertamanya menurutmu apa?",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = listOf(RemSkillSelector.SKILL_IDEKU_STRATEGIST),
            pinnedSkillIds = emptySet(),
            idleTurns = 1,
            candidates = candidates
        )
        assertEquals(listOf(RemSkillSelector.SKILL_IDEKU_STRATEGIST), activeSticky.map { it.id })

        val decayedByTurns = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Terus langkah pertamanya menurutmu apa?",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = listOf(RemSkillSelector.SKILL_IDEKU_STRATEGIST),
            pinnedSkillIds = emptySet(),
            idleTurns = 2,
            candidates = candidates
        )
        assertTrue(decayedByTurns.isEmpty())

        val decayedByDomainShift = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Catat pengeluaran beli kopi 25rb di cucimoney",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = listOf(RemSkillSelector.SKILL_IDEKU_STRATEGIST),
            pinnedSkillIds = emptySet(),
            idleTurns = 0,
            candidates = candidates
        )
        assertTrue(decayedByDomainShift.isEmpty())
    }

    @Test
    fun shouldIncludeManageSkillScopesToolToSkillCreationContextOnly() {
        assertTrue(!RemSkillSelector.shouldIncludeManageSkill(emptyList(), "Catat pengeluaran 133000"))
        assertTrue(!RemSkillSelector.shouldIncludeManageSkill(emptyList(), "Simpan link https://github.com/a/SKILL.md"))
        assertTrue(RemSkillSelector.shouldIncludeManageSkill(listOf(RemSkillSelector.SKILL_ARCHITECT), "Lanjut"))
        assertTrue(RemSkillSelector.shouldIncludeManageSkill(emptyList(), "Tolong buatkan skill baru buat copywriting"))
    }

    @Test
    fun selectSkillIdPrioritizesStressTestForAffordabilityAndSimulationQueries() {
        val id = RemSkillSelector.selectSkillId(
            userMessage = "Rem, kira-kira aku mampu beli laptop 12 juta sekarang atau worth it cicil?",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false
        )
        assertEquals("future-stress-test", id)
    }

    @Test
    fun selectSkillsProgressiveHybridAutoTriggersHighConfidenceWithoutFalsePositives() {
        val financial = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_FINANCIAL_ADVISOR,
            title = "CuciMoney Financial Advisor",
            description = "Audit keuangan dan keputusan wishlist.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = true,
            triggersJson = """["audit keuangan","cashflow","cek keuangan"]""",
            modulesJson = """["cuci","ideku"]""",
            rawMarkdown = """
                ---
                name: cucimoney-financial-advisor
                triggers: [audit keuangan, cashflow, cek keuangan]
                negative_triggers: [stress test, mampu beli]
                modules: [cuci, ideku]
                ---
                # Financial Advisor
            """.trimIndent()
        )
        val stress = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_STRESS_TEST,
            title = "Future-Self Stress Test",
            description = "Simulasi dampak 30-90 hari.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = true,
            triggersJson = """["stress test","mampu beli","uji dampak"]""",
            modulesJson = """["cuci","ideku","dailyos","kronik","kg"]"""
        )
        val marketing = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "marketing-specialist",
            title = "Marketing Specialist",
            description = "Strategi marketing, sales, psikologi, persuasi, negosiasi, dan bisnis.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.EXTERNAL_SAF,
            enabled = true,
            triggersJson = """["strategi marketing","negosiasi harga","closing klien"]""",
            modulesJson = """["ideku"]"""
        )
        val candidates = listOf(financial, stress, marketing)

        val autoTriggered = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Cek cashflow bulan ini dong",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = candidates,
            enableHybridAutoTrigger = true
        )
        assertEquals(listOf(RemSkillSelector.SKILL_FINANCIAL_ADVISOR), autoTriggered.map { it.id })

        val blockedByNeg = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Cek cashflow dan stress test mampu beli laptop",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = candidates,
            enableHybridAutoTrigger = true
        )
        assertEquals(listOf(RemSkillSelector.SKILL_STRESS_TEST), blockedByNeg.map { it.id })

        val quickLog = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Catat beli kopi 25rb pakai BCA",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = candidates,
            enableHybridAutoTrigger = true
        )
        assertTrue(quickLog.isEmpty())

        val casual = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Halo Rem, selamat malam",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = candidates,
            enableHybridAutoTrigger = true
        )
        assertTrue(casual.isEmpty())

        // Weak description overlap stays quiet (LLM decides via load_skill)
        val weakOverlap = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Menurutmu strategi bisnis online gimana ya?",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = candidates,
            enableHybridAutoTrigger = true
        )
        assertTrue(weakOverlap.isEmpty())

        // Fresh high-confidence trigger takes slot before sticky skill
        val switched = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Bantu negosiasi harga sama klien",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = listOf(RemSkillSelector.SKILL_FINANCIAL_ADVISOR),
            candidates = candidates,
            maxSkills = 1,
            enableHybridAutoTrigger = true
        )
        assertEquals(listOf("marketing-specialist"), switched.map { it.id })
    }

    @Test
    fun isMessageRelevantToSkillsKeepsTopicAliveAndFlagsNeutralFollowUps() {
        val marketing = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "marketing-specialist",
            title = "Marketing Specialist",
            description = "Strategi marketing, sales, psikologi, persuasi, negosiasi, dan bisnis.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.EXTERNAL_SAF,
            enabled = true,
            triggersJson = """["strategi marketing","negosiasi harga"]""",
            modulesJson = """["ideku"]"""
        )

        assertTrue(
            RemSkillSelector.isMessageRelevantToSkills(
                userMessage = "Kalau klien nawar harga kemahalan gimana?",
                skills = listOf(marketing)
            )
        )
        assertTrue(
            !RemSkillSelector.isMessageRelevantToSkills(
                userMessage = "Terus menurutmu gimana?",
                skills = listOf(marketing)
            )
        )
        assertTrue(
            !RemSkillSelector.isMessageRelevantToSkills(
                userMessage = "Selamat malam Rem",
                skills = listOf(marketing)
            )
        )
        assertTrue(
            !RemSkillSelector.isMessageRelevantToSkills(
                userMessage = "Jangan pakai skill dulu ya",
                skills = listOf(marketing)
            )
        )
    }

    @Test
    fun matchesNegativeTriggerDetectsAndUpdatesCacheWhenContentChanges() {
        val v1 = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "cached-skill-test",
            title = "Cached Skill",
            contentHash = "hash-v1",
            rawMarkdown = """
                ---
                name: Cached Skill
                negative_triggers: [politik]
                ---
                Body
            """.trimIndent()
        )
        assertTrue(RemSkillSelector.matchesNegativeTrigger("bahas politik sekarang", v1))
        assertTrue(!RemSkillSelector.matchesNegativeTrigger("bahas judi online", v1))

        val v2 = v1.copy(
            contentHash = "hash-v2",
            rawMarkdown = """
                ---
                name: Cached Skill
                negative_triggers: [judi]
                ---
                Body
            """.trimIndent()
        )
        assertTrue(!RemSkillSelector.matchesNegativeTrigger("bahas politik sekarang", v2))
        assertTrue(RemSkillSelector.matchesNegativeTrigger("bahas judi online", v2))
    }

    @Test
    fun selectSkillsProgressiveIgnoresCasualSynonymCollisionsAndSubstrings() {
        val marketing = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "marketing-consultant",
            title = "Marketing Consultant",
            description = "Konsultan strategi marketing, offer, sales, negosiasi harga, dan bisnis.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.INTERNAL,
            enabled = true,
            triggersJson = """["positioning","churn","keberatan harga","negosiasi harga","strategi marketing"]""",
            modulesJson = """["ideku"]"""
        )
        val kronik = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_KRONIK_THERAPIST,
            title = "Kronik Reflection Therapist",
            description = "Refleksi CBT dan pola emosi Kronik.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = true,
            triggersJson = """["nyalahin diri","merasa gagal","gagal total","pemicu emosi","refleksi diri","refleksi emosi","cbt"]""",
            modulesJson = """["kronik","kg"]"""
        )
        val candidates = listOf(marketing, kronik)

        // Everyday words ("untung", "langganan", "ragu", "mahal") must not collide with "positioning"/"churn"
        val casualSub = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Untung aku gak lanjut langganan aplikasi itu, ragu sih soalnya mahal banget",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = candidates,
            enableHybridAutoTrigger = true
        )
        assertTrue(casualSub.isEmpty())

        // Casual venting without reflection/CBT intent must not auto-trigger Kronik therapist
        val casualVent = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Aku mau curhat dikit, hari ini berat banget, capek, agak panik juga",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = candidates,
            enableHybridAutoTrigger = true
        )
        assertTrue(casualVent.isEmpty())

        // Exact trigger must respect word boundaries (no raw substring hit)
        val substringSkill = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "stress-only-test",
            title = "Stress Only",
            description = "Skill uji substring.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.INTERNAL,
            enabled = true,
            triggersJson = """["stres","cemas"]""",
            modulesJson = "[]"
        )
        val substringMiss = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Film tadi stressful banget tentang distress di laut",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = listOf(substringSkill),
            enableHybridAutoTrigger = true
        )
        assertTrue(substringMiss.isEmpty())

        // Explicit reflection/self-blame intent still triggers Kronik therapist
        val realReflection = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Bantu refleksi diri dong, aku terus nyalahin diri sendiri",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = candidates,
            enableHybridAutoTrigger = true
        )
        assertEquals(listOf(RemSkillSelector.SKILL_KRONIK_THERAPIST), realReflection.map { it.id })
    }

    @Test
    fun isMessageRelevantToSkillsRejectsSingleWordSynonymCollisionsAndWeakOverlap() {
        val marketing = com.ecosystemku.assistant.data.local.SkillEntity(
            id = "marketing-consultant",
            title = "Marketing Consultant",
            description = "Konsultan strategi marketing, offer, sales, psikologi persuasi, negosiasi harga, dan bisnis.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.INTERNAL,
            enabled = true,
            triggersJson = """["positioning","churn","ab test","negosiasi harga"]""",
            modulesJson = """["ideku"]"""
        )
        assertTrue(
            !RemSkillSelector.isMessageRelevantToSkills(
                userMessage = "Untung tadi gak hujan ya",
                skills = listOf(marketing)
            )
        )
        assertTrue(
            !RemSkillSelector.isMessageRelevantToSkills(
                userMessage = "Aku mau langganan musik bulanan",
                skills = listOf(marketing)
            )
        )
        assertTrue(
            !RemSkillSelector.isMessageRelevantToSkills(
                userMessage = "Lagi test fitur baru nih",
                skills = listOf(marketing)
            )
        )
        assertTrue(
            !RemSkillSelector.isMessageRelevantToSkills(
                userMessage = "Menurutmu strategi bisnis online gimana?",
                skills = listOf(marketing)
            )
        )
        // Genuine multi-word synonym phrase stays relevant
        assertTrue(
            RemSkillSelector.isMessageRelevantToSkills(
                userMessage = "Kalau klien nawar harga kemahalan gimana?",
                skills = listOf(marketing)
            )
        )
    }

    @Test
    fun selectSkillsProgressiveStressTestDoesNotMatchKuatirSubstring() {
        val stress = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_STRESS_TEST,
            title = "Future-Self Stress Test",
            description = "Simulasi dampak 30-90 hari.",
            sourceType = com.ecosystemku.assistant.data.local.SkillSourceType.BUILTIN,
            enabled = true,
            triggersJson = """["stress test","mampu beli","uji dampak"]""",
            modulesJson = """["cuci","ideku","dailyos","kronik","kg"]"""
        )
        val falseHit = RemSkillSelector.selectSkillsProgressive(
            userMessage = "Aku agak kuatir habis beli makanan tadi kurang segar",
            sessionTitle = "Obrolan Baru",
            isKenaliAku = false,
            sessionActiveSkillIds = emptyList(),
            candidates = listOf(stress),
            enableHybridAutoTrigger = true
        )
        assertTrue(falseHit.isEmpty())
    }

    @Test
    fun selectSkillIdDoesNotHijackCasualStressSadnessOrCurhatIntoKronikTherapist() {
        assertNull(
            RemSkillSelector.selectSkillId(
                userMessage = "Lagi stres dan cemas banget hari ini, kepikiran terus",
                sessionTitle = "Obrolan Baru",
                isKenaliAku = false
            )
        )
        assertNull(
            RemSkillSelector.selectSkillId(
                userMessage = "Aku sedih banget rasanya, mau curhat dikit aja",
                sessionTitle = "Obrolan Baru",
                isKenaliAku = false
            )
        )
        assertEquals(
            RemSkillSelector.SKILL_KRONIK_THERAPIST,
            RemSkillSelector.selectSkillId(
                userMessage = "Habis baca jurnal Kronik kemarin aku jadi sedih dan stres",
                sessionTitle = "Obrolan Baru",
                isKenaliAku = false
            )
        )
    }
}
