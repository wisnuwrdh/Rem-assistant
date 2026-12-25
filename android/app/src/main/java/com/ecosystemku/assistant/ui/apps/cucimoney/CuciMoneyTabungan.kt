package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.CuciWishlistEntity
import kotlin.math.roundToInt

@Composable
internal fun TabunganViewContent(
    uiState: CuciMoneyUiState,
    onBack: () -> Unit,
    onToggleVisibility: () -> Unit,
    onOpenNewWishlist: () -> Unit,
    onOpenDetail: (CuciWishlistEntity) -> Unit,
    onOpenDeposit: (CuciWishlistEntity) -> Unit,
    onOpenWithdraw: (CuciWishlistEntity, Boolean) -> Unit,
    onOpenEditWishlist: (CuciWishlistEntity) -> Unit,
    onOpenStressTest: (CuciWishlistEntity) -> Unit,
    onRetryLoad: () -> Unit
) {
    val active = remember(uiState.wishlists) { uiState.wishlists.filter { it.status != "Selesai" } }
    val done = remember(uiState.wishlists) { uiState.wishlists.filter { it.status == "Selesai" } }

    val readyList = remember(active) {
        active.filter { it.price > 0L && it.saved >= it.price }
            .sortedBy { CuciMoneyHelpers.svPriorityRank(it.priority) }
    }
    val savingList = remember(active) {
        active.filter { it.saved > 0L && (it.price <= 0L || it.saved < it.price) }
            .sortedBy { CuciMoneyHelpers.svPriorityRank(it.priority) }
    }
    val idleList = remember(active) {
        active.filter { it.saved == 0L }
            .sortedBy { CuciMoneyHelpers.svPriorityRank(it.priority) }
    }

    val totalSaved = remember(uiState.accounts, active) {
        uiState.accounts.firstOrNull { it.isSavings }?.balance ?: active.sumOf { it.saved }
    }
    val totalTarget = remember(active) { active.filter { it.price > 0L }.sumOf { it.price } }
    val overallPct = if (totalTarget > 0L) ((totalSaved * 100.0) / totalTarget).roundToInt().coerceIn(0, 100) else 0

    var impactWishlist by remember { mutableStateOf<CuciWishlistEntity?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CuciMoneyColors.BgObsidian)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            // Subpage Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CuciHeaderIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = "Tabungan Wishlist",
                        color = CuciMoneyColors.InkOnDark,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CuciHeaderIconButton(onClick = onToggleVisibility) {
                            Icon(
                                imageVector = if (uiState.visibility) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = "Ubah visibilitas",
                                tint = CuciMoneyColors.InkOnDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        CuciHeaderIconButton(onClick = onOpenNewWishlist) {
                            Icon(Icons.Outlined.Add, "Tambah target tabungan", tint = CuciMoneyColors.AccentLime, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            when {
                uiState.isLoading -> {
                    item {
                        CuciLoadingSkeleton(
                            onLightSurface = false,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                        )
                    }
                }
                uiState.errorMessage != null -> {
                    item {
                        CuciStatePanel(
                            title = "Gagal memuat data CuciMoney+",
                            description = uiState.errorMessage,
                            ctaLabel = "Muat Ulang Data",
                            onCtaClick = onRetryLoad,
                            onLightSurface = false,
                            isError = true,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                        )
                    }
                }
                else -> {
                    // Networth Hero Card
                    item {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(CuciMoneyColors.SurfaceDark)
                                .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(22.dp))
                                .padding(20.dp)
                        ) {
                            Text(
                                text = "Total Tabungan Terkumpul",
                                color = CuciMoneyColors.InkMutedDark,
                                fontFamily = CuciMoneyTypography.Family,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = CuciMoneyHelpers.formatRp(totalSaved, uiState.visibility),
                                color = CuciMoneyColors.InkOnDark,
                                style = CuciMoneyTypography.TabularStyle,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (totalTarget > 0L) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Target aktif: ${CuciMoneyHelpers.formatCompact(totalTarget, uiState.visibility)}",
                                        color = CuciMoneyColors.InkMutedDark,
                                        style = CuciMoneyTypography.TabularStyle,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = "$overallPct%",
                                        color = CuciMoneyColors.AccentLime,
                                        style = CuciMoneyTypography.TabularStyle,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color.White.copy(alpha = 0.09f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(overallPct / 100f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(CuciMoneyColors.AccentLime)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    if (uiState.wishlists.isEmpty()) {
                        item {
                            CuciStatePanel(
                                title = "Belum ada target tabungan",
                                description = "Buat target wishlist pertamamu dan pantau progresnya tanpa mengganggu dana harian.",
                                ctaLabel = "+ Buat Target Tabungan",
                                onCtaClick = onOpenNewWishlist,
                                onLightSurface = false,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                    }

                    if (readyList.isNotEmpty()) {
                        item { WishlistSectionTitle("Siap Dicairkan (${readyList.size})") }
                        items(readyList, key = { "ready_${it.id}" }) { w ->
                            WishlistCard(
                                item = w,
                                visible = uiState.visibility,
                                actionLabel = "Cairkan Target",
                                ready = true,
                                onClick = { onOpenDetail(w) },
                                onAction = { onOpenWithdraw(w, true) },
                                onImpactClick = { impactWishlist = w }
                            )
                        }
                    }

                    if (savingList.isNotEmpty()) {
                        item { WishlistSectionTitle("Sedang Menabung (${savingList.size})") }
                        items(savingList, key = { "saving_${it.id}" }) { w ->
                            WishlistCard(
                                item = w,
                                visible = uiState.visibility,
                                actionLabel = "+ Setor Tabungan",
                                ready = false,
                                onClick = { onOpenDetail(w) },
                                onAction = { onOpenDeposit(w) },
                                onImpactClick = { impactWishlist = w }
                            )
                        }
                    }

                    if (idleList.isNotEmpty()) {
                        item { WishlistSectionTitle("Belum Mulai (${idleList.size})") }
                        items(idleList, key = { "idle_${it.id}" }) { w ->
                            val hasPrice = w.price > 0L
                            WishlistCard(
                                item = w,
                                visible = uiState.visibility,
                                actionLabel = if (hasPrice) "+ Setor Tabungan" else "Atur Target",
                                ready = false,
                                onClick = { onOpenDetail(w) },
                                onAction = { if (hasPrice) onOpenDeposit(w) else onOpenEditWishlist(w) },
                                onImpactClick = { impactWishlist = w }
                            )
                        }
                    }

                    if (done.isNotEmpty()) {
                        item { WishlistSectionTitle("Sudah Terbeli (${done.size})") }
                        items(done, key = { "done_${it.id}" }) { w ->
                            WishlistCard(
                                item = w,
                                visible = uiState.visibility,
                                actionLabel = "Selesai",
                                ready = true,
                                isDone = true,
                                onClick = { onOpenDetail(w) },
                                onAction = { onOpenDetail(w) },
                                onImpactClick = null
                            )
                        }
                    }
                }
            }
        }

        // Inline Uji Dampak Modal (matching HTML + deep 0-token Stress Test link)
        impactWishlist?.let { w ->
            TabunganImpactDialog(
                uiState = uiState,
                impactWishlist = w,
                onOpenStressTest = onOpenStressTest,
                onDismiss = { impactWishlist = null }
            )
        }
    }
}

@Composable
private fun WishlistSectionTitle(title: String) {
    Text(
        text = title.uppercase(),
        color = CuciMoneyColors.InkMutedDark,
        fontFamily = CuciMoneyTypography.Family,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp)
    )
}

@Composable
private fun WishlistCard(
    item: CuciWishlistEntity,
    visible: Boolean,
    actionLabel: String,
    ready: Boolean,
    isDone: Boolean = false,
    onClick: () -> Unit,
    onAction: () -> Unit,
    onImpactClick: (() -> Unit)?
) {
    val pct = if (item.price > 0L) ((item.saved * 100.0) / item.price).roundToInt().coerceIn(0, 100) else 0
    val barColor = if (ready) CuciMoneyColors.SemanticInDark else CuciMoneyColors.AccentLime

    Column(
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(CuciMoneyColors.SurfaceDark)
            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(22.dp))
            .clickable { onClick() }
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CuciMoneyColors.PrimaryDim),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CuciMoneyHelpers.svIconVector(item.image),
                        contentDescription = item.title,
                        tint = CuciMoneyColors.AccentLime,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = CuciMoneyColors.InkOnDark,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Prioritas: ${item.priority}",
                        color = CuciMoneyColors.InkMutedDark,
                        fontSize = 12.sp
                    )
                }
            }
            if (item.price > 0L) {
                Text(
                    text = "$pct%",
                    color = barColor,
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        if (item.price > 0L && !isDone) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.09f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(pct / 100f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(barColor)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Terkumpul ${CuciMoneyHelpers.formatRp(item.saved, visible)}",
                    color = CuciMoneyColors.InkMutedDark,
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 12.sp
                )
                Text(
                    text = "Target ${CuciMoneyHelpers.formatRp(item.price, visible)}",
                    color = CuciMoneyColors.InkMutedDark,
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 12.sp
                )
            }
        }

        if (!isDone) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.AccentLime)
                        .clickable { onAction() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = actionLabel,
                        color = CuciMoneyColors.InkOnLight,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                if (onImpactClick != null) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CuciMoneyColors.SurfaceDark2)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                            .clickable { onImpactClick() }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Uji Dampak",
                            color = CuciMoneyColors.InkOnDark,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WishlistDetailSheet(
    item: CuciWishlistEntity,
    visible: Boolean,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onDeposit: () -> Unit,
    onWithdraw: (realize: Boolean) -> Unit,
    onStressTest: (() -> Unit)? = null
) {
    val history = remember(item.historyJson) { CuciMoneyHelpers.parseWishlistHistory(item.historyJson).sortedByDescending { it.ts } }
    val pct = if (item.price > 0L) ((item.saved * 100.0) / item.price).roundToInt().coerceIn(0, 100) else 0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8050706))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(CuciMoneyColors.SurfaceDark)
                .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.PrimaryDim),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CuciMoneyHelpers.svIconVector(item.image),
                        contentDescription = item.title,
                        tint = CuciMoneyColors.AccentLime,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, color = CuciMoneyColors.InkOnDark, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${item.priority} · ${item.status}", color = CuciMoneyColors.InkMutedDark, fontSize = 12.sp)
                }
                CuciHeaderIconButton(onClick = onEdit, size = 38.dp) {
                    Icon(Icons.Outlined.Edit, "Edit", tint = CuciMoneyColors.AccentLime, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                CuciHeaderIconButton(onClick = onClose, size = 38.dp) {
                    Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CuciMoneyColors.BgObsidian)
                    .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Terkumpul", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp)
                        Text(
                            CuciMoneyHelpers.formatRp(item.saved, visible),
                            color = CuciMoneyColors.AccentLime,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Target", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp)
                        Text(
                            if (item.price > 0L) CuciMoneyHelpers.formatRp(item.price, visible) else "Belum diatur",
                            color = CuciMoneyColors.InkOnDark,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (item.price > 0L) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.09f))) {
                        Box(modifier = Modifier.fillMaxWidth(pct / 100f).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(CuciMoneyColors.AccentLime))
                    }
                }
            }

            if (item.status != "Selesai") {
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CuciMoneyColors.AccentLime)
                            .clickable { onDeposit() }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+ Setor Tabungan", color = CuciMoneyColors.InkOnLight, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    if (item.saved > 0L) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(CuciMoneyColors.SurfaceDark2)
                                .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                                .clickable { onWithdraw(true) }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Cairkan", color = CuciMoneyColors.InkOnDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (item.price > 0L && onStressTest != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CuciMoneyColors.SurfaceDark2)
                            .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                            .clickable(onClick = onStressTest)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Uji Dampak Beli (0-Token)", color = CuciMoneyColors.AccentLime, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text("RIWAYAT TABUNGAN (${history.size})", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            if (history.isEmpty()) {
                Text("Belum ada riwayat setoran", color = CuciMoneyColors.InkMutedDark, fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
            } else {
                LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(history, key = { h -> "${h.ts}_${h.type}_${h.amount}_${h.accountName}" }) { h ->
                        val isIn = h.type == "in"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CuciMoneyColors.BgObsidian)
                                .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isIn) "Setoran dari ${h.accountName}" else if (h.kind == "realize") "Dicairkan ke ${h.accountName}" else "Dikembalikan ke ${h.accountName}",
                                    color = CuciMoneyColors.InkOnDark,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(CuciMoneyHelpers.formatDateShort(h.date), color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp)
                            }
                            Text(
                                text = "${if (isIn) "+" else "−"}${CuciMoneyHelpers.formatRp(h.amount, visible)}",
                                color = if (isIn) CuciMoneyColors.SemanticInDark else CuciMoneyColors.SemanticOutDark,
                                style = CuciMoneyTypography.TabularStyle,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WishlistFormSheet(
    existing: CuciWishlistEntity?,
    onClose: () -> Unit,
    onSave: (title: String, price: Long, priority: String, image: String) -> Unit,
    onDelete: (() -> Unit)?
) {
    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
    var priceText by remember(existing) { mutableStateOf(existing?.price?.takeIf { it > 0L }?.toString() ?: "") }
    var priority by remember(existing) { mutableStateOf(existing?.priority ?: "Nanti") }
    var image by remember(existing) { mutableStateOf(existing?.image ?: "bag") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8050706))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(CuciMoneyColors.SurfaceDark)
                .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (existing == null) "Wishlist Baru" else "Edit Wishlist",
                    color = CuciMoneyColors.InkOnDark,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (existing != null && onDelete != null) {
                        CuciHeaderIconButton(onClick = onDelete, size = 36.dp) {
                            Icon(Icons.Outlined.DeleteOutline, "Hapus", tint = CuciMoneyColors.SemanticOutDark, modifier = Modifier.size(18.dp))
                        }
                    }
                    CuciHeaderIconButton(onClick = onClose, size = 36.dp) {
                        Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("NAMA TARGET", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.BgObsidian)
                    .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 11.dp)
            ) {
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    textStyle = TextStyle(color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (title.isEmpty()) Text("Contoh: Laptop Kerja Baru", color = CuciMoneyColors.InkMutedDark, fontSize = 14.sp)
                        inner()
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("HARGA TARGET (RP)", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.BgObsidian)
                    .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 11.dp)
            ) {
                BasicTextField(
                    value = priceText,
                    onValueChange = { v -> priceText = v.filter { it.isDigit() } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = CuciMoneyTypography.TabularStyle.copy(color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (priceText.isEmpty()) Text("0", color = CuciMoneyColors.InkMutedDark, fontSize = 14.sp)
                        inner()
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("PRIORITAS", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CuciMoneyHelpers.SV_PRIORITIES.forEach { p ->
                    val sel = priority == p
                    val col = CuciMoneyHelpers.svPriorityColor(p)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) col.copy(alpha = 0.2f) else CuciMoneyColors.BgObsidian)
                            .border(1.dp, if (sel) col else CuciMoneyColors.BorderDark, RoundedCornerShape(12.dp))
                            .clickable { priority = p }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(p, color = if (sel) col else CuciMoneyColors.InkMutedDark, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("IKON", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CuciMoneyHelpers.SV_ICONS.forEach { ic ->
                    val sel = image == ic.key
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) CuciMoneyColors.PrimaryDim else CuciMoneyColors.BgObsidian)
                            .border(1.5.dp, if (sel) CuciMoneyColors.AccentLime else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { image = ic.key },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ic.icon,
                            contentDescription = ic.label,
                            tint = if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkOnDark,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.AccentLime)
                    .clickable {
                        if (title.isNotBlank()) {
                            onSave(title.trim(), priceText.toLongOrNull() ?: 0L, priority, image)
                        }
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Wishlist", color = CuciMoneyColors.InkOnLight, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
internal fun WishlistDepositSheet(
    uiState: CuciMoneyUiState,
    item: CuciWishlistEntity,
    onClose: () -> Unit,
    onDeposit: (accountId: Long, amount: Long) -> Unit
) {
    val activeBook = CuciMoneyHelpers.activeBook(uiState)
    val bookAccIds = remember(activeBook) {
        activeBook?.let { CuciMoneyHelpers.parseAccountIds(it.accountIdsJson).toSet() } ?: emptySet()
    }
    val sourceAccounts = remember(uiState.accounts, bookAccIds) {
        val list = uiState.accounts.filter { !it.isSavings && it.id in bookAccIds }
        list.ifEmpty { uiState.accounts.filter { !it.isSavings } }
    }
    var selectedAccId by remember { mutableLongStateOf(sourceAccounts.firstOrNull()?.id ?: 1L) }
    var amountText by remember { mutableStateOf("") }
    val remainingNeeded = (item.price - item.saved).coerceAtLeast(0L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8050706))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(CuciMoneyColors.SurfaceDark)
                .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Setor ke ${item.title}", color = CuciMoneyColors.InkOnDark, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                CuciHeaderIconButton(onClick = onClose, size = 36.dp) {
                    Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text("NOMINAL SETORAN (RP)", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.BgObsidian)
                    .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                BasicTextField(
                    value = amountText,
                    onValueChange = { v -> amountText = v.filter { it.isDigit() } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = CuciMoneyTypography.TabularStyle.copy(color = CuciMoneyColors.InkOnDark, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (amountText.isEmpty()) Text("0", color = CuciMoneyColors.InkMutedDark, fontSize = 16.sp)
                        inner()
                    }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(50_000L to "50rb", 100_000L to "100rb", 500_000L to "500rb").forEach { (amt, lbl) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(CuciMoneyColors.SurfaceDark2)
                            .clickable { amountText = amt.toString() }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(lbl, color = CuciMoneyColors.InkOnDark, style = CuciMoneyTypography.TabularStyle, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (remainingNeeded > 0L) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(CuciMoneyColors.PrimaryDim)
                            .clickable { amountText = remainingNeeded.toString() }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text("Pas sisa", color = CuciMoneyColors.AccentLime, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text("SUMBER AKUN", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 190.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(sourceAccounts, key = { it.id }) { acc ->
                    val sel = acc.id == selectedAccId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) CuciMoneyColors.PrimaryDim else CuciMoneyColors.BgObsidian)
                            .border(1.dp, if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                            .clickable { selectedAccId = acc.id }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = CuciMoneyHelpers.accountIconVector(acc),
                            contentDescription = acc.name,
                            tint = if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkMutedDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(acc.name, color = CuciMoneyColors.InkOnDark, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(
                            CuciMoneyHelpers.formatRp(acc.balance, true),
                            color = CuciMoneyColors.AccentLime,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.AccentLime)
                    .clickable {
                        val amt = amountText.toLongOrNull() ?: 0L
                        if (amt > 0L) onDeposit(selectedAccId, amt)
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Setoran", color = CuciMoneyColors.InkOnLight, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
internal fun WishlistWithdrawSheet(
    uiState: CuciMoneyUiState,
    item: CuciWishlistEntity,
    realizeDefault: Boolean,
    onClose: () -> Unit,
    onConfirm: (accountId: Long, realize: Boolean, markDone: Boolean) -> Unit
) {
    val activeBook = CuciMoneyHelpers.activeBook(uiState)
    val bookAccIds = remember(activeBook) {
        activeBook?.let { CuciMoneyHelpers.parseAccountIds(it.accountIdsJson).toSet() } ?: emptySet()
    }
    val targetAccounts = remember(uiState.accounts, bookAccIds) {
        val list = uiState.accounts.filter { !it.isSavings && it.id in bookAccIds }
        list.ifEmpty { uiState.accounts.filter { !it.isSavings } }
    }
    var selectedAccId by remember { mutableLongStateOf(targetAccounts.firstOrNull()?.id ?: 1L) }
    var realize by remember(realizeDefault) { mutableStateOf(realizeDefault) }
    var markDone by remember(realizeDefault) { mutableStateOf(realizeDefault) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8050706))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(CuciMoneyColors.SurfaceDark)
                .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Cairkan Tabungan", color = CuciMoneyColors.InkOnDark, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                CuciHeaderIconButton(onClick = onClose, size = 36.dp) {
                    Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Saldo tabungan ${item.title}: ${CuciMoneyHelpers.formatRp(item.saved, true)}",
                color = CuciMoneyColors.AccentLime,
                style = CuciMoneyTypography.TabularStyle,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (realize) CuciMoneyColors.PrimaryDim else CuciMoneyColors.BgObsidian)
                        .border(1.dp, if (realize) CuciMoneyColors.AccentLime else CuciMoneyColors.BorderDark, RoundedCornerShape(12.dp))
                        .clickable { realize = true; markDone = true }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Cairkan ke Akun", color = if (realize) CuciMoneyColors.AccentLime else CuciMoneyColors.InkMutedDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (!realize) CuciMoneyColors.ExpenseDim else CuciMoneyColors.BgObsidian)
                        .border(1.dp, if (!realize) CuciMoneyColors.SemanticOutDark else CuciMoneyColors.BorderDark, RoundedCornerShape(12.dp))
                        .clickable { realize = false; markDone = false }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Kembalikan Semua", color = if (!realize) CuciMoneyColors.SemanticOutDark else CuciMoneyColors.InkMutedDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (realize) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { markDone = !markDone }
                ) {
                    Checkbox(
                        checked = markDone,
                        onCheckedChange = { markDone = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = CuciMoneyColors.AccentLime,
                            checkmarkColor = CuciMoneyColors.InkOnLight
                        )
                    )
                    Text("Tandai wishlist Selesai", color = CuciMoneyColors.InkOnDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("AKUN TUJUAN", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 190.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(targetAccounts, key = { it.id }) { acc ->
                    val sel = acc.id == selectedAccId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) CuciMoneyColors.PrimaryDim else CuciMoneyColors.BgObsidian)
                            .border(1.dp, if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                            .clickable { selectedAccId = acc.id }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = CuciMoneyHelpers.accountIconVector(acc),
                            contentDescription = acc.name,
                            tint = if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkMutedDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(acc.name, color = CuciMoneyColors.InkOnDark, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(
                            CuciMoneyHelpers.formatRp(acc.balance, true),
                            color = CuciMoneyColors.AccentLime,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (realize) CuciMoneyColors.AccentLime else CuciMoneyColors.SemanticOutDark)
                    .clickable { onConfirm(selectedAccId, realize, markDone) }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (realize) "Cairkan Sekarang" else "Kembalikan Dana",
                    color = if (realize) CuciMoneyColors.InkOnLight else Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun TabunganImpactDialog(
    uiState: CuciMoneyUiState,
    impactWishlist: CuciWishlistEntity,
    onOpenStressTest: (CuciWishlistEntity, Long) -> Unit,
    onDismiss: () -> Unit
) {
    impactWishlist.let { w ->
        val activeBook = CuciMoneyHelpers.activeBook(uiState)
        val bookAccIds = activeBook?.let { CuciMoneyHelpers.parseAccountIds(it.accountIdsJson).toSet() } ?: emptySet()
        val liquidCash = uiState.accounts.filter { !it.isSavings && it.id in bookAccIds }.sumOf { it.balance }
        val sisa = (w.price - w.saved).coerceAtLeast(0L)
        val ratio = if (liquidCash > 0L) ((sisa * 100.0) / liquidCash).roundToInt() else 100
        val isSafe = ratio <= 35

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB8050706))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(CuciMoneyColors.SurfaceDark)
                    .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(28.dp))
                    .clickable(enabled = false) {}
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Uji Dampak: ${w.title}",
                        color = CuciMoneyColors.InkOnDark,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    CuciHeaderIconButton(onClick = onDismiss, size = 36.dp) {
                        Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (w.price > 0L) {
                        "Kekurangan target saat ini adalah ${CuciMoneyHelpers.formatRp(sisa, uiState.visibility)} ($ratio% dari saldo likuid buku aktif)."
                    } else {
                        "Atur harga target terlebih dahulu untuk mensimulasikan dampak ke arus kas buku aktif."
                    },
                    color = CuciMoneyColors.InkOnDark,
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.BgObsidian)
                        .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Text("Simulasi Status", color = CuciMoneyColors.InkMutedDark, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isSafe) "Aman direalisasikan bertahap" else "Disarankan cicil tabungan bulanan",
                        color = if (isSafe) CuciMoneyColors.SemanticInDark else CuciMoneyColors.SemanticWarn,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                if (w.price > 0L) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CuciMoneyColors.AccentLime)
                            .clickable {
                                onDismiss()
                                onOpenStressTest(w)
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Simulasi Mendalam (0-Token)",
                            color = CuciMoneyColors.InkOnLight,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}
