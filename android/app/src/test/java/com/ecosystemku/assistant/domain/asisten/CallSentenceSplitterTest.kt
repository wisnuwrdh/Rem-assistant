package com.ecosystemku.assistant.domain.asisten

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallSentenceSplitterTest {

    @Test
    fun `keeps short multi-sentence reply in one smooth tail chunk without period pause`() {
        val splitter = CallSentenceSplitter(minFirstChunkChars = 110, minFollowupChunkChars = 220)
        val fullText = "Baik, Tuan. Rem sudah catat pengingatnya."

        assertEquals(emptyList<String>(), splitter.appendVisible("Baik, Tuan. "))
        assertEquals(emptyList<String>(), splitter.appendVisible(fullText))
        assertEquals(fullText, splitter.flushTail(fullText))
        assertNull(splitter.flushTail(fullText))
    }

    @Test
    fun `emits batched first chunk once threshold is reached and flushes remainder`() {
        val splitter = CallSentenceSplitter(minFirstChunkChars = 50, minFollowupChunkChars = 120)

        assertEquals(emptyList<String>(), splitter.appendVisible("Selamat pagi Tuan. "))

        val streamed = "Selamat pagi Tuan. Jadwal rapat pertama Tuan hari ini dimulai pukul sembilan pagi. Setelah itu kosong."
        assertEquals(
            listOf("Selamat pagi Tuan. Jadwal rapat pertama Tuan hari ini dimulai pukul sembilan pagi."),
            splitter.appendVisible(streamed)
        )
        assertEquals("Setelah itu kosong.", splitter.flushTail(streamed))
    }

    @Test
    fun `does not split common abbreviations mid sentence`() {
        val splitter = CallSentenceSplitter(minFirstChunkChars = 10, minFollowupChunkChars = 20)

        val streamed = "Tagihan Rp. 50000 di Jl. Sudirman sudah dicatat. Terima kasih."
        assertEquals(
            listOf("Tagihan Rp. 50000 di Jl. Sudirman sudah dicatat."),
            splitter.appendVisible(streamed)
        )
        assertEquals("Terima kasih.", splitter.flushTail(streamed))
    }

    @Test
    fun `default thresholds emit first complete sentence around 45 chars for fast response`() {
        val splitter = CallSentenceSplitter()
        val first = "Selamat pagi, Tuan. Semoga hari Tuan lancar ya."
        val second = "Ada yang bisa Rem bantu pagi ini?"
        assertEquals(listOf(first), splitter.appendVisible("$first $second"))
        assertEquals(second, splitter.flushTail("$first $second"))
    }

    @Test
    fun `does not re-emit already spoken sentence when markdown asterisks are stripped later`() {
        val splitter = CallSentenceSplitter(minFirstChunkChars = 22, minFollowupChunkChars = 40)

        val chunk1 = "Baik *Tuan, ini catatan pertamanya."
        assertEquals(listOf(chunk1), splitter.appendVisible("$chunk1 Halo"))

        val updatedAfterClosingStar = "Baik Tuan, ini catatan pertamanya. Halo lagi, Tuan."
        assertEquals(emptyList<String>(), splitter.appendVisible(updatedAfterClosingStar))
        assertEquals("Halo lagi, Tuan.", splitter.flushTail(updatedAfterClosingStar))
        assertNull(splitter.flushTail(updatedAfterClosingStar))
    }
}
