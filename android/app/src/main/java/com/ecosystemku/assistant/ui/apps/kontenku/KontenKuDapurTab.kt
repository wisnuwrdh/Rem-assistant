package com.ecosystemku.assistant.ui.apps.kontenku

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.ui.theme.AppDailyOs
import com.ecosystemku.assistant.ui.theme.AppKontenKu
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DapurKontenTabContent(
    items: List<ContentItemEntity>,
    stageFilter: ContentStage?,
    funnelFilter: ContentFunnel?,
    searchQuery: String,
    onStageFilterChange: (ContentStage?) -> Unit,
    onFunnelFilterChange: (ContentFunnel?) -> Unit,
    onSearchChange: (String) -> Unit,
    onRecordVoiceIdea: () -> Unit,
    onAddNew: () -> Unit,
    onOpenItem: (ContentItemEntity) -> Unit,
    onChangeStage: (ContentItemEntity, ContentStage) -> Unit,
    onHookVariations: (ContentItemEntity) -> Unit,
    onRepurpose: (ContentItemEntity) -> Unit,
    onHandoffRem: (ContentItemEntity) -> Unit,
    onDeleteItem: (ContentItemEntity) -> Unit
) {
    val stageCounts = remember(items) {
        ContentStage.entries.associateWith { st ->
            items.count { ContentStage.fromKey(it.status) == st }
        }
    }

    val filtered = remember(items, stageFilter, funnelFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        items.filter { item ->
            val matchStage = stageFilter == null || ContentStage.fromKey(item.status) == stageFilter
            val matchFunnel = funnelFilter == null || ContentFunnel.fromKey(item.funnel) == funnelFilter
            val matchSearch = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.hook.lowercase().contains(q) ||
                item.body.lowercase().contains(q) ||
                item.pillar.lowercase().contains(q) ||
                item.platform.lowercase().contains(q)
            matchStage && matchFunnel && matchSearch
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick Action Row: Search + Voice Ide
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(11.dp))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Search, null, tint = TextSubtle, modifier = Modifier.size(16.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text("Cari judul, hook, pilar...", color = TextSubtle, fontSize = 12.5.sp)
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = UiSans, fontSize = 12.5.sp, color = TextPrimary),
                            cursorBrush = SolidColor(AppKontenKu),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            Icons.Outlined.Close,
                            "Bersihkan",
                            tint = TextMuted,
                            modifier = Modifier.size(14.dp).clickable { onSearchChange("") }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(AppKontenKu.copy(alpha = 0.14f))
                        .border(1.dp, AppKontenKu.copy(alpha = 0.4f), RoundedCornerShape(11.dp))
                        .clickable(onClick = onRecordVoiceIdea)
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Outlined.Mic, "Rekam Ide Suara", tint = AppKontenKu, modifier = Modifier.size(16.dp))
                    Text("Suara", color = AppKontenKu, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 4-Stage Pipeline Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PipelineFilterChip(
                    label = "Semua (${items.size})",
                    selected = stageFilter == null,
                    onClick = { onStageFilterChange(null) }
                )
                ContentStage.entries.forEach { st ->
                    PipelineFilterChip(
                        label = "${st.label} (${stageCounts[st] ?: 0})",
                        selected = stageFilter == st,
                        onClick = { onStageFilterChange(if (stageFilter == st) null else st) }
                    )
                }
            }
        }

        // Funnel Filter Chips (User-friendly labels)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ContentFunnel.entries.forEach { fn ->
                    val active = funnelFilter == fn
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) TextPrimary else SecondarySurface)
                            .border(1.dp, if (active) TextPrimary else BorderSubtle, RoundedCornerShape(50))
                            .clickable { onFunnelFilterChange(if (active) null else fn) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = fn.label,
                            color = if (active) DominantBg else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp))
                        .padding(horizontal = 24.dp, vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Campaign, null, tint = TextSubtle, modifier = Modifier.size(30.dp))
                    Text(
                        text = if (items.isEmpty()) "Dapur Konten masih kosong" else "Tidak ada konten yang cocok",
                        color = TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (items.isEmpty()) {
                            "Catat ide konten pertamamu atau rekam ide suara langsung."
                        } else {
                            "Coba ubah filter status, tujuan, atau kata kunci pencarian."
                        },
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                    if (items.isEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AppKontenKu)
                                    .clickable(onClick = onAddNew)
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text("+ Tambah Draf", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ElevatedSurface)
                                    .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
                                    .clickable(onClick = onRecordVoiceIdea)
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text("Rekam Ide Suara", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                DapurItemCard(
                    item = item,
                    onOpenItem = onOpenItem,
                    onChangeStage = onChangeStage,
                    onHookVariations = onHookVariations,
                    onRepurpose = onRepurpose,
                    onHandoffRem = onHandoffRem,
                    onDeleteItem = onDeleteItem
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DapurItemCard(
    item: ContentItemEntity,
    onOpenItem: (ContentItemEntity) -> Unit,
    onChangeStage: (ContentItemEntity, ContentStage) -> Unit,
    onHookVariations: (ContentItemEntity) -> Unit,
    onRepurpose: (ContentItemEntity) -> Unit,
    onHandoffRem: (ContentItemEntity) -> Unit,
    onDeleteItem: (ContentItemEntity) -> Unit
) {
        val stage = ContentStage.fromKey(item.status)
        val funnel = ContentFunnel.fromKey(item.funnel)
        val nextStage = ContentStage.entries[(ContentStage.entries.indexOf(stage) + 1) % ContentStage.entries.size]

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SecondarySurface)
                .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                .clickable { onOpenItem(item) }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    MiniBadge(
                        text = "${item.platform} · ${item.format}",
                        bg = ElevatedSurface,
                        fg = TextPrimary
                    )
                    MiniBadge(
                        text = funnel.label,
                        bg = AppKontenKu.copy(alpha = 0.14f),
                        fg = AppKontenKu
                    )
                    if (item.pillar.isNotBlank()) {
                        MiniBadge(text = item.pillar, bg = ElevatedSurface, fg = TextMuted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(stageColor(stage).copy(alpha = 0.15f))
                            .border(1.dp, stageColor(stage).copy(alpha = 0.35f), RoundedCornerShape(50))
                            .clickable { onChangeStage(item, nextStage) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(stage.label, color = stageColor(stage), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable { onDeleteItem(item) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, "Hapus", tint = TextSubtle, modifier = Modifier.size(15.dp))
                    }
                }
            }

            Text(
                text = item.title.ifBlank { "(Tanpa judul)" },
                fontFamily = UiSans,
                color = TextPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (item.hook.isNotBlank()) {
                Text(
                    text = "Pembuka: ${item.hook}",
                    color = TextPrimary.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (item.body.isNotBlank()) {
                Text(
                    text = item.body,
                    color = TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.scheduledDate.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.CalendarToday, null, tint = TextMuted, modifier = Modifier.size(12.dp))
                    Text(
                        text = "Tayang: ${formatKontenShortDate(item.scheduledDate)}",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                    if (!item.dailyOsTodoId.isNullOrBlank()) {
                        Text("· Sinkron Daily OS", color = AppDailyOs, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            HorizontalDivider(color = BorderSubtle)

            // Action Buttons Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CardActionChip(
                    icon = Icons.Outlined.AutoAwesome,
                    label = "3 Variasi Pembuka",
                    tint = AppKontenKu,
                    onClick = { onHookVariations(item) }
                )
                CardActionChip(
                    icon = Icons.Outlined.SwapHoriz,
                    label = "Ubah Format",
                    tint = TextPrimary,
                    onClick = { onRepurpose(item) }
                )
                CardActionChip(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    label = "Poles Bareng Rem",
                    tint = AppKontenKu,
                    onClick = { onHandoffRem(item) }
                )
            }
        }
}

@Composable
internal fun PipelineFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) AppKontenKu else SecondarySurface)
            .border(1.dp, if (selected) AppKontenKu else BorderSubtle, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else TextMuted,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
internal fun MiniBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, color = fg, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun CardActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(ElevatedSurface)
            .border(1.dp, BorderSubtle, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(13.dp))
        Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

internal fun stageColor(stage: ContentStage): Color = when (stage) {
    ContentStage.IDEA -> Color(0xFF94A3B8)
    ContentStage.SCRIPTING -> SemanticWarning
    ContentStage.READY -> AppKontenKu
    ContentStage.PUBLISHED -> SemanticSuccess
}

internal fun funnelColor(funnel: ContentFunnel): Color = when (funnel) {
    ContentFunnel.TOFU -> Color(0xFF38BDF8)
    ContentFunnel.MOFU -> Color(0xFFF59E0B)
    ContentFunnel.BOFU -> AppKontenKu
}
