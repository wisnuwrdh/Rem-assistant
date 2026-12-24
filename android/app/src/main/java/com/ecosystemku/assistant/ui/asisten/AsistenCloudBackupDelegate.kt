package com.ecosystemku.assistant.ui.asisten

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import com.ecosystemku.assistant.data.backup.EcosystemBackupRepository
import com.ecosystemku.assistant.data.backup.EcosystemZipImportResult
import com.ecosystemku.assistant.data.cloud.CloudAuthResult
import com.ecosystemku.assistant.data.cloud.CloudBackupCrypto
import com.ecosystemku.assistant.data.cloud.CloudBackupPrefsKeys
import com.ecosystemku.assistant.data.cloud.CloudBackupUiState
import com.ecosystemku.assistant.data.cloud.CloudRestoreFetchResult
import com.ecosystemku.assistant.data.cloud.CloudSyncResult
import com.ecosystemku.assistant.data.cloud.GoogleDriveBackupClient
import com.ecosystemku.assistant.data.cloud.CloudBackupInfo
import com.ecosystemku.assistant.data.local.ApiKeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Delegasi untuk backup/restore ZIP ekosistem v3, enkripsi passphrase,
 * otorisasi OAuth Google Drive, serta unggah/unduh cadangan cloud.
 */
internal class AsistenCloudBackupDelegate(
    private val appContext: Context,
    private val asistenPrefs: SharedPreferences,
    private val backupRepository: EcosystemBackupRepository,
    private val googleDriveClient: GoogleDriveBackupClient,
    private val onSyncSkillsAfterImport: suspend () -> Unit,
    private val onRefreshAfterZipImport: suspend (latestSessionId: Long?) -> Unit,
    private val onRefreshAsistenPrefs: () -> Unit,
    private val updateCloudState: ((CloudBackupUiState) -> CloudBackupUiState) -> Unit,
    private val onSyncCostumesAfterImport: suspend () -> Unit = {}
) {

    suspend fun buildEcosystemZipBytes(): ByteArray {
        val includeCostumes = asistenPrefs.getBoolean(
            com.ecosystemku.assistant.live2d.CostumePrefsKeys.PREF_INCLUDE_COSTUMES_MANUAL,
            true
        )
        val bytes = backupRepository.buildEcosystemZipBytes(
            updateLocalStamp = true,
            includeCostumes = includeCostumes
        )
        onRefreshAsistenPrefs()
        return bytes
    }

    suspend fun importEcosystemZipBytes(
        zipBytes: ByteArray,
        replaceAll: Boolean,
        linkkuPin: String? = null
    ): EcosystemZipImportResult {
        val res = backupRepository.importEcosystemZipBytes(zipBytes, replaceAll, linkkuPin)
        if (res is EcosystemZipImportResult.Success) {
            onSyncSkillsAfterImport()
            onSyncCostumesAfterImport()
            onRefreshAfterZipImport(res.latestSessionId)
        }
        return res
    }

    suspend fun connectGoogleDrive(): CloudAuthResult {
        val res = googleDriveClient.authorizeInteractive()
        if (res is CloudAuthResult.Authorized) {
            persistCloudStatus(
                status = "Terhubung ke Google Drive",
                connected = true
            )
            refreshCloudRemoteInfo()
        }
        return res
    }

    suspend fun handleGoogleDriveAuthIntent(data: Intent?): CloudAuthResult {
        val res = googleDriveClient.extractTokenFromIntent(data)
        when (res) {
            is CloudAuthResult.Authorized -> {
                persistCloudStatus(
                    status = "Terhubung ke Google Drive",
                    connected = true
                )
                refreshCloudRemoteInfo()
            }
            is CloudAuthResult.Failure -> {
                persistCloudStatus(status = res.message)
            }
            is CloudAuthResult.NeedsResolution -> Unit
        }
        return res
    }

    fun disconnectGoogleDrive() {
        persistCloudStatus(
            status = "Terputus dari Google Drive",
            connected = false,
            clearRemoteInfo = true
        )
    }

    suspend fun refreshCloudRemoteInfo() {
        updateCloudState { it.copy(isSyncing = true) }
        when (val res = googleDriveClient.getRemoteBackupInfo()) {
            is CloudSyncResult.Success -> {
                updateCloudState {
                    it.copy(
                        connected = true,
                        remoteBackupInfo = res.data,
                        isSyncing = false
                    )
                }
            }
            CloudSyncResult.NeedsReauth -> {
                persistCloudStatus(
                    status = "Perlu hubungkan ulang Google Drive",
                    connected = false,
                    syncing = false
                )
            }
            is CloudSyncResult.Failure -> {
                persistCloudStatus(
                    status = res.message,
                    syncing = false
                )
            }
        }
    }

    suspend fun backupToCloudNow(): String {
        updateCloudState { it.copy(isSyncing = true) }
        return try {
            val includeCostumes = asistenPrefs.getBoolean(
                com.ecosystemku.assistant.live2d.CostumePrefsKeys.PREF_INCLUDE_COSTUMES_CLOUD,
                false
            )
            val zipBytes = backupRepository.buildEcosystemZipBytes(
                updateLocalStamp = false,
                includeCostumes = includeCostumes
            )
            val passphrase = ApiKeyStore.getCloudPassphrase(appContext)
            val (payload, encrypted) = if (passphrase.isNotEmpty()) {
                CloudBackupCrypto.encrypt(zipBytes, passphrase) to true
            } else {
                zipBytes to false
            }

            when (val res = googleDriveClient.uploadBackup(payload, encrypted)) {
                is CloudSyncResult.Success -> {
                    val stamp = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("in", "ID")).format(Date())
                    asistenPrefs.edit()
                        .putLong(
                            CloudBackupPrefsKeys.PREF_REMOTE_SIZE,
                            res.data.sizeBytes.takeIf { it > 0L } ?: payload.size.toLong()
                        )
                        .putBoolean(CloudBackupPrefsKeys.PREF_REMOTE_ENCRYPTED, encrypted)
                        .apply()
                    persistCloudStatus(
                        status = "Cadangan terakhir berhasil ($stamp)",
                        connected = true,
                        lastBackup = stamp,
                        remoteInfo = res.data,
                        syncing = false
                    )
                    "Cadangan berhasil diunggah ke Google Drive"
                }
                CloudSyncResult.NeedsReauth -> {
                    persistCloudStatus(
                        status = "Izin Google Drive habis. Hubungkan ulang.",
                        connected = false,
                        syncing = false
                    )
                    "Izin Google Drive habis, silakan hubungkan ulang akun"
                }
                is CloudSyncResult.Failure -> {
                    persistCloudStatus(
                        status = res.message,
                        syncing = false
                    )
                    res.message
                }
            }
        } catch (t: Throwable) {
            val msg = "Gagal membuat cadangan cloud: ${t.message}"
            persistCloudStatus(
                status = msg,
                syncing = false
            )
            msg
        }
    }

    suspend fun prepareCloudRestore(): CloudRestoreFetchResult {
        updateCloudState { it.copy(isSyncing = true) }
        return try {
            val remoteInfo = when (val infoRes = googleDriveClient.getRemoteBackupInfo()) {
                is CloudSyncResult.Success -> infoRes.data
                CloudSyncResult.NeedsReauth -> {
                    persistCloudStatus(
                        status = "Izin Google Drive habis. Hubungkan ulang.",
                        connected = false
                    )
                    return CloudRestoreFetchResult.NeedsReauth
                }
                is CloudSyncResult.Failure -> return CloudRestoreFetchResult.Error(infoRes.message)
            } ?: return CloudRestoreFetchResult.Error("Belum ada file cadangan tersimpan di Google Drive")

            updateCloudState { it.copy(remoteBackupInfo = remoteInfo) }

            when (val dl = googleDriveClient.downloadBackup(remoteInfo.fileId)) {
                is CloudSyncResult.Success -> {
                    val rawBytes = dl.data
                    if (CloudBackupCrypto.isEncrypted(rawBytes)) {
                        val savedPass = ApiKeyStore.getCloudPassphrase(appContext)
                        if (savedPass.isNotEmpty()) {
                            val dec = runCatching { CloudBackupCrypto.decrypt(rawBytes, savedPass) }.getOrNull()
                            if (dec != null) {
                                CloudRestoreFetchResult.Ready(dec)
                            } else {
                                CloudRestoreFetchResult.NeedsPassphrase(rawBytes, wrongSavedPassphrase = true)
                            }
                        } else {
                            CloudRestoreFetchResult.NeedsPassphrase(rawBytes, wrongSavedPassphrase = false)
                        }
                    } else {
                        CloudRestoreFetchResult.Ready(rawBytes)
                    }
                }
                CloudSyncResult.NeedsReauth -> CloudRestoreFetchResult.NeedsReauth
                is CloudSyncResult.Failure -> CloudRestoreFetchResult.Error(dl.message)
            }
        } finally {
            updateCloudState { it.copy(isSyncing = false) }
        }
    }

    fun decryptCloudBytesWithPassphrase(encryptedBytes: ByteArray, passphrase: String): Result<ByteArray> =
        runCatching { CloudBackupCrypto.decrypt(encryptedBytes, passphrase) }

    fun setCloudAutoSchedule(schedule: String, wifiOnly: Boolean) {
        asistenPrefs.edit()
            .putString(CloudBackupPrefsKeys.PREF_AUTO_SCHEDULE, schedule)
            .putBoolean(CloudBackupPrefsKeys.PREF_WIFI_ONLY, wifiOnly)
            .apply()
        onRefreshAsistenPrefs()
    }

    fun setCloudPassphrase(passphrase: String) {
        ApiKeyStore.setCloudPassphrase(passphrase, appContext)
        onRefreshAsistenPrefs()
    }

    private fun persistCloudStatus(
        status: String,
        connected: Boolean? = null,
        lastBackup: String? = null,
        remoteInfo: CloudBackupInfo? = null,
        clearRemoteInfo: Boolean = false,
        syncing: Boolean? = null
    ) {
        asistenPrefs.edit().apply {
            if (connected != null) putBoolean(CloudBackupPrefsKeys.PREF_CONNECTED, connected)
            if (lastBackup != null) putString(CloudBackupPrefsKeys.PREF_LAST_BACKUP, lastBackup)
            putString(CloudBackupPrefsKeys.PREF_LAST_STATUS, status)
        }.apply()

        if (remoteInfo != null || clearRemoteInfo || syncing != null) {
            updateCloudState { current ->
                current.copy(
                    remoteBackupInfo = when {
                        clearRemoteInfo -> null
                        remoteInfo != null -> remoteInfo
                        else -> current.remoteBackupInfo
                    },
                    isSyncing = syncing ?: current.isSyncing
                )
            }
        }
        onRefreshAsistenPrefs()
    }
}
