package com.ecosystemku.assistant.ui.setelan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.audio.AmbientFadeHelper
import com.ecosystemku.assistant.data.audio.AmbientUiState
import com.ecosystemku.assistant.live2d.CostumeOption
import com.ecosystemku.assistant.live2d.StageParticleDensity
import com.ecosystemku.assistant.live2d.StageParticleEffect
import com.ecosystemku.assistant.live2d.StageScheduleConfig
import com.ecosystemku.assistant.live2d.StageScheduleResolver
import com.ecosystemku.assistant.live2d.StageTimeSlot
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.UiSans

/**
 * Konten sub-halaman khusus Setelan -> Panggung & Suasana.
 * Menyatukan kontrol 4 fitur suasana (Jadwal Wallpaper, Jadwal Kostum,
 * Partikel Panggung, dan Ambient Sound Mixer) agar tab Tampilan tidak penuh.
 */
internal fun LazyListScope.setelanPanggungSuasanaItems(
    remCostumeId: String,
    availableCostumes: List<CostumeOption>,
    stageWallpaperFile: String?,
    stageSchedule: StageScheduleConfig,
    activeScheduleSlotId: String?,
    stageParticleEffect: String,
    stageParticleDensity: String,
    ambientState: AmbientUiState,
    onToggleWallpaperSchedule: (Boolean) -> Unit,
    onToggleCostumeSchedule: (Boolean) -> Unit,
    onToggleParticleSchedule: (Boolean) -> Unit,
    onSetStageScheduleSlotTime: (String, Int, Int) -> Unit,
    onPickSlotWallpaper: (String) -> Unit,
    onClearSlotWallpaper: (String) -> Unit,
    onSetStageScheduleSlotCostume: (String, String?) -> Unit,
    onSetStageScheduleSlotParticle: (String, String?) -> Unit,
    onSetStageParticleEffect: (String) -> Unit,
    onSetStageParticleDensity: (String) -> Unit,
    onToggleAmbientPlaying: () -> Unit,
    onOpenAmbientMixer: () -> Unit
) {
    // 1. Ringkasan status aktif saat ini
    item(key = "panggung_ringkasan") {
        val activeSlotEnum = StageTimeSlot.fromId(activeScheduleSlotId)
        val activeSlotConfig = stageSchedule.slots.firstOrNull { it.slotId == activeScheduleSlotId }
        val activeSlotText = if (activeSlotEnum != null && activeSlotConfig != null) {
            "${activeSlotEnum.label} (${StageScheduleResolver.formatMinuteOfDay(activeSlotConfig.startMinuteOfDay)})"
        } else {
            "-"
        }
        val costumeLabel = availableCostumes.firstOrNull { it.id == remCostumeId }?.displayName ?: remCostumeId
        val particleLabel = StageParticleEffect.fromIdOrDefault(stageParticleEffect).label
        val densityLabel = StageParticleDensity.fromIdOrDefault(stageParticleDensity).label
        val scheduleActiveCount = listOf(
            stageSchedule.wallpaperScheduleEnabled,
            stageSchedule.costumeScheduleEnabled,
            stageSchedule.particleScheduleEnabled
        ).count { it }

        SettingsSection(title = "RINGKASAN", trailing = activeSlotText) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryChipCard(
                        title = "Kostum",
                        value = costumeLabel,
                        active = true,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryChipCard(
                        title = "Wallpaper",
                        value = when {
                            stageSchedule.wallpaperScheduleEnabled -> "Terjadwal"
                            stageWallpaperFile != null -> "Kustom"
                            else -> "Default"
                        },
                        active = stageSchedule.wallpaperScheduleEnabled || stageWallpaperFile != null,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SummaryChipCard(
                        title = "Partikel",
                        value = if (stageParticleEffect == StageParticleEffect.NONE.id && !stageSchedule.particleScheduleEnabled) {
                            "Mati"
                        } else if (stageSchedule.particleScheduleEnabled) {
                            "Terjadwal • $densityLabel"
                        } else {
                            "$particleLabel • $densityLabel"
                        },
                        active = stageParticleEffect != StageParticleEffect.NONE.id || stageSchedule.particleScheduleEnabled,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryChipCard(
                        title = "Jadwal Otomatis",
                        value = if (scheduleActiveCount > 0) "$scheduleActiveCount fitur aktif" else "Nonaktif",
                        active = scheduleActiveCount > 0,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // 2. Suara Alam / Ambient Mixer
    item(key = "panggung_ambient") {
        val statusText = when {
            ambientState.isPlaying && ambientState.timerMinutes > 0 && ambientState.remainingSeconds > 0 ->
                "${ambientState.activeChannelCount} suara aktif • mati dalam ${AmbientFadeHelper.formatRemaining(ambientState.remainingSeconds)}"
            ambientState.isPlaying -> "${ambientState.activeChannelCount} suara aktif"
            ambientState.hasActiveVolume -> "Dijeda • ${ambientState.activeChannelCount} suara tersimpan"
            else -> "Hujan, petir, ombak, burung, api unggun, & musik impor"
        }

        SettingsSection(title = "SUARA ALAM (AMBIENT)") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (ambientState.isPlaying) AccentBlue.copy(alpha = 0.16f) else ElevatedSurface)
                            .border(
                                width = 1.dp,
                                color = if (ambientState.isPlaying) AccentBlue.copy(alpha = 0.5f) else BorderSubtle,
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            tint = if (ambientState.isPlaying) AccentBlue else TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mixer Suara Alam",
                            fontFamily = UiSans,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                        Text(
                            text = statusText,
                            fontFamily = UiSans,
                            fontSize = 11.sp,
                            color = if (ambientState.isPlaying) AccentBlue else TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AccentBlue)
                            .clickable(onClick = onOpenAmbientMixer)
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            tint = DominantBg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "  Buka Mixer",
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DominantBg
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(ElevatedSurface)
                            .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
                            .clickable(onClick = onToggleAmbientPlaying)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (ambientState.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            tint = if (ambientState.isPlaying) AccentBlue else TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (ambientState.isPlaying) " Jeda" else " Putar",
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                    }
                }
            }
        }
    }

    // 3. Efek Partikel Panggung (Manual + Kepadatan)
    item(key = "panggung_partikel") {
        SettingsSection(title = "PARTIKEL PANGGUNG") {
            StageParticleSection(
                activeEffectId = stageParticleEffect,
                activeDensityId = stageParticleDensity,
                onSelectEffect = onSetStageParticleEffect,
                onSelectDensity = onSetStageParticleDensity
            )
        }
    }

    // 4. Jadwal Otomatis 4 Slot (Wallpaper, Kostum, Partikel)
    item(key = "panggung_jadwal") {
        SettingsSection(title = "JADWAL OTOMATIS (4 SLOT)") {
            StageScheduleSection(
                schedule = stageSchedule,
                activeSlotId = activeScheduleSlotId,
                availableCostumes = availableCostumes,
                onToggleWallpaperSchedule = onToggleWallpaperSchedule,
                onToggleCostumeSchedule = onToggleCostumeSchedule,
                onToggleParticleSchedule = onToggleParticleSchedule,
                onChangeSlotTime = onSetStageScheduleSlotTime,
                onPickSlotWallpaper = onPickSlotWallpaper,
                onClearSlotWallpaper = onClearSlotWallpaper,
                onSelectSlotCostume = onSetStageScheduleSlotCostume,
                onSelectSlotParticle = onSetStageScheduleSlotParticle
            )
        }
    }
}

@androidx.compose.runtime.Composable
private fun SummaryChipCard(
    title: String,
    value: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ElevatedSurface)
            .border(
                width = 1.dp,
                color = if (active) AccentBlue.copy(alpha = 0.3f) else BorderSubtle,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            fontFamily = UiSans,
            fontSize = 10.sp,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontFamily = UiSans,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) TextPrimary else TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
