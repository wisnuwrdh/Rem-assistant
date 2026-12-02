package com.ecosystemku.assistant.domain.asisten

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallSentenceSplitterTest {

    @Test
    fun `keeps short multi-sentence reply in one smooth tail chunk without period pause`() {
        val splitter = CallSentenceSplitter(minFirstChunkChars = 110, minFollowupChunkChars = 220)

        assertEquals(emptyList<String>(), splitter.appendVisible("Baik, Tuan. "))
        assertEquals(emptyList<String>(), splitter.appendVisible("Baik, Tuan. Rem sudah catat pengingatnya."))
        assertEquals("Baik, Tuan. Rem sudah catat pengingatnya.", splitter.flushTail())
        assertNull(splitter.flushTail())
    }

    @Test
    fun `emits batched first chunk once threshold is reached and groups followup sentences`() {
        val splitter = CallSentenceSplitter(minFirstChunkChars = 50, minFollowupChunkChars = 120)

        val step1 = splitter.appendVisible("Selamat pagi Tuan. ")
        assertEquals(emptyList<String>(), step1)

        val step2 = splitter.appendVisible(
            "Selamat pagi Tuan. Jadwal rapat pertama Tuan hari ini dimulai pukul sembilan pagi. Setelah itu kosong."
        )
        assertEquals(
            listOf("Selamat pagi Tuan. Jadwal rapat pertama Tuan hari ini dimulai pukul sembilan pagi."),
            step2
        )
        assertEquals("Setelah itu kosong.", splitter.flushTail())
    }

    @Test
    fun `ignores decimal dots inside numbers`() {
        val splitter = CallSentenceSplitter(minFirstChunkChars = 20, minFollowupChunkChars = 40)

        val emitted = splitter.appendVisible("Total saldo 12.500 rupiah sudah tercatat. Selesai")
        assertEquals(listOf("Total saldo 12.500 rupiah sudah tercatat."), emitted)
        assertEquals("Selesai", splitter.flushTail())
    }

    @Test
    fun `strips inline sse tags when emitting`() {
        val splitter = CallSentenceSplitter(minFirstChunkChars = 14, minFollowupChunkChars = 30)

        val emitted = splitter.appendVisible("[EXPRESSION:happy] Siap Tuan, jadwal sudah beres. Sampai nanti")
        assertEquals(listOf("Siap Tuan, jadwal sudah beres."), emitted)
        assertEquals("Sampai nanti", splitter.flushTail())
    }
}
