package com.ecosystemku.assistant.data.audio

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
import java.util.zip.ZipOutputStream

class LocalPiperModelStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeLocalPiperPrefs : LocalPiperPrefs {
        var installed: Boolean = false
        var modelDir: String? = null
        var pendingPathState: String? = null
        var failedReasonState: String? = null
        var crashStrikesState: Int = 0
        var failedAtMsState: Long = 0L

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            if (key == LocalPiperModelStore.KEY_INSTALLED) installed else defaultValue

        override fun getString(key: String): String? =
            if (key == LocalPiperModelStore.KEY_MODEL_DIR) modelDir else null

        override fun saveInstalled(modelDirPath: String) {
            installed = true
            modelDir = modelDirPath
        }

        override fun clear() {
            installed = false
            modelDir = null
            pendingPathState = null
            failedReasonState = null
            crashStrikesState = 0
            failedAtMsState = 0L
        }

        override fun getInitPendingPath(): String? = pendingPathState

        override fun setInitPendingPath(path: String?) {
            pendingPathState = path
        }

        override fun getInitFailedReason(): String? = failedReasonState

        override fun setInitFailedReason(reason: String?) {
            failedReasonState = reason
        }

        override fun getInitCrashStrikes(): Int = crashStrikesState

        override fun setInitCrashStrikes(strikes: Int) {
            crashStrikesState = strikes
        }

        override fun getInitFailedAtMs(): Long = failedAtMsState

