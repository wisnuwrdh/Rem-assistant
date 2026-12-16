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
    val modelFileSizeBytes: Long = 0L,
    val hasEnglishModel: Boolean = false,
    val englishModelFileSizeBytes: Long = 0L
) {
    val isBilingual: Boolean
        get() = isInstalled && hasEnglishModel

    val totalModelFileSizeBytes: Long
        get() = modelFileSizeBytes + englishModelFileSizeBytes

    val displayLabel: String
        get() = when {
            !isInstalled -> "Belum terpasang"
            hasEnglishModel -> "Aktif: ID + EN"
            else -> "Aktif: ${LocalPiperZipExtractor.MODEL_FILENAME}"
        }
}

interface LocalPiperPrefs {
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun getString(key: String): String?
    fun saveInstalled(modelDirPath: String)
    fun clear()
    fun getInitPendingPath(): String? = null
    fun setInitPendingPath(path: String?) {}
    fun getInitFailedReason(): String? = null
    fun setInitFailedReason(reason: String?) {}
    fun getInitCrashStrikes(): Int = 0
    fun setInitCrashStrikes(strikes: Int) {}
    fun getInitFailedAtMs(): Long = 0L
    fun setInitFailedAtMs(timestampMs: Long) {}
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
            .remove(LocalPiperModelStore.KEY_INIT_PENDING_PATH)
            .remove(LocalPiperModelStore.KEY_INIT_FAILED_REASON)
            .remove(LocalPiperModelStore.KEY_INIT_CRASH_STRIKES)
            .remove(LocalPiperModelStore.KEY_INIT_FAILED_AT_MS)
            .apply()
    }

    override fun getInitPendingPath(): String? =
        prefs.getString(LocalPiperModelStore.KEY_INIT_PENDING_PATH, null)

    override fun setInitPendingPath(path: String?) {
        val editor = prefs.edit()
        if (path.isNullOrBlank()) {
            editor.remove(LocalPiperModelStore.KEY_INIT_PENDING_PATH)
        } else {
            editor.putString(LocalPiperModelStore.KEY_INIT_PENDING_PATH, path)
        }
        editor.commit()
    }

    override fun getInitFailedReason(): String? =
        prefs.getString(LocalPiperModelStore.KEY_INIT_FAILED_REASON, null)

    override fun setInitFailedReason(reason: String?) {
        val editor = prefs.edit()
        if (reason.isNullOrBlank()) {
            editor.remove(LocalPiperModelStore.KEY_INIT_FAILED_REASON)
        } else {
            editor.putString(LocalPiperModelStore.KEY_INIT_FAILED_REASON, reason)
        }
        editor.commit()
    }

    override fun getInitCrashStrikes(): Int =
        prefs.getInt(LocalPiperModelStore.KEY_INIT_CRASH_STRIKES, 0)

    override fun setInitCrashStrikes(strikes: Int) {
        val editor = prefs.edit()
        if (strikes <= 0) {
            editor.remove(LocalPiperModelStore.KEY_INIT_CRASH_STRIKES)
        } else {
            editor.putInt(LocalPiperModelStore.KEY_INIT_CRASH_STRIKES, strikes)
        }
        editor.commit()
    }

    override fun getInitFailedAtMs(): Long =
        prefs.getLong(LocalPiperModelStore.KEY_INIT_FAILED_AT_MS, 0L)

    override fun setInitFailedAtMs(timestampMs: Long) {
        val editor = prefs.edit()
        if (timestampMs <= 0L) {
            editor.remove(LocalPiperModelStore.KEY_INIT_FAILED_AT_MS)
        } else {
            editor.putLong(LocalPiperModelStore.KEY_INIT_FAILED_AT_MS, timestampMs)
        }
        editor.commit()
    }
}

object LocalPiperZipExtractor {
    const val MODEL_FILENAME = "rem_id.onnx"
    const val MODEL_JSON_FILENAME = "rem_id.onnx.json"
    const val TOKENS_FILENAME = "tokens.txt"
    const val EN_MODEL_FILENAME = "rem_en.onnx"
    const val EN_MODEL_JSON_FILENAME = "rem_en.onnx.json"
    const val EN_TOKENS_FILENAME = "tokens_en.txt"
    const val ESPEAK_DIRNAME = "espeak-ng-data"

