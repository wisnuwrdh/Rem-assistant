package com.ecosystemku.assistant.data.network

import com.ecosystemku.assistant.domain.stresstest.FutureStressTestEngine
import com.ecosystemku.assistant.domain.stresstest.StressHorizon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StressTestToolMappingTest {

    @Test
    fun parseFinal_extractsStressTagIntoSearchActionsAndStripsFromCleanText() {
        val raw = "Bentar ya Tuan, Rem hitung dulu.\n[STRESS:title=Beli Laptop;book=Personal;spend=12000000;horizon=60]\n[EXPR:thinking]"
        val parsed = SseTagParser.parseFinal(raw)

        assertEquals(1, parsed.searchActions.size)
        val act = parsed.searchActions.first()
        assertEquals("stress_test", act.scope)
        assertFalse(parsed.cleanText.contains("[STRESS:"))

        val scenario = FutureStressTestEngine.parseScenarioQuery(act.query)
        assertEquals("Beli Laptop", scenario.title)
        assertEquals("Personal", scenario.bookNameOrId)
        assertEquals(12_000_000L, scenario.oneTimeSpendRupiah)
        assertEquals(StressHorizon.DAYS_60, scenario.horizon)
    }

    @Test
    fun toolCallMapper_mapsStressTestFunctionIntoRoundTripScenario() {
        val call = LlmToolCallDto(
            id = "call_1",
            function = LlmToolCallFunctionDto(
                name = "stress_test",
                arguments = """{"title":"Side Project","book":"Bisnis","monthly_income":2500000,"projects":1,"hours":8,"content_target":3,"delay_months":1,"horizon":90}"""
            )
        )
        val mapped = ToolCallMapper.mapToolCalls(listOf(call))
        assertEquals(1, mapped.searchActions.size)
        val act = mapped.searchActions.first()
        assertEquals("stress_test", act.scope)

        val scenario = FutureStressTestEngine.parseScenarioQuery(act.query)
        assertEquals("Side Project", scenario.title)
        assertEquals("Bisnis", scenario.bookNameOrId)
        assertEquals(2_500_000L, scenario.monthlyIncomeDeltaRupiah)
        assertEquals(1, scenario.addedActiveProjects)
        assertEquals(8f, scenario.addedWeeklyHours, 0.01f)
        assertEquals(3, scenario.targetWeeklyContent)
        assertEquals(1, scenario.delayStartMonths)
        assertEquals(StressHorizon.DAYS_90, scenario.horizon)
    }

    @Test
    fun toolsForContext_includesStressTestInTemporaryAndNormalModes() {
        val normal = RemToolDefinitions.toolsForContext(isTemporary = false, includeManageSkill = false)
        val temp = RemToolDefinitions.toolsForContext(isTemporary = true, includeManageSkill = false)

        assertTrue(normal.any { it.function.name == "stress_test" })
        assertTrue(temp.any { it.function.name == "stress_test" })
    }
}
