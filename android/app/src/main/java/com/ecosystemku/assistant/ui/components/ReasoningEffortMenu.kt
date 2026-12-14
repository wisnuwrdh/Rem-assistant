package com.ecosystemku.assistant.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.network.ReasoningEffortPreset
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans

/**
 * Expandable reasoning-level selector shared by the `+` input menus in chat and quick overlay.
 */
@Composable
fun ReasoningEffortMenuSection(
    selected: ReasoningEffortPreset,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelect: (ReasoningEffortPreset) -> Unit,
    showTopDivider: Boolean = true
) {
    if (showTopDivider) {
        HorizontalDivider(
            thickness = 1.dp,
            color = BorderSubtle,
            modifier = Modifier.padding(vertical = 4.dp)
        )
    }
    DropdownMenuItem(
        text = {
            Column {
                Text(
                    text = "Tingkat penalaran",
                    fontFamily = UiSans,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
                Text(
                    text = selected.label,
                    fontFamily = UiSans,
                    fontSize = 11.sp,
                    color = if (selected != ReasoningEffortPreset.AUTO) AccentBlue else TextMuted
                )
            }
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = AccentBlue,
                modifier = Modifier.size(18.dp)
            )
        },
        trailingIcon = {
            Icon(
                imageVector = if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(18.dp)
            )
        },
        onClick = onToggleExpanded
    )
    if (expanded) {
        ReasoningEffortPreset.entries.forEach { preset ->
            val isSelected = preset == selected
            DropdownMenuItem(
                text = {
                    Column(modifier = Modifier.padding(start = 8.dp)) {
                        Text(
                            text = preset.label,
                            fontFamily = UiSans,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) AccentBlue else TextPrimary
                        )
                        Text(
                            text = reasoningPresetSubtitle(preset),
                            fontFamily = UiSans,
                            fontSize = 10.5.sp,
                            color = TextSubtle
                        )
                    }
                },
                trailingIcon = if (isSelected) {
                    {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = AccentBlue,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    null
                },
                onClick = { onSelect(preset) }
            )
        }
    }
}

internal fun reasoningPresetSubtitle(preset: ReasoningEffortPreset): String = when (preset) {
    ReasoningEffortPreset.AUTO -> "Ikut bawaan model"
    ReasoningEffortPreset.LOW -> "Cepat & ringkas"
    ReasoningEffortPreset.MEDIUM -> "Seimbang"
    ReasoningEffortPreset.HIGH -> "Analisis lebih dalam"
}
