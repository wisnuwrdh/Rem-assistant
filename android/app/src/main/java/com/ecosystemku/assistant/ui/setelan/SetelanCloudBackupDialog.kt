package com.ecosystemku.assistant.ui.setelan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ecosystemku.assistant.data.cloud.CloudBackupUiState
import com.ecosystemku.assistant.data.cloud.CloudRestoreFetchResult
import com.ecosystemku.assistant.ui.components.RemAlertDialog
import com.ecosystemku.assistant.ui.components.RemAlertTone
import com.ecosystemku.assistant.ui.components.RemInputDialog
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.EditorialSerif
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun CloudBackupDialog(
    cloudState: CloudBackupUiState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefreshInfo: () -> Unit,
    onBackupNow: () -> Unit,
    onPrepareRestore: suspend () -> CloudRestoreFetchResult,
    onDecryptBytes: (ByteArray, String) -> Result<ByteArray>,
    onImportPlainZip: suspend (ByteArray, Boolean) -> Unit,
    onSetAutoSchedule: (String, Boolean) -> Unit,
    onSetPassphrase: (String) -> Unit,
    onShowBanner: (String) -> Unit,
    onDismiss: () -> Unit,
    includeCostumesInCloudBackup: Boolean = false,
    customCostumeCount: Int = 0,
    customCostumeBytes: Long = 0L,
    onSetIncludeCostumesInCloudBackup: (Boolean) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("in", "ID")) }

    var showRestoreModeDialog by remember { mutableStateOf(false) }
    var pendingRestoreReplace by remember { mutableStateOf(false) }
    var pendingEncryptedPayload by remember { mutableStateOf<ByteArray?>(null) }
    var restorePassInput by remember { mutableStateOf("") }
    var restorePassError by remember { mutableStateOf<String?>(null) }
    var isDecrypting by remember { mutableStateOf(false) }

    var showPassphraseDialog by remember { mutableStateOf(false) }
    var passphraseInput by remember { mutableStateOf("") }
    var passphraseConfirm by remember { mutableStateOf("") }
    var passphraseReveal by remember { mutableStateOf(false) }
    var passphraseError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(cloudState.connected) {
        if (cloudState.connected) {
            onRefreshInfo()
        }
    }

    fun launchCloudRestore(replaceAll: Boolean) {
        showRestoreModeDialog = false
        pendingRestoreReplace = replaceAll
        scope.launch {
            when (val res = onPrepareRestore()) {
                is CloudRestoreFetchResult.Ready -> onImportPlainZip(res.zipBytes, replaceAll)
                is CloudRestoreFetchResult.NeedsPassphrase -> {
                    restorePassInput = ""
                    restorePassError = if (res.wrongSavedPassphrase) "Passphrase tersimpan tidak cocok." else null
                    isDecrypting = false
                    pendingEncryptedPayload = res.encryptedBytes
                }
                CloudRestoreFetchResult.NeedsReauth -> onShowBanner("Sesi Google Drive berakhir, silakan hubungkan ulang.")
                is CloudRestoreFetchResult.Error -> onShowBanner(res.message)
            }
        }
    }

    if (showRestoreModeDialog) {
        RemAlertDialog(
            title = "Mode Restore Cloud",
            description = "Merge: tambahkan data cloud yang belum ada di HP.\nReplace: ganti total data modul saat ini dengan backup cloud.",
            confirmText = "Merge",
            secondaryConfirmText = "Replace",
            dismissText = "Batal",
            tone = RemAlertTone.INFO,
            badgeIcon = Icons.Outlined.Settings,
            onConfirm = { launchCloudRestore(replaceAll = false) },
            onSecondaryConfirm = { launchCloudRestore(replaceAll = true) },
            onDismiss = { showRestoreModeDialog = false }
        )
    }

    pendingEncryptedPayload?.let { encBytes ->
        RemInputDialog(
            subtitle = "Passphrase Cadangan Cloud",
            value = restorePassInput,
            onValueChange = {
                restorePassInput = it
                restorePassError = null
            },
            placeholder = "Passphrase…",
            helperText = if (isDecrypting) {
                "Mendekripsi cadangan terenkripsi…"
            } else {
                "File backup di Google Drive terenkripsi AES-256-GCM. Masukkan passphrase untuk mendekripsi."
            },
            errorText = restorePassError,
            isSecret = true,
            confirmText = if (isDecrypting) "Membuka…" else "Buka & Restore",
            dismissText = "Batal",
            confirmEnabled = restorePassInput.isNotBlank() && !isDecrypting,
            onConfirm = {
                if (isDecrypting) return@RemInputDialog
                val pass = restorePassInput
                isDecrypting = true
                restorePassError = null
                scope.launch {
                    val decRes = withContext(Dispatchers.Default) {
                        onDecryptBytes(encBytes, pass)
                    }
                    isDecrypting = false
                    decRes.onSuccess { plainZip ->
                        pendingEncryptedPayload = null
                        onImportPlainZip(plainZip, pendingRestoreReplace)
                    }.onFailure {
                        restorePassError = "Passphrase salah atau file rusak."
                    }
                }
            },
            onDismiss = {
                if (!isDecrypting) {
                    pendingEncryptedPayload = null
                }
            }
        )
    }

    if (showPassphraseDialog) {
        AlertDialog(
            onDismissRequest = { showPassphraseDialog = false },
            containerColor = SecondarySurface,
            title = {
                Text("Enkripsi Passphrase Cloud", fontFamily = EditorialSerif, fontSize = 20.sp, color = TextPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Mengunci seluruh arsip ZIP v3 dengan AES-256-GCM sebelum diunggah ke Google Drive. Penting: jika lupa passphrase, cadangan cloud tidak bisa didekripsi.",
                        fontFamily = UiSans,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = SemanticWarning.copy(alpha = 0.95f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (passphraseInput.isEmpty()) {
                                Text("Passphrase baru (min. 4 karakter)", fontFamily = UiSans, fontSize = 12.5.sp, color = TextSubtle)
                            }
                            BasicTextField(
                                value = passphraseInput,
                                onValueChange = {
                                    passphraseInput = it
                                    passphraseError = null
                                },
                                singleLine = true,
                                visualTransformation = if (passphraseReveal) VisualTransformation.None else PasswordVisualTransformation(),
                                textStyle = TextStyle(fontFamily = UiSans, fontSize = 13.sp, color = TextPrimary),
                                cursorBrush = SolidColor(AccentBlue),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Icon(
                            imageVector = if (passphraseReveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = "Tampilkan",
                            tint = TextMuted,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { passphraseReveal = !passphraseReveal }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        if (passphraseConfirm.isEmpty()) {
                            Text("Ulangi passphrase", fontFamily = UiSans, fontSize = 12.5.sp, color = TextSubtle)
                        }
                        BasicTextField(
                            value = passphraseConfirm,
                            onValueChange = {
                                passphraseConfirm = it
                                passphraseError = null
                            },
                            singleLine = true,
                            visualTransformation = if (passphraseReveal) VisualTransformation.None else PasswordVisualTransformation(),
                            textStyle = TextStyle(fontFamily = UiSans, fontSize = 13.sp, color = TextPrimary),
                            cursorBrush = SolidColor(AccentBlue),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (!passphraseError.isNullOrBlank()) {
                        Text(passphraseError!!, fontFamily = UiSans, fontSize = 11.sp, color = SemanticDanger)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val p = passphraseInput.trim()
                        when {
                            p.length < 4 -> passphraseError = "Passphrase minimal 4 karakter."
                            p != passphraseConfirm.trim() -> passphraseError = "Konfirmasi passphrase tidak cocok."
                            else -> {
                                onSetPassphrase(p)
                                showPassphraseDialog = false
                                onShowBanner("Enkripsi passphrase cloud diaktifkan")
                            }
                        }
                    }
                ) {
                    Text("Simpan", color = AccentBlue, fontFamily = UiSans, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPassphraseDialog = false }) {
                    Text("Batal", color = TextMuted, fontFamily = UiSans)
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DominantBg)
                .statusBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DominantBg.copy(alpha = 0.96f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ElevatedSurface)
                        .border(1.dp, BorderLight, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Kembali",
                        tint = TextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Cloud Backup",
                        fontFamily = UiSans,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Google Drive • appDataFolder",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        color = TextMuted
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ElevatedSurface)
                        .border(1.dp, BorderLight, CircleShape)
                        .clickable(enabled = cloudState.connected && !cloudState.isSyncing) { onRefreshInfo() },
                    contentAlignment = Alignment.Center
                ) {
                    if (cloudState.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = AccentBlue
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Segarkan Info Cloud",
                            tint = if (cloudState.connected) TextPrimary else TextSubtle,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Status Koneksi & Remote Info
                SettingsSection(
                    title = "KONEKSI GOOGLE DRIVE",
                    badgeText = if (cloudState.connected) "Terhubung" else null
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = cloudState.lastStatusLabel,
                            fontFamily = UiSans,
                            fontSize = 12.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = "Backup cloud terakhir: ${cloudState.lastBackupLabel}",
                            fontFamily = UiSans,
                            fontSize = 11.5.sp,
                            color = TextMuted
                        )

                        cloudState.remoteBackupInfo?.let { info ->
                            val remoteStamp = if (info.modifiedAtMs > 0L) dateFmt.format(Date(info.modifiedAtMs)) else "-"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ElevatedSurface)
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${info.fileName} (${formatCloudSize(info.sizeBytes)})",
                                        fontFamily = UiSans,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Di Drive: $remoteStamp",
                                        fontFamily = UiSans,
                                        fontSize = 10.5.sp,
                                        color = TextMuted
                                    )
                                }
                                if (info.encrypted) {
                                    NestedPill {
                                        Text("REMC1", fontFamily = UiSans, fontSize = 10.sp, color = AccentBlue)
                                    }
                                }
                            }
                        }

                        if (!cloudState.connected) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AccentBlue)
                                    .clickable(enabled = !cloudState.isSyncing, onClick = onConnect)
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Hubungkan Google Drive",
                                    fontFamily = UiSans,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DominantBg
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SemanticDanger.copy(alpha = 0.08f))
                                    .border(1.dp, SemanticDanger.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                    .clickable(enabled = !cloudState.isSyncing, onClick = onDisconnect)
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Putuskan Koneksi Drive",
                                    fontFamily = UiSans,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = SemanticDanger
                                )
                            }
                        }
                    }
                }

                // Aksi Manual
                SettingsSection(title = "SINKRONISASI MANUAL") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (cloudState.connected) ElevatedSurface else ElevatedSurface.copy(alpha = 0.5f))
                                    .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
                                    .clickable(enabled = cloudState.connected && !cloudState.isSyncing, onClick = onBackupNow)
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Outlined.CloudUpload, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                                    Text("Cadangkan", fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (cloudState.connected) TextPrimary else TextSubtle)
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (cloudState.connected) ElevatedSurface else ElevatedSurface.copy(alpha = 0.5f))
                                    .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
                                    .clickable(enabled = cloudState.connected && !cloudState.isSyncing) {
                                        showRestoreModeDialog = true
                                    }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Outlined.CloudDownload, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                    Text("Pulihkan", fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (cloudState.connected) TextPrimary else TextSubtle)
                                }
                            }
                        }
                        Text(
                            text = "Mencadangkan seluruh memori, obrolan, dan 7 modul produktivitas (ZIP v3). API Key LLM/TTS tidak ikut diunggah.",
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = TextMuted
                        )
                    }
                }

                // Auto-Backup WorkManager
                SettingsSection(title = "AUTO-BACKUP TERJADWAL") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("off" to "Mati", "daily" to "Harian", "weekly" to "Mingguan").forEach { (key, label) ->
                                val active = cloudState.autoSchedule == key
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) AccentBlue.copy(alpha = 0.2f) else ElevatedSurface)
                                        .border(1.dp, if (active) AccentBlue.copy(alpha = 0.6f) else BorderSubtle, RoundedCornerShape(10.dp))
                                        .clickable {
                                            onSetAutoSchedule(key, cloudState.wifiOnly)
                                        }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = UiSans,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) AccentBlue else TextMuted
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSetAutoSchedule(cloudState.autoSchedule, !cloudState.wifiOnly) },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Hanya via Wi-Fi", fontFamily = UiSans, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                                Text("Hemat kuota seluler saat auto-backup berjalan", fontFamily = UiSans, fontSize = 11.sp, color = TextMuted)
                            }
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(24.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (cloudState.wifiOnly) AccentBlue else ElevatedSurface)
                                    .border(1.dp, if (cloudState.wifiOnly) AccentBlue else BorderLight, RoundedCornerShape(50))
                                    .padding(3.dp),
                                contentAlignment = if (cloudState.wifiOnly) Alignment.CenterEnd else Alignment.CenterStart
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(if (cloudState.wifiOnly) DominantBg else TextMuted)
                                )
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSetIncludeCostumesInCloudBackup(!includeCostumesInCloudBackup) },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text(
                                        text = "Sertakan Kostum di Cloud Backup",
                                        fontFamily = UiSans,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = if (customCostumeCount > 0) {
                                            "$customCostumeCount kostum impor • ${formatCostumeSizeMb(customCostumeBytes)}"
                                        } else {
                                            "Belum ada kostum impor"
                                        },
                                        fontFamily = UiSans,
                                        fontSize = 11.sp,
                                        color = TextMuted
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(42.dp)
                                        .height(24.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (includeCostumesInCloudBackup) AccentBlue else ElevatedSurface)
                                        .border(1.dp, if (includeCostumesInCloudBackup) AccentBlue else BorderLight, RoundedCornerShape(50))
                                        .padding(3.dp),
                                    contentAlignment = if (includeCostumesInCloudBackup) Alignment.CenterEnd else Alignment.CenterStart
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(if (includeCostumesInCloudBackup) DominantBg else TextMuted)
                                    )
                                }
                            }
                            Text(
                                text = "Berlaku untuk backup Drive manual maupun terjadwal karena menimpa 1 file yang sama.",
                                fontFamily = UiSans,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                color = TextMuted
                            )
                            if (includeCostumesInCloudBackup && customCostumeBytes > 25L * 1024L * 1024L) {
                                Text(
                                    text = "Total kostum melebihi 25 MB — upload & enkripsi cloud bisa lebih lambat atau berat di RAM.",
                                    fontFamily = UiSans,
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.sp,
                                    color = SemanticWarning
                                )
                            }
                        }
                    }
                }

                // Enkripsi Passphrase
                SettingsSection(
                    title = "ENKRIPSI PASSPHRASE (OPSIONAL)",
                    badgeText = if (cloudState.encryptionEnabled) "AES-256" else null
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (cloudState.encryptionEnabled) {
                                "Aktif: Seluruh file ZIP dikunci AES-256-GCM sebelum diunggah."
                            } else {
                                "Nonaktif: ZIP v3 diunggah tanpa password tambahan (hanya link privat LinkKu yang terenkripsi PIN)."
                            },
                            fontFamily = UiSans,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = TextMuted
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ElevatedSurface)
                                    .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
                                    .clickable {
                                        passphraseInput = ""
                                        passphraseConfirm = ""
                                        passphraseError = null
                                        showPassphraseDialog = true
                                    }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (cloudState.encryptionEnabled) "Ubah Passphrase" else "Aktifkan Passphrase",
                                    fontFamily = UiSans,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AccentBlue
                                )
                            }
                            if (cloudState.encryptionEnabled) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SemanticDanger.copy(alpha = 0.08f))
                                        .border(1.dp, SemanticDanger.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                        .clickable {
                                            onSetPassphrase("")
                                            onShowBanner("Enkripsi passphrase cloud dinonaktifkan")
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Matikan",
                                        fontFamily = UiSans,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = SemanticDanger
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatCloudSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    return String.format(Locale.US, "%.2f MB", kb / 1024.0)
}
