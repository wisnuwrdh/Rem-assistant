package com.ecosystemku.assistant.data.skills

import com.ecosystemku.assistant.data.local.SkillReferenceChunkEntity
import com.ecosystemku.assistant.data.local.SkillReferenceOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillReferenceRetrieverTest {

    @Test
    fun rankChunksSelectsMostRelevantIndonesianChunksAndEnforcesCaps() {
        val chunks = listOf(
            SkillReferenceChunkEntity(
                id = 1,
                skillId = "copywriting",
                fileName = "hooks.md",
                sourceOrigin = SkillReferenceOrigin.INTERNAL,
                sectionTitle = "Hook Formula > Curiosity Gap",
                chunkIndex = 0,
                content = "Gunakan headline pembuka yang memicu rasa ingin tahu tanpa membocorkan solusi utama di kalimat pertama.",
                charCount = 104,
                fileHash = "h1",
                fileModifiedAt = 100L
            ),
            SkillReferenceChunkEntity(
                id = 2,
                skillId = "copywriting",
                fileName = "pricing.md",
                sourceOrigin = SkillReferenceOrigin.INTERNAL,
                sectionTitle = "Strategi Diskon",
                chunkIndex = 0,
                content = "Diskon bertingkat cocok untuk paket bundling akhir bulan agar margin tetap terjaga.",
                charCount = 84,
                fileHash = "h2",
                fileModifiedAt = 100L
            ),
            SkillReferenceChunkEntity(
                id = 3,
                skillId = "copywriting",
                fileName = "cta.md",
                sourceOrigin = SkillReferenceOrigin.INTERNAL,
                sectionTitle = "Call To Action",
                chunkIndex = 0,
                content = "Akhiri halaman penawaran dengan ajakan bertindak satu langkah yang jelas dan minim friksi.",
                charCount = 91,
                fileHash = "h3",
                fileModifiedAt = 100L
            ),
            SkillReferenceChunkEntity(
                id = 4,
                skillId = "copywriting",
                fileName = "story.md",
                sourceOrigin = SkillReferenceOrigin.INTERNAL,
                sectionTitle = "Storytelling Produk",
                chunkIndex = 0,
                content = "Ceritakan transformasi pelanggan sebelum dan sesudah memakai produk secara ringkas.",
                charCount = 85,
                fileHash = "h4",
                fileModifiedAt = 100L
            )
        )

        val ranked = SkillReferenceRetriever.rankChunks(
            query = "tolong buatkan headline pembuka yang bikin penasaran",
            candidates = chunks,
            skillTitles = mapOf("copywriting" to "Copywriting"),
            maxChunks = 2,
            maxTotalChars = 1800
        )

        assertTrue(ranked.isNotEmpty())
        assertTrue(ranked.size <= 2)
        assertEquals("hooks.md", ranked.first().fileName)
        assertEquals("Hook Formula > Curiosity Gap", ranked.first().sectionTitle)
    }

    @Test
    fun rankChunksPrefersInternalShadowOverExternalSafOnSameFileName() {
        val chunks = listOf(
            SkillReferenceChunkEntity(
                id = 10,
                skillId = "copywriting",
                fileName = "hooks.md",
                sourceOrigin = SkillReferenceOrigin.EXTERNAL_SAF,
                sectionTitle = "Hook Lama",
                chunkIndex = 0,
                content = "Versi eksternal lama tentang hook headline.",
                charCount = 43,
                fileHash = "ext1",
                fileModifiedAt = 100L
            ),
            SkillReferenceChunkEntity(
                id = 11,
                skillId = "copywriting",
                fileName = "hooks.md",
                sourceOrigin = SkillReferenceOrigin.INTERNAL,
                sectionTitle = "Hook Baru",
                chunkIndex = 0,
                content = "Versi internal terbaru tentang hook headline yang sudah direvisi.",
                charCount = 65,
                fileHash = "int1",
                fileModifiedAt = 200L
            )
        )

        val ranked = SkillReferenceRetriever.rankChunks(
            query = "hook headline",
            candidates = chunks,
            skillTitles = mapOf("copywriting" to "Copywriting"),
            maxChunks = 3,
            maxTotalChars = 1800
        )

        assertEquals(1, ranked.size)
        assertTrue(ranked.first().content.contains("Versi internal terbaru"))
        assertFalse(ranked.any { it.content.contains("Versi eksternal lama") })
    }

    @Test
    fun rankChunksWithBlankQueryReturnsUpToMaxChunksInFileAndChunkOrder() {
        val chunks = listOf(
            SkillReferenceChunkEntity(
                id = 1,
                skillId = "copywriting",
                fileName = "b-cta.md",
                sourceOrigin = SkillReferenceOrigin.INTERNAL,
                sectionTitle = "CTA",
                chunkIndex = 0,
                content = "Isi CTA.",
                charCount = 8,
                fileHash = "h1",
                fileModifiedAt = 100L
            ),
            SkillReferenceChunkEntity(
                id = 2,
                skillId = "copywriting",
                fileName = "a-hooks.md",
                sourceOrigin = SkillReferenceOrigin.INTERNAL,
                sectionTitle = "Hooks",
                chunkIndex = 1,
                content = "Hook kedua.",
                charCount = 11,
                fileHash = "h2",
                fileModifiedAt = 100L
            ),
            SkillReferenceChunkEntity(
                id = 3,
                skillId = "copywriting",
                fileName = "a-hooks.md",
                sourceOrigin = SkillReferenceOrigin.INTERNAL,
                sectionTitle = "Hooks",
                chunkIndex = 0,
                content = "Hook pertama.",
                charCount = 13,
                fileHash = "h2",
                fileModifiedAt = 100L
            )
        )

        val ranked = SkillReferenceRetriever.rankChunks(
            query = "",
            candidates = chunks,
            skillTitles = mapOf("copywriting" to "Copywriting"),
            maxChunks = 3,
            maxTotalChars = 1800
        )

        assertEquals(3, ranked.size)
        assertEquals("a-hooks.md", ranked[0].fileName)
        assertEquals("Hook pertama.", ranked[0].content)
        assertEquals("Hook kedua.", ranked[1].content)
        assertEquals("b-cta.md", ranked[2].fileName)
    }

    @Test
    fun isListAllQueryDistinguishesCatalogListingFromTargetedLookup() {
        assertTrue(SkillReferenceRetriever.isListAllQuery(""))
        assertTrue(SkillReferenceRetriever.isListAllQuery("all"))
        assertTrue(SkillReferenceRetriever.isListAllQuery("daftar"))
        assertFalse(SkillReferenceRetriever.isListAllQuery("copywriting hook"))
        assertFalse(SkillReferenceRetriever.isListAllQuery("strategi margin"))
    }

    @Test
    fun rankChunksReturnsEmptyWhenUnrelatedQueryHasNoRelevantMatches() {
        val chunks = listOf(
            SkillReferenceChunkEntity(
                id = 1,
                skillId = "copywriting",
                fileName = "hooks.md",
                sourceOrigin = SkillReferenceOrigin.INTERNAL,
                sectionTitle = "Hook Formula",
                chunkIndex = 0,
                content = "Gunakan headline pembuka yang memicu rasa ingin tahu.",
                charCount = 54,
                fileHash = "h1",
                fileModifiedAt = 100L
            )
        )

        val ranked = SkillReferenceRetriever.rankChunks(
            query = "cuaca hari ini hujan deras",
            candidates = chunks,
            skillTitles = mapOf("copywriting" to "Copywriting"),
            maxChunks = 3,
            maxTotalChars = 1800
        )

        assertTrue(ranked.isEmpty())
    }

    @Test
    fun rankChunksMatchesMarketingNegotiationSynonymsAcrossIndonesianAndEnglish() {
        val chunks = listOf(
            SkillReferenceChunkEntity(
                id = 1,
                skillId = "marketing-specialist",
                fileName = "05-negosiasi-pricing.md",
                sourceOrigin = SkillReferenceOrigin.EXTERNAL_SAF,
                sectionTitle = "Negotiation & Pricing > Mengatasi Diskon",
                chunkIndex = 0,
                content = "Gunakan anchoring dan framing sebelum memberi konsesi atau paket bundling.",
                charCount = 74,
                fileHash = "n1",
                fileModifiedAt = 100L
            ),
            SkillReferenceChunkEntity(
                id = 2,
                skillId = "marketing-specialist",
                fileName = "02-funnel.md",
                sourceOrigin = SkillReferenceOrigin.EXTERNAL_SAF,
                sectionTitle = "Awareness & Traffic",
                chunkIndex = 0,
                content = "Tarik prospek baru lewat konten edukasi ringan di bagian atas corong.",
                charCount = 69,
                fileHash = "n2",
                fileModifiedAt = 100L
            )
        )

        val ranked = SkillReferenceRetriever.rankChunks(
            query = "klien nawar harga kemahalan",
            candidates = chunks,
            skillTitles = mapOf("marketing-specialist" to "Marketing Specialist"),
            maxChunks = 2,
            maxTotalChars = 3200
        )

        assertTrue(ranked.isNotEmpty())
        assertEquals("05-negosiasi-pricing.md", ranked.first().fileName)
    }

    @Test
    fun filterByNegativeTriggersBlocksMismatchedSkillsAndKeepsValidOnes() {
        val financial = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_FINANCIAL_ADVISOR,
            title = "CuciMoney Financial Advisor",
            contentHash = "fin-v1",
            rawMarkdown = """
                ---
                name: cucimoney-financial-advisor
                negative_triggers: [stress test, mampu beli]
                ---
                # Financial
            """.trimIndent()
        )
        val stress = com.ecosystemku.assistant.data.local.SkillEntity(
            id = RemSkillSelector.SKILL_STRESS_TEST,
            title = "Future-Self Stress Test",
            contentHash = "str-v1",
            rawMarkdown = """
                ---
                name: future-stress-test
                ---
                # Stress Test
            """.trimIndent()
        )

        val (allowed, blocked) = SkillReferenceRetriever.filterByNegativeTriggers(
            candidates = listOf(financial, stress),
            contextText = "Rem, stress test mampu beli laptop 15 juta gak?"
        )

        assertEquals(listOf(RemSkillSelector.SKILL_STRESS_TEST), allowed.map { it.id })
        assertEquals(listOf(RemSkillSelector.SKILL_FINANCIAL_ADVISOR), blocked.map { it.id })
    }
}
