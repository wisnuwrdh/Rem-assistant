package com.ecosystemku.assistant.data.backup

import com.ecosystemku.assistant.live2d.CostumeBaseAssetsProvider
import com.ecosystemku.assistant.live2d.CostumeStore
import com.ecosystemku.assistant.live2d.CustomCostumeRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class EcosystemCostumeBackupTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val provider = object : CostumeBaseAssetsProvider {
        override fun readTemplateModel3Json(): String = """
            { "Version": 3, "FileReferences": { "Moc": "Character.moc3", "Textures": [], "Motions": {} }, "Groups": [] }
        """.trimIndent()

        override fun readBaseAssetBytes(baseName: String, relativePath: String): ByteArray? = null
    }

    private fun makeZip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Test
    fun streamingExtractWritesValidCostumeAndIgnoresTraversal() {
        val stagingParent = tempFolder.newFolder("staging_parent")
        val staging = File(stagingParent, "costumes")
        val zipBytes = makeZip(
            listOf(
                "assistant/costumes/baju_tidur/Character.moc3" to "MOC".toByteArray(),
                "assistant/costumes/baju_tidur/Character.model3.json" to "{}".toByteArray(),
                "assistant/costumes/baju_tidur/textures/texture_01.png" to "PNG".toByteArray(),
                "assistant/costumes/../../evil.txt" to "BAD".toByteArray()
            )
        )

        var totalWritten = 0L
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    totalWritten += CostumeBackupCodec.extractStagedCostumeEntry(
                        rawEntryName = entry.name,
                        zis = zis,
                        stagingRoot = staging,
                        remainingBudgetBytes = 1024L - totalWritten
                    )
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        assertEquals(8L, totalWritten) // "MOC" (3) + "{}" (2) + "PNG" (3)
        assertTrue(File(staging, "baju_tidur/Character.moc3").exists())
        assertTrue(File(staging, "baju_tidur/textures/texture_01.png").exists())
        assertFalse(File(stagingParent, "evil.txt").exists())
        assertFalse(File(tempFolder.root, "evil.txt").exists())
    }

    @Test(expected = IllegalArgumentException::class)
    fun streamingExtractRejectsEntryExceedingPerEntryCapAndDeletesPartialFile() {
        val staging = tempFolder.newFolder("staging_cap")
        val zipBytes = makeZip(
            listOf("assistant/costumes/baju_tidur/textures/texture_01.png" to ByteArray(64) { 1 })
        )
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            val entry = zis.nextEntry!!
            try {
                CostumeBackupCodec.extractStagedCostumeEntry(
                    rawEntryName = entry.name,
                    zis = zis,
                    stagingRoot = staging,
                    remainingBudgetBytes = 1024L,
                    maxEntryBytes = 32L
                )
            } finally {
                assertFalse(File(staging, "baju_tidur/textures/texture_01.png").exists())
            }
        }
    }

    @Test
    fun backupWithoutCostumeSectionNeverWipesLocalOnReplaceAll() {
        val store = CostumeStore(tempFolder.newFolder("costumes"), provider)
        val dir = store.costumeDir("existing").apply { mkdirs() }
        File(dir, CostumeStore.MOC_FILENAME).writeBytes("MOC".toByteArray())
        File(dir, CostumeStore.MODEL_JSON_FILENAME).writeText("{}")
        store.saveIndex(
            listOf(CustomCostumeRecord("existing", "Existing", 1L, 5L, 1, "local", "none"))
        )

        val result = CostumeBackupCodec.unpackCostumeFiles(
            stagedCostumesDir = tempFolder.newFolder("empty"),
            meta = null,
            store = store,
            currentActiveCostumeId = "existing",
            replaceAll = true
        )
        assertFalse(result.hasPayload)
        assertNull(result.nextActiveCostumeId)
        assertEquals(listOf("existing"), store.listCostumeRecords().map { it.id })
    }
}
