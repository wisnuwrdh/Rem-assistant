package com.ecosystemku.assistant.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IndonesianQueryExpanderTest {

    @Test
    fun stemIndonesianStripsCommonAffixesWithoutOverstemmingShortWords() {
        assertEquals("uang", IndonesianQueryExpander.stemIndonesian("keuangan"))
        assertEquals("catat", IndonesianQueryExpander.stemIndonesian("catatan"))
        assertEquals("kopi", IndonesianQueryExpander.stemIndonesian("kopi"))
    }

    @Test
    fun buildFts4MatchQueryQuotesTokensAndRemovesUnsafeOperators() {
        val query = IndonesianQueryExpander.buildFts4MatchQuery("makan: siang* \"kopi\" OR begadang!")
        assertTrue(query.contains("makan*"))
        assertTrue(query.contains("kopi*"))
        assertTrue(query.contains("begadang*"))
        assertTrue(query.contains(" OR "))
        assertFalse(query.contains("!"))
        assertFalse(query.contains(":"))
        assertFalse(query.contains("\""))
    }

    @Test
    fun buildFts4MatchQueryReturnsEmptyWhenOnlyStopwordsOrPunctuation() {
        assertEquals("", IndonesianQueryExpander.buildFts4MatchQuery("yang dan untuk ???"))
    }

    @Test
    fun expandTokensIncludesSynonymsAcrossIndonesianTerms() {
        val expanded = IndonesianQueryExpander.expandTokens("pengeluaran boros bulan ini")
        assertTrue(expanded.contains("keluar"))
        assertTrue(expanded.contains("pengeluaran"))

        val semantic = IndonesianQueryExpander.semanticTokens("stres pekerjaan menumpuk")
        assertTrue(semantic.contains("stres"))
        assertTrue(semantic.contains("kerja"))
    }

    @Test
    fun characterTrigramDiceDetectsMinorTyposAndRejectsUnrelatedText() {
        val typoScore = IndonesianQueryExpander.characterTrigramDice("kopi susu", "kopi ssuu")
        val unrelatedScore = IndonesianQueryExpander.characterTrigramDice("kopi susu", "olahraga lari")
        assertTrue(typoScore > 0.45f)
        assertTrue(unrelatedScore < 0.15f)
    }

    @Test
    fun positioningDoesNotCollideWithEverydayUntungSynonym() {
        val untungCanon = IndonesianQueryExpander.canonicalizeToken("untung")
        val positioningCanon = IndonesianQueryExpander.canonicalizeToken("positioning")
        assertFalse(untungCanon == positioningCanon)
    }
}
