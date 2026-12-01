package com.ecosystemku.assistant.data.search

import org.junit.Assert.assertTrue
import org.junit.Test

class HybridSearchScorerTest {

    @Test
    fun exactTitleMatchOutranksBodyOnlyMatch() {
        val now = 1_750_000_000_000L
        val titleHit = HybridSearchScorer.scoreDocument(
            rawQuery = "keyboard mekanikal",
            title = "Wishlist Keyboard Mekanikal",
            body = "Target beli akhir tahun",
            timestampMs = now,
            nowMs = now
        )
        val bodyHit = HybridSearchScorer.scoreDocument(
            rawQuery = "keyboard mekanikal",
            title = "Catatan Belanja Bulanan",
            body = "Pernah kepikiran beli keyboard mekanikal tapi ditunda dulu",
            timestampMs = now,
            nowMs = now
        )
        assertTrue(titleHit > bodyHit)
    }

    @Test
    fun synonymCanonicalizationMatchesCrossTermQueries() {
        val now = 1_750_000_000_000L
        val synonymScore = HybridSearchScorer.scoreDocument(
            rawQuery = "duit cepat habis",
            title = "Audit Pengeluaran & Anggaran",
            body = "Keuangan bulan ini agak boros untuk jajan kopi",
            timestampMs = now,
            nowMs = now
        )
        val unrelatedScore = HybridSearchScorer.scoreDocument(
            rawQuery = "duit cepat habis",
            title = "Jadwal Lari Pagi",
            body = "Olahraga rutin sebelum sarapan",
            timestampMs = now,
            nowMs = now
        )
        assertTrue(synonymScore > unrelatedScore + 1.0f)
    }

    @Test
    fun fresherDocumentScoresHigherOnSameTextMatch() {
        val now = 1_750_000_000_000L
        val sixtyDaysAgo = now - 60L * 86_400_000L
        val freshScore = HybridSearchScorer.scoreDocument(
            rawQuery = "refleksi tidur",
            title = "Refleksi Tidur Malam",
            body = "Mulai konsisten tidur jam sepuluh",
            timestampMs = now,
            nowMs = now
        )
        val olderScore = HybridSearchScorer.scoreDocument(
            rawQuery = "refleksi tidur",
            title = "Refleksi Tidur Malam",
            body = "Mulai konsisten tidur jam sepuluh",
            timestampMs = sixtyDaysAgo,
            nowMs = now
        )
        assertTrue(freshScore > olderScore)
    }
}
