package com.ecosystemku.assistant.data.network

import com.ecosystemku.assistant.data.local.UserMemoryEntity
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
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
    fun parseProfileSectionsRecoversCompleteSectionsFromTruncatedJson() {
        val truncated = """
            {"sections":[{"title":"Gambaran Umum","body":"Kamu adalah kreator dan developer yang fokus pada produktivitas."},{"title":"Tujuan","body":"Kamu ingin menabung sebelum membeli barang
        """.trimIndent()

        val sections = client.parseProfileSections(truncated)
        assertNotNull(sections)
        assertEquals(1, sections!!.size)
        assertEquals("Gambaran Umum", sections[0].title)
        assertTrue(sections[0].body.contains("kreator dan developer"))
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
}
