package com.ecosystemku.assistant.data.backup

import com.ecosystemku.assistant.live2d.CostumePrefsKeys
import com.ecosystemku.assistant.live2d.CostumeStore
import com.ecosystemku.assistant.live2d.CustomCostumeRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class CostumesBackupMetaDto(
    val version: Int = 1,
    val activeCostumeId: String = CostumePrefsKeys.COSTUME_MAID_ID,
    val costumes: List<CustomCostumeRecord> = emptyList()
)

data class CostumeUnpackResult(
    val restoredCount: Int,
    val hasPayload: Boolean,
    val nextActiveCostumeId: String?
)

object CostumeBackupCodec {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

    const val COSTUME_ZIP_PREFIX = "assistant/costumes/"
    const val COSTUME_META_FILENAME = "costumes_meta.json"
    private const val STREAM_BUFFER_SIZE = 8192

    private val ALLOWED_ROOT_FILES = setOf(
        CostumeStore.MOC_FILENAME,
        CostumeStore.MODEL_JSON_FILENAME,
        CostumeStore.PHYSICS_FILENAME
    )
    private val SAFE_TEXTURE_NAME = Regex("^[A-Za-z0-9._-]+\\.png$", RegexOption.IGNORE_CASE)

    fun encodeMeta(meta: CostumesBackupMetaDto): String = json.encodeToString(meta)

    fun decodeMeta(raw: String): CostumesBackupMetaDto? =
        runCatching { json.decodeFromString<CostumesBackupMetaDto>(raw) }.getOrNull()

    fun isAllowedRelativeFile(segments: List<String>): Boolean {
        if (segments.any { it.isEmpty() || it == "." || it == ".." || it.contains('/') || it.contains('\\') }) {
            return false
        }
        return when (segments.size) {
            1 -> segments[0] in ALLOWED_ROOT_FILES
            2 -> segments[0] == "textures" && SAFE_TEXTURE_NAME.matches(segments[1])
            else -> false
        }
    }

    /**
     * Tulis seluruh file kostum kustom secara streaming langsung dari disk ke [ZipOutputStream]
     * tanpa menampung semua byte kostum di memori sekaligus.
     */
    fun packCostumeFiles(store: CostumeStore, zos: ZipOutputStream) {
        val buf = ByteArray(STREAM_BUFFER_SIZE)
        store.listCostumeRecords().forEach { rec ->
            val dir = store.costumeDir(rec.id)
            if (!dir.isDirectory) return@forEach
            dir.walkTopDown()
                .filter { it.isFile }
                .sortedBy { it.relativeTo(dir).path.replace('\\', '/') }
                .forEach { file ->
                    val relPath = file.relativeTo(dir).path.replace('\\', '/')
                    val segments = relPath.split('/')
                    if (!isAllowedRelativeFile(segments)) return@forEach
                    zos.putNextEntry(ZipEntry("$COSTUME_ZIP_PREFIX${rec.id}/$relPath"))
                    file.inputStream().use { ins ->
                        while (true) {
                            val read = ins.read(buf)
                            if (read <= 0) break
                            zos.write(buf, 0, read)
                        }
                    }
                    zos.closeEntry()
                }
        }
    }

    /**
     * Ekstrak satu entry `assistant/costumes/<id>/...` secara streaming ke [stagingRoot].
     * Mengembalikan jumlah byte yang ditulis, atau `0L` jika entry tidak diizinkan/dilewati.
     */
    fun extractStagedCostumeEntry(
        rawEntryName: String,
        zis: ZipInputStream,
        stagingRoot: File,
        remainingBudgetBytes: Long = CostumeStore.MAX_TOTAL_BYTES,
        maxEntryBytes: Long = CostumeStore.MAX_ENTRY_BYTES
    ): Long {
        val normalized = rawEntryName.replace('\\', '/').trimStart('/')
        if (!normalized.startsWith(COSTUME_ZIP_PREFIX)) return 0L
        val sub = normalized.removePrefix(COSTUME_ZIP_PREFIX)
        val parts = sub.split('/').filter { it.isNotEmpty() }
        if (parts.size < 2) return 0L
        if (parts.any { it == "." || it == ".." }) return 0L

        val costumeId = parts[0]
        if (costumeId in CostumePrefsKeys.RESERVED_IDS || !SAFE_ID_REGEX.matches(costumeId)) {
            return 0L
        }
        val relSegments = parts.drop(1)
        if (!isAllowedRelativeFile(relSegments)) return 0L

        stagingRoot.mkdirs()
        val canonicalRoot = stagingRoot.canonicalPath
        val prefix = if (canonicalRoot.endsWith(File.separator)) canonicalRoot else "$canonicalRoot${File.separator}"
        val outFile = File(stagingRoot, "$costumeId/${relSegments.joinToString("/")}")
        if (!outFile.canonicalPath.startsWith(prefix)) return 0L

        outFile.parentFile?.mkdirs()
        val buf = ByteArray(STREAM_BUFFER_SIZE)
        var written = 0L
        try {
            FileOutputStream(outFile).use { fos ->
                while (true) {
                    val read = zis.read(buf)
                    if (read <= 0) break
                    written += read
                    if (written > maxEntryBytes) {
                        throw IllegalArgumentException("File kostum di backup melebihi batas ukuran per file: $sub")
                    }
                    if (written > remainingBudgetBytes) {
                        throw IllegalArgumentException("Total ukuran kostum di backup melebihi batas aman.")
                    }
                    fos.write(buf, 0, read)
                }
            }
        } catch (t: Throwable) {
            outFile.delete()
            throw t
        }
        return written
    }

