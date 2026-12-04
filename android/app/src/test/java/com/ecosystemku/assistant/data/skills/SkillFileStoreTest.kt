package com.ecosystemku.assistant.data.skills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SkillFileStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writeReadAndListSkillAndReferencesSanitizesPaths() {
        val store = SkillFileStore(tempFolder.newFolder("skills"))
        val slug = store.writeSkillMarkdown("Copywriting!", "# Copywriting\nBody")
        assertEquals("copywriting", slug)

        val refName = store.writeReferenceFile(slug, "../hooks/curiosity-gap", "## Curiosity\nIsi hook")
        assertEquals("curiosity-gap.md", refName)

        assertEquals("# Copywriting\nBody", store.readSkillMarkdown(slug))
        assertEquals("## Curiosity\nIsi hook", store.readReferenceFile(slug, refName))
        assertEquals(listOf("copywriting"), store.listSkillSlugs())
        assertEquals(listOf("curiosity-gap.md"), store.listReferenceFiles(slug))
    }

    @Test
    fun deleteReferenceAndSkillDirectoryRemovesFilesCleanly() {
        val store = SkillFileStore(tempFolder.newFolder("skills"))
        store.writeSkillMarkdown("audit", "# Audit")
        store.writeReferenceFile("audit", "rumus.md", "## Margin")

        assertTrue(store.deleteReferenceFile("audit", "rumus.md"))
        assertNull(store.readReferenceFile("audit", "rumus.md"))
        assertTrue(store.listReferenceFiles("audit").isEmpty())

        assertTrue(store.deleteSkillDir("audit"))
        assertFalse(store.listSkillSlugs().contains("audit"))
    }

    @Test
    fun sha256ProducesConsistentHexDigest() {
        val a = SkillFileStore.sha256("halo dunia")
        val b = SkillFileStore.sha256("halo dunia")
        assertEquals(64, a.length)
        assertEquals(a, b)
    }
}
