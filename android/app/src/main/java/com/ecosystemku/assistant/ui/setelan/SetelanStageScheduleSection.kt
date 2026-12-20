package com.ecosystemku.assistant.ui.setelan

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ecosystemku.assistant.live2d.CostumeOption
import com.ecosystemku.assistant.live2d.StageParticleDensity
import com.ecosystemku.assistant.live2d.StageParticleEffect
import com.ecosystemku.assistant.live2d.StageScheduleConfig
import com.ecosystemku.assistant.live2d.StageScheduleResolver
import com.ecosystemku.assistant.live2d.StageScheduleSlotConfig
import com.ecosystemku.assistant.live2d.StageTimeSlot
import com.ecosystemku.assistant.ui.components.RemTimePickerDialog
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticDanger
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.UiSans
import java.io.File

@Composable
internal fun StageParticleSection(
    activeEffectId: String,
    activeDensityId: String,
    onSelectEffect: (String) -> Unit,
    onSelectDensity: (String) -> Unit
) {
    var showEffectPicker by remember { mutableStateOf(false) }
    val activeEffect = StageParticleEffect.fromIdOrDefault(activeEffectId)
    val activeDensity = StageParticleDensity.fromIdOrDefault(activeDensityId)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = "Efek Partikel Panggung",
                    fontFamily = UiSans,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
                Text(
                    text = "Sakura, hujan, salju, kunang-kunang, dll.",
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    color = TextMuted
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(ElevatedSurface)
                    .border(
                        width = 1.dp,
                        color = if (activeEffect != StageParticleEffect.NONE) AccentBlue.copy(alpha = 0.45f) else BorderSubtle,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { showEffectPicker = true }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = if (activeEffect != StageParticleEffect.NONE) AccentBlue else TextMuted,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = activeEffect.label,
                    fontFamily = UiSans,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (activeEffect != StageParticleEffect.NONE) TextPrimary else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Kepadatan Partikel",
                fontFamily = UiSans,
                fontSize = 11.5.sp,
                color = TextMuted
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StageParticleDensity.entries.forEach { density ->
                    val selected = density == activeDensity
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) AccentBlue else ElevatedSurface)
                            .border(
                                width = 1.dp,
                                color = if (selected) AccentBlue else BorderSubtle,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectDensity(density.id) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = density.label,
                            fontFamily = UiSans,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) DominantBg else TextMuted
                        )
                    }
                }
            }
        }
    }

    if (showEffectPicker) {
        ScheduleParticlePickerDialog(
            title = "Pilih Efek Partikel",
            subtitle = "Pilihan manual untuk panggung Rem",
            allowDefaultManual = false,
            selectedEffectId = activeEffect.id,
            onDismiss = { showEffectPicker = false },
            onSelect = { chosen ->
                onSelectEffect(chosen ?: StageParticleEffect.NONE.id)
                showEffectPicker = false
            }
        )
    }
}

