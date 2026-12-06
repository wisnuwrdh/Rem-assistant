package com.ecosystemku.assistant.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCallMapperSkillTest {

    @Test
    fun mapToolCallsMapsManageSkillCreateAndAppendActions() {
        val createCall = LlmToolCallDto(
            id = "call_1",
            function = LlmToolCallFunctionDto(
                name = "manage_skill",
                arguments = """
                    {
                      "action": "create_skill",
                      "slug": "audit-bisnis",
                      "title": "Audit Bisnis",
                      "description": "Analisis margin dan bottleneck.",
                      "triggers": ["audit bisnis", "margin"],
                      "modules": "cuci,ideku",
                      "instructions": "# Audit Bisnis\nCek unit economics.",
                      "ref_filename": "formula.md",
                      "ref_title": "Margin Kotor",
                      "ref_content": "(Omzet - HPP) / Omzet"
                    }
                """.trimIndent()
            )
        )
        val appendCall = LlmToolCallDto(
            id = "call_2",
            function = LlmToolCallFunctionDto(
                name = "manage_skill",
                arguments = """
                    {
                      "action": "replace_reference",
                      "slug": "audit-bisnis",
                      "ref_filename": "benchmark.md",
                      "ref_content": "# Benchmark\nTarget > 30%"
                    }
                """.trimIndent()
            )
        )

        val mapped = ToolCallMapper.mapToolCalls(listOf(createCall, appendCall))
        assertEquals(2, mapped.skillActions.size)

        val first = mapped.skillActions[0] as SseTagParser.SkillChatAction.SaveSkill
        assertEquals("audit-bisnis", first.slug)
        assertEquals(listOf("audit bisnis", "margin"), first.triggers)
        assertEquals(listOf("cuci", "ideku"), first.modules)
        assertEquals("formula.md", first.refFilename)
        assertFalse(first.isUpdate)

        val second = mapped.skillActions[1] as SseTagParser.SkillChatAction.SaveReference
        assertEquals("audit-bisnis", second.slug)
        assertEquals("benchmark.md", second.refFilename)
        assertFalse(second.append)
        assertTrue(second.refContent.contains("Target > 30%"))
    }

    @Test
    fun readOnlyToolsContainOnlySearchArchiveAndReadUrl() {
        val names = RemToolDefinitions.READ_ONLY_TOOLS.map { it.function.name }
        assertEquals(listOf("search_archive", "read_url"), names)
    }
}
