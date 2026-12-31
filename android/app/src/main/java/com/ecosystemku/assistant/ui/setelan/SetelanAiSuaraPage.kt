package com.ecosystemku.assistant.ui.setelan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.audio.CallSttMode
import com.ecosystemku.assistant.data.audio.LocalPiperModelStatus
import com.ecosystemku.assistant.data.audio.TtsEngineMode
import com.ecosystemku.assistant.data.audio.TtsLanguagePreset
import com.ecosystemku.assistant.data.audio.TtsProviderId
import com.ecosystemku.assistant.data.audio.TtsProviderRegistry
import com.ecosystemku.assistant.data.audio.TwsMicMode
import com.ecosystemku.assistant.data.local.AiConfigField
import com.ecosystemku.assistant.data.local.AiConfigSnapshot
import com.ecosystemku.assistant.data.local.LlmProfileSlot
import com.ecosystemku.assistant.data.local.TtsFieldKind
import com.ecosystemku.assistant.data.network.MaxTokensPreset
import com.ecosystemku.assistant.data.network.ToolCallMode
import com.ecosystemku.assistant.domain.asisten.RemVoiceClipSelector
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import java.util.Locale

/**
 * Konten sub-halaman Setelan -> AI & Suara (Konfigurasi LLM utama/vision,
 * tool calling, max_tokens, provider TTS cloud & Piper offline,
 * Mode Telepon latar belakang/TWS, dan tes koneksi API).
 */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.setelanAiSuaraItems(
    aiConfig: AiConfigSnapshot,
    toolCallMode: ToolCallMode,
    maxTokensPreset: MaxTokensPreset,
    customStyleInstructions: String,
    ttsEngineMode: TtsEngineMode,
    inspectedTtsProvider: TtsProviderId,
    isTestingTts: Boolean,
    ttsStatusMessage: String?,
    ttsStatusOk: Boolean,
    localPiperStatus: LocalPiperModelStatus,
    isImportingLocalPiper: Boolean,
    localPiperError: String?,
    localPiperTestMessage: String?,
    localPiperTestStatusOk: Boolean,
    isTestingApi: Boolean,
    apiConnectionOk: Boolean,
    apiConnectionLabel: String,
    callBackgroundEnabled: Boolean,
    callTwsMicMode: TwsMicMode,
    callSttMode: CallSttMode,
    onEditAiField: (AiConfigField) -> Unit,
    onSetToolCallMode: (ToolCallMode) -> Unit,
    onSetMaxTokensPreset: (MaxTokensPreset) -> Unit,
    onEditCustomStyleInstructions: () -> Unit,
    onSelectLlmProfile: (LlmProfileSlot) -> Unit,
    onSetTtsEngineMode: (TtsEngineMode) -> Unit,
    onSelectInspectedTtsProvider: (TtsProviderId) -> Unit,
    onEditTtsField: (TtsProviderId, TtsFieldKind) -> Unit,
    onEditTtsLanguage: (TtsProviderId, String) -> Unit,
    onSaveTtsFieldValue: (TtsProviderId, TtsFieldKind, String) -> Unit,
    onTestCloudTtsVoice: (TtsProviderId) -> Unit,
    onLaunchLocalPiperZip: () -> Unit,
    onTestLocalPiperVoice: () -> Unit,
    onTestLocalPiperBilingualVoice: () -> Unit,
    onRequestDeleteLocalPiper: () -> Unit,
    onTestApiConnection: () -> Unit,
    onToggleCallBackground: (Boolean) -> Unit,
    onSetCallTwsMicMode: (TwsMicMode) -> Unit,
    onSetCallSttMode: (CallSttMode) -> Unit
) {
    item(key = "ai_suara_main") {
        SettingsSection(title = "AI & SUARA", trailing = "Full Custom") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Profil LLM Aktif untuk Chat",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LlmProfileSlot.entries.forEach { slot ->
                            AiOptionChip(
                                label = aiConfig.labelFor(slot),
                                active = aiConfig.activeChatProfile == slot,
                                onClick = { onSelectLlmProfile(slot) }
                            )
                        }
                    }
                    Text(
                        text = "Chat utama, Mode Telepon, & Overlay memakai profil aktif. Tugas latar belakang (Memori, Otak Digital, Daily OS, IdeKu, Kronik) selalu memakai Profil Utama agar kuota alternatif hemat.",
                        fontFamily = UiSans,
                        fontSize = 10.5.sp,
                        color = TextSubtle
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Profil Utama — ${aiConfig.labelFor(LlmProfileSlot.PRIMARY)} (Default & Latar Belakang)",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextMuted
                    )
                    listOf(
                        AiConfigField.LLM_PRIMARY_LABEL,
                        AiConfigField.LLM_BASE_URL,
                        AiConfigField.LLM_MODEL,
                        AiConfigField.LLM_API_KEY
                    ).forEach { field ->
                        AiConfigRow(
                            label = field.title,
                            displayValue = aiConfig.displayFor(field),
                            filled = aiConfig.isFilled(field),
                            isSecret = field.isSecret,
                            onClick = { onEditAiField(field) }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Profil Alternatif — ${aiConfig.labelFor(LlmProfileSlot.ALT)} (Opsional — khusus chat)",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                    listOf(
                        AiConfigField.LLM_ALT_LABEL,
                        AiConfigField.LLM_ALT_BASE_URL,
                        AiConfigField.LLM_ALT_MODEL,
                        AiConfigField.LLM_ALT_API_KEY
                    ).forEach { field ->
                        AiConfigRow(
                            label = field.title,
                            displayValue = aiConfig.displayFor(field),
                            filled = aiConfig.isFilled(field),
                            isSecret = field.isSecret,
                            onClick = { onEditAiField(field) }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "LLM Vision / Gambar (Opsional — agar model utama tetap hemat)",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                    listOf(
                        AiConfigField.LLM_VISION_MODEL,
                        AiConfigField.LLM_VISION_BASE_URL,
                        AiConfigField.LLM_VISION_API_KEY
                    ).forEach { field ->
                        AiConfigRow(
                            label = field.title,
                            displayValue = aiConfig.displayFor(field),
                            filled = aiConfig.isFilled(field),
                            isSecret = field.isSecret,
                            onClick = { onEditAiField(field) }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Mode Tool Calling AI",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ToolCallMode.entries.forEach { mode ->
                            AiOptionChip(
                                label = mode.label,
                                active = toolCallMode == mode,
                                onClick = { onSetToolCallMode(mode) }
                            )
                        }
                    }
                    Text(
                        text = when (toolCallMode) {
                            ToolCallMode.AUTO -> "Otomatis: kirim skema tool native OpenAI dan otomatis fallback ke tag teks jika tidak didukung."
                            ToolCallMode.NATIVE_TOOLS -> "Tool Native: selalu kirim skema function/tool terstruktur."
                            ToolCallMode.TEXT_TAGS_ONLY -> "Tag Teks: mode klasik berbasis tag teks tersembunyi."
                        },
                        fontFamily = UiSans,
                        fontSize = 10.5.sp,
                        color = TextSubtle
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Panjang Respons LLM (max_tokens)",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MaxTokensPreset.entries.forEach { preset ->
                            AiOptionChip(
                                label = preset.label,
                                active = maxTokensPreset == preset,
                                onClick = { onSetMaxTokensPreset(preset) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Instruksi Gaya Tambahan (Opsional)",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                    val trimmedStyle = customStyleInstructions.replace('\n', ' ').trim()
                    AiConfigRow(
                        label = "Gaya & Persona",
                        displayValue = trimmedStyle.ifEmpty { "Bawaan Rem" },
                        filled = trimmedStyle.isNotEmpty(),
                        isSecret = false,
                        onClick = onEditCustomStyleInstructions
                    )
                    Text(
                        text = "Ditempel setelah persona Rem tanpa menimpa protokol tag ekspresi, pilihan cepat, atau izin tulis modul.",
                        fontFamily = UiSans,
                        fontSize = 10.5.sp,
                        color = TextSubtle
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                Text(
                    text = "Suara Rem (TTS Cloud & Lokal)",
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextMuted
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Mode / Provider Suara",
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TtsEngineMode.entries.forEach { mode ->
                            AiOptionChip(
                                label = mode.label,
                                active = ttsEngineMode == mode,
                                onClick = { onSetTtsEngineMode(mode) }
                            )
                        }
                    }
                    Text(
                        text = ttsEngineMode.description,
                        fontFamily = UiSans,
                        fontSize = 10.5.sp,
                        color = TextSubtle
                    )
                }

                TtsModeDetailSection(
                    aiConfig = aiConfig,
                    ttsEngineMode = ttsEngineMode,
                    inspectedTtsProvider = inspectedTtsProvider,
                    isTestingTts = isTestingTts,
                    ttsStatusMessage = ttsStatusMessage,
                    ttsStatusOk = ttsStatusOk,
                    localPiperStatus = localPiperStatus,
                    onSelectInspectedTtsProvider = onSelectInspectedTtsProvider,
                    onEditTtsField = onEditTtsField,
                    onEditTtsLanguage = onEditTtsLanguage,
                    onSaveTtsFieldValue = onSaveTtsFieldValue,
                    onTestCloudTtsVoice = onTestCloudTtsVoice
                )

                LocalPiperCard(
                    localPiperStatus = localPiperStatus,
                    isImportingLocalPiper = isImportingLocalPiper,
                    isTestingTts = isTestingTts,
                    localPiperError = localPiperError,
                    localPiperTestMessage = localPiperTestMessage,
                    localPiperTestStatusOk = localPiperTestStatusOk,
                    onLaunchLocalPiperZip = onLaunchLocalPiperZip,
                    onTestLocalPiperVoice = onTestLocalPiperVoice,
                    onTestLocalPiperBilingualVoice = onTestLocalPiperBilingualVoice,
                    onRequestDeleteLocalPiper = onRequestDeleteLocalPiper
                )

                ApiConnectionTestBar(
                    isTestingApi = isTestingApi,
                    apiConnectionOk = apiConnectionOk,
                    apiConnectionLabel = apiConnectionLabel,
                    onTestApiConnection = onTestApiConnection
                )
            }
        }
    }

    item(key = "ai_suara_call_tws") {
        SettingsSection(
            title = "MODE TELEPON & TWS",
            badgeText = if (callBackgroundEnabled) "Aktif" else null
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleCallBackground(!callBackgroundEnabled) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Tetap Jalan Saat Layar Mati",
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Jalankan Mode Telepon lewat layanan latar belakang agar ngobrol via TWS tetap hidup saat layar mati (jika mati, balik ke mode layar menyala)",
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                    NotifSwitchPill(checked = callBackgroundEnabled)
                }

                if (callBackgroundEnabled) {
                    HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Mikrofon saat Pakai TWS",
                            fontFamily = UiSans,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextMuted
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TwsMicMode.entries.forEach { mode ->
                                AiOptionChip(
                                    label = mode.label,
                                    active = callTwsMicMode == mode,
                                    onClick = { onSetCallTwsMicMode(mode) }
                                )
                            }
                        }
                        Text(
                            text = callTwsMicMode.description,
                            fontFamily = UiSans,
                            fontSize = 10.5.sp,
                            color = TextSubtle
                        )
                    }

                    HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Pengenal Suara (STT)",
                            fontFamily = UiSans,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextMuted
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CallSttMode.entries.forEach { mode ->
                                AiOptionChip(
                                    label = mode.label,
                                    active = callSttMode == mode,
                                    onClick = { onSetCallSttMode(mode) }
                                )
                            }
                        }
                        Text(
                            text = callSttMode.description,
                            fontFamily = UiSans,
                            fontSize = 10.5.sp,
                            color = TextSubtle
                        )
                    }

                    if (callSttMode == CallSttMode.CLOUD_WHISPER) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Endpoint Cloud STT (Opsional — kosongkan untuk pakai Base URL & API Key LLM utama)",
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextMuted
                            )
                            listOf(
                                AiConfigField.STT_BASE_URL,
                                AiConfigField.STT_MODEL,
                                AiConfigField.STT_API_KEY
                            ).forEach { field ->
                                AiConfigRow(
                                    label = field.title,
                                    displayValue = aiConfig.displayFor(field),
                                    filled = aiConfig.isFilled(field),
                                    isSecret = field.isSecret,
                                    onClick = { onEditAiField(field) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TtsModeDetailSection(
    aiConfig: AiConfigSnapshot,
    ttsEngineMode: TtsEngineMode,
    inspectedTtsProvider: TtsProviderId,
    isTestingTts: Boolean,
    ttsStatusMessage: String?,
    ttsStatusOk: Boolean,
    localPiperStatus: LocalPiperModelStatus,
    onSelectInspectedTtsProvider: (TtsProviderId) -> Unit,
    onEditTtsField: (TtsProviderId, TtsFieldKind) -> Unit,
    onEditTtsLanguage: (TtsProviderId, String) -> Unit,
    onSaveTtsFieldValue: (TtsProviderId, TtsFieldKind, String) -> Unit,
    onTestCloudTtsVoice: (TtsProviderId) -> Unit
) {
    when (ttsEngineMode) {
        TtsEngineMode.CLIPS_ONLY -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElevatedSurface)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Text(
                    text = "Mode Klip Bawaan aktif: Rem hanya memutar ${RemVoiceClipSelector.TOTAL_BUNDLED_CLIPS} klip suara karakter pendek (.mp3) bawaan tanpa memanggil API TTS cloud maupun lokal.",
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    color = TextMuted
                )
            }
        }

        TtsEngineMode.LOCAL_PIPER -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElevatedSurface)
                    .border(
                        1.dp,
                        if (localPiperStatus.isInstalled) SemanticSuccess.copy(alpha = 0.35f)
                        else SemanticWarning.copy(alpha = 0.35f),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(10.dp)
            ) {
                Text(
                    text = when {
                        localPiperStatus.isBilingual ->
                            "Mode Lokal (Piper Dwibahasa ID + EN) aktif: Rem berbicara offline memakai model Indonesia & Inggris di perangkat tanpa internet."
                        localPiperStatus.isInstalled ->
                            "Mode Lokal (Piper ID) aktif: Rem berbicara sepenuhnya offline memakai model Indonesia lokal di perangkat tanpa internet."
                        else ->
                            "Mode Lokal (Piper) dipilih, namun model suara belum terpasang. Impor paket .zip model Piper di kartu di bawah ini."
                    },
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    color = if (localPiperStatus.isInstalled) TextMuted else SemanticWarning
                )
            }
        }

        else -> {
            val activeProviderId = when (ttsEngineMode) {
                TtsEngineMode.ELEVENLABS -> TtsProviderId.ELEVENLABS
                TtsEngineMode.FISH_AUDIO -> TtsProviderId.FISH_AUDIO
                else -> inspectedTtsProvider
            }
            val activeProvider = TtsProviderRegistry.get(activeProviderId)
            val spec = activeProvider.spec
            val providerSnap = aiConfig.ttsSnapshot(activeProviderId)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ElevatedSurface)
                    .border(
                        1.dp,
                        if (providerSnap.isConfigured) SemanticSuccess.copy(alpha = 0.35f) else BorderSubtle,
                        RoundedCornerShape(14.dp)
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (ttsEngineMode == TtsEngineMode.AUTO) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Konfigurasi Provider (Mode Otomatis)",
                            fontFamily = UiSans,
                            fontSize = 10.5.sp,
                            color = TextSubtle
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TtsProviderRegistry.providers.forEach { p ->
                                val selected = activeProviderId == p.id
                                val ready = aiConfig.ttsSnapshot(p.id).isConfigured
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) AccentBlue.copy(alpha = 0.2f) else SecondarySurface)
                                        .border(
                                            1.dp,
                                            if (selected) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { onSelectInspectedTtsProvider(p.id) }
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (ready) SemanticSuccess else TextSubtle)
                                    )
                                    Text(
                                        text = p.spec.displayName,
                                        fontFamily = UiSans,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) AccentBlue else TextMuted
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${spec.displayName} Cloud",
                        fontFamily = UiSans,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    AiStatusBadge(
                        text = if (providerSnap.isConfigured) "Siap · Chat & Call" else "Belum Lengkap",
                        color = if (providerSnap.isConfigured) SemanticSuccess else SemanticWarning
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        TtsFieldKind.API_KEY,
                        TtsFieldKind.VOICE_ID,
                        TtsFieldKind.MODEL,
                        TtsFieldKind.BASE_URL
                    ).forEach { kind ->
                        AiConfigRow(
                            label = "${kind.title} ${spec.displayName}",
                            displayValue = providerSnap.displayFor(kind),
                            filled = providerSnap.isFilled(kind),
                            isSecret = kind.isSecret,
                            onClick = { onEditTtsField(activeProviderId, kind) }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Bahasa TTS (${TtsLanguagePreset.displayLabel(providerSnap.languageCode)})",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TtsLanguagePreset.QUICK_OPTIONS.forEach { (code, label) ->
                            val active = providerSnap.languageCode.equals(code, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) AccentBlue.copy(alpha = 0.2f) else SecondarySurface)
                                    .border(
                                        1.dp,
                                        if (active) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        onSaveTtsFieldValue(activeProviderId, TtsFieldKind.LANGUAGE, code)
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = UiSans,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) AccentBlue else TextMuted
                                )
                            }
                        }
                        val isCustomLang = !TtsLanguagePreset.isQuickOption(providerSnap.languageCode)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isCustomLang) AccentBlue.copy(alpha = 0.2f) else SecondarySurface)
                                .border(
                                    1.dp,
                                    if (isCustomLang) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    onEditTtsLanguage(activeProviderId, providerSnap.languageCode)
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (isCustomLang) "Kustom: ${providerSnap.languageCode}" else "Kustom…",
                                fontFamily = UiSans,
                                fontSize = 10.5.sp,
                                fontWeight = if (isCustomLang) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCustomLang) AccentBlue else TextMuted
                            )
                        }
                    }
                    Text(
                        text = "Teks chat tetap bahasa Indonesia. Pilih 'id'/'auto' untuk mode tutor dwibahasa, atau pilih bahasa target agar Rem berbicara dalam bahasa tersebut.",
                        fontFamily = UiSans,
                        fontSize = 10.sp,
                        color = TextSubtle
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AiActionChip(
                        icon = Icons.AutoMirrored.Outlined.VolumeUp,
                        text = if (isTestingTts) "Menguji…" else "Test Suara",
                        accentColor = AccentBlue,
                        backgroundColor = AccentBlue.copy(alpha = 0.14f),
                        borderColor = AccentBlue.copy(alpha = 0.35f),
                        enabled = !isTestingTts,
                        onClick = { onTestCloudTtsVoice(activeProviderId) }
                    )

                    if (!ttsStatusMessage.isNullOrBlank()) {
                        val msgColor = when {
                            isTestingTts -> SemanticWarning
                            ttsStatusOk -> SemanticSuccess
                            else -> SemanticDanger
                        }
                        Text(
                            text = ttsStatusMessage,
                            fontFamily = UiSans,
                            fontSize = 10.5.sp,
                            color = msgColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalPiperCard(
    localPiperStatus: LocalPiperModelStatus,
    isImportingLocalPiper: Boolean,
    isTestingTts: Boolean,
    localPiperError: String?,
    localPiperTestMessage: String?,
    localPiperTestStatusOk: Boolean,
    onLaunchLocalPiperZip: () -> Unit,
    onTestLocalPiperVoice: () -> Unit,
    onTestLocalPiperBilingualVoice: () -> Unit,
    onRequestDeleteLocalPiper: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ElevatedSurface)
            .border(
                1.dp,
                if (localPiperStatus.isInstalled) SemanticSuccess.copy(alpha = 0.35f) else BorderSubtle,
                RoundedCornerShape(14.dp)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Model Suara Lokal (Offline Piper)",
                fontFamily = UiSans,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            AiStatusBadge(
                text = localPiperStatus.displayLabel,
                color = if (localPiperStatus.isInstalled) SemanticSuccess else SemanticWarning
            )
        }

        Text(
            text = when {
                localPiperStatus.isBilingual -> {
                    val idMb = String.format(Locale.US, "%.1f MB", localPiperStatus.modelFileSizeBytes / (1024.0 * 1024.0))
                    val enMb = String.format(Locale.US, "%.1f MB", localPiperStatus.englishModelFileSizeBytes / (1024.0 * 1024.0))
                    val totalMb = String.format(Locale.US, "%.1f MB", localPiperStatus.totalModelFileSizeBytes / (1024.0 * 1024.0))
                    "Paket dwibahasa ID + EN terpasang (ID $idMb + EN $enMb = $totalMb). Siap untuk Chat, Mode Telepon, & failover otomatis saat offline."
                }
                localPiperStatus.isInstalled -> {
                    val sizeMb = String.format(
                        Locale.US,
                        "%.1f MB",
                        localPiperStatus.modelFileSizeBytes / (1024.0 * 1024.0)
                    )
                    "Paket Indonesia (ID) terpasang di tts_models/rem_id ($sizeMb). Siap untuk Chat, Mode Telepon, & failover otomatis saat offline."
                }
                else -> {
                    "Belum terpasang. Impor rem_piper_bilingual_pack.zip (ID + EN) atau rem_piper_android_pack.zip (ID) untuk suara offline tanpa memperbesar APK."
                }
            },
            fontFamily = UiSans,
            fontSize = 10.5.sp,
            color = TextSubtle
        )

        if (isImportingLocalPiper) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = AccentBlue,
                    trackColor = SecondarySurface
                )
                Text(
                    text = "Mengekstrak & memvalidasi paket model ZIP…",
                    fontFamily = UiSans,
                    fontSize = 10.5.sp,
                    color = AccentBlue
                )
            }
        }

        if (!localPiperError.isNullOrBlank()) {
            Text(
                text = localPiperError,
                fontFamily = UiSans,
                fontSize = 10.5.sp,
                color = SemanticDanger
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AiActionChip(
                icon = Icons.Outlined.UploadFile,
                text = if (isImportingLocalPiper) "Mengimpor…" else "Impor Paket Model (.zip)",
                accentColor = AccentBlue,
                backgroundColor = AccentBlue.copy(alpha = 0.14f),
                borderColor = AccentBlue.copy(alpha = 0.35f),
                enabled = !isImportingLocalPiper,
                onClick = onLaunchLocalPiperZip
            )

            if (localPiperStatus.isInstalled) {
                AiActionChip(
                    icon = Icons.AutoMirrored.Outlined.VolumeUp,
                    text = when {
                        isTestingTts -> "Menguji…"
                        localPiperStatus.hasEnglishModel -> "Test Suara (ID)"
                        else -> "Test Suara"
                    },
                    accentColor = AccentBlue,
                    backgroundColor = AccentBlue.copy(alpha = 0.14f),
                    borderColor = AccentBlue.copy(alpha = 0.35f),
                    enabled = !isTestingTts && !isImportingLocalPiper,
                    onClick = onTestLocalPiperVoice
                )

                if (localPiperStatus.hasEnglishModel) {
                    AiActionChip(
                        icon = Icons.AutoMirrored.Outlined.VolumeUp,
                        text = if (isTestingTts) "Menguji…" else "Test Dwibahasa (ID+EN)",
                        accentColor = SemanticSuccess,
                        backgroundColor = SemanticSuccess.copy(alpha = 0.14f),
                        borderColor = SemanticSuccess.copy(alpha = 0.35f),
                        enabled = !isTestingTts && !isImportingLocalPiper,
                        onClick = onTestLocalPiperBilingualVoice
                    )
                }

                AiActionChip(
                    icon = Icons.Outlined.DeleteOutline,
                    text = "Hapus Model",
                    accentColor = SemanticDanger,
                    backgroundColor = SemanticDanger.copy(alpha = 0.12f),
                    borderColor = SemanticDanger.copy(alpha = 0.3f),
                    enabled = !isImportingLocalPiper,
                    onClick = onRequestDeleteLocalPiper
                )
            }
        }

        if (!localPiperTestMessage.isNullOrBlank()) {
            val msgColor = when {
                isTestingTts -> SemanticWarning
                localPiperTestStatusOk -> SemanticSuccess
                else -> SemanticDanger
            }
            Text(
                text = localPiperTestMessage,
                fontFamily = UiSans,
                fontSize = 10.5.sp,
                color = msgColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ApiConnectionTestBar(
    isTestingApi: Boolean,
    apiConnectionOk: Boolean,
    apiConnectionLabel: String,
    onTestApiConnection: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = !isTestingApi, onClick = onTestApiConnection)
        ) {
            NestedPill {
                Icon(
                    imageVector = Icons.Outlined.MonitorHeart,
                    contentDescription = null,
                    tint = AccentBlue,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (isTestingApi) "Menguji…" else "Test Koneksi",
                    fontFamily = UiSans,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        val statusColor = when {
            isTestingApi -> SemanticWarning
            apiConnectionOk -> SemanticSuccess
            else -> SemanticDanger
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(statusColor.copy(alpha = 0.1f))
                    .border(1.dp, statusColor.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = apiConnectionLabel,
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AiOptionChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) AccentBlue.copy(alpha = 0.2f) else ElevatedSurface)
            .border(
                1.dp,
                if (active) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontFamily = UiSans,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) AccentBlue else TextMuted
        )
    }
}

@Composable
private fun AiStatusBadge(
    text: String,
    color: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.3f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontFamily = UiSans,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

@Composable
private fun AiActionChip(
    icon: ImageVector,
    text: String,
    accentColor: Color,
    backgroundColor: Color,
    borderColor: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(backgroundColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = text,
            fontFamily = UiSans,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = accentColor
        )
    }
}
