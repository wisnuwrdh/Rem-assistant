package com.ecosystemku.assistant.data.backup

import com.ecosystemku.assistant.data.skills.SkillFileStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EcosystemSkillBackupTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun packAndUnpackSkillFilesRoundTripsSkillsAndReferencesAndIgnoresUnsafePaths() {
        val srcStore = SkillFileStore(tempFolder.newFolder("src_skills"))
        srcStore.writeSkillMarkdown("copywriting", "---\nname: Copywriting\n---\n\n# Copy")
        srcStore.writeReferenceFile("copywriting", "hooks.md", "## Curiosity\nIsi hook")
        // External skill with internal-only reference addition (no SKILL.md on internal disk)
        srcStore.writeReferenceFile("ext-notes", "tambahan.md", "## Tambahan\nCatatan Rem")

        val packed = SkillBackupCodec.packSkillFiles(srcStore)
        assertTrue(packed.containsKey("assistant/skills/copywriting/SKILL.md"))
        assertTrue(packed.containsKey("assistant/skills/copywriting/references/hooks.md"))
        assertTrue(packed.containsKey("assistant/skills/ext-notes/references/tambahan.md"))

        val dstStore = SkillFileStore(tempFolder.newFolder("dst_skills"))
        val unsafeAndValid = packed + mapOf(
            "assistant/skills/../../evil/SKILL.md" to "bad".toByteArray(),
            "assistant/skills/copywriting/references/../../escape.md" to "bad".toByteArray()
        )
        val restoredCount = SkillBackupCodec.unpackSkillFiles(unsafeAndValid, dstStore, replaceAll = true)
        assertEquals(3, restoredCount)
        assertEquals("---\nname: Copywriting\n---\n\n# Copy", dstStore.readSkillMarkdown("copywriting"))
        assertEquals("## Curiosity\nIsi hook", dstStore.readReferenceFile("copywriting", "hooks.md"))
        assertEquals("## Tambahan\nCatatan Rem", dstStore.readReferenceFile("ext-notes", "tambahan.md"))
    }

    @Test
    fun encodeAndDecodeSkillsMetaPreservesEnabledStates() {
        val meta = SkillsBackupMetaDto(
            enabledBySkillId = mapOf(
                "cucimoney-financial-advisor" to false,
                "copywriting" to true
            )
        )
        val raw = SkillBackupCodec.encodeMeta(meta)
        val decoded = SkillBackupCodec.decodeMeta(raw)
        assertEquals(false, decoded?.enabledBySkillId?.get("cucimoney-financial-advisor"))
        assertEquals(true, decoded?.enabledBySkillId?.get("copywriting"))
    }
}
