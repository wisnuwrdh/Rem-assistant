package com.ecosystemku.assistant.domain.asisten

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallTurnEndpointHelperTest {

    @Test
    fun extendsWaitOnContinuationTailWordsAndPunctuation() {
        val defaultWait = CallTurnEndpointHelper.computeTurnWaitMs("Besok saya mau meeting jam sembilan")
        assertEquals(CallTurnEndpointHelper.DEFAULT_PAUSE_MS, defaultWait)

        val conjWait = CallTurnEndpointHelper.computeTurnWaitMs("Aku mau cerita soal kerjaan tadi tapi")
        assertTrue(conjWait >= 2000L)

        val commaWait = CallTurnEndpointHelper.computeTurnWaitMs("Tolong cek agenda besok,")
        assertTrue(commaWait >= 2000L)

        val fillerWait = CallTurnEndpointHelper.computeTurnWaitMs("Eh bentar kayaknya")
        assertTrue(fillerWait >= 2000L)
    }

    @Test
    fun usesSnappyWaitOnShortCompleteUtterancesOrQuestions() {
        val questionWait = CallTurnEndpointHelper.computeTurnWaitMs("Jam berapa sekarang?")
        assertEquals(CallTurnEndpointHelper.SHORT_COMPLETE_PAUSE_MS, questionWait)

        val shortCommandWait = CallTurnEndpointHelper.computeTurnWaitMs("Tutup teleponnya")
        assertEquals(CallTurnEndpointHelper.SHORT_COMPLETE_PAUSE_MS, shortCommandWait)
    }

    @Test
    fun appendSegmentJoinsCleanlyAndAvoidsExactSuffixOverlap() {
        assertEquals(
            "Halo Rem tolong",
            CallTurnEndpointHelper.appendSegment("", "Halo Rem tolong")
        )
        assertEquals(
            "Halo Rem tolong matikan musik",
            CallTurnEndpointHelper.appendSegment("Halo Rem tolong", "matikan musik")
        )
        assertEquals(
            "Halo Rem tolong",
            CallTurnEndpointHelper.appendSegment("Halo Rem tolong", "Halo Rem tolong")
        )
    }
}
