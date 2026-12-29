package com.ecosystemku.assistant.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryNoiseFilterTest {

    @Test
    fun isNoisyFactBlocksTransientBalancesTransactionsAndLinks() {
        assertTrue(
            MemoryNoiseFilter.isNoisyFact(
                "catatan",
                "kondisi_keuangan_hari_ini",
                "Hari ini merasa uangnya aman dengan Dana Cash Rp526.500 dan aset bersih Rp628.029"
            )
        )
        assertTrue(
            MemoryNoiseFilter.isNoisyFact(
                "catatan",
                "status_keuangan_hari_ini",
                "Hari ini merasa uangnya aman (Dana Cash Rp526.500, aset bersih Rp628.029)"
            )
        )
        assertTrue(
            MemoryNoiseFilter.isNoisyFact(
                "catatan",
                "pemasukan_hasil_10rb",
                "Mendapat pemasukan Rp10.000 kategori Hasil ke akun Dana Cash"
            )
        )
        assertTrue(
            MemoryNoiseFilter.isNoisyFact(
                "catatan",
                "link_agent_reach",
                "Menyimpan link GitHub https://github.com/Panniantong/agent-reach di LinkKu dengan judul agent-reach"
            )
        )
    }

    @Test
    fun isNoisyFactPreservesGenuineLongTermPersonalFacts() {
        assertFalse(MemoryNoiseFilter.isNoisyFact("identitas", "nama_panggilan", "Wisnu"))
        assertFalse(MemoryNoiseFilter.isNoisyFact("preferensi", "minuman_kopi", "Suka kopi hitam tanpa gula"))
        assertFalse(MemoryNoiseFilter.isNoisyFact("kebiasaan", "jam_tidur", "Tidur sekitar jam 11 malam dan journaling sebelumnya"))
        assertFalse(MemoryNoiseFilter.isNoisyFact("tujuan", "dana_darurat", "Menjaga patokan tabungan minimal 3x harga barang"))
        assertFalse(MemoryNoiseFilter.isNoisyFact("catatan", "prinsip_belanja", "Menahan pembelian impulsif dan mempertimbangkan ulang di akhir"))
    }

    @Test
    fun isNoisySummaryFiltersRoutineCrudTurnsAndKeepsReflectiveSummaries() {
        assertTrue(
            MemoryNoiseFilter.isNoisySummary(
                "User mengonfirmasi pekerjaan hari ini sudah selesai dan menyapa malam Rem."
            )
        )
        assertTrue(
            MemoryNoiseFilter.isNoisySummary(
                "User menambahkan pemasukan Rp10.000 dan menyatakan kondisi keuangannya hari ini aman."
            )
        )
        assertTrue(
            MemoryNoiseFilter.isNoisySummary(
                "User membatalkan pengeluaran Rp10.000 lalu mencatat pemasukan hasil Rp10.000 ke Dana Cash."
            )
        )
        assertFalse(
            MemoryNoiseFilter.isNoisySummary(
                "Rem memulai Sesi Kenali Aku dengan menanyakan alasan User mempertahankan patokan tabungan 3x harga barang."
            )
        )
    }

    @Test
    fun isNoisyTripleBlocksTransientTransactionsAndUrls() {
        assertTrue(
            MemoryNoiseFilter.isNoisyTriple(
                "Wisnu",
                "Pemasukan Rp10.000",
                "Mencatat pemasukan Rp10.000 ke Dana Cash hari ini"
            )
        )
        assertTrue(
            MemoryNoiseFilter.isNoisyTriple(
                "Wisnu",
                "https://github.com/example",
                "Menyimpan bookmark"
            )
        )
        assertFalse(
            MemoryNoiseFilter.isNoisyTriple(
                "Kehati-hatian finansial",
                "Patokan tabungan 3x harga barang",
                "Menjaga cadangan sebelum membeli barang baru"
            )
        )
    }

    @Test
    fun selectExistingFactsForExtractionIncludesRelevantAndRecentBeforeOlderHighConfidence() {
        val olderHighConf = (1..50).map { i ->
            com.ecosystemku.assistant.data.local.UserMemoryEntity(
                id = i.toLong(),
                category = "identitas",
                factKey = "lama_$i",
                factValue = "Fakta lama nomor $i",
                confidence = 1.0f,
                updatedAt = i * 1000L
            )
        }
        val recentMediumConf = com.ecosystemku.assistant.data.local.UserMemoryEntity(
            id = 51L,
            category = "preferensi",
            factKey = "preferensi_tidak_suka_interogasi",
            factValue = "Merasa risih jika ditanya berulang-ulang dengan gaya seperti interogasi",
            confidence = 0.8f,
            updatedAt = 900_000L
        )
        val relevantOld = com.ecosystemku.assistant.data.local.UserMemoryEntity(
            id = 52L,
            category = "tujuan",
            factKey = "latihan_mirroring",
            factValue = "Sedang mempelajari teknik mirroring untuk negosiasi",
            confidence = 0.7f,
            updatedAt = 100L
        )

        val selected = MemoryClient.selectExistingFactsForExtraction(
            activeMemories = olderHighConf + recentMediumConf + relevantOld,
            queryText = "Apakah orang risih kalau mirroring dipakai seperti interogasi?",
            limit = 40
        )

        assertEquals(40, selected.size)
        assertTrue(selected.any { it.factKey == "preferensi_tidak_suka_interogasi" })
        assertTrue(selected.any { it.factKey == "latihan_mirroring" })
    }

    @Test
    fun findNearDuplicateFactCatchesSynonymousDuplicatesAndRespectsPolarityDigitsAndIdentitas() {
        val existing = listOf(
            com.ecosystemku.assistant.data.local.UserMemoryEntity(
                id = 1L,
                category = "preferensi",
                factKey = "preferensi_tidak_suka_interogasi",
                factValue = "Merasa risih jika ditanya berulang-ulang dengan gaya seperti interogasi"
            ),
            com.ecosystemku.assistant.data.local.UserMemoryEntity(
                id = 2L,
                category = "preferensi",
                factKey = "kopi_favorit",
                factValue = "Suka kopi hitam"
            ),
            com.ecosystemku.assistant.data.local.UserMemoryEntity(
                id = 3L,
                category = "kebiasaan",
                factKey = "jam_tidur",
                factValue = "Ingin tidur jam 10 malam"
            ),
            com.ecosystemku.assistant.data.local.UserMemoryEntity(
                id = 4L,
                category = "identitas",
                factKey = "nama_awal",
                factValue = "Nama lengkap Ahmad Budi"
            )
        )

        // Synonymous duplicate with different key is caught
        val dup = ExtractedFactDto(
            category = "preferensi",
            factKey = "tidak_suka_ditanya_berulang",
            factValue = "Tidak suka ditanya berulang-ulang seperti sedang diinterogasi"
        )
        assertEquals(1L, MemoryClient.findNearDuplicateFact(dup, existing)?.id)

        // Exact same key returns null so upsertByFactKey updates it normally
        val sameKey = dup.copy(factKey = "preferensi_tidak_suka_interogasi")
        org.junit.Assert.assertNull(MemoryClient.findNearDuplicateFact(sameKey, existing))

        // Opposite polarity is never treated as duplicate
        val opposite = ExtractedFactDto(
            category = "preferensi",
            factKey = "benci_kopi",
            factValue = "Tidak suka kopi hitam"
        )
        org.junit.Assert.assertNull(MemoryClient.findNearDuplicateFact(opposite, existing))

        // Different numeric values are treated as updates, not duplicates
        val diffNum = ExtractedFactDto(
            category = "kebiasaan",
            factKey = "tidur_malam",
            factValue = "Ingin tidur jam 11 malam"
        )
        org.junit.Assert.assertNull(MemoryClient.findNearDuplicateFact(diffNum, existing))

        // Identitas facts with different names are never treated as duplicates
        val diffIdentity = ExtractedFactDto(
            category = "identitas",
            factKey = "nama_baru",
            factValue = "Nama lengkap Ahmad Dani"
        )
        org.junit.Assert.assertNull(MemoryClient.findNearDuplicateFact(diffIdentity, existing))
    }

    @Test
    fun isNoisyFactAndTripleRejectMetaphorsFictionHypotheticalsAndJokes() {
        assertTrue(
            MemoryNoiseFilter.isNoisyFact(
                "catatan",
                "kondisi_hidup",
                "Merasa ibarat kapal tanpa nahkoda saat bingung"
            )
        )
        assertTrue(
            MemoryNoiseFilter.isNoisyFact(
                "tujuan",
                "rencana_ceo",
                "Misalnya aku jadi CEO ingin membuat perusahaan kecil"
            )
        )
        assertTrue(
            MemoryNoiseFilter.isNoisyFact(
                "catatan",
                "pindah_mars",
                "Cuma bercanda ingin pindah ke planet lain"
            )
        )
        assertTrue(
            MemoryNoiseFilter.isNoisyTriple(
                "Tokoh di anime",
                "Sikap pantang menyerah",
                "Cerita karakter di anime yang sedang ditonton"
            )
        )

        // Genuine hobbies involving anime/games or comparisons like "seperti interogasi" stay valid
        assertFalse(MemoryNoiseFilter.isNoisyFact("preferensi", "hiburan", "Suka menonton anime slice of life"))
        assertFalse(MemoryNoiseFilter.isNoisyFact("preferensi", "game", "Hobi main game strategi di akhir pekan"))
        assertFalse(
            MemoryNoiseFilter.isNoisyFact(
                "preferensi",
                "gaya_komunikasi",
                "Merasa risih jika ditanya berulang-ulang dengan gaya seperti interogasi"
            )
        )
    }
}
