package com.ecosystemku.assistant.domain.asisten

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
}
