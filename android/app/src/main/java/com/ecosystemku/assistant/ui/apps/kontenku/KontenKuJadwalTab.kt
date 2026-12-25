package com.ecosystemku.assistant.ui.apps.kontenku

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.ui.theme.AppDailyOs
import com.ecosystemku.assistant.ui.theme.AppKontenKu
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val dayHeaderFmt = DateTimeFormatter.ofPattern("EEEE, dd MMM", Locale("in", "ID"))

@Composable
internal fun JadwalTabContent(
    items: List<ContentItemEntity>,
    weekStartDate: String,
    onShiftWeek: (Int) -> Unit,
    onResetWeek: () -> Unit,
    onPlanWithAi: (List<ContentItemEntity>) -> Unit,
    onOpenDayPicker: (String) -> Unit,
    onEditItemDate: (ContentItemEntity) -> Unit,
    onClearItemDate: (ContentItemEntity) -> Unit,
    onSyncToDailyOs: (ContentItemEntity) -> Unit,
    onOpenItem: (ContentItemEntity) -> Unit,
    onStressTestTarget: () -> Unit = {}
) {
    val weekDates = remember(weekStartDate) { KontenKuHelpers.weekRangeDates(weekStartDate) }
    val funnelCounts = remember(items, weekStartDate) {
        KontenKuHelpers.weeklyFunnelCounts(items, weekStartDate)
    }
    val pillarCounts = remember(items, weekStartDate) {
        KontenKuHelpers.weeklyPillarCounts(items, weekStartDate)
    }
    val unscheduled = remember(items) {
        items.filter { it.scheduledDate.isBlank() && ContentStage.fromKey(it.status) != ContentStage.PUBLISHED }
    }
    val itemsByDate = remember(items, weekDates) {
        val set = weekDates.toSet()
        items.filter { it.scheduledDate.trim() in set }.groupBy { it.scheduledDate.trim() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Week Header + AI Schedule Button
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SecondarySurface)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(ElevatedSurface)
                            .clickable { onShiftWeek(-1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.ChevronLeft, "Minggu Sebelumnya", tint = TextPrimary, modifier = Modifier.size(18.dp))
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable(onClick = onResetWeek)
                    ) {
                        val rangeLabel = if (weekDates.size == 7) {
                            "${formatKontenShortDate(weekDates.first())} – ${formatKontenShortDate(weekDates.last())}"
                        } else weekStartDate
                        Text(rangeLabel, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        Text("Ketuk untuk kembali ke minggu ini", color = TextSubtle, fontSize = 10.5.sp)
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(ElevatedSurface)
                            .clickable { onShiftWeek(1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.ChevronRight, "Minggu Berikutnya", tint = TextPrimary, modifier = Modifier.size(18.dp))
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(AppKontenKu)
                        .clickable { onPlanWithAi(unscheduled) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Bantu Atur Jadwal (${unscheduled.size} draf belum terjadwal)",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, AppKontenKu.copy(alpha = 0.4f), RoundedCornerShape(11.dp))
                        .clickable(onClick = onStressTestTarget)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Uji Target Konten Mingguan (0-Token)",
                        color = AppKontenKu,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Balance Bars (3 Funnel + Pillar Breakdown)
        item {
            val totalScheduled = funnelCounts.values.sum().coerceAtLeast(1)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SecondarySurface)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("KESEIMBANGAN 3 TUJUAN MINGGU INI", color = TextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                ContentFunnel.entries.forEach { fn ->
                    val count = funnelCounts[fn] ?: 0
                    val frac = if (funnelCounts.values.sum() == 0) 0f else (count.toFloat() / totalScheduled.toFloat()).coerceIn(0.05f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(fn.label, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("$count konten", color = TextMuted, fontSize = 11.5.sp)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(ElevatedSurface)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(funnelColor(fn))
                            )
                        }
                    }
                }

                if (pillarCounts.isNotEmpty()) {
                    HorizontalDivider(color = BorderSubtle)
                    Text("SEBARAN PILAR MINGGU INI", color = TextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pillarCounts.entries.forEach { (pil, cnt) ->
                            MiniBadge(text = "$pil: $cnt", bg = ElevatedSurface, fg = TextPrimary)
                        }
                    }
                }
            }
        }

        // 7-Day Senin–Minggu Cards
        items(weekDates, key = { it }) { dateStr ->
            JadwalDayCard(
                dateStr = dateStr,
                dayItems = itemsByDate[dateStr].orEmpty(),
                onOpenDayPicker = onOpenDayPicker,
                onEditItemDate = onEditItemDate,
                onClearItemDate = onClearItemDate,
                onSyncToDailyOs = onSyncToDailyOs,
                onOpenItem = onOpenItem
            )
        }

        // Unscheduled Backlog Quick List
        if (unscheduled.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "BELUM TERJADWAL (${unscheduled.size})",
                        color = TextMuted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                    unscheduled.take(10).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElevatedSurface)
                                .clickable { onEditItemDate(item) }
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title.ifBlank { "(Tanpa judul)" }, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${item.platform} · ${ContentFunnel.fromKey(item.funnel).label}", color = TextMuted, fontSize = 10.5.sp)
                            }
                            Text("Jadwalkan", color = AppKontenKu, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JadwalDayCard(
    dateStr: String,
    dayItems: List<ContentItemEntity>,
    onOpenDayPicker: (String) -> Unit,
    onEditItemDate: (ContentItemEntity) -> Unit,
    onClearItemDate: (ContentItemEntity) -> Unit,
    onSyncToDailyOs: (ContentItemEntity) -> Unit,
    onOpenItem: (ContentItemEntity) -> Unit
) {
                val formattedDay = remember(dateStr) {
        runCatching {
            LocalDate.parse(dateStr).format(dayHeaderFmt).replaceFirstChar { it.uppercase() }
        }.getOrDefault(dateStr)
    }
    val isToday = dateStr == LocalDate.now().toString()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SecondarySurface)
            .border(
                1.dp,
                if (isToday) AppKontenKu.copy(alpha = 0.55f) else BorderSubtle,
                RoundedCornerShape(14.dp)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(formattedDay, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (isToday) {
                    MiniBadge(text = "Hari Ini", bg = AppKontenKu.copy(alpha = 0.16f), fg = AppKontenKu)
                }
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ElevatedSurface)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                    .clickable { onOpenDayPicker(dateStr) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Add, "Jadwalkan di $dateStr", tint = AppKontenKu, modifier = Modifier.size(16.dp))
            }
        }

        if (dayItems.isEmpty()) {
            Text("Belum ada jadwal tayang.", color = TextSubtle, fontSize = 11.5.sp)
        } else {
            dayItems.forEach { item ->
                val synced = !item.dailyOsTodoId.isNullOrBlank()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElevatedSurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        .clickable { onOpenItem(item) }
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.title.ifBlank { "(Tanpa judul)" },
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.platform} · ${ContentStage.fromKey(item.status).label}",
                            color = TextMuted,
                            fontSize = 10.5.sp
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (synced) AppDailyOs.copy(alpha = 0.14f) else SecondarySurface)
                                .border(
                                    1.dp,
                                    if (synced) AppDailyOs.copy(alpha = 0.4f) else BorderSubtle,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { onSyncToDailyOs(item) }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (synced) Icons.Outlined.CheckCircle else Icons.Outlined.Check,
                                contentDescription = null,
                                tint = if (synced) AppDailyOs else TextPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (synced) "Perbarui Daily OS" else "Kirim ke Daily OS",
                                color = if (synced) AppDailyOs else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SecondarySurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                                .clickable { onEditItemDate(item) }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text("Pindah", color = TextMuted, fontSize = 11.sp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SecondarySurface)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                                .clickable { onClearItemDate(item) }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text("Lepas", color = TextSubtle, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