    private const val COPY_BUFFER_SIZE = 16 * 1024

    internal data class StagedValidationResult(
        val stagingDir: File,
        val resolvedRoot: File
    )

    fun isValidModelDir(dir: File): Boolean = findMissingAssets(dir).isEmpty()

    fun hasAnyEnglishAsset(dir: File): Boolean {
        if (!dir.isDirectory) return false
        return File(dir, EN_MODEL_FILENAME).exists() ||
            File(dir, EN_TOKENS_FILENAME).exists() ||
            File(dir, EN_MODEL_JSON_FILENAME).exists()
    }

    fun hasEnglishAssets(dir: File): Boolean {
        if (!dir.isDirectory) return false
        val enModel = File(dir, EN_MODEL_FILENAME)
        val enTokens = File(dir, EN_TOKENS_FILENAME)
        return enModel.isFile && enModel.length() > 0L &&
            enTokens.isFile && enTokens.length() > 0L
    }

    fun findMissingEnglishAssets(dir: File): List<String> {
        if (!dir.isDirectory) {
            return listOf(EN_MODEL_FILENAME, EN_TOKENS_FILENAME)
        }
        val missing = mutableListOf<String>()
        val enModel = File(dir, EN_MODEL_FILENAME)
        if (!enModel.isFile || enModel.length() <= 0L) {
            missing += EN_MODEL_FILENAME
        }
        val enTokens = File(dir, EN_TOKENS_FILENAME)
        if (!enTokens.isFile || enTokens.length() <= 0L) {
            missing += EN_TOKENS_FILENAME
        }
        return missing
    }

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
        if (hasAnyEnglishAsset(dir)) {
            missing += findMissingEnglishAssets(dir)
        }
        return missing
    }

    internal fun buildInstalledStatus(dir: File): LocalPiperModelStatus {
        val modelFile = File(dir, MODEL_FILENAME)
        val hasEn = hasEnglishAssets(dir)
        val enModelFile = File(dir, EN_MODEL_FILENAME)
        return LocalPiperModelStatus(
            isInstalled = true,
            modelDirPath = dir.absolutePath,
            modelFileSizeBytes = modelFile.length(),
            hasEnglishModel = hasEn,
            englishModelFileSizeBytes = if (hasEn && enModelFile.isFile) enModelFile.length() else 0L
        )
    }

    fun readStatus(targetDir: File, prefs: LocalPiperPrefs): LocalPiperModelStatus {
        val prefInstalled = prefs.getBoolean(LocalPiperModelStore.KEY_INSTALLED, false)
        val savedPath = prefs.getString(LocalPiperModelStore.KEY_MODEL_DIR)?.trim()?.takeIf { it.isNotEmpty() }
        val candidateDir = if (savedPath != null && File(savedPath).isDirectory) File(savedPath) else targetDir

        if (isValidModelDir(candidateDir)) {
            if (!prefInstalled || savedPath != candidateDir.absolutePath) {
                prefs.saveInstalled(candidateDir.absolutePath)
            }
            return buildInstalledStatus(candidateDir)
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
            Result.success(buildInstalledStatus(targetDir))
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

    internal const val DEFAULT_CRASH_LOOP_MESSAGE =
        "Inisialisasi mesin Piper lokal sebelumnya terhenti mendadak. Impor ulang paket model atau coba uji ulang di Setelan."

    /** Jumlah init native terhenti berturut-turut sebelum Piper dikarantina. */
    internal const val MAX_CRASH_STRIKES = 2

    /** Setelah masa ini karantina kedaluwarsa dan Piper dicoba lagi otomatis. */
    internal const val QUARANTINE_COOLDOWN_MS = 10L * 60L * 1000L

    fun beginNativeInitAttempt(prefs: LocalPiperPrefs, modelDirPath: String) {
        prefs.setInitPendingPath(modelDirPath)
    }

    fun markNativeInitSuccess(prefs: LocalPiperPrefs) {
        prefs.setInitPendingPath(null)
        prefs.setInitFailedReason(null)
        prefs.setInitCrashStrikes(0)
        prefs.setInitFailedAtMs(0L)
    }

    fun markNativeInitKotlinFailure(prefs: LocalPiperPrefs) {
        prefs.setInitPendingPath(null)
    }

    fun consumeCrashLoopIfPending(
        prefs: LocalPiperPrefs,
        modelDirPath: String,
        nowMs: Long = System.currentTimeMillis()
    ): String? {
        val pending = prefs.getInitPendingPath()?.trim()
        if (!pending.isNullOrEmpty() && pending == modelDirPath) {
            // Proses mati di tengah init native. Bisa jadi crash sungguhan, bisa juga hanya
            // app di-swipe/dibunuh sistem, jadi baru dikarantina bila terulang berturut-turut.
            prefs.setInitPendingPath(null)
            val strikes = prefs.getInitCrashStrikes() + 1
            if (strikes >= MAX_CRASH_STRIKES) {
                prefs.setInitCrashStrikes(0)
                prefs.setInitFailedReason(DEFAULT_CRASH_LOOP_MESSAGE)
                prefs.setInitFailedAtMs(nowMs)
                return DEFAULT_CRASH_LOOP_MESSAGE
            }
            prefs.setInitCrashStrikes(strikes)
        }
        val reason = prefs.getInitFailedReason()?.takeIf { it.isNotBlank() } ?: return null
        val failedAt = prefs.getInitFailedAtMs()
        val expired = failedAt <= 0L || nowMs - failedAt >= QUARANTINE_COOLDOWN_MS
        if (expired) {
            prefs.setInitFailedReason(null)
            prefs.setInitFailedAtMs(0L)
            return null
        }
        return reason
    }

    fun clearInitFailure(prefs: LocalPiperPrefs) {
        prefs.setInitPendingPath(null)
        prefs.setInitFailedReason(null)
        prefs.setInitCrashStrikes(0)
        prefs.setInitFailedAtMs(0L)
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

    fun beginNativeInitAttempt(modelDirPath: String) {
        LocalPiperZipExtractor.beginNativeInitAttempt(prefs, modelDirPath)
    }

    fun markNativeInitSuccess() {
        LocalPiperZipExtractor.markNativeInitSuccess(prefs)
    }

    fun markNativeInitKotlinFailure() {
        LocalPiperZipExtractor.markNativeInitKotlinFailure(prefs)
    }

    fun consumeCrashLoopIfPending(modelDirPath: String): String? =
        LocalPiperZipExtractor.consumeCrashLoopIfPending(prefs, modelDirPath)

    fun clearInitFailure() {
        LocalPiperZipExtractor.clearInitFailure(prefs)
    }

    suspend fun importFromUri(
        uri: Uri,
        onBeforeReplace: suspend () -> Unit = {}
    ): Result<LocalPiperModelStatus> = withContext(Dispatchers.IO) {
        val staged = runCatching {
            val stream = appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Tidak dapat membuka file ZIP yang dipilih.")
            val extracted = stream.use { input ->
                LocalPiperZipExtractor.stageAndValidate(input, modelsRootDir).getOrThrow()
            }
            try {
                LocalPiperOnnxMetadataHelper.prepareAndValidateForSherpa(extracted.resolvedRoot)
                extracted
            } catch (t: Throwable) {
                extracted.stagingDir.deleteRecursively()
                throw t
            }
        }.getOrElse { err ->
            return@withContext Result.failure(err)
        }

        try {
            onBeforeReplace()
            val committed = LocalPiperZipExtractor.commitStagedModel(
                staged = staged,
                modelsRootDir = modelsRootDir,
                targetDir = modelDir,
                prefs = prefs
            )
            if (committed.isSuccess) {
                LocalPiperZipExtractor.clearInitFailure(prefs)
            }
            committed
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
        const val KEY_INIT_PENDING_PATH = "local_piper_init_pending_path"
        const val KEY_INIT_FAILED_REASON = "local_piper_init_failed_reason"
        const val KEY_INIT_CRASH_STRIKES = "local_piper_init_crash_strikes"
        const val KEY_INIT_FAILED_AT_MS = "local_piper_init_failed_at_ms"
    }
}
