package com.ecosystemku.assistant.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SseTagParserSkillTest {

    @Test
    fun visibleTextDuringStreamHidesIncompleteAndCompleteSkillSaveBlocksWithNestedBrackets() {
        val streamingPartial = """
            Baik Tuan, Rem buatkan skill copywriting ya.
            [SKILL_SAVE]{"action":"create_skill","title":"Copywriting","instructions":"Lihat [contoh](https://a.com) dan [CHOICES]
        """.trimIndent()
        val partialVisible = SseTagParser.visibleTextDuringStream(streamingPartial)
        assertEquals("Baik Tuan, Rem buatkan skill copywriting ya.", partialVisible.trim())
        assertFalse(partialVisible.contains("SKILL_SAVE"))
        assertFalse(partialVisible.contains("create_skill"))

        val complete = """
            Skill Copywriting sudah Rem simpan ya, Tuan.
            [SKILL_SAVE]{"action":"create_skill","slug":"copywriting","title":"Copywriting","triggers":["copywriting","iklan"],"modules":["ideku"],"instructions":"# Copywriting\n\n- Gunakan [formula](https://contoh.id)"}[/SKILL_SAVE]
            [EXPR:smile]
        """.trimIndent()
        val parsed = SseTagParser.parseFinal(complete)
        assertEquals("Skill Copywriting sudah Rem simpan ya, Tuan.", parsed.cleanText)
        assertEquals("smile", parsed.expression)
        assertTrue(parsed.hasAnyWriteAction())
        assertEquals(1, parsed.skillActions.size)
        val act = parsed.skillActions.first() as SseTagParser.SkillChatAction.SaveSkill
        assertEquals("copywriting", act.slug)
        assertEquals("Copywriting", act.title)
        assertEquals(listOf("copywriting", "iklan"), act.triggers)
        assertEquals(listOf("ideku"), act.modules)
        assertTrue(act.instructions.contains("[formula](https://contoh.id)"))
    }

    @Test
    fun parseFinalParsesAppendReferenceBlock() {
        val raw = """
            Sudah Rem tambahkan ke referensi Copywriting.
            [SKILL_SAVE]{"action":"append_reference","slug":"copywriting","ref_filename":"hooks.md","ref_title":"Curiosity Gap","ref_content":"Mulai dengan pertanyaan terbuka."}[/SKILL_SAVE]
            [EXPR:proud]
        """.trimIndent()

        val parsed = SseTagParser.parseFinal(raw)
        assertEquals(1, parsed.skillActions.size)
        val refAct = parsed.skillActions.first() as SseTagParser.SkillChatAction.SaveReference
        assertEquals("copywriting", refAct.slug)
        assertEquals("hooks.md", refAct.refFilename)
        assertEquals("Curiosity Gap", refAct.refTitle)
        assertEquals("Mulai dengan pertanyaan terbuka.", refAct.refContent)
        assertTrue(refAct.append)
    }
}