@Composable
internal fun StageScheduleSection(
    schedule: StageScheduleConfig,
    activeSlotId: String?,
    availableCostumes: List<CostumeOption>,
    onToggleWallpaperSchedule: (Boolean) -> Unit,
    onToggleCostumeSchedule: (Boolean) -> Unit,
    onToggleParticleSchedule: (Boolean) -> Unit,
    onChangeSlotTime: (slotId: String, hour: Int, minute: Int) -> Unit,
    onPickSlotWallpaper: (slotId: String) -> Unit,
    onClearSlotWallpaper: (slotId: String) -> Unit,
    onSelectSlotCostume: (slotId: String, costumeId: String?) -> Unit,
    onSelectSlotParticle: (slotId: String, effectId: String?) -> Unit
) {
    val context = LocalContext.current
    var editingTimeSlot by remember { mutableStateOf<StageScheduleSlotConfig?>(null) }
    var editingCostumeSlot by remember { mutableStateOf<StageScheduleSlotConfig?>(null) }
    var editingParticleSlot by remember { mutableStateOf<StageScheduleSlotConfig?>(null) }

    val anyScheduleEnabled = schedule.wallpaperScheduleEnabled ||
        schedule.costumeScheduleEnabled ||
        schedule.particleScheduleEnabled
    val costumeNameById = remember(availableCostumes) {
        availableCostumes.associate { it.id to it.displayName }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Jadwal Otomatis Panggung",
                fontFamily = UiSans,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary
            )
            Text(
                text = "Ganti wallpaper, kostum, atau partikel sesuai waktu (4 slot)",
                fontFamily = UiSans,
                fontSize = 11.sp,
                color = TextMuted
            )
        }

        ScheduleToggleRow(
            title = "Ganti Wallpaper Otomatis",
            subtitle = "Pakai gambar berbeda tiap waktu",
            enabled = schedule.wallpaperScheduleEnabled,
            onToggle = onToggleWallpaperSchedule
        )

        ScheduleToggleRow(
            title = "Ganti Kostum Otomatis",
            subtitle = "Mendukung kostum bawaan & impor ZIP",
            enabled = schedule.costumeScheduleEnabled,
            onToggle = onToggleCostumeSchedule
        )

        ScheduleToggleRow(
            title = "Ganti Partikel Otomatis",
            subtitle = "Atur suasana tiap waktu (sakura, salju, dll.)",
            enabled = schedule.particleScheduleEnabled,
            onToggle = onToggleParticleSchedule
        )

        if (anyScheduleEnabled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElevatedSurface.copy(alpha = 0.55f))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                schedule.slots.forEachIndexed { idx, slot ->
                    val slotEnum = StageTimeSlot.fromId(slot.slotId)
                    val label = slotEnum?.label ?: slot.slotId
                    val isActive = slot.slotId == activeSlotId
                    val formattedTime = StageScheduleResolver.formatMinuteOfDay(slot.startMinuteOfDay)

                    val slotBmp = remember(slot.wallpaperFile) {
                        slot.wallpaperFile?.let { fileName ->
                            runCatching {
                                val file = File(File(context.filesDir, "stage_wallpaper"), fileName)
                                if (file.exists()) {
                                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                    BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
                                } else null
                            }.getOrNull()
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = UiSans,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                                if (isActive) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(AccentBlue.copy(alpha = 0.16f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "Aktif",
                                            fontFamily = UiSans,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = AccentBlue
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { editingTimeSlot = slot }
                                ) {
                                    NestedPill {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = null,
                                            tint = TextMuted,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = formattedTime,
                                            fontFamily = UiSans,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }

                            if (schedule.wallpaperScheduleEnabled) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(SecondarySurface)
                                            .border(
                                                width = 1.dp,
                                                color = if (slotBmp != null) AccentBlue.copy(alpha = 0.45f) else BorderSubtle,
                                                shape = RoundedCornerShape(9.dp)
                                            )
                                            .clickable { onPickSlotWallpaper(slot.slotId) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (slotBmp != null) {
                                            Image(
                                                bitmap = slotBmp,
                                                contentDescription = "Wallpaper $label",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.Image,
                                                contentDescription = "Pilih wallpaper $label",
                                                tint = TextMuted,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    if (slot.wallpaperFile != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(SecondarySurface)
                                                .border(0.8.dp, BorderSubtle, CircleShape)
                                                .clickable { onClearSlotWallpaper(slot.slotId) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Hapus wallpaper $label",
                                                tint = SemanticDanger,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (schedule.costumeScheduleEnabled || schedule.particleScheduleEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (schedule.costumeScheduleEnabled) {
                                    val costumeLabel = slot.costumeId
                                        ?.let { costumeNameById[it] }
                                        ?: "Default"
                                    val hasValidCostume = slot.costumeId != null && costumeNameById.containsKey(slot.costumeId)
                                    SlotDropdownPill(
                                        prefix = "Kostum",
                                        value = costumeLabel,
                                        isActive = hasValidCostume,
                                        modifier = Modifier.weight(1f),
                                        onClick = { editingCostumeSlot = slot }
                                    )
                                }
                                if (schedule.particleScheduleEnabled) {
                                    val particleEnum = StageParticleEffect.fromIdOrNull(slot.particleEffect)
                                    SlotDropdownPill(
                                        prefix = "Partikel",
                                        value = particleEnum?.label ?: "Default",
                                        isActive = particleEnum != null,
                                        modifier = Modifier.weight(1f),
                                        onClick = { editingParticleSlot = slot }
                                    )
                                }
                            }
                        }
                    }

                    if (idx < schedule.slots.lastIndex) {
                        HorizontalDivider(thickness = 0.8.dp, color = BorderSubtle.copy(alpha = 0.7f))
                    }
                }
            }
        }
    }

    editingTimeSlot?.let { target ->
        val slotEnum = StageTimeSlot.fromId(target.slotId)
        val presets = when (slotEnum) {
            StageTimeSlot.MORNING -> listOf("05:00", "06:00", "07:00")
            StageTimeSlot.NOON -> listOf("11:00", "12:00", "13:00")
            StageTimeSlot.AFTERNOON -> listOf("15:00", "16:00", "17:00")
            StageTimeSlot.NIGHT -> listOf("18:30", "19:00", "21:00")
            null -> listOf("05:00", "12:00", "18:30")
        }
        RemTimePickerDialog(
            initialTime = StageScheduleResolver.formatMinuteOfDay(target.startMinuteOfDay),
            title = "Atur Jam ${slotEnum?.label ?: target.slotId}",
            subtitle = "Jadwal otomatis panggung Rem",
            presets = presets,
            onDismiss = { editingTimeSlot = null },
            onConfirm = { picked ->
                val minutes = StageScheduleResolver.parseMinuteOfDay(picked, target.startMinuteOfDay)
                onChangeSlotTime(target.slotId, minutes / 60, minutes % 60)
                editingTimeSlot = null
            }
        )
    }

    editingCostumeSlot?.let { target ->
        val slotEnum = StageTimeSlot.fromId(target.slotId)
        ScheduleCostumePickerDialog(
            slotLabel = slotEnum?.label ?: target.slotId,
            selectedCostumeId = target.costumeId,
            costumes = availableCostumes,
            onDismiss = { editingCostumeSlot = null },
            onSelect = { chosenId ->
                onSelectSlotCostume(target.slotId, chosenId)
                editingCostumeSlot = null
            }
        )
    }

    editingParticleSlot?.let { target ->
        val slotEnum = StageTimeSlot.fromId(target.slotId)
        ScheduleParticlePickerDialog(
            title = "Pilih Partikel — ${slotEnum?.label ?: target.slotId}",
            subtitle = "Kosongkan untuk mengikuti pilihan manual",
            allowDefaultManual = true,
            selectedEffectId = target.particleEffect,
            onDismiss = { editingParticleSlot = null },
            onSelect = { chosenId ->
                onSelectSlotParticle(target.slotId, chosenId)
                editingParticleSlot = null
            }
        )
    }
}

@Composable
private fun SlotDropdownPill(
    prefix: String,
    value: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SecondarySurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = prefix,
                fontFamily = UiSans,
                fontSize = 9.5.sp,
                color = TextMuted
            )
            Text(
                text = value,
                fontFamily = UiSans,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = if (isActive) TextPrimary else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Outlined.KeyboardArrowDown,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun ScheduleToggleRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontFamily = UiSans,
                fontSize = 12.5.sp,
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
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(50))
                .background(if (enabled) AccentBlue else ElevatedSurface)
                .border(1.dp, if (enabled) AccentBlue else BorderLight, RoundedCornerShape(50))
                .clickable { onToggle(!enabled) }
                .padding(3.dp),
            contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (enabled) DominantBg else TextMuted)
            )
        }
    }
}

