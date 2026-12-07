package com.ecosystemku.assistant.data.audio

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

data class LocalPiperModelStatus(
    val isInstalled: Boolean = false,
    val modelDirPath: String? = null,
    val modelFileSizeBytes: Long = 0L
) {
    val displayLabel: String
        get() = if (isInstalled) "Aktif: ${LocalPiperZipExtractor.MODEL_FILENAME}" else "Belum terpasang"
}

interface LocalPiperPrefs {
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun getString(key: String): String?
    fun saveInstalled(modelDirPath: String)
    fun clear()
}

private class SharedPrefsLocalPiperPrefs(
    private val prefs: SharedPreferences
) : LocalPiperPrefs {
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun getString(key: String): String? =
        prefs.getString(key, null)

    override fun saveInstalled(modelDirPath: String) {
        prefs.edit()
            .putBoolean(LocalPiperModelStore.KEY_INSTALLED, true)
            .putString(LocalPiperModelStore.KEY_MODEL_DIR, modelDirPath)
            .apply()
    }

    override fun clear() {
        prefs.edit()
            .remove(LocalPiperModelStore.KEY_INSTALLED)
            .remove(LocalPiperModelStore.KEY_MODEL_DIR)
            .apply()
    }
}

object LocalPiperZipExtractor {
    const val MODEL_FILENAME = "rem_id.onnx"
    const val TOKENS_FILENAME = "tokens.txt"
    const val ESPEAK_DIRNAME = "espeak-ng-data"

    private const val COPY_BUFFER_SIZE = 16 * 1024

    internal data class StagedValidationResult(
        val stagingDir: File,
        val resolvedRoot: File
    )

    fun isValidModelDir(dir: File): Boolean = findMissingAssets(dir).isEmpty()

    fun findMissingAssets(dir: File): List<String> {
        if (!dir.isDirectory) {
            return listOf(MODEL_FILENAME, TOKENS_FILENAME, "$ESPEAK_DIRNAME/")
        }
        val missing = mutableListOf<String>()
        val modelFile = File(dir, MODEL_FILENAME)
        if (!modelFile.isFile || modelFile.length() <= 0L) {
            missing += MODEL_FILENAME
        }
        val tokensFile = File(dir, TOKENS_FILENAME)
        if (!tokensFile.isFile || tokensFile.length() <= 0L) {
            missing += TOKENS_FILENAME
        }
        val espeakDir = File(dir, ESPEAK_DIRNAME)
        val hasEspeakContents = espeakDir.isDirectory &&
            espeakDir.walkTopDown().any { it.isFile && it.length() > 0L }
        if (!hasEspeakContents) {
            missing += "$ESPEAK_DIRNAME/ (kosong atau tidak ditemukan)"
        }
        return missing
    }

    fun readStatus(targetDir: File, prefs: LocalPiperPrefs): LocalPiperModelStatus {
        val prefInstalled = prefs.getBoolean(LocalPiperModelStore.KEY_INSTALLED, false)
        val savedPath = prefs.getString(LocalPiperModelStore.KEY_MODEL_DIR)?.trim()?.takeIf { it.isNotEmpty() }
        val candidateDir = if (savedPath != null && File(savedPath).isDirectory) File(savedPath) else targetDir

        if (isValidModelDir(candidateDir)) {
            if (!prefInstalled || savedPath != candidateDir.absolutePath) {
                prefs.saveInstalled(candidateDir.absolutePath)
            }
            val modelFile = File(candidateDir, MODEL_FILENAME)
            return LocalPiperModelStatus(
                isInstalled = true,
                modelDirPath = candidateDir.absolutePath,
                modelFileSizeBytes = modelFile.length()
            )
        }

        if (prefInstalled || savedPath != null) {
            prefs.clear()
        }
        return LocalPiperModelStatus(isInstalled = false)
    }

    fun deleteModel(
        targetDir: File,
        prefs: LocalPiperPrefs,
        onBeforeDelete: () -> Unit = {}
    ) {
        onBeforeDelete()
        if (targetDir.exists()) {
            targetDir.deleteRecursively()
        }
        prefs.clear()
    }

    fun extractAndInstall(
        zipStream: InputStream,
        modelsRootDir: File,
        targetDir: File,
        prefs: LocalPiperPrefs,
        onBeforeReplace: () -> Unit = {}
    ): Result<LocalPiperModelStatus> {
        val staged = stageAndValidate(zipStream, modelsRootDir).getOrElse { err ->
            return Result.failure(err)
        }
        return try {
            onBeforeReplace()
            commitStagedModel(staged, modelsRootDir, targetDir, prefs)
        } finally {
            staged.stagingDir.deleteRecursively()
        }
    }

    internal fun stageAndValidate(
        zipStream: InputStream,
        modelsRootDir: File
    ): Result<StagedValidationResult> {
        modelsRootDir.mkdirs()
        val stagingDir = File(modelsRootDir, ".staging_${System.currentTimeMillis()}_${System.nanoTime()}")
        if (!stagingDir.mkdirs() && !stagingDir.isDirectory) {
            return Result.failure(IllegalStateException("Gagal membuat direktori sementara untuk ekstraksi model."))
        }

        return try {
            val canonicalRoot = stagingDir.canonicalPath
            var extractedEntries = 0
            val buffer = ByteArray(COPY_BUFFER_SIZE)

            ZipInputStream(BufferedInputStream(zipStream)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                    if (normalizedName.isBlank() || shouldIgnoreZipEntry(normalizedName)) {
                        zis.closeEntry()
                        continue
                    }
                    if (normalizedName.split('/').any { it == ".." }) {
                        throw SecurityException("Entri ZIP tidak aman (Zip Slip): ${entry.name}")
                    }

                    val destFile = File(stagingDir, normalizedName)
                    val canonicalDest = destFile.canonicalPath
                    if (canonicalDest != canonicalRoot &&
                        !canonicalDest.startsWith(canonicalRoot + File.separator)
                    ) {
                        throw SecurityException("Entri ZIP keluar dari direktori target: ${entry.name}")
                    }

                    if (entry.isDirectory) {
                        destFile.mkdirs()
                    } else {
                        destFile.parentFile?.mkdirs()
                        destFile.outputStream().use { out ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                out.write(buffer, 0, read)
                            }
                        }
                        extractedEntries++
                    }
                    zis.closeEntry()
                }
            }

