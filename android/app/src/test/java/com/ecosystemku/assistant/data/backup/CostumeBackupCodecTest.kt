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

class CostumeBackupCodecTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val dummyProvider = object : CostumeBaseAssetsProvider {
        override fun readTemplateModel3Json(): String = """
            {
              "Version": 3,
              "FileReferences": { "Moc": "Character.moc3", "Textures": ["textures/texture_00.png"], "Motions": {} },
              "Groups": []
            }
        """.trimIndent()

        override fun readBaseAssetBytes(baseName: String, relativePath: String): ByteArray? = null
    }

    private fun seedCostume(store: CostumeStore, id: String, displayName: String, importedAtMs: Long): CustomCostumeRecord {
        val dir = store.costumeDir(id).apply { mkdirs() }
        File(dir, CostumeStore.MOC_FILENAME).writeBytes("MOC_$id".toByteArray())
        File(dir, CostumeStore.MODEL_JSON_FILENAME).writeText("""{"Version":3}""")
        File(dir, "textures").apply { mkdirs() }
            .let { File(it, "texture_01.png").writeBytes("TEX_$id".toByteArray()) }
        val rec = CustomCostumeRecord(
            id = id,
            displayName = displayName,
            importedAtMs = importedAtMs,
            sizeBytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() },
            textureCount = 2,
            baseTextureSource = "rem_swimsuit",
            physicsSource = "rem_swimsuit"
        )
        store.saveIndex(store.listCostumeRecords() + rec)
        return rec
    }

    private fun packToBytes(store: CostumeStore, extraEntries: List<Pair<String, ByteArray>> = emptyList()): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            CostumeBackupCodec.packCostumeFiles(store, zos)
            extraEntries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun stageFromZip(zipBytes: ByteArray, stagingRoot: File) {
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    CostumeBackupCodec.extractStagedCostumeEntry(entry.name, zis, stagingRoot)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    @Test
    fun packAndUnpackRoundtripReplaceAll() {
        val src = CostumeStore(tempFolder.newFolder("src"), dummyProvider)
        val r1 = seedCostume(src, "baju_tidur", "Baju Tidur", 100L)
        val r2 = seedCostume(src, "wedding_dress", "Wedding Dress", 200L)

        val zipBytes = packToBytes(src)
        val meta = CostumesBackupMetaDto(activeCostumeId = "wedding_dress", costumes = listOf(r1, r2))
        val staging = tempFolder.newFolder("staging")
        stageFromZip(zipBytes, staging)

        val dst = CostumeStore(tempFolder.newFolder("dst"), dummyProvider)
        val result = CostumeBackupCodec.unpackCostumeFiles(
            stagedCostumesDir = staging,
            meta = meta,
            store = dst,
            currentActiveCostumeId = "maid",
            replaceAll = true
        )

        assertTrue(result.hasPayload)
        assertEquals(2, result.restoredCount)
        assertEquals("wedding_dress", result.nextActiveCostumeId)
        assertTrue(File(dst.costumeDir("baju_tidur"), "textures/texture_01.png").exists())
        assertTrue(File(dst.costumeDir("wedding_dress"), "Character.moc3").exists())
        assertEquals(listOf("baju_tidur", "wedding_dress"), dst.listCostumeRecords().map { it.id })
    }

    @Test
    fun replaceAllWithoutCostumePayloadPreservesLocalCostumes() {
        val dst = CostumeStore(tempFolder.newFolder("dst"), dummyProvider)
        seedCostume(dst, "baju_tidur", "Baju Tidur", 100L)

        val result = CostumeBackupCodec.unpackCostumeFiles(
            stagedCostumesDir = null,
            meta = null,
            store = dst,
            currentActiveCostumeId = "baju_tidur",
            replaceAll = true
        )

        assertFalse(result.hasPayload)
        assertEquals(0, result.restoredCount)
        assertNull(result.nextActiveCostumeId)
        assertEquals(listOf("baju_tidur"), dst.listCostumeRecords().map { it.id })
        assertTrue(dst.costumeDir("baju_tidur").exists())
    }

    @Test
    fun mergeSkipsExistingIdsAddsNewAndKeepsCurrentActiveCostume() {
        val src = CostumeStore(tempFolder.newFolder("src"), dummyProvider)
        val r1 = seedCostume(src, "baju_tidur", "Baju Tidur Backup", 100L)
        val r2 = seedCostume(src, "wedding_dress", "Wedding Dress", 200L)
        val zipBytes = packToBytes(src)
        val staging = tempFolder.newFolder("staging")
        stageFromZip(zipBytes, staging)

        val dst = CostumeStore(tempFolder.newFolder("dst"), dummyProvider)
        seedCostume(dst, "baju_tidur", "Baju Tidur Lokal", 50L)

        val result = CostumeBackupCodec.unpackCostumeFiles(
            stagedCostumesDir = staging,
            meta = CostumesBackupMetaDto(activeCostumeId = "wedding_dress", costumes = listOf(r1, r2)),
            store = dst,
            currentActiveCostumeId = "baju_tidur",
            replaceAll = false
        )

        assertTrue(result.hasPayload)
        assertEquals(1, result.restoredCount)
        assertNull(result.nextActiveCostumeId)
        val records = dst.listCostumeRecords().associateBy { it.id }
        assertEquals("Baju Tidur Lokal", records["baju_tidur"]?.displayName)
        assertEquals("Wedding Dress", records["wedding_dress"]?.displayName)
    }

    @Test
    fun mergeFallsBackToMetaActiveWhenCurrentActiveMissing() {
        val src = CostumeStore(tempFolder.newFolder("src"), dummyProvider)
        val r1 = seedCostume(src, "wedding_dress", "Wedding Dress", 200L)
        val staging = tempFolder.newFolder("staging")
        stageFromZip(packToBytes(src), staging)

        val dst = CostumeStore(tempFolder.newFolder("dst"), dummyProvider)
        val result = CostumeBackupCodec.unpackCostumeFiles(
            stagedCostumesDir = staging,
            meta = CostumesBackupMetaDto(activeCostumeId = "wedding_dress", costumes = listOf(r1)),
            store = dst,
            currentActiveCostumeId = "missing_id",
            replaceAll = false
        )
        assertEquals("wedding_dress", result.nextActiveCostumeId)
    }

    @Test
    fun replaceAllWithMissingActiveFolderFallsBackToMaid() {
        val dst = CostumeStore(tempFolder.newFolder("dst"), dummyProvider)
        seedCostume(dst, "old_one", "Old One", 10L)
        val ghostMeta = CostumesBackupMetaDto(
            activeCostumeId = "ghost",
            costumes = listOf(
                CustomCostumeRecord("ghost", "Ghost", 99L, 100L, 1, "local", "none")
            )
        )
        val result = CostumeBackupCodec.unpackCostumeFiles(
            stagedCostumesDir = tempFolder.newFolder("empty_staging"),
            meta = ghostMeta,
            store = dst,
            currentActiveCostumeId = "old_one",
            replaceAll = true
        )
        assertTrue(result.hasPayload)
        assertEquals(0, result.restoredCount)
        assertEquals("maid", result.nextActiveCostumeId)
        assertTrue(dst.listCostumeRecords().isEmpty())
    }

    @Test
    fun rejectsDisallowedFilesAndPathTraversal() {
        val src = CostumeStore(tempFolder.newFolder("src"), dummyProvider)
        seedCostume(src, "baju_tidur", "Baju Tidur", 100L)
        val zipBytes = packToBytes(
            src,
            extraEntries = listOf(
                "assistant/costumes/../evil.txt" to "bad".toByteArray(),
                "assistant/costumes/baju_tidur/shell.sh" to "bad".toByteArray(),
                "assistant/costumes/maid/Character.moc3" to "bad".toByteArray(),
                "assistant/costumes/swimsuit/Character.moc3" to "bad".toByteArray()
            )
        )
        val staging = tempFolder.newFolder("staging")
        stageFromZip(zipBytes, staging)

        assertFalse(File(staging.parentFile, "evil.txt").exists())
        assertFalse(File(staging, "baju_tidur/shell.sh").exists())
        assertFalse(File(staging, "maid").exists())
        assertFalse(File(staging, "swimsuit").exists())
        assertTrue(File(staging, "baju_tidur/Character.moc3").exists())
    }

    @Test
    fun unpackPreservesDescriptionAndLegacyMetaDefaultsEmpty() {
        val src = CostumeStore(tempFolder.newFolder("src_desc"), dummyProvider)
        val r1 = seedCostume(src, "wedding_dress", "Wedding Dress", 300L)
        val described = src.updateCostumeDescription(r1.id, "Gaun pengantin putih berenda panjang.").getOrThrow()

        val zipBytes = packToBytes(src)
        val metaJson = CostumeBackupCodec.encodeMeta(
            CostumesBackupMetaDto(activeCostumeId = "wedding_dress", costumes = listOf(described))
        )
        val decodedMeta = CostumeBackupCodec.decodeMeta(metaJson)
        val staging = tempFolder.newFolder("staging_desc")
        stageFromZip(zipBytes, staging)

        val dst = CostumeStore(tempFolder.newFolder("dst_desc"), dummyProvider)
        CostumeBackupCodec.unpackCostumeFiles(
            stagedCostumesDir = staging,
            meta = decodedMeta,
            store = dst,
            currentActiveCostumeId = "maid",
            replaceAll = true
        )
        assertEquals(
            "Gaun pengantin putih berenda panjang.",
            dst.listCostumeRecords().first { it.id == "wedding_dress" }.description
        )

        val legacyJson = """{"version":1,"activeCostumeId":"wedding_dress","costumes":[{"id":"wedding_dress","displayName":"Wedding Dress","importedAtMs":300,"sizeBytes":10,"textureCount":2,"baseTextureSource":"rem_swimsuit","physicsSource":"rem_swimsuit"}]}"""
        val legacyMeta = CostumeBackupCodec.decodeMeta(legacyJson)
        assertEquals("", legacyMeta?.costumes?.firstOrNull()?.description)
    }
}
