package com.ecosystemku.assistant.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemFlowParserTest {

    @Test
    fun parseHandlesVerticalFlowWithSubtitlesAndBidirectionalArrow() {
        val raw = """
            Mikrofon EYRA | Menangkap suara pemilik
            -> Speech-to-Text API | Suara menjadi teks
            <-> LLM API | Memahami dan membuat jawaban
            Speaker EYRA
        """.trimIndent()

        val diagram = RemFlowParser.parse(raw)
        assertNotNull(diagram)
        assertEquals(4, diagram!!.steps.size)
        assertNull(diagram.steps[0].arrowFromPrev)
        assertEquals("Mikrofon EYRA", diagram.steps[0].nodes[0].title)
        assertEquals("Menangkap suara pemilik", diagram.steps[0].nodes[0].subtitle)
        assertEquals(RemFlowArrow.DOWN, diagram.steps[1].arrowFromPrev)
        assertEquals(RemFlowArrow.BOTH, diagram.steps[2].arrowFromPrev)
        assertEquals(RemFlowArrow.DOWN, diagram.steps[3].arrowFromPrev)
        assertNull(diagram.steps[3].nodes[0].subtitle)
    }

    @Test
    fun parseHandlesParallelBracketRowsAndStandaloneArrows() {
        val raw = """
            AI Computer | Raspberry Pi
            <->
            Flight Controller | Stabilitas & navigasi
            -> [Kamera; Sensor | IMU; Motor]
        """.trimIndent()

        val diagram = RemFlowParser.parse(raw)
        assertNotNull(diagram)
        assertEquals(3, diagram!!.steps.size)
        assertEquals(RemFlowArrow.BOTH, diagram.steps[1].arrowFromPrev)
        assertEquals(3, diagram.steps[2].nodes.size)
        assertEquals("Kamera", diagram.steps[2].nodes[0].title)
        assertEquals("Sensor", diagram.steps[2].nodes[1].title)
        assertEquals("IMU", diagram.steps[2].nodes[1].subtitle)
        assertEquals("Motor", diagram.steps[2].nodes[2].title)
    }

    @Test
    fun parseSupportsSingleLineChainAndRejectsBlankInput() {
        val chain = RemFlowParser.parse("Input -> Proses <-> Output")
        assertNotNull(chain)
        assertEquals(3, chain!!.steps.size)
        assertEquals(RemFlowArrow.DOWN, chain.steps[1].arrowFromPrev)
        assertEquals(RemFlowArrow.BOTH, chain.steps[2].arrowFromPrev)

        assertNull(RemFlowParser.parse("   \n -> \n  "))
        assertTrue(RemFlowParser.isFlowLanguage("flow"))
        assertTrue(RemFlowParser.isFlowLanguage("DIAGRAM"))
    }
}