            if (extractedEntries == 0) {
                throw IllegalArgumentException("File ZIP kosong atau bukan paket ZIP model yang valid.")
            }

            val resolvedRoot = resolveAssetRoot(stagingDir)
            val missing = findMissingAssets(resolvedRoot)
            if (missing.isNotEmpty()) {
                throw IllegalArgumentException(
                    "Paket model tidak lengkap. File/folder wajib tidak ditemukan: ${missing.joinToString(", ")}"
                )
            }

            Result.success(StagedValidationResult(stagingDir = stagingDir, resolvedRoot = resolvedRoot))
        } catch (t: Throwable) {
            stagingDir.deleteRecursively()
            Result.failure(t)
        }
    }

    internal fun commitStagedModel(
        staged: StagedValidationResult,
        modelsRootDir: File,
        targetDir: File,
        prefs: LocalPiperPrefs
    ): Result<LocalPiperModelStatus> {
        val backupDir = File(modelsRootDir, ".backup_${System.currentTimeMillis()}_${System.nanoTime()}")
        var movedOldToBackup = false
        return try {
            targetDir.parentFile?.mkdirs()
            if (targetDir.exists()) {
                if (targetDir.renameTo(backupDir)) {
                    movedOldToBackup = true
                } else {
                    targetDir.deleteRecursively()
                }
            }

            if (!staged.resolvedRoot.renameTo(targetDir)) {
                if (!staged.resolvedRoot.copyRecursively(targetDir, overwrite = true)) {
                    throw IllegalStateException("Gagal memindahkan model tervalidasi ke ${targetDir.absolutePath}")
                }
            }

            val missingAfterSwap = findMissingAssets(targetDir)
            if (missingAfterSwap.isNotEmpty()) {
                throw IllegalStateException("Validasi pasca-salin gagal: ${missingAfterSwap.joinToString(", ")}")
            }

            if (movedOldToBackup) {
                backupDir.deleteRecursively()
            }
            prefs.saveInstalled(targetDir.absolutePath)
            val modelFile = File(targetDir, MODEL_FILENAME)
            Result.success(
                LocalPiperModelStatus(
                    isInstalled = true,
                    modelDirPath = targetDir.absolutePath,
                    modelFileSizeBytes = modelFile.length()
                )
            )
        } catch (t: Throwable) {
            if (movedOldToBackup && backupDir.exists()) {
                if (targetDir.exists()) {
                    targetDir.deleteRecursively()
                }
                backupDir.renameTo(targetDir)
            }
            Result.failure(t)
        } finally {
            if (backupDir.exists() && targetDir.exists()) {
                backupDir.deleteRecursively()
            }
            staged.stagingDir.deleteRecursively()
        }
    }

    private fun shouldIgnoreZipEntry(normalizedName: String): Boolean {
        val segments = normalizedName.split('/')
        if (segments.any { it == "__MACOSX" }) return true
        val fileName = segments.lastOrNull { it.isNotEmpty() }.orEmpty()
        return fileName.startsWith("._")
    }

    private fun resolveAssetRoot(stagingDir: File): File {
        if (findMissingAssets(stagingDir).isEmpty()) return stagingDir
        val children = stagingDir.listFiles()?.filter { it.name != "__MACOSX" }.orEmpty()
        if (children.size == 1 && children[0].isDirectory) {
            return children[0]
        }
        return stagingDir
    }
}

class LocalPiperModelStore(context: Context) {
    private val appContext = context.applicationContext
    private val modelsRootDir = File(appContext.filesDir, "tts_models")
    val modelDir: File = File(modelsRootDir, "rem_id")
    private val prefs: LocalPiperPrefs = SharedPrefsLocalPiperPrefs(
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    fun readStatus(): LocalPiperModelStatus =
        LocalPiperZipExtractor.readStatus(modelDir, prefs)

    suspend fun importFromUri(
        uri: Uri,
        onBeforeReplace: suspend () -> Unit = {}
    ): Result<LocalPiperModelStatus> = withContext(Dispatchers.IO) {
        val staged = runCatching {
            val stream = appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Tidak dapat membuka file ZIP yang dipilih.")
            stream.use { input ->
                LocalPiperZipExtractor.stageAndValidate(input, modelsRootDir).getOrThrow()
            }
        }.getOrElse { err ->
            return@withContext Result.failure(err)
        }

        try {
            onBeforeReplace()
            LocalPiperZipExtractor.commitStagedModel(
                staged = staged,
                modelsRootDir = modelsRootDir,
                targetDir = modelDir,
                prefs = prefs
            )
        } finally {
            staged.stagingDir.deleteRecursively()
        }
    }

    suspend fun deleteModel(onBeforeDelete: suspend () -> Unit = {}): LocalPiperModelStatus =
        withContext(Dispatchers.IO) {
            onBeforeDelete()
            LocalPiperZipExtractor.deleteModel(modelDir, prefs)
            readStatus()
        }

    companion object {
        private const val PREFS_NAME = "asisten_prefs"
        const val KEY_INSTALLED = "local_piper_installed"
        const val KEY_MODEL_DIR = "local_piper_model_dir"
    }
}
