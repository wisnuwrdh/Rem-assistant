package com.ecosystemku.assistant.ui.asisten

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsBoat
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Water
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.audio.AmbientChannel
import com.ecosystemku.assistant.data.audio.AmbientFadeHelper
import com.ecosystemku.assistant.data.audio.AmbientMixPreset
import com.ecosystemku.assistant.data.audio.AmbientPresets
import com.ecosystemku.assistant.data.audio.AmbientUiState
import com.ecosystemku.assistant.ui.components.RemInputDialog
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmbientMixerSheet(
    state: AmbientUiState,
    onDismiss: () -> Unit,
    onTogglePlaying: () -> Unit,
    onChangeChannelVolume: (String, Float) -> Unit,
    onApplyPreset: (AmbientMixPreset) -> Unit,
    onSaveCustomMix: (String) -> Unit,
    onDeleteCustomMix: (String) -> Unit,
    onSetTimerMinutes: (Int) -> Unit,
    onResetVolumes: () -> Unit,
    onImportCustomMusic: (Uri) -> Unit,
    onClearCustomMusic: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSaveMixDialog by remember { mutableStateOf(false) }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) onImportCustomMusic(uri)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SecondarySurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(TextSubtle.copy(alpha = 0.6f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Suara Alam",
                        fontFamily = UiSans,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    val statusText = when {
                        state.isPlaying && state.timerMinutes > 0 && state.remainingSeconds > 0 ->
                            "${state.activeChannelCount} suara · mati dalam ${AmbientFadeHelper.formatRemaining(state.remainingSeconds)}"
                        state.isPlaying -> "${state.activeChannelCount} suara aktif"
                        state.hasActiveVolume -> "Dijeda · ${state.activeChannelCount} suara siap"
                        else -> "Geser slider untuk mencampur suasana"
                    }
                    Text(
                        text = statusText,
                        fontFamily = UiSans,
                        fontSize = 11.5.sp,
                        color = if (state.isPlaying) AccentBlue else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.hasActiveVolume) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(ElevatedSurface)
                                .border(1.dp, BorderSubtle, CircleShape)
                                .clickable(onClick = onResetVolumes),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RestartAlt,
                                contentDescription = "Reset suara",
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (state.isPlaying) AccentBlue else ElevatedSurface)
                            .border(
                                width = 1.dp,
                                color = if (state.isPlaying) AccentBlue else BorderLight,
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clickable(onClick = onTogglePlaying)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (state.isPlaying) "Jeda" else "Putar",
                            tint = if (state.isPlaying) DominantBg else TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (state.isPlaying) "Jeda" else "Putar",
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.isPlaying) DominantBg else TextPrimary
                        )
                    }
                }
            }

            // Timer row
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Timer,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Timer Fade-Out",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val timerOptions = buildList {
                        addAll(AmbientPresets.TIMER_OPTIONS_MINUTES)
                        if (state.timerMinutes > 0 && state.timerMinutes !in this) {
                            add(state.timerMinutes)
                        }
                    }.sorted()
                    timerOptions.forEach { mins ->
                        val selected = state.timerMinutes == mins
                        val label = when {
                            mins == 0 -> "Mati"
                            mins >= 60 && mins % 60 == 0 -> "${mins / 60} jam"
                            mins >= 60 -> "${mins / 60}j ${mins % 60}m"
                            else -> "$mins mnt"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) AccentBlue.copy(alpha = 0.16f) else ElevatedSurface)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onSetTimerMinutes(mins) }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = label,
                                fontFamily = UiSans,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) AccentBlue else TextMuted
                            )
                        }
                    }
                }
            }

            // Mixes / Presets row
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Mixes / Preset",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                    if (state.hasActiveVolume) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showSaveMixDialog = true }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                tint = AccentBlue,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Simpan Mix",
                                fontFamily = UiSans,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentBlue
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AmbientPresets.BUILT_IN.forEach { preset ->
                        MixPresetChip(
                            name = preset.name,
                            isCustom = false,
                            onApply = { onApplyPreset(preset) },
                            onDelete = null
                        )
                    }
                    state.customMixes.forEach { preset ->
                        MixPresetChip(
                            name = preset.name,
                            isCustom = true,
                            onApply = { onApplyPreset(preset) },
                            onDelete = { onDeleteCustomMix(preset.id) }
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.8.dp, color = BorderSubtle)

            // Channel sliders
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(AmbientChannel.entries, key = { it.id }) { channel ->
                    val vol = (state.volumes[channel.id] ?: 0f).coerceIn(0f, 1f)
                    val isCustomChannel = channel == AmbientChannel.CUSTOM_MUSIC
                    val hasCustomFile = !state.customMusicFile.isNullOrBlank()
                    val subtitle = if (isCustomChannel && hasCustomFile) {
                        state.customMusicLabel ?: state.customMusicFile ?: channel.subtitle
                    } else {
                        channel.subtitle
                    }

                    AmbientChannelCard(
                        icon = ambientChannelIcon(channel),
                        title = channel.label,
                        subtitle = subtitle,
                        volume = vol,
                        sliderEnabled = !isCustomChannel || hasCustomFile,
                        onVolumeChange = { onChangeChannelVolume(channel.id, it) },
                        trailingAction = if (isCustomChannel) {
                            {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(AccentBlue.copy(alpha = 0.14f))
                                            .border(0.8.dp, AccentBlue.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                            .clickable { audioPickerLauncher.launch("audio/*") }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = if (hasCustomFile) "Ganti" else "Pilih",
                                            fontFamily = UiSans,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = AccentBlue
                                        )
                                    }
                                    if (hasCustomFile) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(SecondarySurface)
                                                .clickable(onClick = onClearCustomMusic),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = "Hapus audio kustom",
                                                tint = SemanticDanger,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else null
                    )
                }
            }
        }
    }

    if (showSaveMixDialog) {
        var draftMixName by remember { mutableStateOf("") }
        RemInputDialog(
            subtitle = "Simpan kombinasi suara favorit saat ini",
            value = draftMixName,
            onValueChange = { draftMixName = it },
            placeholder = "Mis. Hujan Fokus Malam",
            maxLength = 40,
            confirmText = "Simpan",
            confirmEnabled = draftMixName.trim().isNotEmpty(),
            onDismiss = { showSaveMixDialog = false },
            onConfirm = {
                val clean = draftMixName.trim()
                if (clean.isNotEmpty()) {
                    onSaveCustomMix(clean)
                    showSaveMixDialog = false
                }
            }
        )
    }
}