    fun unpackCostumeFiles(
        stagedCostumesDir: File?,
        meta: CostumesBackupMetaDto?,
        store: CostumeStore,
        currentActiveCostumeId: String,
        replaceAll: Boolean
    ): CostumeUnpackResult {
        val validStagedDirs = stagedCostumesDir
            ?.takeIf { it.isDirectory }
            ?.listFiles()
            ?.filter { dir ->
                dir.isDirectory &&
                    dir.name !in CostumePrefsKeys.RESERVED_IDS &&
                    SAFE_ID_REGEX.matches(dir.name) &&
                    File(dir, CostumeStore.MOC_FILENAME).isFile &&
                    File(dir, CostumeStore.MODEL_JSON_FILENAME).isFile
            }
            ?.sortedBy { it.name }
            .orEmpty()

        val hasPayload = meta != null || validStagedDirs.isNotEmpty()
        if (!hasPayload) {
            return CostumeUnpackResult(
                restoredCount = 0,
                hasPayload = false,
                nextActiveCostumeId = null
            )
        }

        val existingBefore = if (replaceAll) {
            store.deleteAllCustom()
            emptyList()
        } else {
            store.listCostumeRecords()
        }

        val metaById = meta?.costumes.orEmpty().associateBy { it.id }
        val mergedById = LinkedHashMap<String, CustomCostumeRecord>()
        existingBefore.forEach { mergedById[it.id] = it }

        var restoredCount = 0
        validStagedDirs.forEach { stagedDir ->
            val id = stagedDir.name
            val targetDir = store.costumeDir(id)
            if (!replaceAll && targetDir.exists() && id in mergedById) {
                return@forEach
            }
            targetDir.deleteRecursively()
            targetDir.mkdirs()

            stagedDir.walkTopDown()
                .filter { it.isFile }
                .forEach { src ->
                    val rel = src.relativeTo(stagedDir).path.replace('\\', '/')
                    val segments = rel.split('/')
                    if (!isAllowedRelativeFile(segments)) return@forEach
                    val dst = File(targetDir, rel)
                    dst.parentFile?.mkdirs()
                    src.copyTo(dst, overwrite = true)
                }

            if (!File(targetDir, CostumeStore.MOC_FILENAME).isFile ||
                !File(targetDir, CostumeStore.MODEL_JSON_FILENAME).isFile
            ) {
                targetDir.deleteRecursively()
                return@forEach
            }

            val sizeBytes = targetDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val localTexCount = File(targetDir, "textures").listFiles()
                ?.count { it.isFile && it.extension.equals("png", ignoreCase = true) }
                ?: 0
            val metaRec = metaById[id]
            val finalRec = CustomCostumeRecord(
                id = id,
                displayName = metaRec?.displayName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: store.deriveDisplayName(id),
                importedAtMs = metaRec?.importedAtMs?.takeIf { it > 0L } ?: System.currentTimeMillis(),
                sizeBytes = sizeBytes,
                textureCount = metaRec?.textureCount?.takeIf { it > 0 } ?: localTexCount,
                baseTextureSource = metaRec?.baseTextureSource?.takeIf { it.isNotBlank() } ?: "local",
                physicsSource = metaRec?.physicsSource?.takeIf { it.isNotBlank() } ?: "none",
                description = CostumeStore.normalizeDescription(metaRec?.description)
            )
            mergedById[id] = finalRec
            restoredCount++
        }

        val finalRecords = mergedById.values.toList()
        store.saveIndex(finalRecords)

        val validIds = finalRecords.map { it.id }.toSet() + CostumePrefsKeys.RESERVED_IDS
        val metaActive = meta?.activeCostumeId?.lowercase(Locale.ROOT)?.takeIf { it in validIds }
        val nextActiveCostumeId = if (replaceAll) {
            metaActive ?: CostumePrefsKeys.COSTUME_MAID_ID
        } else {
            if (currentActiveCostumeId in validIds) {
                null
            } else {
                metaActive ?: CostumePrefsKeys.COSTUME_MAID_ID
            }
        }

        return CostumeUnpackResult(
            restoredCount = restoredCount,
            hasPayload = true,
            nextActiveCostumeId = nextActiveCostumeId
        )
    }

    private val SAFE_ID_REGEX = Regex("^[a-z0-9_]+$")
}
