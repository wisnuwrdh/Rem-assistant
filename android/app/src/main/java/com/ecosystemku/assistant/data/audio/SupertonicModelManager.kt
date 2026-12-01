package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

class SupertonicModelManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val modelRootDir = File(appContext.filesDir, MODEL_REL_DIR)
    private val stagingDir = File(appContext.filesDir, "${MODEL_REL_DIR}_staging")

    fun getStatus(): SupertonicModelStatus {
        val voicesDir = File(modelRootDir, VOICE_STYLES_DIR)
        val voices = voicesDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json", ignoreCase = true) && it.length() > 0L }
            ?.map { it.name.removeSuffix(".json") }
            ?.sortedWith(compareBy<String> { !it.startsWith("F") }.thenBy { it })
            .orEmpty()

        val missing = REQUIRED_CORE_FILES.filter { name ->
            val f = File(modelRootDir, name)
            !f.isFile || f.length() <= 0L
        }.toMutableList()
        if (voices.isEmpty()) {
            missing.add("voice_styles/*.json")
        }

        val installed = missing.isEmpty()
        val savedVoice = prefs.getString(PREF_SELECTED_VOICE, "F1")?.trim().orEmpty()
        val resolvedVoice = when {
            voices.isEmpty() -> savedVoice.ifBlank { "F1" }
            savedVoice in voices -> savedVoice
            "F1" in voices -> "F1"
            else -> voices.first()
        }
        if (installed && resolvedVoice != savedVoice) {
            prefs.edit().putString(PREF_SELECTED_VOICE, resolvedVoice).apply()
        }

        val totalBytes = if (modelRootDir.exists()) {
            modelRootDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } else 0L

        return SupertonicModelStatus(
            isInstalled = installed,
            availableVoices = voices,
            selectedVoice = resolvedVoice,
            totalSizeBytes = totalBytes,
            missingFiles = missing
        )
    }

    fun getSelectedVoice(): String = getStatus().selectedVoice

    fun setSelectedVoice(voice: String) {
        val clean = voice.trim()
        if (clean.isNotEmpty()) {
            prefs.edit().putString(PREF_SELECTED_VOICE, clean).apply()
        }
    }

    fun resolveVoiceStyleFile(voice: String): File? {
        val voicesDir = File(modelRootDir, VOICE_STYLES_DIR)
        val exact = File(voicesDir, "$voice.json")
        if (exact.isFile && exact.length() > 0L) return exact
        return voicesDir.listFiles()
            ?.firstOrNull { it.isFile && it.name.endsWith(".json", ignoreCase = true) && it.length() > 0L }
    }

    suspend fun importFromZip(uri: Uri): Result<SupertonicModelStatus> = withContext(Dispatchers.IO) {
        runCatching {
            prepareCleanStaging()
            val stream = appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("File ZIP tidak dapat dibuka")
            stream.use { raw ->
                ZipInputStream(raw.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val relTarget = mapArchiveEntryTarget(entry.name)
                            if (relTarget != null) {
                                val outFile = safeResolveStaging(relTarget)
                                outFile.parentFile?.mkdirs()
                                outFile.outputStream().use { out -> zis.copyTo(out) }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
            finalizeStagingAndCheck()
        }.onFailure {
            stagingDir.deleteRecursively()
        }
    }

    suspend fun importFromFolderTree(treeUri: Uri): Result<SupertonicModelStatus> = withContext(Dispatchers.IO) {
        runCatching {
            prepareCleanStaging()
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            copyTreeRecursive(treeUri = treeUri, docId = rootDocId, relPrefix = "", depth = 0)
            finalizeStagingAndCheck()
        }.onFailure {
            stagingDir.deleteRecursively()
        }
    }

    suspend fun deleteModel(): SupertonicModelStatus = withContext(Dispatchers.IO) {
        stagingDir.deleteRecursively()
        modelRootDir.deleteRecursively()
        getStatus()
    }

    private fun prepareCleanStaging() {
        stagingDir.deleteRecursively()
        stagingDir.mkdirs()
        File(stagingDir, VOICE_STYLES_DIR).mkdirs()
    }

    private fun safeResolveStaging(relPath: String): File {
        val target = File(stagingDir, relPath)
        val stagingCanon = stagingDir.canonicalPath
        val targetCanon = target.canonicalPath
        require(targetCanon.startsWith("$stagingCanon${File.separator}")) {
            "Path tidak valid dalam arsip: $relPath"
        }
        return target
    }

    private fun copyTreeRecursive(treeUri: Uri, docId: String, relPrefix: String, depth: Int) {
        if (depth > 4) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val childId = cursor.getString(idIdx) ?: continue
                val childName = cursor.getString(nameIdx) ?: continue
                val mime = cursor.getString(mimeIdx).orEmpty()
                val childRel = if (relPrefix.isEmpty()) childName else "$relPrefix/$childName"
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    copyTreeRecursive(treeUri, childId, childRel, depth + 1)
                } else {
                    val mapped = mapArchiveEntryTarget(childRel) ?: continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    val outFile = safeResolveStaging(mapped)
                    outFile.parentFile?.mkdirs()
                    appContext.contentResolver.openInputStream(docUri)?.use { input: InputStream ->
                        outFile.outputStream().use { out -> input.copyTo(out) }
                    }
                }
            }
        }
    }

    private fun finalizeStagingAndCheck(): SupertonicModelStatus {
        val missing = REQUIRED_CORE_FILES.filter { name ->
            val f = File(stagingDir, name)
            !f.isFile || f.length() <= 0L
        }.toMutableList()
        val voicesCount = File(stagingDir, VOICE_STYLES_DIR)
            .listFiles()
            ?.count { it.isFile && it.name.endsWith(".json", ignoreCase = true) && it.length() > 0L }
            ?: 0
        if (voicesCount == 0) {
            missing.add("voice_styles/*.json")
        }
        if (missing.isNotEmpty()) {
            throw IllegalStateException("File model Supertonic tidak lengkap: ${missing.joinToString(", ")}")
        }

        modelRootDir.deleteRecursively()
        modelRootDir.parentFile?.mkdirs()
        if (!stagingDir.renameTo(modelRootDir)) {
            stagingDir.copyRecursively(modelRootDir, overwrite = true)
            stagingDir.deleteRecursively()
        }
        return getStatus()
    }

    companion object {
        private const val PREFS_NAME = "supertonic_prefs"
        private const val PREF_SELECTED_VOICE = "selected_voice"
        private const val MODEL_REL_DIR = "tts_models/supertonic3"
        private const val VOICE_STYLES_DIR = "voice_styles"
        private val VOICE_FILE_REGEX = Regex("""^[FM]\d+\.json$""", RegexOption.IGNORE_CASE)

        val REQUIRED_CORE_FILES = listOf(
            "duration_predictor.onnx",
            "text_encoder.onnx",
            "vector_estimator.onnx",
            "vocoder.onnx",
            "tts.json",
            "unicode_indexer.json"
        )

        internal fun mapArchiveEntryTarget(rawPath: String): String? {
            val normalized = rawPath.replace('\\', '/').trim('/')
            if (normalized.isEmpty()) return null
            val lowerPath = normalized.lowercase()
            val fileName = normalized.substringAfterLast('/')
            if (fileName.startsWith(".") || lowerPath.startsWith("__macosx/") || lowerPath.contains("/__macosx/")) return null

            val lowerName = fileName.lowercase()
            if (lowerName in REQUIRED_CORE_FILES) {
                return lowerName
            }

            val isVoiceDir = lowerPath.contains("voice_styles/")
            val isPresetVoiceName = VOICE_FILE_REGEX.matches(fileName)
            if ((isVoiceDir || isPresetVoiceName) && lowerName.endsWith(".json")) {
                return "$VOICE_STYLES_DIR/$fileName"
            }
            return null
        }
    }
}