        override fun setInitFailedAtMs(timestampMs: Long) {
            failedAtMsState = timestampMs
        }
    }

    private fun buildZip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                if (!name.endsWith("/")) {
                    zos.write(data)
                }
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Test
    fun validFlatZipInstallsAndPersistsStatus() {
        val filesDir = tempFolder.newFolder("files")
        val modelsRoot = File(filesDir, "tts_models")
        val targetDir = File(modelsRoot, "rem_id")
        val prefs = FakeLocalPiperPrefs()

        val zipBytes = buildZip(
            listOf(
                "rem_id.onnx" to byteArrayOf(1, 2, 3, 4),
                "tokens.txt" to "a 0\nb 1\n".toByteArray(),
                "espeak-ng-data/" to ByteArray(0),
                "espeak-ng-data/phontab" to byteArrayOf(9, 8, 7)
            )
        )

        var unloadCalled = false
        val result = LocalPiperZipExtractor.extractAndInstall(
            zipStream = ByteArrayInputStream(zipBytes),
            modelsRootDir = modelsRoot,
            targetDir = targetDir,
            prefs = prefs,
            onBeforeReplace = { unloadCalled = true }
        )

        assertTrue(result.isSuccess)
        assertTrue(unloadCalled)
        val status = result.getOrThrow()
        assertTrue(status.isInstalled)
        assertEquals(targetDir.absolutePath, status.modelDirPath)
        assertEquals("Aktif: rem_id.onnx", status.displayLabel)
        assertEquals(4L, status.modelFileSizeBytes)
        assertTrue(File(targetDir, "rem_id.onnx").isFile)
        assertTrue(File(targetDir, "tokens.txt").isFile)
        assertTrue(File(targetDir, "espeak-ng-data/phontab").isFile)
        assertTrue(prefs.installed)
        assertEquals(targetDir.absolutePath, prefs.modelDir)
    }

    @Test
    fun validSingleWrapperFolderZipUnwrapsAndInstalls() {
        val filesDir = tempFolder.newFolder("files")
        val modelsRoot = File(filesDir, "tts_models")
        val targetDir = File(modelsRoot, "rem_id")
        val prefs = FakeLocalPiperPrefs()

        val zipBytes = buildZip(
            listOf(
                "__MACOSX/._rem_id.onnx" to byteArrayOf(0),
                "rem_piper_android_pack/" to ByteArray(0),
                "rem_piper_android_pack/rem_id.onnx" to byteArrayOf(10, 20, 30),
                "rem_piper_android_pack/tokens.txt" to "id 0\n".toByteArray(),
                "rem_piper_android_pack/espeak-ng-data/id_dict" to byteArrayOf(5, 6)
            )
        )

        val result = LocalPiperZipExtractor.extractAndInstall(
            zipStream = ByteArrayInputStream(zipBytes),
            modelsRootDir = modelsRoot,
            targetDir = targetDir,
            prefs = prefs
        )

        assertTrue(result.isSuccess)
        assertTrue(File(targetDir, "rem_id.onnx").isFile)
        assertTrue(File(targetDir, "tokens.txt").isFile)
        assertTrue(File(targetDir, "espeak-ng-data/id_dict").isFile)
        assertFalse(File(targetDir, "rem_piper_android_pack").exists())
    }

    @Test
    fun zipSlipAttackIsRejectedWithoutWritingOutside() {
        val filesDir = tempFolder.newFolder("files")
        val modelsRoot = File(filesDir, "tts_models")
        val targetDir = File(modelsRoot, "rem_id")
        val prefs = FakeLocalPiperPrefs()

        val zipBytes = buildZip(
            listOf(
                "../../evil.txt" to "pwned".toByteArray(),
                "rem_id.onnx" to byteArrayOf(1),
                "tokens.txt" to "a 0".toByteArray(),
                "espeak-ng-data/phontab" to byteArrayOf(1)
            )
        )

        val result = LocalPiperZipExtractor.extractAndInstall(
            zipStream = ByteArrayInputStream(zipBytes),
            modelsRootDir = modelsRoot,
            targetDir = targetDir,
            prefs = prefs
        )

        assertTrue(result.isFailure)
        assertFalse(File(tempFolder.root, "evil.txt").exists())
        assertFalse(File(filesDir, "evil.txt").exists())
        assertFalse(targetDir.exists())
        assertFalse(prefs.installed)
    }

    @Test
    fun incompleteZipFailsValidationAndPreservesExistingModel() {
        val filesDir = tempFolder.newFolder("files")
        val modelsRoot = File(filesDir, "tts_models")
        val targetDir = File(modelsRoot, "rem_id")
        val prefs = FakeLocalPiperPrefs()

        val initialZip = buildZip(
            listOf(
                "rem_id.onnx" to "ORIGINAL_MODEL".toByteArray(),
                "tokens.txt" to "orig 0\n".toByteArray(),
                "espeak-ng-data/phontab" to byteArrayOf(1, 2)
            )
        )
        assertTrue(
            LocalPiperZipExtractor.extractAndInstall(
                ByteArrayInputStream(initialZip),
                modelsRoot,
                targetDir,
                prefs
            ).isSuccess
        )

        val brokenZip = buildZip(
            listOf(
                "rem_id.onnx" to "BROKEN_MODEL".toByteArray(),
                "tokens.txt" to "broken 0\n".toByteArray(),
                "espeak-ng-data/" to ByteArray(0)
            )
        )

        var replaceCalled = false
        val failedResult = LocalPiperZipExtractor.extractAndInstall(
            zipStream = ByteArrayInputStream(brokenZip),
            modelsRootDir = modelsRoot,
            targetDir = targetDir,
            prefs = prefs,
            onBeforeReplace = { replaceCalled = true }
        )

        assertTrue(failedResult.isFailure)
        assertFalse(replaceCalled)
        assertTrue(
            failedResult.exceptionOrNull()?.message?.contains("espeak-ng-data", ignoreCase = true) == true
        )
        assertEquals("ORIGINAL_MODEL", File(targetDir, "rem_id.onnx").readText())
        val leftoverStaging = modelsRoot.listFiles()?.filter { it.name.startsWith(".staging_") }.orEmpty()
        assertTrue(leftoverStaging.isEmpty())
    }

    @Test
    fun stalePrefsSelfHealWhenFilesDeletedAndDeleteModelCleansUp() {
        val filesDir = tempFolder.newFolder("files")
        val modelsRoot = File(filesDir, "tts_models")
        val targetDir = File(modelsRoot, "rem_id")
        val prefs = FakeLocalPiperPrefs()

        val validZip = buildZip(
            listOf(
                "rem_id.onnx" to byteArrayOf(1, 2, 3),
                "tokens.txt" to "a 0\n".toByteArray(),
                "espeak-ng-data/phontab" to byteArrayOf(7)
            )
        )
        assertTrue(
            LocalPiperZipExtractor.extractAndInstall(
                ByteArrayInputStream(validZip),
                modelsRoot,
                targetDir,
                prefs
            ).isSuccess
        )

        // Simulate external deletion of rem_id.onnx
        File(targetDir, "rem_id.onnx").delete()
        val healedStatus = LocalPiperZipExtractor.readStatus(targetDir, prefs)
        assertFalse(healedStatus.isInstalled)
        assertNull(healedStatus.modelDirPath)
        assertEquals("Belum terpasang", healedStatus.displayLabel)
        assertFalse(prefs.installed)

        // Reinstall and verify deleteModel cleans everything
        assertTrue(
            LocalPiperZipExtractor.extractAndInstall(
                ByteArrayInputStream(validZip),
                modelsRoot,
                targetDir,
                prefs
            ).isSuccess
        )
        var beforeDeleteCalled = false
        LocalPiperZipExtractor.deleteModel(targetDir, prefs) { beforeDeleteCalled = true }
        assertTrue(beforeDeleteCalled)
        assertFalse(targetDir.exists())
        assertFalse(prefs.installed)
        assertNull(prefs.modelDir)
        assertEquals("Belum terpasang", LocalPiperZipExtractor.readStatus(targetDir, prefs).displayLabel)
    }

    @Test
    fun commitStagedModelRestoresBackupWhenPostCopyValidationFails() {
        val filesDir = tempFolder.newFolder("files")
        val modelsRoot = File(filesDir, "tts_models")
        val targetDir = File(modelsRoot, "rem_id")
        val prefs = FakeLocalPiperPrefs()

        val originalZip = buildZip(
            listOf(
                "rem_id.onnx" to "ORIGINAL_MODEL".toByteArray(),
                "tokens.txt" to "orig 0\n".toByteArray(),
                "espeak-ng-data/phontab" to byteArrayOf(1, 2)
            )
        )
        assertTrue(
            LocalPiperZipExtractor.extractAndInstall(
                ByteArrayInputStream(originalZip),
                modelsRoot,
                targetDir,
                prefs
            ).isSuccess
        )

        // Simulate a staged dir whose rem_id.onnx is deleted right before commit, forcing post-swap failure
        val stagingDir = File(modelsRoot, ".staging_broken").apply { mkdirs() }
        File(stagingDir, "tokens.txt").writeText("new 0\n")
        File(stagingDir, "espeak-ng-data").mkdirs()
        File(stagingDir, "espeak-ng-data/phontab").writeBytes(byteArrayOf(3, 4))

        val result = LocalPiperZipExtractor.commitStagedModel(
            staged = LocalPiperZipExtractor.StagedValidationResult(
                stagingDir = stagingDir,
                resolvedRoot = stagingDir
            ),
            modelsRootDir = modelsRoot,
            targetDir = targetDir,
            prefs = prefs
        )

        assertTrue(result.isFailure)
        assertTrue(targetDir.isDirectory)
        assertEquals("ORIGINAL_MODEL", File(targetDir, "rem_id.onnx").readText())
        assertTrue(prefs.installed)
    }

    @Test
    fun nativeInitCrashLoopGuardQuarantinesOnlyAfterConsecutiveKillsAndResetsOnClearOrSuccess() {
        val prefs = FakeLocalPiperPrefs()
        val path = "/data/user/0/com.ecosystemku.assistant/files/tts_models/rem_id"
        val t0 = 1_000_000L

        assertNull(LocalPiperZipExtractor.consumeCrashLoopIfPending(prefs, path, t0))

        LocalPiperZipExtractor.beginNativeInitAttempt(prefs, path)
        assertEquals(path, prefs.getInitPendingPath())

        // Normal Kotlin exception clears pending without quarantining auto-prewarm
        LocalPiperZipExtractor.markNativeInitKotlinFailure(prefs)
        assertNull(prefs.getInitPendingPath())
        assertNull(LocalPiperZipExtractor.consumeCrashLoopIfPending(prefs, path, t0))

        // Satu kali proses mati di tengah init (mis. app di-swipe) TIDAK boleh mengarantina Piper
        LocalPiperZipExtractor.beginNativeInitAttempt(prefs, path)
        assertNull(LocalPiperZipExtractor.consumeCrashLoopIfPending(prefs, path, t0))
        assertEquals(1, prefs.getInitCrashStrikes())
        assertNull(prefs.getInitFailedReason())

        // Kill kedua berturut-turut -> karantina
        LocalPiperZipExtractor.beginNativeInitAttempt(prefs, path)
        val quarantined = LocalPiperZipExtractor.consumeCrashLoopIfPending(prefs, path, t0)
        assertEquals(LocalPiperZipExtractor.DEFAULT_CRASH_LOOP_MESSAGE, quarantined)
        assertNull(prefs.getInitPendingPath())
        assertEquals(LocalPiperZipExtractor.DEFAULT_CRASH_LOOP_MESSAGE, prefs.getInitFailedReason())

        // Masih dalam cooldown -> tetap dikarantina
        assertEquals(
            LocalPiperZipExtractor.DEFAULT_CRASH_LOOP_MESSAGE,
            LocalPiperZipExtractor.consumeCrashLoopIfPending(prefs, path, t0 + 1_000L)
        )

        // Manual retry / clear removes quarantine
        LocalPiperZipExtractor.clearInitFailure(prefs)
        assertNull(LocalPiperZipExtractor.consumeCrashLoopIfPending(prefs, path, t0))
        assertEquals(0, prefs.getInitCrashStrikes())
    }

    @Test
    fun quarantineExpiresAfterCooldownAndLegacyQuarantineWithoutTimestampSelfHeals() {
        val prefs = FakeLocalPiperPrefs()
        val path = "/models/rem_id"
        val t0 = 5_000_000L

        prefs.setInitFailedReason(LocalPiperZipExtractor.DEFAULT_CRASH_LOOP_MESSAGE)
        prefs.setInitFailedAtMs(t0)
        assertEquals(
            LocalPiperZipExtractor.DEFAULT_CRASH_LOOP_MESSAGE,
            LocalPiperZipExtractor.consumeCrashLoopIfPending(
                prefs, path, t0 + LocalPiperZipExtractor.QUARANTINE_COOLDOWN_MS - 1L
            )
        )
        assertNull(
            LocalPiperZipExtractor.consumeCrashLoopIfPending(
                prefs, path, t0 + LocalPiperZipExtractor.QUARANTINE_COOLDOWN_MS
            )
        )
        assertNull(prefs.getInitFailedReason())

        // Karantina lama (versi sebelumnya) tanpa timestamp tidak boleh permanen
        prefs.setInitFailedReason(LocalPiperZipExtractor.DEFAULT_CRASH_LOOP_MESSAGE)
        prefs.setInitFailedAtMs(0L)
        assertNull(LocalPiperZipExtractor.consumeCrashLoopIfPending(prefs, path, t0))
    }

    @Test
    fun nativeInitSuccessResetsCrashStrikes() {
        val prefs = FakeLocalPiperPrefs()
        val path = "/models/rem_id"
        LocalPiperZipExtractor.beginNativeInitAttempt(prefs, path)
        assertNull(LocalPiperZipExtractor.consumeCrashLoopIfPending(prefs, path, 1L))
        assertEquals(1, prefs.getInitCrashStrikes())

        LocalPiperZipExtractor.markNativeInitSuccess(prefs)
        assertEquals(0, prefs.getInitCrashStrikes())

        LocalPiperZipExtractor.beginNativeInitAttempt(prefs, path)
        assertNull(LocalPiperZipExtractor.consumeCrashLoopIfPending(prefs, path, 2L))
        assertNull(prefs.getInitFailedReason())
    }

    @Test
    fun bilingualZipInstallsBothIndonesianAndEnglishModelsAndReportsIdPlusEnStatus() {
        val filesDir = tempFolder.newFolder("files")
        val modelsRoot = File(filesDir, "tts_models")
        val targetDir = File(modelsRoot, "rem_id")
        val prefs = FakeLocalPiperPrefs()

        val zipBytes = buildZip(
            listOf(
                "rem_piper_bilingual_pack/" to ByteArray(0),
                "rem_piper_bilingual_pack/rem_id.onnx" to byteArrayOf(1, 2, 3, 4),
                "rem_piper_bilingual_pack/rem_id.onnx.json" to "{}".toByteArray(),
                "rem_piper_bilingual_pack/tokens.txt" to "_ 0\n^ 1\n$ 2\n  3\na 4\n".toByteArray(),
                "rem_piper_bilingual_pack/rem_en.onnx" to byteArrayOf(5, 6, 7, 8, 9, 10),
                "rem_piper_bilingual_pack/rem_en.onnx.json" to "{}".toByteArray(),
                "rem_piper_bilingual_pack/tokens_en.txt" to "_ 0\n^ 1\n$ 2\n  3\naɪ 4\n".toByteArray(),
                "rem_piper_bilingual_pack/espeak-ng-data/phontab" to byteArrayOf(9, 8, 7)
            )
        )

        val result = LocalPiperZipExtractor.extractAndInstall(
            zipStream = ByteArrayInputStream(zipBytes),
            modelsRootDir = modelsRoot,
            targetDir = targetDir,
            prefs = prefs
        )

        assertTrue(result.isSuccess)
        val status = result.getOrThrow()
        assertTrue(status.isInstalled)
        assertTrue(status.hasEnglishModel)
        assertTrue(status.isBilingual)
        assertEquals("Aktif: ID + EN", status.displayLabel)
        assertEquals(4L, status.modelFileSizeBytes)
        assertEquals(6L, status.englishModelFileSizeBytes)
        assertEquals(10L, status.totalModelFileSizeBytes)
        assertTrue(File(targetDir, "rem_en.onnx").isFile)
        assertTrue(File(targetDir, "tokens_en.txt").isFile)

        val reread = LocalPiperZipExtractor.readStatus(targetDir, prefs)
        assertTrue(reread.hasEnglishModel)
        assertEquals("Aktif: ID + EN", reread.displayLabel)
        assertEquals(6L, reread.englishModelFileSizeBytes)
    }

    @Test
    fun partialEnglishAssetsInZipAreRejectedWhileIndonesianOnlyZipRemainsSupported() {
        val filesDir = tempFolder.newFolder("files")
        val modelsRoot = File(filesDir, "tts_models")
        val targetDir = File(modelsRoot, "rem_id")
        val prefs = FakeLocalPiperPrefs()

        val brokenBilingualZip = buildZip(
            listOf(
                "rem_id.onnx" to byteArrayOf(1, 2, 3),
                "tokens.txt" to "_ 0\n^ 1\n$ 2\n".toByteArray(),
                "rem_en.onnx" to byteArrayOf(4, 5, 6),
                "espeak-ng-data/phontab" to byteArrayOf(7)
            )
        )

        val failedRes = LocalPiperZipExtractor.extractAndInstall(
            zipStream = ByteArrayInputStream(brokenBilingualZip),
            modelsRootDir = modelsRoot,
            targetDir = targetDir,
            prefs = prefs
        )

        assertTrue(failedRes.isFailure)
        assertTrue(failedRes.exceptionOrNull()?.message?.contains("tokens_en.txt") == true)
        assertFalse(targetDir.exists())
    }
}