@Composable
private fun MixPresetChip(
    name: String,
    isCustom: Boolean,
    onApply: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(ElevatedSurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
            .clickable(onClick = onApply)
            .padding(
                start = 10.dp,
                end = if (isCustom && onDelete != null) 6.dp else 10.dp,
                top = 6.dp,
                bottom = 6.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = name,
            fontFamily = UiSans,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            maxLines = 1,
            softWrap = false
        )
        if (isCustom && onDelete != null) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Hapus mix $name",
                    tint = TextMuted,
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }
}

@Composable
private fun AmbientChannelCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    volume: Float,
    sliderEnabled: Boolean,
    onVolumeChange: (Float) -> Unit,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val active = volume > 0.005f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) AccentBlue.copy(alpha = 0.08f) else ElevatedSurface.copy(alpha = 0.7f))
            .border(
                width = 1.dp,
                color = if (active) AccentBlue.copy(alpha = 0.38f) else BorderSubtle,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) AccentBlue.copy(alpha = 0.16f) else SecondarySurface)
                        .border(0.8.dp, if (active) AccentBlue.copy(alpha = 0.4f) else BorderSubtle, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) AccentBlue else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontFamily = UiSans,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontFamily = UiSans,
                        fontSize = 10.5.sp,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (trailingAction != null) {
                trailingAction()
                Spacer(modifier = Modifier.width(8.dp))
            }

            Text(
                text = "${(volume * 100).roundToInt()}%",
                fontFamily = UiSans,
                fontSize = 11.5.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = if (active) AccentBlue else TextSubtle
            )
        }

        Slider(
            value = volume.coerceIn(0f, 1f),
            onValueChange = onVolumeChange,
            enabled = sliderEnabled,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = if (sliderEnabled) AccentBlue else TextSubtle,
                activeTrackColor = AccentBlue,
                inactiveTrackColor = SecondarySurface
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun ambientChannelIcon(channel: AmbientChannel): ImageVector = when (channel) {
    AmbientChannel.RAIN -> Icons.Outlined.WaterDrop
    AmbientChannel.RAIN_WINDOW -> Icons.Outlined.Window
    AmbientChannel.STORM -> Icons.Outlined.Bolt
    AmbientChannel.WAVES -> Icons.Outlined.Waves
    AmbientChannel.STREAM -> Icons.Outlined.Water
    AmbientChannel.BOAT -> Icons.Outlined.DirectionsBoat
    AmbientChannel.WIND -> Icons.Outlined.Air
    AmbientChannel.SNOW_WIND -> Icons.Outlined.AcUnit
    AmbientChannel.BIRDS -> Icons.Outlined.Eco
    AmbientChannel.CRICKETS -> Icons.Outlined.NightsStay
    AmbientChannel.FROGS -> Icons.Outlined.Spa
    AmbientChannel.FURIN -> Icons.Outlined.Notifications
    AmbientChannel.FIREPLACE -> Icons.Outlined.LocalFireDepartment
    AmbientChannel.COFFEE_SHOP -> Icons.Outlined.LocalCafe
    AmbientChannel.CITY -> Icons.Outlined.LocationCity
    AmbientChannel.TRAIN -> Icons.Outlined.Train
    AmbientChannel.KEYBOARD -> Icons.Outlined.Keyboard
    AmbientChannel.BROWN_NOISE -> Icons.Outlined.GraphicEq
    AmbientChannel.PINK_NOISE -> Icons.Outlined.Equalizer
    AmbientChannel.WHITE_NOISE -> Icons.Outlined.Tune
    AmbientChannel.SOFT_FAN -> Icons.Outlined.Air
    AmbientChannel.CLOCK_TICK -> Icons.Outlined.Schedule
    AmbientChannel.CUSTOM_MUSIC -> Icons.Outlined.MusicNote
}
