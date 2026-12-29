package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.network.RemToolDefinitions
import com.ecosystemku.assistant.data.skills.ActiveRemSkill
import com.ecosystemku.assistant.data.skills.RetrievedReferenceChunk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemPromptBuilderSkillTest {

    @Test
    fun resolveEffectiveFocusEnablesSelectiveBudgetFromActiveSkillModules() {
        val ideSkill = ActiveRemSkill(
            id = "copywriting-ide",
            title = "Copywriting Ide",
            body = "Gunakan referensi hook.",
            modules = listOf("ideku")
        )
        val (selective, domains) = RemPromptBuilder.resolveEffectiveFocus(
            userMessage = "Tolong bantu headline untuk proyek ini",
            activeSkills = listOf(ideSkill)
        )
        assertTrue(selective)
        assertTrue(RemPromptBuilder.FocusDomain.IDEKU in domains)
        assertFalse(RemPromptBuilder.FocusDomain.CUCI in domains)

        val noneSkill = ActiveRemSkill(
            id = "pure-copy",
            title = "Pure Copy",
            body = "Mandiri.",
            modules = listOf("none")
        )
        val (selectiveNone, domainsNone) = RemPromptBuilder.resolveEffectiveFocus(
            userMessage = "Buatkan headline jualan",
            activeSkills = listOf(noneSkill)
        )
        assertTrue(selectiveNone)
        assertTrue(domainsNone.isEmpty())
    }

    @Test
    fun formatEphemeralReferencesAndStaticPrefixOrderingStayCacheFriendly() {
        val skill = ActiveRemSkill(
            id = "copywriting",
            title = "Copywriting",
            body = "## Aturan\nFokus ke pain point.",
            modules = listOf("none")
        )
        val chunks = listOf(
            RetrievedReferenceChunk(
                skillId = "copywriting",
                skillTitle = "Copywriting",
                fileName = "hooks.md",
                sectionTitle = "Hook Formula > Curiosity Gap",
                content = "Buka dengan pertanyaan tak terduga.",
                score = 2.1f
            )
        )

        val assembled = RemPromptBuilder.assembleStaticSkillSection(listOf(skill)) +
            "\n\n## Konteks Waktu Saat Ini\nWaktu lokal perangkat: Senin" +
            RemPromptBuilder.formatEphemeralReferencesSection(chunks)

        val skillIdx = assembled.indexOf("## Panduan Keahlian Aktif (Copywriting)")
        val timeIdx = assembled.indexOf("## Konteks Waktu Saat Ini")
        val refIdx = assembled.indexOf("## Referensi Keahlian Relevan (Sementara)")
        assertTrue(skillIdx in 0 until timeIdx)
        assertTrue(timeIdx < refIdx)
        assertTrue(assembled.contains("Hook Formula > Curiosity Gap"))
        assertTrue(assembled.contains("Buka dengan pertanyaan tak terduga."))
    }

    @Test
    fun assembleInstalledSkillCatalogAndActiveRefFilesExposeInstalledSkills() {
        val catalog = listOf(
            com.ecosystemku.assistant.data.skills.SkillCatalogEntry(
                id = "copywriting",
                title = "Copywriting",
                description = "Menulis copy jualan dan headline.",
                triggers = listOf("copywriting", "headline"),
                modules = listOf("ideku"),
                referenceFiles = listOf("hooks.md", "cta.md")
            )
        )
        val catalogSection = RemPromptBuilder.assembleInstalledSkillCatalogSection(catalog)
        assertTrue(catalogSection.contains("Daftar Keahlian Terpasang"))
        assertTrue(catalogSection.contains("[id=copywriting] Copywriting"))
        assertTrue(catalogSection.contains("pemicu: copywriting, headline"))
        assertTrue(catalogSection.contains("ref: hooks.md, cta.md"))

        val skill = ActiveRemSkill(
            id = "copywriting",
            title = "Copywriting",
            body = "## Aturan\nFokus ke pain point.",
            modules = listOf("ideku")
        )
        val staticSection = RemPromptBuilder.assembleStaticSkillSection(
            activeSkills = listOf(skill),
            referenceFilesBySkill = mapOf("copywriting" to listOf("hooks.md", "cta.md"))
        )
        assertTrue(staticSection.contains("File referensi terpasang untuk skill ini: hooks.md, cta.md"))

        val withNegative = listOf(
            com.ecosystemku.assistant.data.skills.SkillCatalogEntry(
                id = "copywriting",
                title = "Copywriting",
                description = "Menulis copy jualan.",
                triggers = listOf("copywriting"),
                negativeTriggers = listOf("politik"),
                modules = listOf("ideku"),
                referenceFiles = emptyList()
            )
        )
        val negCatalog = RemPromptBuilder.assembleInstalledSkillCatalogSection(withNegative)
        assertTrue(negCatalog.contains("kecuali: politik"))
    }

    @Test
    fun temporaryReadOnlyAddendumEmitsStrictConstraintOnlyWhenEnabled() {
        assertTrue(RemPromptBuilder.temporaryReadOnlyAddendum(false).isEmpty())
        val addendum = RemPromptBuilder.temporaryReadOnlyAddendum(true)
        assertTrue(addendum.contains("Read-Only", ignoreCase = true))
        assertTrue(addendum.contains("DILARANG"))
    }

    @Test
    fun compactSkillCatalogOmitsTriggersAndRefListsToSavePromptTokens() {
        val catalog = listOf(
            com.ecosystemku.assistant.data.skills.SkillCatalogEntry(
                id = "copywriting",
                title = "Copywriting",
                description = "Menulis copy jualan dan headline.",
                triggers = listOf("copywriting", "headline"),
                negativeTriggers = listOf("politik"),
                modules = listOf("ideku"),
                referenceFiles = listOf("hooks.md", "cta.md")
            )
        )
        val compact = RemPromptBuilder.assembleInstalledSkillCatalogSection(catalog, compact = true)
        assertTrue(compact.contains("[id=copywriting] Copywriting"))
        assertTrue(compact.contains("Menulis copy jualan"))
        assertTrue(compact.contains("load_skill"))
        assertFalse(compact.contains("pemicu:"))
        assertFalse(compact.contains("ref:"))
        assertFalse(compact.contains("kecuali:"))

        val compactTextTags = RemPromptBuilder.assembleInstalledSkillCatalogSection(
            catalog = catalog,
            compact = true,
            useNativeTools = false
        )
        assertTrue(compactTextTags.contains("[SEARCH:skills|skill=id_skill]"))
        assertFalse(compactTextTags.contains("load_skill"))
    }

    @Test
    fun basePromptEnforcesExplicitConsentExceptRealTransactionsAndDailyChecks() {
        val prompt = RemPromptBuilder.BASE_SYSTEM_PROMPT
        assertTrue(prompt.contains("ATURAN IZIN EKSPLISIT (ANTI-INISIATIF SIMPAN)"))
        assertFalse(prompt.contains("Jika Tuan membagikan tautan/URL atau meminta menyimpan bookmark ke LinkKu"))
        assertTrue(prompt.contains("laporan transaksi keuangan nyata yang sudah terjadi"))
        assertTrue(prompt.contains("sudah menyelesaikan habit/to-do hari ini"))
    }

    @Test
    fun writeToolDescriptionsReflectExplicitConsentAndAllowedExceptions() {
        val byName = RemToolDefinitions.ALL_TOOLS.associate { it.function.name to it.function.description }
        assertTrue(byName.getValue("manage_kronik").contains("HANYA panggil jika user eksplisit"))
        assertTrue(byName.getValue("manage_ideku").contains("HANYA panggil jika user eksplisit"))
        assertTrue(byName.getValue("manage_linkku").contains("HANYA panggil jika user eksplisit"))
        assertTrue(byName.getValue("manage_memory_kg").contains("HANYA panggil jika user secara eksplisit"))
        assertTrue(byName.getValue("manage_skill").contains("HANYA panggil setelah rancangan disetujui"))
        assertTrue(byName.getValue("device_action").contains("HANYA panggil jika user secara eksplisit"))
        assertTrue(byName.getValue("manage_cucimoney").contains("transaksi nyata"))
        assertTrue(byName.getValue("manage_dailyos").contains("Aksi 'check' boleh langsung dijalankan"))
    }

    @Test
    fun localPiperBilingualAddendumEmitsEnglishSegmentRulesOnlyWhenEnabled() {
        assertTrue(RemPromptBuilder.localPiperBilingualAddendum(false).isEmpty())
        val rule = RemPromptBuilder.localPiperBilingualAddendum(true)
        assertTrue(rule.contains("[TTS_SEG:en]"))
        assertTrue(rule.contains("[/TTS_SEG]"))
        assertTrue(rule.contains("PENCERMINAN BAHASA OTOMATIS"))
        assertTrue(rule.contains("JANGAN membungkus kata serapan"))
    }

    @Test
    fun compactSkillCatalogRanksByUserQueryAndReportsOmittedSkills() {
        val fillers = (1..26).map { idx ->
            com.ecosystemku.assistant.data.skills.SkillCatalogEntry(
                id = "filler-skill-$idx",
                title = "Filler Skill $idx",
                description = "Panduan umum nomor $idx untuk kebutuhan lain yang tidak terkait dengan diskusi saat ini.",
                triggers = listOf("umum-$idx"),
                modules = emptyList(),
                referenceFiles = emptyList()
            )
        }
        val marketing = com.ecosystemku.assistant.data.skills.SkillCatalogEntry(
            id = "marketing-specialist",
            title = "Marketing Specialist",
            description = "Strategi marketing, sales, psikologi, persuasi, negosiasi, dan bisnis.",
            triggers = listOf("negosiasi harga", "strategi marketing"),
            modules = listOf("ideku"),
            referenceFiles = listOf("05-negosiasi-pricing.md")
        )
        val rendered = RemPromptBuilder.assembleInstalledSkillCatalogSection(
            catalog = fillers + marketing,
            compact = true,
            useNativeTools = true,
            userQuery = "klien nawar harga kemahalan nih"
        )
        val mktIdx = rendered.indexOf("[id=marketing-specialist]")
        val filler1Idx = rendered.indexOf("[id=filler-skill-1]")
        assertTrue(mktIdx >= 0)
        assertTrue(filler1Idx < 0 || mktIdx < filler1Idx)
        assertTrue(rendered.contains("keahlian lain tersedia"))
    }

    @Test
    fun resolveEffectiveFocusStaysSelectiveForGeneralChatsAndExpandsOnlyForCrossModule() {
        val (generalSelective, generalDomains) = RemPromptBuilder.resolveEffectiveFocus(
            userMessage = "Hari ini capek banget rasanya, mau cerita aja",
            activeSkills = emptyList()
        )
        assertTrue(generalSelective)
        assertTrue(generalDomains.isEmpty())

        val (reviewSelective, reviewDomains) = RemPromptBuilder.resolveEffectiveFocus(
            userMessage = "Tolong rekap minggu ini dari semua aktivitas",
            activeSkills = emptyList()
        )
        assertFalse(reviewSelective)
        assertTrue(reviewDomains.isEmpty())

        val weeklySkill = ActiveRemSkill(
            id = "weekly-life-review",
            title = "Weekly Life Review",
            body = "Review lintas modul.",
            modules = emptyList()
        )
        val (skillReviewSelective, _) = RemPromptBuilder.resolveEffectiveFocus(
            userMessage = "Ayo evaluasi",
            activeSkills = listOf(weeklySkill)
        )
        assertFalse(skillReviewSelective)
    }

    @Test
    fun ephemeralReferencesAndBasePromptGuardAgainstFilenameAndPersonaLeaks() {
        val chunks = listOf(
            RetrievedReferenceChunk(
                skillId = "marketing-specialist",
                skillTitle = "Marketing Specialist",
                fileName = "05-negosiasi-pricing.md",
                sectionTitle = "Fondasi Negosiasi",
                content = "BATNA adalah alternatif terbaik bila kesepakatan batal.",
                score = 2.0f
            )
        )
        val refSection = RemPromptBuilder.formatEphemeralReferencesSection(chunks)
        assertTrue(refSection.contains("JANGAN menyebut nama file referensi"))
        assertTrue(refSection.contains("konsistensi peran"))

        val base = RemPromptBuilder.BASE_SYSTEM_PROMPT
        assertTrue(base.contains("PENGECUALIAN SUDUT PANDANG (CONTOH, SIMULASI, & PIHAK KETIGA)"))
        assertTrue(base.contains("jangan langsung menumpahkan daftar panjang seperti buku teks"))
        assertTrue(base.contains("Baik, Tuan."))
    }

    @Test
    fun basePromptAndHelpersSupportNaturalPartnershipAndConditionalFinanceRules() {
        val base = RemPromptBuilder.BASE_SYSTEM_PROMPT
        assertTrue(base.contains("## Sikap Partner & Teman Curhat"))
        assertTrue(base.contains("Dengarkan dulu saat curhat"))
        assertTrue(base.contains("Jujur & anti-menyanjung"))
        assertTrue(base.contains("Jangan memunculkan `[CHOICES:...]` saat Tuan sedang curhat emosional murni"))
        assertFalse(base.contains("Tuan sudah berusaha keras hari ini, jadi wajar kalau lelah."))

        assertTrue(RemPromptBuilder.detectFocusedDomains("Hari ini capek banget, mau curhat bentar").isEmpty())
        assertTrue(
            RemPromptBuilder.FocusDomain.KRONIK in RemPromptBuilder.detectFocusedDomains("Cek jurnal kronik minggu lalu")
        )

        assertFalse(
            RemPromptBuilder.shouldIncludeFinanceRules(
                userMessage = "Hari ini capek banget, mau cerita aja",
                focusedDomains = emptySet(),
                useSelectiveBudget = true,
                activeSkillIds = emptyList(),
                searchContextOverride = null
            )
        )
        assertFalse(RemPromptBuilder.formatClosingModulesRule(false).contains("ATURAN PENTING KEUANGAN"))
        assertTrue(
            RemPromptBuilder.shouldIncludeFinanceRules(
                userMessage = "Cicilan ini aman nggak ya?",
                focusedDomains = emptySet(),
                useSelectiveBudget = true,
                activeSkillIds = emptyList(),
                searchContextOverride = null
            )
        )
        assertTrue(
            RemPromptBuilder.shouldIncludeFinanceRules(
                userMessage = "Lanjut yang tadi",
                focusedDomains = emptySet(),
                useSelectiveBudget = true,
                activeSkillIds = emptyList(),
                searchContextOverride = "### Pencarian [cuci | \"kopi\"]\n..."
            )
        )
        assertTrue(RemPromptBuilder.formatClosingModulesRule(true).contains("ATURAN PENTING KEUANGAN"))
    }
}
