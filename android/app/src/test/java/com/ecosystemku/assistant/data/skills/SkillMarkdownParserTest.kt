package com.ecosystemku.assistant.data.skills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillMarkdownParserTest {

    @Test
    fun parseExtractsInlineTriggersAndModulesAndStripsFrontmatter() {
        val raw = """
            ---
            name: Copywriting Jualan
            description: "Bantu menyusun copy landing page & iklan."
            triggers: [copywriting, landing page, "iklan meta"]
            modules: [IdeKu, Kronik]
            ---

            # Copywriting Jualan

            ## Aturan
            Fokus ke pain point pembaca.
        """.trimIndent()

        val parsed = SkillMarkdownParser.parse(raw, fallbackSlug = "copywriting")
        assertTrue(parsed.hasFrontmatter)
        assertEquals("Copywriting Jualan", parsed.name)
        assertEquals("Bantu menyusun copy landing page & iklan.", parsed.description)
        assertEquals(listOf("copywriting", "landing page", "iklan meta"), parsed.triggers)
        assertEquals(listOf("ideku", "kronik"), parsed.modules)
        assertTrue(parsed.body.startsWith("# Copywriting Jualan"))
        assertFalse(parsed.body.contains("triggers:"))
    }

    @Test
    fun parseExtractsMultilineYamlLists() {
        val raw = """
            ---
            name: Audit Bisnis
            description: Evaluasi margin dan bottleneck operasional.
            triggers:
              - audit bisnis
              - "margin tipis"
            modules:
              - cuci
              - ideku
            ---
            # Audit Bisnis
            Gunakan unit economics.
        """.trimIndent()

        val parsed = SkillMarkdownParser.parse(raw)
        assertEquals(listOf("audit bisnis", "margin tipis"), parsed.triggers)
        assertEquals(listOf("cuci", "ideku"), parsed.modules)
    }

    @Test
    fun parseHandlesMarkdownWithoutFrontmatter() {
        val raw = "# Panduan Singkat\nLangsung ke inti."
        val parsed = SkillMarkdownParser.parse(raw, fallbackSlug = "panduan-singkat")
        assertFalse(parsed.hasFrontmatter)
        assertEquals("panduan-singkat", parsed.name)
        assertEquals("", parsed.description)
        assertTrue(parsed.triggers.isEmpty())
        assertTrue(parsed.modules.isEmpty())
        assertEquals(raw, parsed.body)
    }

    @Test
    fun buildRawMarkdownRoundTripsCleanly() {
        val built = SkillMarkdownParser.buildRawMarkdown(
            slug = "strategi-harga",
            title = "Strategi Harga",
            description = "Menentukan harga jual produk.",
            triggers = listOf("pricing", "tentukan harga"),
            modules = listOf("cuci", "ideku"),
            body = "# Strategi Harga\n\nBandingkan margin kotor dan nilai persepsi."
        )
        val reparsed = SkillMarkdownParser.parse(built)
        assertTrue(reparsed.hasFrontmatter)
        assertEquals("Strategi Harga", reparsed.name)
        assertEquals("Menentukan harga jual produk.", reparsed.description)
        assertEquals(listOf("pricing", "tentukan harga"), reparsed.triggers)
        assertEquals(listOf("cuci", "ideku"), reparsed.modules)
        assertTrue(reparsed.body.contains("Bandingkan margin kotor"))
    }

    @Test
    fun slugifyProducesCleanKebabCase() {
        assertEquals("strategi-copywriting-ads", SkillMarkdownParser.slugify("Strategi Copywriting & Ads!"))
        assertEquals("skill", SkillMarkdownParser.slugify("   ---   "))
    }

    @Test
    fun parseAcceptsKeywordsAndSingularTriggerAliases() {
        val raw = """
            ---
            title: Riset Pasar
            keywords: [riset pasar, kompetitor]
            module: ideku
            ---
            # Riset Pasar
            Bandingkan 3 kompetitor.
        """.trimIndent()

        val parsed = SkillMarkdownParser.parse(raw)
        assertEquals("Riset Pasar", parsed.name)
        assertEquals(listOf("riset pasar", "kompetitor"), parsed.triggers)
        assertEquals(listOf("ideku"), parsed.modules)
    }

    @Test
    fun parseAndBuildRoundTripNegativeTriggers() {
        val raw = """
            ---
            name: Strategi Konten
            description: Optimasi artikel blog.
            triggers: [konten, artikel]
            negative_triggers: [berita politik, "gosip artis"]
            modules: [ideku]
            ---
            # Strategi Konten
            Fokus evergreen.
        """.trimIndent()

        val parsed = SkillMarkdownParser.parse(raw)
        assertEquals(listOf("berita politik", "gosip artis"), parsed.negativeTriggers)

        val rebuilt = SkillMarkdownParser.buildRawMarkdown(
            slug = "strategi-konten",
            title = parsed.name,
            description = parsed.description,
            triggers = parsed.triggers,
            modules = parsed.modules,
            body = parsed.body,
            negativeTriggers = parsed.negativeTriggers
        )
        val reparsed = SkillMarkdownParser.parse(rebuilt)
        assertEquals(listOf("berita politik", "gosip artis"), reparsed.negativeTriggers)
    }
}