@Composable
private fun ScheduleCostumePickerDialog(
    slotLabel: String,
    selectedCostumeId: String?,
    costumes: List<CostumeOption>,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pilih Kostum — $slotLabel",
                        fontFamily = UiSans,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Bawaan & kostum hasil impor ZIP",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(ElevatedSurface)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Tutup",
                        tint = TextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "__default_manual__") {
                    PickerChoiceRow(
                        title = "Default (Manual)",
                        badge = null,
                        selected = selectedCostumeId == null || costumes.none { it.id == selectedCostumeId },
                        onClick = { onSelect(null) }
                    )
                }
                items(costumes, key = { it.id }) { option ->
                    PickerChoiceRow(
                        title = option.displayName,
                        badge = if (option.isBuiltIn) "Bawaan" else "Impor",
                        selected = selectedCostumeId == option.id,
                        onClick = { onSelect(option.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduleParticlePickerDialog(
    title: String,
    subtitle: String,
    allowDefaultManual: Boolean,
    selectedEffectId: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontFamily = UiSans,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = subtitle,
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(ElevatedSurface)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Tutup",
                        tint = TextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (allowDefaultManual) {
                    item(key = "__particle_default__") {
                        PickerChoiceRow(
                            title = "Default (Manual)",
                            badge = null,
                            selected = StageParticleEffect.fromIdOrNull(selectedEffectId) == null,
                            onClick = { onSelect(null) }
                        )
                    }
                }
                items(StageParticleEffect.entries, key = { it.id }) { effect ->
                    PickerChoiceRow(
                        title = effect.label,
                        badge = null,
                        selected = StageParticleEffect.fromIdOrNull(selectedEffectId) == effect,
                        onClick = { onSelect(effect.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerChoiceRow(
    title: String,
    badge: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AccentBlue.copy(alpha = 0.14f) else ElevatedSurface)
            .border(
                width = 1.dp,
                color = if (selected) AccentBlue.copy(alpha = 0.55f) else BorderSubtle,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                fontFamily = UiSans,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) AccentBlue else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (badge != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SecondarySurface)
                        .border(0.8.dp, BorderSubtle, RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badge,
                        fontFamily = UiSans,
                        fontSize = 9.5.sp,
                        color = TextMuted
                    )
                }
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = AccentBlue,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
