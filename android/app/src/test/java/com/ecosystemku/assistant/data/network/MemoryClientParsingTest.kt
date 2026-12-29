package com.ecosystemku.assistant.data.network

import com.ecosystemku.assistant.data.local.UserMemoryEntity
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryClientParsingTest {

    private val client = MemoryClient(OkHttpClient())

    @Test
    fun parseProfileSectionsHandlesOrphanClosingThinkTagAndAlternateFieldNames() {
        val raw = """
            Sedang merangkum fakta tentang pengguna...
            </think>
            ```json
            {
              "data": {
                "sections": [
                  {"judul": "Gambaran Umum", "content": "Kamu sedang membangun aplikasi Android bernama Rem Assistant."},
                  {"heading": "Kebiasaan", "isi": "Kamu rutin menulis insight bisnis dan menjaga jadwal harian."}
                ]
              }
            }
            ```
        """.trimIndent()

        val sections = client.parseProfileSections(raw)
        assertNotNull(sections)
        assertEquals(2, sections!!.size)
        assertEquals("Gambaran Umum", sections[0].title)
        assertEquals("Kamu sedang membangun aplikasi Android bernama Rem Assistant.", sections[0].body)
        assertEquals("Kebiasaan", sections[1].title)
        assertEquals("Kamu rutin menulis insight bisnis dan menjaga jadwal harian.", sections[1].body)
    }

    @Test
    fun parseProfileSectionsRecoversAllCompleteSectionsFromTruncatedJson() {
        val truncated = """
            {"sections":[
              {"title":"Gambaran Umum","body":"Kamu adalah kreator dan developer yang fokus pada produktivitas."},
              {"title":"Tujuan","body":"Kamu ingin membangun asisten pribadi yang menjaga data tetap lokal."},
              {"title":"Kebiasaan","body":"Kamu rutin mengevaluasi jadwal dan habit setiap malam."},
              {"title":"Catatan","body":"Kamu sedang merapikan proyek yang terpotong di tengah
        """.trimIndent()

        val sections = client.parseProfileSections(truncated)
        assertNotNull(sections)
        assertEquals(3, sections!!.size)
        assertEquals("Gambaran Umum", sections[0].title)
        assertEquals("Tujuan", sections[1].title)
        assertEquals("Kebiasaan", sections[2].title)
    }

    @Test
    fun parseProfileSectionsAcceptsSingleObjectOrMarkdownHeadingFallback() {
        val singleObj = """{"title":"Fokus Utama","text":"Kamu memprioritaskan konsistensi habit harian."}"""
        val singleParsed = client.parseProfileSections(singleObj)
        assertEquals(1, singleParsed?.size)
        assertEquals("Fokus Utama", singleParsed?.first()?.title)

        val markdown = """
            ## Gambaran Umum
            Kamu adalah pengembang aplikasi Android yang fokus pada sistem produktivitas lokal.

            ## Tujuan Jangka Panjang
            Kamu membangun ekosistem asisten pribadi yang ringan dan tetap aman secara lokal.
        """.trimIndent()
        val mdParsed = client.parseProfileSections(markdown)
        assertNotNull(mdParsed)
        assertEquals(2, mdParsed!!.size)
        assertEquals("Gambaran Umum", mdParsed[0].title)
        assertEquals("Tujuan Jangka Panjang", mdParsed[1].title)
    }

    @Test
    fun parseProfileSectionsRejectsPlainErrorOrRefusalText() {
        assertNull(client.parseProfileSections("Maaf, saya tidak dapat memproses permintaan ini."))
        assertNull(client.parseProfileSections(""))
    }

    @Test
    fun synthesizeProfileSummaryRetriesTruncatedAndRefusesDoubleTruncatedOutput() = runBlocking {
        val sampleMemories = listOf(
            UserMemoryEntity(
                id = 1L,
                category = "identitas",
                factKey = "peran",
                factValue = "Pengembang aplikasi Android"
            )
        )

        val seenMaxTokens = mutableListOf<Int>()
        val recovered = client.synthesizeProfileSummaryWith(sampleMemories, emptyList()) { _, _, maxTok ->
            seenMaxTokens.add(maxTok)
            if (seenMaxTokens.size == 1) {
                Result.success(
                    CompletionPayload(
                        content = """{"sections":[{"title":"Gambaran Umum","body":"Kamu pengembang."},{"title":"Tujuan","body":"terpotong""",
                        finishReason = "length"
                    )
                )
            } else {
                Result.success(
                    CompletionPayload(
                        content = """{"sections":[{"title":"Gambaran Umum","body":"Kamu pengembang Android."},{"title":"Tujuan","body":"Kamu fokus membangun Rem secara lokal."}]}""",
                        finishReason = "stop"
                    )
                )
            }
        }
        assertTrue(recovered.isSuccess)
        assertEquals(listOf(2800, 4096), seenMaxTokens)
        assertEquals(2, recovered.getOrThrow().sections.size)

        val stillTruncated = client.synthesizeProfileSummaryWith(sampleMemories, emptyList()) { _, _, _ ->
            Result.success(
                CompletionPayload(
                    content = """{"sections":[{"title":"Gambaran Umum","body":"Kamu pengembang Android."}]}""",
                    finishReason = "length"
                )
            )
        }
        assertTrue(stillTruncated.isFailure)
    }

    @Test
    fun shouldSkipAutoProfileRefreshRespectsManualFlagAndCooldown() {
        val now = 100_000L
        val section = listOf(MemoryProfileSectionDto(title = "Gambaran Umum", body = "Ringkasan awal."))

        assertTrue(
            MemoryClient.shouldSkipAutoProfileRefresh(
                MemoryProfileData(sections = section, updatedAt = 0L, manuallyEdited = true),
                nowMs = now
            )
        )
        assertTrue(
            MemoryClient.shouldSkipAutoProfileRefresh(
                MemoryProfileData(sections = section, updatedAt = now - 10_000L, manuallyEdited = false),
                nowMs = now
            )
        )
        assertFalse(
            MemoryClient.shouldSkipAutoProfileRefresh(
                MemoryProfileData(sections = section, updatedAt = now - 45_000L, manuallyEdited = false),
                nowMs = now
            )
        )
        assertFalse(
            MemoryClient.shouldSkipAutoProfileRefresh(
                MemoryProfileData(sections = emptyList(), updatedAt = now, manuallyEdited = false),
                nowMs = now
            )
        )
    }

    @Test
    fun selectMemoriesForProfileKeepsNewestFactsWhenExceedingLimit() {
        assertEquals(1200, MemoryClient.MAX_PROFILE_SECTION_BODY_CHARS)
        val ascending = (1..75).map { idx ->
            UserMemoryEntity(
                id = idx.toLong(),
                category = "catatan",
                factKey = "fakta_$idx",
                factValue = "Nilai $idx",
                confidence = 0.8f,
                updatedAt = idx * 1000L
            )
        }
        val selected = MemoryClient.selectMemoriesForProfile(ascending, limit = 60)
        assertEquals(60, selected.size)
        assertEquals("fakta_75", selected.first().factKey)
        assertEquals("fakta_16", selected.last().factKey)
        assertTrue(selected.none { it.factKey == "fakta_1" })
    }

    @Test
    fun shouldSkipExtractionSkipsTrivialTurnsAndKeepsRealPersonalMessages() {
        assertTrue(MemoryClient.shouldSkipExtraction(listOf("Pagi Rem")))
        assertTrue(MemoryClient.shouldSkipExtraction(listOf("oke siap", "makasih ya")))
        assertTrue(MemoryClient.shouldSkipExtraction(listOf("wkwk")))
        assertTrue(MemoryClient.shouldSkipExtraction(listOf("https://example.com/artikel")))
        assertTrue(MemoryClient.shouldSkipExtraction(listOf("capek banget")))

        assertFalse(MemoryClient.shouldSkipExtraction(listOf("Pagi Rem"), isKenaliSession = true))
        assertFalse(MemoryClient.shouldSkipExtraction(listOf("Namaku Wisnu")))
        assertFalse(MemoryClient.shouldSkipExtraction(listOf("Aku rutin tidur jam 11 malam sekarang")))
        assertFalse(MemoryClient.shouldSkipExtraction(listOf("ok", "hobi baru aku lari pagi")))
    }

    @Test
    fun parseAndFilterExtractionEnforcesConfidenceThresholdAndGroundedEvidence() {
        val rawJson = """
            {
              "facts": [
                {
                  "category": "preferensi",
                  "factKey": "kopi_pagi",
                  "factValue": "Suka kopi hitam tanpa gula setiap pagi",
                  "confidence": 0.82,
                  "evidence": "aku suka kopi hitam tanpa gula tiap pagi"
                },
                {
                  "category": "tujuan",
                  "factKey": "tebakan_lemah",
                  "factValue": "Ingin pindah kota tahun depan",
                  "confidence": 0.55,
                  "evidence": "aku suka kopi hitam tanpa gula tiap pagi"
                },
                {
                  "category": "catatan",
                  "factKey": "bukti_metafora",
                  "factValue": "Merasa sering tertekan saat bekerja",
                  "confidence": 0.90,
                  "evidence": "ibarat tenggelam di tugas"
                },
                {
                  "category": "catatan",
                  "factKey": "bukti_halusinasi",
                  "factValue": "Punya anjing di rumah",
                  "confidence": 0.90,
                  "evidence": "aku pelihara anjing di rumah"
                },
                {
                  "category": "identitas",
                  "factKey": "tanpa_bukti_sedang",
                  "factValue": "Bekerja di bank",
                  "confidence": 0.78
                },
                {
                  "category": "identitas",
                  "factKey": "nama_user",
                  "factValue": "Wisnu",
                  "confidence": 0.92
                }
              ],
              "deleteKeys": [],
              "summary": null,
              "triples": [
                {
                  "fromType": "POLA_PIKIR",
                  "fromLabel": "Ketenangan",
                  "relation": "MENDUKUNG",
                  "toType": "KEBIASAAN",
                  "toLabel": "Kopi pagi tanpa gula",
                  "evidence": "rutin minum kopi hitam tanpa gula",
                  "confidence": 0.80
                },
                {
                  "fromType": "SELF",
                  "fromLabel": "Wisnu",
                  "relation": "TERKAIT",
                  "toType": "KONTEKS",
                  "toLabel": "Tebakan lemah",
                  "evidence": "mungkin saja",
                  "confidence": 0.50
                }
              ]
            }
        """.trimIndent()

        val parsed = client.parseAndFilterExtraction(
            rawContent = rawJson,
            newUserText = "Namaku Wisnu. Aku suka kopi hitam tanpa gula tiap pagi, rasanya tenang. Kadang kerjaan ibarat tenggelam di tugas."
        )
        assertNotNull(parsed)
        assertEquals(listOf("kopi_pagi", "nama_user"), parsed!!.facts.map { it.factKey })
        assertEquals(1, parsed.triples.size)
        assertEquals("Kopi pagi tanpa gula", parsed.triples.first().toLabel)
    }

    @Test
    fun shouldAcceptAutoProfileUpdateProtectsManualAndShrunkProfiles() {
        val richProfile = MemoryProfileData(
            sections = listOf(
                MemoryProfileSectionDto("Gambaran Umum", "A".repeat(120)),
                MemoryProfileSectionDto("Tujuan", "B".repeat(120)),
                MemoryProfileSectionDto("Kebiasaan", "C".repeat(120))
            ),
            updatedAt = 1L,
            manuallyEdited = false
        )
        val tinyProfile = MemoryProfileData(
            sections = listOf(MemoryProfileSectionDto("Gambaran Umum", "Ringkas banget.")),
            updatedAt = 2L
        )
        val updatedRich = MemoryProfileData(
            sections = listOf(
                MemoryProfileSectionDto("Gambaran Umum", "A".repeat(110)),
                MemoryProfileSectionDto("Tujuan", "B".repeat(110)),
                MemoryProfileSectionDto("Jejak Perjalanan", "C".repeat(110))
            ),
            updatedAt = 2L
        )

        assertFalse(MemoryClient.shouldAcceptAutoProfileUpdate(richProfile, MemoryProfileData(), force = false))
        assertFalse(MemoryClient.shouldAcceptAutoProfileUpdate(richProfile, tinyProfile, force = false))
        assertTrue(MemoryClient.shouldAcceptAutoProfileUpdate(richProfile, tinyProfile, force = true))
        assertFalse(
            MemoryClient.shouldAcceptAutoProfileUpdate(
                richProfile.copy(manuallyEdited = true),
                updatedRich,
                force = false
            )
        )
        assertTrue(MemoryClient.shouldAcceptAutoProfileUpdate(richProfile, updatedRich, force = false))
    }

    @Test
    fun synthesizeProfileSummaryWithIncludesExistingProfileForIncrementalUpdates() = runBlocking {
        val existing = MemoryProfileData(
            sections = listOf(
                MemoryProfileSectionDto(
                    "Jejak Perjalanan",
                    "Tahun lalu kamu sempat kewalahan saat merintis proyek pertama namun akhirnya tetap konsisten."
                )
            ),
            updatedAt = 100L
        )
        val memories = listOf(
            UserMemoryEntity(id = 1L, category = "tujuan", factKey = "target_baru", factValue = "Merilis versi stabil bulan depan")
        )
        var capturedUserPayload = ""
        val result = client.synthesizeProfileSummaryWith(memories, emptyList(), existingProfile = existing) { msgs, _, _ ->
            capturedUserPayload = msgs.last().content
            Result.success(
                CompletionPayload(
                    content = """{"sections":[{"title":"Jejak Perjalanan","body":"Kamu sempat kewalahan di proyek pertama, lalu bangkit hingga menargetkan versi stabil bulan depan."}]}""",
                    finishReason = "stop"
                )
            )
        }
        assertTrue(result.isSuccess)
        assertTrue(capturedUserPayload.contains("Ringkasan Memori sebelumnya"))
        assertTrue(capturedUserPayload.contains("merintis proyek pertama"))
        assertEquals("Jejak Perjalanan", result.getOrThrow().sections.first().title)
    }
}
