package com.ecosystemku.assistant.domain.asisten

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallSentenceSplitterTest {

    @Test
    fun emitsCompleteSentencesIncrementallyAndFlushesTail() {
        val splitter = CallSentenceSplitter(minChunkChars = 14)

        assertTrue(splitter.appendVisible("Halo Tuan").isEmpty())
        assertTrue(splitter.appendVisible("Halo Tuan, saldo").isEmpty())

        val firstBatch = splitter.appendVisible("Halo Tuan, saldo BCA aman. Hari ini")
        assertEquals(listOf("Halo Tuan, saldo BCA aman."), firstBatch)

        val secondBatch = splitter.appendVisible(
            "Halo Tuan, saldo BCA aman. Hari ini belum ada pengeluaran! Mau cek apa lagi?"
        )
        assertEquals(listOf("Hari ini belum ada pengeluaran!"), secondBatch)

        val tail = splitter.flushTail(
            "Halo Tuan, saldo BCA aman. Hari ini belum ada pengeluaran! Mau cek apa lagi?"
        )
        assertEquals("Mau cek apa lagi?", tail)
    }

    @Test
    fun doesNotSplitOnRupiahThousandsDecimalsOrUrls() {
        val splitter = CallSentenceSplitter(minChunkChars = 14)

        val step1 = splitter.appendVisible("Total jajan hari ini Rp 25.000 di ")
        assertTrue(step1.isEmpty())

        val step2 = splitter.appendVisible("Total jajan hari ini Rp 25.000 di example.com ya. ")
        assertEquals(listOf("Total jajan hari ini Rp 25.000 di example.com ya."), step2)

        assertNull(splitter.flushTail("Total jajan hari ini Rp 25.000 di example.com ya."))
    }

    @Test
    fun mergesShortFragmentsUntilMinLengthAndResetsCleanly() {
        val splitter = CallSentenceSplitter(minChunkChars = 14)

        assertTrue(splitter.appendVisible("Oh! ").isEmpty())
        val emitted = splitter.appendVisible("Oh! Baik Tuan, sudah Rem catat. ")
        assertEquals(listOf("Oh! Baik Tuan, sudah Rem catat."), emitted)

        splitter.reset()
        val afterReset = splitter.flushTail("Siap, Tuan.")
        assertEquals("Siap, Tuan.", afterReset)
    }
}
