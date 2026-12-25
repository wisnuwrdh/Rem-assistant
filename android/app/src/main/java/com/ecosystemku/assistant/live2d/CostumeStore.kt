package com.ecosystemku.assistant.live2d

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

interface CostumeBaseAssetsProvider {
    fun readTemplateModel3Json(): String
    fun readBaseAssetBytes(baseName: String, relativePath: String): ByteArray?
}

class AndroidCostumeBaseAssetsProvider(
    private val context: Context
) : CostumeBaseAssetsProvider {
    override fun readTemplateModel3Json(): String =
        context.assets.open("live2d/characters/rem/Character.model3.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

    override fun readBaseAssetBytes(baseName: String, relativePath: String): ByteArray? =
        runCatching {
            context.assets.open("live2d/characters/$baseName/$relativePath").use { it.readBytes() }
        }.getOrNull()
}

class CostumeStore(
    val rootDir: File,
    private val baseAssets: CostumeBaseAssetsProvider
) {
    private val indexFile: File
        get() = File(rootDir, INDEX_FILENAME)

    private val baseAssetHashesCache: Map<String, String> by lazy {
        buildMap {
            for (base in DEDUP_BASES) {
                baseAssets.readBaseAssetBytes(base, BASE_TEXTURE_REL)?.let { bytes ->
                    put("$base|$BASE_TEXTURE_REL", sha256Hex(bytes))
                }
                baseAssets.readBaseAssetBytes(base, PHYSICS_FILENAME)?.let { bytes ->
                    put("$base|$PHYSICS_FILENAME", sha256Hex(bytes))
                }
            }
        }
    }

    fun listCostumeRecords(): List<CustomCostumeRecord> {
        if (!indexFile.exists()) return emptyList()
        val parsed = runCatching {
            json.decodeFromString<CostumeIndexDto>(indexFile.readText(Charsets.UTF_8))
        }.getOrNull() ?: return emptyList()
        return parsed.costumes
            .filter { it.id !in CostumePrefsKeys.RESERVED_IDS && isSafeSingleSegment(it.id) }
            .sortedBy { it.importedAtMs }
    }

    fun listCostumeOptions(): List<CostumeOption> {
        val builtIns = builtInOptions()
        val custom = listCostumeRecords()
            .filter { File(costumeDir(it.id), MODEL_JSON_FILENAME).exists() }
            .map { rec ->
                CostumeOption(
                    id = rec.id,
                    displayName = rec.displayName,
                    isBuiltIn = false,
                    modelUrl = "/costumes/${rec.id}/$MODEL_JSON_FILENAME",
                    sizeBytes = rec.sizeBytes,
                    importedAtMs = rec.importedAtMs,
                    description = normalizeDescription(rec.description)
                )
            }
        return builtIns + custom
    }

    fun totalCustomBytes(): Long = listCostumeRecords().sumOf { it.sizeBytes.coerceAtLeast(0L) }

    fun costumeDir(id: String): File {
        require(isSafeSingleSegment(id) && id !in CostumePrefsKeys.RESERVED_IDS) {
            "ID kostum tidak valid: $id"
        }
        return File(rootDir, id)
    }

    fun saveIndex(records: List<CustomCostumeRecord>) {
        rootDir.mkdirs()
        val cleaned = records
            .filter { it.id !in CostumePrefsKeys.RESERVED_IDS && isSafeSingleSegment(it.id) }
            .distinctBy { it.id }
            .sortedBy { it.importedAtMs }
        val payload = json.encodeToString(CostumeIndexDto(version = 1, costumes = cleaned))
        synchronized(storeLock) {
            val tmpFile = File(rootDir, ".index_${UUID.randomUUID()}.tmp")
            try {
                tmpFile.writeText(payload, Charsets.UTF_8)
                if (!tmpFile.renameTo(indexFile)) {
                    tmpFile.copyTo(indexFile, overwrite = true)
                }
            } finally {
                if (tmpFile.exists()) tmpFile.delete()
            }
        }
    }

    fun cleanupOrphanTempDirs(minAgeMs: Long = ORPHAN_TEMP_MAX_AGE_MS, nowMs: Long = System.currentTimeMillis()) {
        synchronized(storeLock) {
            if (!rootDir.exists()) return
            rootDir.listFiles()?.forEach { child ->
                if (child.name.startsWith(".tmp_") || child.name.startsWith(".index_")) {
                    val ageMs = nowMs - child.lastModified()
                    if (minAgeMs <= 0L || ageMs >= minAgeMs) {
                        child.deleteRecursively()
                    }
                }
            }
        }
    }

    fun deleteAllCustom() {
        synchronized(storeLock) {
            listCostumeRecords().forEach { rec ->
                runCatching { costumeDir(rec.id).deleteRecursively() }
            }
            rootDir.listFiles()?.forEach { child ->
                if (child.isDirectory && !child.name.startsWith(".")) {
                    child.deleteRecursively()
                }
            }
            if (indexFile.exists()) indexFile.delete()
        }
    }

    fun safeCostumeId(raw: String): String {
        val lowered = raw.trim().lowercase(Locale.ROOT)
        val cleaned = lowered
            .replace(NON_ID_CHAR_REGEX, "_")
            .replace(MULTI_UNDERSCORE_REGEX, "_")
            .trim('_')
            .take(MAX_ID_LEN)
            .trim('_')
        return cleaned.ifEmpty { "costume" }
    }

    fun deriveDisplayName(fileName: String?): String {
        val base = fileName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            .orEmpty()
            .removeSuffix(".zip")
            .removeSuffix(".ZIP")
            .replace(Regex("(?i)^rem[\\s_-]+"), "")
            .replace(Regex("(?i)[\\s_-]+costume$"), "")
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (base.isEmpty()) return "Kostum Baru"
        val titled = base.split(' ').joinToString(" ") { word ->
            word.lowercase(Locale.ROOT).replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
            }
        }
        return titled.take(MAX_DISPLAY_NAME_LEN).trim().ifEmpty { "Kostum Baru" }
    }

    fun importCostumeZip(
        zipInput: InputStream,
        suggestedFileName: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): Result<CustomCostumeRecord> = runCatching {
        rootDir.mkdirs()
        val extractTemp = File(rootDir, ".tmp_extract_${UUID.randomUUID()}").apply { mkdirs() }
        val stageTemp = File(rootDir, ".tmp_stage_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            extractZipSecurely(zipInput, extractTemp)

            val located = locateModelEntry(extractTemp)
                ?: throw IllegalArgumentException(
                    "File ZIP tidak berisi paket Rem Costume Studio (*.model3.json + *.moc3)."
                )
            val modelDir = located.modelDir
            val parsedModelJson = located.modelJson

            val fileRefs = parsedModelJson["FileReferences"]?.let { it as? JsonObject }
                ?: throw IllegalArgumentException("Format Character.model3.json tidak valid (FileReferences hilang).")

            val mocRel = fileRefs["Moc"]?.jsonPrimitive?.contentOrNull
                ?.let { normalizeRelPath(it) }
                ?: MOC_FILENAME
            val mocFile = resolveInputAsset(modelDir, extractTemp, mocRel)
                ?: modelDir.listFiles()?.firstOrNull { it.isFile && it.extension.equals("moc3", ignoreCase = true) }
                ?: throw IllegalArgumentException("File .moc3 tidak ditemukan di dalam ZIP.")

            val textureRefs = extractTextureRefs(fileRefs, modelDir, extractTemp)
            if (textureRefs.isEmpty()) {
                throw IllegalArgumentException("Tekstur kostum (textures/texture_*.png) tidak ditemukan di dalam ZIP.")
            }

            val stageTexturesDir = File(stageTemp, "textures")
            val finalTexturePaths = mutableListOf<String>()
            val usedLocalTexNames = mutableSetOf<String>()
            var baseTextureSource = "local"
            var recordedBaseTex = false

            textureRefs.forEach { ref ->
                val srcFile = resolveInputAsset(modelDir, extractTemp, ref)
                    ?: throw IllegalArgumentException("File tekstur tidak ditemukan: $ref")
                val srcHash = sha256File(srcFile)
                val matchedBase = matchDedupBase(BASE_TEXTURE_REL, srcHash)
                if (matchedBase != null) {
                    finalTexturePaths += "../../assets/live2d/characters/$matchedBase/$BASE_TEXTURE_REL"
                    if (!recordedBaseTex) {
                        baseTextureSource = matchedBase
                        recordedBaseTex = true
                    }
                } else {
                    stageTexturesDir.mkdirs()
                    val safeName = allocateUniqueFileName(sanitizeFileName(srcFile.name, "texture.png"), usedLocalTexNames)
                    srcFile.copyTo(File(stageTexturesDir, safeName), overwrite = true)
                    finalTexturePaths += "textures/$safeName"
                    if (!recordedBaseTex && srcFile.name.equals("texture_00.png", ignoreCase = true)) {
                        baseTextureSource = "local"
                        recordedBaseTex = true
                    }
                }
            }

            var physicsSource = "none"
            var finalPhysicsPath: String? = null
            val physicsRef = fileRefs["Physics"]?.jsonPrimitive?.contentOrNull?.let { normalizeRelPath(it) }
            if (physicsRef != null) {
                val physicsFile = resolveInputAsset(modelDir, extractTemp, physicsRef)
                if (physicsFile != null && physicsFile.exists()) {
                    val physicsHash = sha256File(physicsFile)
                    val matchedBase = matchDedupBase(PHYSICS_FILENAME, physicsHash)
                    if (matchedBase != null) {
                        finalPhysicsPath = "../../assets/live2d/characters/$matchedBase/$PHYSICS_FILENAME"
                        physicsSource = matchedBase
                    } else {
                        physicsFile.copyTo(File(stageTemp, PHYSICS_FILENAME), overwrite = true)
                        finalPhysicsPath = PHYSICS_FILENAME
                        physicsSource = "local"
                    }
                }
            }

            mocFile.copyTo(File(stageTemp, MOC_FILENAME), overwrite = true)

            val rewrittenJson = buildRewrittenModel3Json(
                templateJson = baseAssets.readTemplateModel3Json(),
                textures = finalTexturePaths,
                physicsPath = finalPhysicsPath
            )
            File(stageTemp, MODEL_JSON_FILENAME).writeText(rewrittenJson, Charsets.UTF_8)

            synchronized(storeLock) {
                val existing = listCostumeRecords()
                val displayName = deriveDisplayName(suggestedFileName)
                val id = allocateUniqueId(safeCostumeId(displayName), existing.map { it.id }.toSet())
                val finalDir = costumeDir(id)

                if (!stageTemp.renameTo(finalDir)) {
                    finalDir.mkdirs()
                    stageTemp.copyRecursively(finalDir, overwrite = true)
                    stageTemp.deleteRecursively()
                }

                val totalBytes = directorySizeBytes(finalDir)
                val record = CustomCostumeRecord(
                    id = id,
                    displayName = displayName,
                    importedAtMs = nowMs,
                    sizeBytes = totalBytes,
                    textureCount = finalTexturePaths.size,
                    baseTextureSource = baseTextureSource,
                    physicsSource = physicsSource
                )
                saveIndex(existing + record)
                record
            }
        } finally {
            extractTemp.deleteRecursively()
            if (stageTemp.exists()) stageTemp.deleteRecursively()
        }
    }

    fun renameCostume(id: String, newName: String): Result<CustomCostumeRecord> = runCatching {
        if (id in CostumePrefsKeys.RESERVED_IDS) {
            throw IllegalArgumentException("Kostum bawaan tidak dapat diubah namanya.")
        }
        val trimmed = newName.trim().take(MAX_DISPLAY_NAME_LEN).trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Nama kostum tidak boleh kosong.")
        }
        synchronized(storeLock) {
            val existing = listCostumeRecords()
            val idx = existing.indexOfFirst { it.id == id }
            if (idx < 0) {
                throw IllegalArgumentException("Kostum tidak ditemukan.")
            }
            val updated = existing[idx].copy(displayName = trimmed)
            val nextList = existing.toMutableList().apply { set(idx, updated) }
            saveIndex(nextList)
            updated
        }
    }

    fun updateCostumeDescription(id: String, description: String): Result<CustomCostumeRecord> = runCatching {
        if (id in CostumePrefsKeys.RESERVED_IDS) {
            throw IllegalArgumentException("Deskripsi kostum bawaan tidak dapat diubah.")
        }
        val cleaned = normalizeDescription(description)
        synchronized(storeLock) {
            val existing = listCostumeRecords()
            val idx = existing.indexOfFirst { it.id == id }
            if (idx < 0) {
                throw IllegalArgumentException("Kostum tidak ditemukan.")
            }
            val updated = existing[idx].copy(description = cleaned)
            val nextList = existing.toMutableList().apply { set(idx, updated) }
            saveIndex(nextList)
            updated
        }
    }

    fun deleteCostume(id: String): Result<Unit> = runCatching {
        if (id in CostumePrefsKeys.RESERVED_IDS) {
            throw IllegalArgumentException("Kostum bawaan tidak dapat dihapus.")
        }
        synchronized(storeLock) {
            val existing = listCostumeRecords()
            val remaining = existing.filterNot { it.id == id }
            if (remaining.size == existing.size) {
                throw IllegalArgumentException("Kostum tidak ditemukan.")
            }
            costumeDir(id).deleteRecursively()
            saveIndex(remaining)
        }
    }

    private fun extractZipSecurely(zipInput: InputStream, targetDir: File) {
        val canonicalTarget = targetDir.canonicalPath
        val prefix = if (canonicalTarget.endsWith(File.separator)) canonicalTarget else "$canonicalTarget${File.separator}"
        var totalWritten = 0L
        val buffer = ByteArray(8192)

        ZipInputStream(zipInput).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val normalized = entry.name.replace('\\', '/')
                if (normalized.startsWith("/") || normalized.split('/').any { it == ".." }) {
                    throw SecurityException("Path berbahaya di dalam ZIP ditolak: ${entry.name}")
                }
                val cleanRel = normalized.trimStart('/')
                if (cleanRel.isNotEmpty() && !entry.isDirectory) {
                    val outFile = File(targetDir, cleanRel)
                    val canonicalOut = outFile.canonicalPath
                    if (!canonicalOut.startsWith(prefix)) {
                        throw SecurityException("Path ZIP keluar dari direktori tujuan: ${entry.name}")
                    }
                    outFile.parentFile?.mkdirs()
                    var entryWritten = 0L
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            entryWritten += read
                            totalWritten += read
                            if (entryWritten > MAX_ENTRY_BYTES) {
                                throw IllegalArgumentException("Ukuran file di dalam ZIP melebihi batas 25 MB: $cleanRel")
                            }
                            if (totalWritten > MAX_TOTAL_BYTES) {
                                throw IllegalArgumentException("Total ukuran ekstrak kostum melebihi batas 100 MB.")
                            }
                            fos.write(buffer, 0, read)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private data class LocatedModel(val modelDir: File, val modelJson: JsonObject)

    private fun locateModelEntry(extractRoot: File): LocatedModel? {
        val candidates = mutableListOf<Pair<Int, File>>()
        fun scan(dir: File, depth: Int) {
            if (depth > MAX_SUBFOLDER_DEPTH) return
            val children = dir.listFiles() ?: return
            children.forEach { f ->
                if (f.isFile && f.name.endsWith(".model3.json", ignoreCase = true)) {
                    candidates += depth to f
                } else if (f.isDirectory) {
                    scan(f, depth + 1)
                }
            }
        }
        scan(extractRoot, 0)
        candidates.sortBy { it.first }
        for ((_, modelFile) in candidates) {
            val obj = runCatching {
                json.parseToJsonElement(modelFile.readText(Charsets.UTF_8)).jsonObject
            }.getOrNull() ?: continue
            val parent = modelFile.parentFile ?: extractRoot
            val mocRef = obj["FileReferences"]
                ?.let { it as? JsonObject }
                ?.get("Moc")
                ?.jsonPrimitive
                ?.contentOrNull
                ?.let { normalizeRelPath(it) }
            val hasMoc = (mocRef != null && resolveInputAsset(parent, extractRoot, mocRef) != null) ||
                (parent.listFiles()?.any { it.isFile && it.extension.equals("moc3", ignoreCase = true) } == true)
            if (hasMoc) {
                return LocatedModel(parent, obj)
            }
        }
        return null
    }

    private fun extractTextureRefs(
        fileRefs: JsonObject,
        modelDir: File,
        extractRoot: File
    ): List<String> {
        val fromJson = (fileRefs["Textures"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.map { normalizeRelPath(it) }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        if (fromJson.isNotEmpty()) return fromJson

        val discovered = mutableListOf<File>()
        val texDir = File(modelDir, "textures")
        if (texDir.isDirectory) {
            texDir.listFiles()
                ?.filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
                ?.sortedBy { it.name.lowercase(Locale.ROOT) }
                ?.let { discovered += it }
        }
        if (discovered.isEmpty()) {
            modelDir.listFiles()
                ?.filter { it.isFile && it.name.lowercase(Locale.ROOT).startsWith("texture_") && it.extension.equals("png", ignoreCase = true) }
                ?.sortedBy { it.name.lowercase(Locale.ROOT) }
                ?.let { discovered += it }
        }
        if (discovered.isEmpty() && modelDir != extractRoot) {
            File(extractRoot, "textures").listFiles()
                ?.filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
                ?.sortedBy { it.name.lowercase(Locale.ROOT) }
                ?.let { discovered += it }
        }
        return discovered.map { it.relativeTo(extractRoot).path.replace('\\', '/') }
    }

    private fun resolveInputAsset(modelDir: File, extractRoot: File, relPath: String): File? {
        val normalized = normalizeRelPath(relPath)
        if (normalized.isEmpty() || normalized.split('/').any { it == ".." }) return null
        val canonicalRoot = extractRoot.canonicalPath
        val prefix = if (canonicalRoot.endsWith(File.separator)) canonicalRoot else "$canonicalRoot${File.separator}"

        val baseName = normalized.substringAfterLast('/')
        val candidates = listOf(
            File(modelDir, normalized),
            File(modelDir, baseName),
            File(extractRoot, normalized),
            File(extractRoot, baseName)
        )
        return candidates.firstOrNull { candidate ->
            candidate.isFile && candidate.canonicalPath.startsWith(prefix)
        }
    }

    private fun matchDedupBase(relPath: String, fileHash: String): String? {
        for (base in DEDUP_BASES) {
            val expectedHash = baseAssetHashesCache["$base|$relPath"] ?: continue
            if (expectedHash.equals(fileHash, ignoreCase = true)) {
                return base
            }
        }
        return null
    }

    private fun buildRewrittenModel3Json(
        templateJson: String,
        textures: List<String>,
        physicsPath: String?
    ): String {
        val templateObj = json.parseToJsonElement(templateJson).jsonObject
        val templateRefs = templateObj["FileReferences"]?.jsonObject
            ?: throw IllegalStateException("Template rem/Character.model3.json tidak memiliki FileReferences.")
        val templateMotions = templateRefs["Motions"]?.jsonObject ?: JsonObject(emptyMap())
        val templateGroups = templateObj["Groups"]?.jsonArray ?: JsonArray(emptyList())

        val rewrittenMotions = buildJsonObject {
            templateMotions.forEach { (groupName, value) ->
                val arr = value as? JsonArray ?: return@forEach
                put(
                    groupName,
                    buildJsonArray {
                        arr.forEach { item ->
                            val itemObj = item as? JsonObject ?: return@forEach
                            add(
                                buildJsonObject {
                                    itemObj.forEach { (k, v) ->
                                        if (k == "File") {
                                            val rawFile = v.jsonPrimitive.contentOrNull.orEmpty()
                                            val cleanFile = normalizeRelPath(rawFile)
                                            val rewritten = if (cleanFile.startsWith("../") || cleanFile.startsWith("/")) {
                                                cleanFile
                                            } else {
                                                "../../assets/live2d/characters/rem/$cleanFile"
                                            }
                                            put(k, JsonPrimitive(rewritten))
                                        } else {
                                            put(k, v)
                                        }
                                    }
                                }
                            )
                        }
                    }
                )
            }
        }

        val outObj = buildJsonObject {
            put("Version", 3)
            put(
                "FileReferences",
                buildJsonObject {
                    put("Moc", MOC_FILENAME)
                    put("Textures", buildJsonArray { textures.forEach { add(JsonPrimitive(it)) } })
                    if (!physicsPath.isNullOrBlank()) {
                        put("Physics", physicsPath)
                    }
                    put("Motions", rewrittenMotions)
                }
            )
            put("Groups", templateGroups)
        }
        return jsonPretty.encodeToString(JsonElement.serializer(), outObj)
    }

    private fun allocateUniqueId(baseSlug: String, existingIds: Set<String>): String {
        val reservedOrUsed = existingIds + CostumePrefsKeys.RESERVED_IDS
        if (baseSlug !in reservedOrUsed) return baseSlug
        var suffix = 2
        while (true) {
            val tail = "_$suffix"
            val candidate = baseSlug.take(MAX_ID_LEN - tail.length).trim('_') + tail
            if (candidate !in reservedOrUsed) return candidate
            suffix++
        }
    }

    private fun allocateUniqueFileName(rawName: String, usedNames: MutableSet<String>): String {
        val lower = rawName.lowercase(Locale.ROOT)
        if (usedNames.add(lower)) return rawName
        val dot = rawName.lastIndexOf('.')
        val stem = if (dot > 0) rawName.substring(0, dot) else rawName
        val ext = if (dot > 0) rawName.substring(dot) else ""
        var i = 2
        while (true) {
            val candidate = "${stem}_$i$ext"
            if (usedNames.add(candidate.lowercase(Locale.ROOT))) return candidate
            i++
        }
    }

    private fun sanitizeFileName(raw: String, fallback: String): String {
        val name = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
        return if (name.isEmpty() || name == "." || name == "..") fallback else name
    }

    private fun normalizeRelPath(raw: String): String =
        raw.replace('\\', '/').trim().trimStart('/')

    private fun isSafeSingleSegment(segment: String): Boolean =
        segment.isNotEmpty() &&
            segment != "." &&
            segment != ".." &&
            !segment.contains('/') &&
            !segment.contains('\\') &&
            SINGLE_SEGMENT_REGEX.matches(segment)

    private fun directorySizeBytes(dir: File): Long =
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun sha256File(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(8192)
        file.inputStream().use { ins ->
            while (true) {
                val read = ins.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().toHex()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    private fun ByteArray.toHex(): String = buildString(size * 2) {
        for (b in this@toHex) {
            val v = b.toInt() and 0xFF
            append(HEX_CHARS[v ushr 4])
            append(HEX_CHARS[v and 0x0F])
        }
    }

    companion object {
        const val INDEX_FILENAME = "index.json"
        const val MOC_FILENAME = "Character.moc3"
        const val MODEL_JSON_FILENAME = "Character.model3.json"
        const val PHYSICS_FILENAME = "Character.physics3.json"
        const val BASE_TEXTURE_REL = "textures/texture_00.png"

        const val MAX_ENTRY_BYTES = 25L * 1024L * 1024L
        const val MAX_TOTAL_BYTES = 100L * 1024L * 1024L
        const val ORPHAN_TEMP_MAX_AGE_MS = 60_000L
        private const val MAX_SUBFOLDER_DEPTH = 3
        private const val MAX_ID_LEN = 40
        private const val MAX_DISPLAY_NAME_LEN = 40
        const val MAX_DESCRIPTION_LEN = 280

        private val storeLock = Any()
        private val DEDUP_BASES = listOf("rem_swimsuit", "rem")
        private val NON_ID_CHAR_REGEX = Regex("[^a-z0-9]+")
        private val MULTI_UNDERSCORE_REGEX = Regex("_+")
        private val SINGLE_SEGMENT_REGEX = Regex("^[a-z0-9_]+$")
        private val MULTI_SPACE_REGEX = Regex("\\s+")
        private val HEX_CHARS = "0123456789abcdef".toCharArray()

        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = true
        }
        private val jsonPretty = Json {
            prettyPrint = true
            encodeDefaults = true
        }

        fun normalizeDescription(raw: String?): String {
            var cleaned = raw
                ?.replace(MULTI_SPACE_REGEX, " ")
                ?.trim()
                .orEmpty()
            while (cleaned.length >= 2 &&
                ((cleaned.startsWith('"') && cleaned.endsWith('"')) ||
                    (cleaned.startsWith('\'') && cleaned.endsWith('\'')))
            ) {
                cleaned = cleaned.substring(1, cleaned.length - 1).trim()
            }
            return cleaned.take(MAX_DESCRIPTION_LEN).trim()
        }

        fun builtInOptions(): List<CostumeOption> = listOf(
            CostumeOption(
                id = CostumePrefsKeys.COSTUME_MAID_ID,
                displayName = "Maid",
                isBuiltIn = true,
                modelUrl = "./characters/rem/Character.model3.json",
                description = "Gaun maid hitam-putih dengan celemek putih berenda lis hitam, lengan terpisah hitam berenda putih, pita leher kecil hitam, bando maid hitam-putih, stoking putih panjang, dan sepatu hitam bertali."
            ),
            CostumeOption(
                id = CostumePrefsKeys.COSTUME_SWIMSUIT_ID,
                displayName = "Swimsuit",
                isBuiltIn = true,
                modelUrl = "./characters/rem_swimsuit/Character.model3.json",
                description = "Baju renang biru motif polkadot dengan rok rumbai biru-putih, pita rumbai biru-putih, kalung emas kecil berliontin kerang, serta aksesori bunga kembang sepatu merah-kuning di rambut."
            )
        )
    }
}
