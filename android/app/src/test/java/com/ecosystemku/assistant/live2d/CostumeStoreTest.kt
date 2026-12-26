package com.ecosystemku.assistant.live2d

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CostumeStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val swimsuitTexBytes = "SWIMSUIT_TEX00_BYTES".toByteArray()
    private val swimsuitPhysicsBytes = "{\"physics\":\"swimsuit\"}".toByteArray()
    private val maidTexBytes = "MAID_TEX00_BYTES".toByteArray()
    private val maidPhysicsBytes = "{\"physics\":\"maid\"}".toByteArray()
    private val customTex01Bytes = "CUSTOM_ATLAS_01".toByteArray()
    private val fakeMocBytes = "MOC3_DATA".toByteArray()

    private val templateModel3Json = """
        {
          "Version": 3,
          "FileReferences": {
            "Moc": "Character.moc3",
            "Textures": ["textures/texture_00.png"],
            "Physics": "Character.physics3.json",
            "Motions": {
              "idle": [
                { "File": "motions/00_Wait_01.motion3.json" },
                { "File": "motions/00_Wait_02.motion3.json" }
              ],
              "wave": [
                { "File": "motions/00_Wave_01.motion3.json" }
              ],
              "explain": [
                { "File": "motions/00_Explain_01.motion3.json" }
              ]
            }
          },
          "Groups": [
            { "Target": "Parameter", "Name": "EyeBlink", "Ids": ["PARAM_EYE_L_OPEN", "PARAM_EYE_R_OPEN"] },
            { "Target": "Parameter", "Name": "LipSync", "Ids": ["PARAM_MOUTH_OPEN_Y"] }
          ]
        }
    """.trimIndent()

    private val rawStudioModel3Json = """
        {
          "Version": 3,
          "FileReferences": {
            "Moc": "Character.moc3",
            "Textures": ["textures/texture_00.png", "textures/texture_01.png"],
            "Physics": "Character.physics3.json",
            "Motions": {
              "": [{ "File": "motions/00_Wait_01.motion3.json" }]
            }
          },
          "Groups": []
        }
    """.trimIndent()

    private fun fakeProvider(): CostumeBaseAssetsProvider = object : CostumeBaseAssetsProvider {
        override fun readTemplateModel3Json(): String = templateModel3Json
        override fun readBaseAssetBytes(baseName: String, relativePath: String): ByteArray? = when {
            baseName == "rem_swimsuit" && relativePath == "textures/texture_00.png" -> swimsuitTexBytes
            baseName == "rem_swimsuit" && relativePath == "Character.physics3.json" -> swimsuitPhysicsBytes
            baseName == "rem" && relativePath == "textures/texture_00.png" -> maidTexBytes
            baseName == "rem" && relativePath == "Character.physics3.json" -> maidPhysicsBytes
            else -> null
        }
    }

    private fun buildZip(entries: List<Pair<String, ByteArray>>): ByteArray {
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
    fun deriveDisplayNameAndSafeIdNormalizeAndReserveBuiltIns() {
        val store = CostumeStore(tempFolder.newFolder("costumes"), fakeProvider())
        assertEquals("Baju Tidur", store.deriveDisplayName("rem_baju_tidur_costume.zip"))
        assertEquals("Wedding Dress", store.deriveDisplayName("rem_wedding_dress_costume.zip"))
        assertEquals("rem_baju_tidur", store.safeCostumeId("Rem Baju Tidur!!!"))
        assertTrue(store.safeCostumeId("A".repeat(60)).length <= 40)

        val zip = buildZip(
            listOf(
                "Character.moc3" to fakeMocBytes,
                "Character.model3.json" to rawStudioModel3Json.toByteArray(),
                "textures/texture_00.png" to swimsuitTexBytes,
                "textures/texture_01.png" to customTex01Bytes
            )
        )
        val rec = store.importCostumeZip(ByteArrayInputStream(zip), "maid.zip").getOrThrow()
        assertEquals("maid_2", rec.id)
        val rec2 = store.importCostumeZip(ByteArrayInputStream(zip), "swimsuit.zip").getOrThrow()
        assertEquals("swimsuit_2", rec2.id)
    }

    @Test
    fun importValidZipDeduplicatesSwimsuitBaseAndRewritesModel3Json() {
        val store = CostumeStore(tempFolder.newFolder("costumes"), fakeProvider())
        val zip = buildZip(
            listOf(
                "Character.moc3" to fakeMocBytes,
                "Character.model3.json" to rawStudioModel3Json.toByteArray(),
                "Character.physics3.json" to swimsuitPhysicsBytes,
                "textures/texture_00.png" to swimsuitTexBytes,
                "textures/texture_01.png" to customTex01Bytes,
                "motions/00_Wait_01.motion3.json" to "{}".toByteArray()
            )
        )

        val rec = store.importCostumeZip(ByteArrayInputStream(zip), "rem_baju_tidur_costume.zip", nowMs = 1234L)
            .getOrThrow()

        assertEquals("baju_tidur", rec.id)
        assertEquals("Baju Tidur", rec.displayName)
        assertEquals("rem_swimsuit", rec.baseTextureSource)
        assertEquals("rem_swimsuit", rec.physicsSource)
        assertEquals(2, rec.textureCount)

        val dir = store.costumeDir(rec.id)
        assertTrue(File(dir, "Character.moc3").exists())
        assertTrue(File(dir, "textures/texture_01.png").exists())
        assertFalse(File(dir, "textures/texture_00.png").exists())
        assertFalse(File(dir, "Character.physics3.json").exists())
        assertFalse(File(dir, "motions").exists())

        val modelObj = Json.parseToJsonElement(File(dir, "Character.model3.json").readText()).jsonObject
        val refs = modelObj["FileReferences"]!!.jsonObject
        val textures = refs["Textures"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(
            listOf(
                "../../assets/live2d/characters/rem_swimsuit/textures/texture_00.png",
                "textures/texture_01.png"
            ),
            textures
        )
        assertEquals(
            "../../assets/live2d/characters/rem_swimsuit/Character.physics3.json",
            refs["Physics"]!!.jsonPrimitive.content
        )
        val motions = refs["Motions"]!!.jsonObject
        assertEquals(
            "../../assets/live2d/characters/rem/motions/00_Wave_01.motion3.json",
            motions["wave"]!!.jsonArray[0].jsonObject["File"]!!.jsonPrimitive.content
        )
        assertEquals(
            "../../assets/live2d/characters/rem/motions/00_Explain_01.motion3.json",
            motions["explain"]!!.jsonArray[0].jsonObject["File"]!!.jsonPrimitive.content
        )
        assertEquals(2, modelObj["Groups"]!!.jsonArray.size)
    }

    @Test
    fun importNonMatchingBaseCopiesTextureAndPhysicsLocally() {
        val store = CostumeStore(tempFolder.newFolder("costumes"), fakeProvider())
        val otherTex = "OTHER_TEX00".toByteArray()
        val otherPhysics = "{\"physics\":\"other\"}".toByteArray()
        val zip = buildZip(
            listOf(
                "Character.moc3" to fakeMocBytes,
                "Character.model3.json" to rawStudioModel3Json.toByteArray(),
                "Character.physics3.json" to otherPhysics,
                "textures/texture_00.png" to otherTex,
                "textures/texture_01.png" to customTex01Bytes
            )
        )

        val rec = store.importCostumeZip(ByteArrayInputStream(zip), "rem_custom.zip").getOrThrow()
        assertEquals("local", rec.baseTextureSource)
        assertEquals("local", rec.physicsSource)
        val dir = store.costumeDir(rec.id)
        assertTrue(File(dir, "textures/texture_00.png").exists())
        assertTrue(File(dir, "Character.physics3.json").exists())
    }

    @Test
    fun importSubfolderWrappedZipAndDuplicateImportGenerateUniqueIds() {
        val store = CostumeStore(tempFolder.newFolder("costumes"), fakeProvider())
        val zip = buildZip(
            listOf(
                "export/rem_dress/Character.moc3" to fakeMocBytes,
                "export/rem_dress/Character.model3.json" to rawStudioModel3Json.toByteArray(),
                "export/rem_dress/textures/texture_00.png" to swimsuitTexBytes,
                "export/rem_dress/textures/texture_01.png" to customTex01Bytes
            )
        )
        val first = store.importCostumeZip(ByteArrayInputStream(zip), "dress.zip").getOrThrow()
        val second = store.importCostumeZip(ByteArrayInputStream(zip), "dress.zip").getOrThrow()
        assertEquals("dress", first.id)
        assertEquals("dress_2", second.id)
        assertEquals(2, store.listCostumeRecords().size)
    }

    @Test
    fun importHandlesBackslashesFlattenedTextureAndRejectsZipSlipOrMissingMoc() {
        val root = tempFolder.newFolder("costumes")
        val store = CostumeStore(root, fakeProvider())

        val validFlattened = buildZip(
            listOf(
                "Character.moc3" to fakeMocBytes,
                "Character.model3.json" to rawStudioModel3Json.toByteArray(),
                "texture_00.png" to swimsuitTexBytes,
                "textures\\texture_01.png" to customTex01Bytes
            )
        )
        assertTrue(store.importCostumeZip(ByteArrayInputStream(validFlattened), "flat.zip").isSuccess)

        val zipSlip = buildZip(
            listOf(
                "../../evil.txt" to "bad".toByteArray(),
                "Character.moc3" to fakeMocBytes,
                "Character.model3.json" to rawStudioModel3Json.toByteArray()
            )
        )
        assertTrue(store.importCostumeZip(ByteArrayInputStream(zipSlip), "evil.zip").isFailure)

        val missingMoc = buildZip(
            listOf(
                "Character.model3.json" to rawStudioModel3Json.toByteArray(),
                "textures/texture_00.png" to swimsuitTexBytes
            )
        )
        assertTrue(store.importCostumeZip(ByteArrayInputStream(missingMoc), "nomoc.zip").isFailure)

        val missingTexturesJson = """{ "Version": 3, "FileReferences": { "Moc": "Character.moc3" } }"""
        val missingTextures = buildZip(
            listOf(
                "Character.moc3" to fakeMocBytes,
                "Character.model3.json" to missingTexturesJson.toByteArray()
            )
        )
        assertTrue(store.importCostumeZip(ByteArrayInputStream(missingTextures), "notex.zip").isFailure)

        // Pastikan tidak ada folder .tmp_* yang tersisa dan hanya 1 kostum valid terdaftar
        assertTrue(root.listFiles().orEmpty().none { it.name.startsWith(".tmp_") })
        assertEquals(1, store.listCostumeRecords().size)
    }

    @Test
    fun renameAndDeleteEnforceBuiltInProtection() {
        val store = CostumeStore(tempFolder.newFolder("costumes"), fakeProvider())
        assertTrue(store.renameCostume("maid", "Other").isFailure)
        assertTrue(store.renameCostume("swimsuit", "Other").isFailure)
        assertTrue(store.deleteCostume("maid").isFailure)
        assertTrue(store.deleteCostume("swimsuit").isFailure)

        val zip = buildZip(
            listOf(
                "Character.moc3" to fakeMocBytes,
                "Character.model3.json" to rawStudioModel3Json.toByteArray(),
                "textures/texture_00.png" to swimsuitTexBytes,
                "textures/texture_01.png" to customTex01Bytes
            )
        )
        val rec = store.importCostumeZip(ByteArrayInputStream(zip), "rem_party.zip").getOrThrow()
        val renamed = store.renameCostume(rec.id, "  Gaun Pesta Rem  ").getOrThrow()
        assertEquals(rec.id, renamed.id)
        assertEquals("Gaun Pesta Rem", renamed.displayName)
        assertTrue(store.renameCostume(rec.id, "   ").isFailure)

        assertTrue(store.deleteCostume(rec.id).isSuccess)
        assertFalse(store.costumeDir(rec.id).exists())
        assertTrue(store.listCostumeRecords().isEmpty())
    }

    @Test
    fun cleanupOrphanTempDirsRemovesOnlyTmpDirectories() {
        val root = tempFolder.newFolder("costumes")
        val store = CostumeStore(root, fakeProvider())
        val zip = buildZip(
            listOf(
                "Character.moc3" to fakeMocBytes,
                "Character.model3.json" to rawStudioModel3Json.toByteArray(),
                "textures/texture_00.png" to swimsuitTexBytes,
                "textures/texture_01.png" to customTex01Bytes
            )
        )
        val rec = store.importCostumeZip(ByteArrayInputStream(zip), "keep.zip").getOrThrow()
        val orphan = File(root, ".tmp_extract_abc").apply { mkdirs() }
        File(orphan, "junk").writeText("x")
        val indexTmp = File(root, ".index_123.tmp").apply { writeText("{}") }

        // Entry yang baru dibuat tidak boleh dihapus oleh cleanup startup
        val now = System.currentTimeMillis()
        store.cleanupOrphanTempDirs(minAgeMs = CostumeStore.ORPHAN_TEMP_MAX_AGE_MS, nowMs = now)
        assertTrue(orphan.exists())
        assertTrue(indexTmp.exists())

        // Entry yang sudah melewati batas umur wajib dibersihkan
        store.cleanupOrphanTempDirs(
            minAgeMs = CostumeStore.ORPHAN_TEMP_MAX_AGE_MS,
            nowMs = now + CostumeStore.ORPHAN_TEMP_MAX_AGE_MS + 1000L
        )

        assertFalse(orphan.exists())
        assertFalse(indexTmp.exists())
        assertTrue(store.costumeDir(rec.id).exists())
        assertTrue(File(root, CostumeStore.INDEX_FILENAME).exists())
    }

    @Test
    fun updateAndNormalizeCostumeDescriptionPersistsAndRejectsBuiltIns() {
        val root = tempFolder.newFolder("costumes_desc")
        val store = CostumeStore(root, fakeProvider())
        val zip = buildZip(
            listOf(
                "Character.moc3" to fakeMocBytes,
                "Character.model3.json" to rawStudioModel3Json.toByteArray(),
                "textures/texture_00.png" to swimsuitTexBytes,
                "textures/texture_01.png" to customTex01Bytes
            )
        )
        val rec = store.importCostumeZip(ByteArrayInputStream(zip), "rem_dress.zip").getOrThrow()

        assertTrue(store.updateCostumeDescription("maid", "custom").isFailure)
        assertTrue(store.updateCostumeDescription("swimsuit", "custom").isFailure)

        val updated = store.updateCostumeDescription(
            rec.id,
            "  \"Gaun putih\nberenda   biru muda.\"  "
        ).getOrThrow()
        assertEquals("Gaun putih berenda biru muda.", updated.description)
        assertEquals(
            "Gaun putih berenda biru muda.",
            store.listCostumeOptions().first { it.id == rec.id }.description
        )

        val cleared = store.updateCostumeDescription(rec.id, "   ").getOrThrow()
        assertEquals("", cleared.description)

        val longInput = "a".repeat(CostumeStore.MAX_DESCRIPTION_LEN + 40)
        assertEquals(CostumeStore.MAX_DESCRIPTION_LEN, CostumeStore.normalizeDescription(longInput).length)
    }

    @Test
    fun builtInOptionsIncludeVerifiedDefaultDescriptions() {
        val builtIns = CostumeStore.builtInOptions().associateBy { it.id }
        assertTrue(builtIns["maid"]?.description?.contains("hitam-putih") == true)
        assertTrue(builtIns["swimsuit"]?.description?.contains("polkadot") == true)
    }
}
