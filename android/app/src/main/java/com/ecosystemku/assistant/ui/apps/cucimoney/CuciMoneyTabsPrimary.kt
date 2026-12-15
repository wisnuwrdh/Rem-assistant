package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import kotlin.math.abs

@Composable
internal fun BukuTabContent(
    uiState: CuciMoneyUiState,
    viewMonth: Int,
    viewYear: Int,
    onChangeMonth: (Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenBookSheet: () -> Unit,
    onToggleVisibility: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenTabungan: () -> Unit,
    onOpenLainnya: () -> Unit,
    onOpenAddAccount: () -> Unit,
    onOpenAccountDetail: (CuciAccountEntity) -> Unit,
    onOpenAllTransactions: () -> Unit,
    onOpenBudgetDetail: (Int, Int) -> Unit,
    onOpenSetupBudget: (Int, Int) -> Unit,
    onOpenTrxDetail: (CuciTransactionEntity) -> Unit,
    onOpenRecordTrx: () -> Unit,
    onRetryLoad: () -> Unit
) {
    val activeBook = CuciMoneyHelpers.activeBook(uiState)
    val bookId = activeBook?.id ?: uiState.currentBookId
    val bookAccIds = remember(activeBook) {
        activeBook?.let { CuciMoneyHelpers.parseAccountIds(it.accountIdsJson).toSet() } ?: emptySet()
    }
    val bookAccounts = remember(uiState.accounts, bookAccIds) {
        uiState.accounts.filter { !it.isSavings && it.id in bookAccIds }
    }
    val balance = remember(uiState.accounts, bookAccIds) {
        uiState.accounts.filter { it.id in bookAccIds }.sumOf { it.balance }
    }

    val monthPrefix = remember(viewYear, viewMonth) {
        String.format("%04d-%02d", viewYear, viewMonth + 1)
    }
    val allBookTrxs = remember(uiState.transactions, bookId) {
        uiState.transactions.filter { it.bookId == bookId }
    }
    val monthTrxs = remember(allBookTrxs, monthPrefix) {
        allBookTrxs.filter { it.date.startsWith(monthPrefix) }
            .sortedWith(compareByDescending<CuciTransactionEntity> { it.date }.thenByDescending { it.createdAt })
    }
    val monthIncome = remember(monthTrxs) {
        monthTrxs.filter { it.transferPair == null && it.direction == "in" }.sumOf { it.amount }
    }
    val monthExpense = remember(monthTrxs) {
        monthTrxs.filter { it.transferPair == null && it.direction == "out" }.sumOf { it.amount }
    }

    val (nowYear, nowMonth) = CuciMoneyHelpers.currentYearMonth()
    val isCurrentMonth = viewYear == nowYear && viewMonth == nowMonth

    val catById = remember(uiState.categories) { uiState.categories.associateBy { it.id } }
    val accById = remember(uiState.accounts) { uiState.accounts.associateBy { it.id } }

    val activeBudget = remember(uiState.masterBudgets, bookId, viewMonth, viewYear) {
        uiState.masterBudgets.firstOrNull {
            it.bookId == bookId && it.month == viewMonth && it.year == viewYear
        }
    }

    val periodLabel = remember(viewMonth, viewYear) {
        "${CuciMoneyHelpers.MONTH_SHORT[viewMonth].uppercase()} $viewYear"
    }

    // Collapse transfer pairs into single display entries
    val displayTrxs = remember(monthTrxs) {
        val seenPairs = mutableSetOf<Long>()
        monthTrxs.filter { t ->
            val p = t.transferPair
            if (p != null) {
                if (p in seenPairs) false else {
                    seenPairs.add(p)
                    true
                }
            } else true
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CuciMoneyColors.BgObsidian)
    ) {
        // Top Header with Book Switcher + Search + Visibility
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CuciMoney+ · Buku Aktif",
                        color = CuciMoneyColors.InkMutedDark,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenBookSheet() }
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = activeBook?.name ?: "Personal",
                            color = CuciMoneyColors.InkOnDark,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = "Pilih buku",
                            tint = CuciMoneyColors.AccentLime,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CuciHeaderIconButton(onClick = onOpenSearch) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Cari transaksi",
                            tint = CuciMoneyColors.InkOnDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    CuciHeaderIconButton(onClick = onToggleVisibility) {
                        Icon(
                            imageVector = if (uiState.visibility) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            contentDescription = if (uiState.visibility) "Sembunyikan nominal" else "Tampilkan nominal",
                            tint = CuciMoneyColors.InkOnDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Hero Balance + Inline Month Stepper
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Total Saldo",
                        color = CuciMoneyColors.InkMutedDark,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(CuciMoneyColors.SurfaceDark)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(999.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { onChangeMonth(-1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.ChevronLeft,
                                contentDescription = "Bulan sebelumnya",
                                tint = CuciMoneyColors.InkOnDark,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "${CuciMoneyHelpers.MONTH_SHORT[viewMonth]} $viewYear",
                            color = CuciMoneyColors.InkOnDark,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .then(
                                    if (!isCurrentMonth) Modifier.clickable { onChangeMonth(1) }
                                    else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.ChevronRight,
                                contentDescription = "Bulan berikutnya",
                                tint = if (!isCurrentMonth) CuciMoneyColors.InkOnDark else CuciMoneyColors.InkMutedDark.copy(alpha = 0.35f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = CuciMoneyHelpers.formatHero(balance, uiState.visibility),
                        color = CuciMoneyColors.InkOnDark,
                        style = CuciMoneyTypography.TabularStyle,
                        fontSize = 31.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (uiState.visibility && abs(balance) < 100_000_000L) {
                        Text(
                            text = ",00",
                            color = CuciMoneyColors.InkMutedDark,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Masuk",
                            color = CuciMoneyColors.InkMutedDark,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = CuciMoneyHelpers.formatCompact(monthIncome, uiState.visibility),
                            color = CuciMoneyColors.SemanticInDark,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Keluar",
                            color = CuciMoneyColors.InkMutedDark,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = CuciMoneyHelpers.formatCompact(monthExpense, uiState.visibility),
                            color = CuciMoneyColors.SemanticOutDark,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Quick Action Pills Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(CuciMoneyColors.SurfaceDark)
                        .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(999.dp))
                        .clickable { onOpenTransfer() }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Outlined.SwapHoriz, null, tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Transfer",
                        color = CuciMoneyColors.InkOnDark,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(CuciMoneyColors.SurfaceDark)
                        .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(999.dp))
                        .clickable { onOpenTabungan() }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Outlined.Savings, null, tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Tabungan",
                        color = CuciMoneyColors.InkOnDark,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(CuciMoneyColors.SurfaceDark)
                        .border(1.dp, CuciMoneyColors.BorderDark, CircleShape)
                        .clickable { onOpenLainnya() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.GridView, "Buka menu lainnya", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Section Header: Dompet Saya + Tambah
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Dompet Saya",
                    color = CuciMoneyColors.InkOnDark,
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenAddAccount() }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+ Tambah",
                        color = CuciMoneyColors.AccentLime,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Individual Wallet Cards Carousel (NO duplicate "Semua Dompet" card)
        item {
            when {
                uiState.isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(280.dp)
                                .height(176.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(CuciMoneyColors.SurfaceDark)
                        )
                        Box(
                            modifier = Modifier
                                .width(90.dp)
                                .height(176.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(CuciMoneyColors.SurfaceDark)
                        )
                    }
                }
                bookAccounts.isEmpty() -> {
                    CuciStatePanel(
                        title = "Belum ada dompet di buku ini",
                        description = "Tambahkan rekening bank, e-wallet, atau tunai agar saldo terpantau.",
                        ctaLabel = "Tambah Dompet",
                        onCtaClick = onOpenAddAccount,
                        onLightSurface = false,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
                    )
                }
                else -> {
                    LazyRow(
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(bookAccounts, key = { it.id }) { acc ->
                            CuciVisualWalletCard(
                                account = acc,
                                bookTransactions = monthTrxs,
                                cardStyles = uiState.cardStyles,
                                periodText = periodLabel,
                                visible = uiState.visibility,
                                onClick = { onOpenAccountDetail(acc) }
                            )
                        }
                    }
                }
            }
        }

        // White Bottom Sheet Ledger ("Transaksi Terbaru")
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 380.dp)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(CuciMoneyColors.SheetLight)
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 96.dp)
            ) {
                // Sheet drag handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFFD6DCD9))
                )
                Spacer(modifier = Modifier.height(14.dp))

                // Sheet header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Transaksi Terbaru",
                        color = CuciMoneyColors.InkOnLight,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenAllTransactions() }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Lihat semua",
                            color = CuciMoneyColors.InkMutedLight,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                when {
                    uiState.isLoading -> {
                        CuciLoadingSkeleton(onLightSurface = true)
                    }
                    uiState.errorMessage != null -> {
                        CuciStatePanel(
                            title = "Gagal memuat data CuciMoney+",
                            description = uiState.errorMessage,
                            ctaLabel = "Muat Ulang Data",
                            onCtaClick = onRetryLoad,
                            onLightSurface = true,
                            isError = true
                        )
                    }
                    else -> {
                        // Compact Budget Strip inside White Sheet
                        val spent = if (activeBudget != null) {
                            computeBudgetSpent(activeBudget, uiState.transactions)
                        } else monthExpense
                        val limit = activeBudget?.limitAmount ?: 0L
                        val budgetPct = if (limit > 0L) ((spent * 100.0) / limit).toInt() else 0
                        val clampedPct = budgetPct.coerceIn(0, 100)
                        val barColor = when {
                            budgetPct > 100 -> CuciMoneyColors.SemanticOutLight
                            budgetPct >= 70 -> CuciMoneyColors.SemanticWarn
                            else -> CuciMoneyColors.InkOnLight
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CuciMoneyColors.SheetLightMuted)
                                .border(1.dp, CuciMoneyColors.BorderLight, RoundedCornerShape(16.dp))
                                .clickable {
                                    if (activeBudget != null) onOpenBudgetDetail(viewMonth, viewYear)
                                    else onOpenSetupBudget(viewMonth, viewYear)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Anggaran ${CuciMoneyHelpers.MONTH_NAMES[viewMonth]}",
                                    color = CuciMoneyColors.InkOnLight,
                                    fontFamily = CuciMoneyTypography.Family,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (activeBudget != null) {
                                        "$budgetPct% dari ${CuciMoneyHelpers.formatCompact(limit, uiState.visibility)}"
                                    } else {
                                        "Belum diatur · Ketuk atur"
                                    },
                                    color = CuciMoneyColors.InkMutedLight,
                                    style = CuciMoneyTypography.TabularStyle,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (activeBudget != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0xFFDFE5E2))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(clampedPct / 100f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(barColor)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (displayTrxs.isEmpty()) {
                            CuciStatePanel(
                                title = "Belum ada catatan transaksi",
                                description = "Catat pemasukan, pengeluaran, atau transfer pertama kamu dengan tombol tambah di bawah.",
                                ctaLabel = "Catat Transaksi Pertama",
                                onCtaClick = onOpenRecordTrx,
                                onLightSurface = true
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                displayTrxs.take(15).forEach { t ->
                                    val isTransfer = t.transferPair != null
                                    if (isTransfer) {
                                        val pair = uiState.transactions.firstOrNull {
                                            it.transferPair == t.transferPair && it.id != t.id
                                        }
                                        val outTrx = if (t.direction == "out") t else pair
                                        val inTrx = if (t.direction == "in") t else pair
                                        val fromAcc = accById[outTrx?.accountId]?.name ?: "Akun"
                                        val toAcc = accById[inTrx?.accountId]?.name ?: "Akun"
                                        CuciTransactionRow(
                                            isTransfer = true,
                                            iconBg = CuciMoneyColors.SheetLightMuted,
                                            title = "$fromAcc → $toAcc",
                                            subtitle = "Transfer · ${CuciMoneyHelpers.formatDayMonthShort(t.date)}",
                                            amountText = CuciMoneyHelpers.formatRp(t.amount, uiState.visibility),
                                            amountColor = CuciMoneyColors.TransferOnLight,
                                            onLightSurface = true,
                                            onClick = { onOpenTrxDetail(outTrx ?: t) }
                                        )
                                    } else {
                                        val cat = catById[t.categoryId]
                                        val acc = accById[t.accountId]
                                        val isIn = t.direction == "in"
                                        val sign = if (isIn) "+ " else "- "
                                        CuciTransactionRow(
                                            icon = CuciMoneyHelpers.categoryIconVector(cat?.emoji),
                                            iconBg = CuciMoneyColors.SheetLightMuted,
                                            title = t.title,
                                            subtitle = "${cat?.name ?: "Lainnya"} · ${acc?.name ?: ""} · ${CuciMoneyHelpers.formatDayMonthShort(t.date)}",
                                            amountText = "$sign${CuciMoneyHelpers.formatRp(t.amount, uiState.visibility)}",
                                            amountColor = if (isIn) CuciMoneyColors.SemanticInLight else CuciMoneyColors.InkOnLight,
                                            onLightSurface = true,
                                            onClick = { onOpenTrxDetail(t) }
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
}

@Composable
internal fun DompetTabContent(
    uiState: CuciMoneyUiState,
    onBack: () -> Unit,
    onToggleVisibility: () -> Unit,
    onOpenAccountDetail: (CuciAccountEntity) -> Unit,
    onOpenAddAccount: () -> Unit,
    onOpenTabungan: () -> Unit,
    onRetryLoad: () -> Unit
) {
    val activeBook = CuciMoneyHelpers.activeBook(uiState)
    val bookId = activeBook?.id ?: uiState.currentBookId
    val bookAccIds = remember(activeBook) {
        activeBook?.let { CuciMoneyHelpers.parseAccountIds(it.accountIdsJson).toSet() } ?: emptySet()
    }
    val activeAccounts = remember(uiState.accounts, bookAccIds) {
        uiState.accounts.filter { !it.isSavings && it.id in bookAccIds }
    }
    val savingsAcc = remember(uiState.accounts) { uiState.accounts.firstOrNull { it.isSavings } }
    val activeWishlists = remember(uiState.wishlists) { uiState.wishlists.filter { it.status != "Selesai" } }
    val totalSavings = remember(savingsAcc, activeWishlists) {
        savingsAcc?.balance ?: activeWishlists.sumOf { it.saved }
    }

    val (nowYear, nowMonth) = CuciMoneyHelpers.currentYearMonth()
    val monthPrefix = remember(nowYear, nowMonth) {
        String.format("%04d-%02d", nowYear, nowMonth + 1)
    }
    val monthTrxs = remember(uiState.transactions, bookId, monthPrefix) {
        uiState.transactions.filter { it.bookId == bookId && it.date.startsWith(monthPrefix) }
    }
    val totalIn = remember(monthTrxs) {
        monthTrxs.filter { it.transferPair == null && it.direction == "in" }.sumOf { it.amount }
    }
    val totalOut = remember(monthTrxs) {
        monthTrxs.filter { it.transferPair == null && it.direction == "out" }.sumOf { it.amount }
    }
    val periodText = "${CuciMoneyHelpers.MONTH_SHORT[nowMonth].uppercase()} $nowYear"

    var asset = 0L
    var liability = 0L
    activeAccounts.forEach { a ->
        if (a.type == "credit") liability += abs(a.balance) else asset += a.balance
    }
    asset += totalSavings

    val grouped = remember(activeAccounts) {
        activeAccounts.groupBy { CuciMoneyHelpers.accountGroup(it.type) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CuciMoneyColors.BgObsidian),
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
                    text = "Dompet",
                    color = CuciMoneyColors.InkOnDark,
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CuciHeaderIconButton(onClick = onToggleVisibility) {
                        Icon(
                            imageVector = if (uiState.visibility) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            contentDescription = "Visibilitas",
                            tint = CuciMoneyColors.InkOnDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    CuciHeaderIconButton(onClick = onOpenAddAccount) {
                        Icon(Icons.Outlined.Add, "Tambah akun dompet", tint = CuciMoneyColors.AccentLime, modifier = Modifier.size(20.dp))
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
                // Hero Card: Semua Dompet
                item {
                    Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                        AllWalletsHeroCard(
                            accounts = activeAccounts,
                            cardStyles = uiState.cardStyles,
                            periodText = periodText,
                            totalIn = totalIn,
                            totalOut = totalOut,
                            visible = uiState.visibility
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // Savings Wishlist Shortcut Banner (Bright Lime)
                item {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFFC7FF63), Color(0xFF98E635))
                                )
                            )
                            .clickable { onOpenTabungan() }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tabungan Wishlist",
                                color = CuciMoneyColors.InkOnLight,
                                fontFamily = CuciMoneyTypography.Family,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${activeWishlists.size} target aktif · ${CuciMoneyHelpers.formatCompact(totalSavings, uiState.visibility)} terkumpul",
                                color = CuciMoneyColors.InkOnLight.copy(alpha = 0.82f),
                                style = CuciMoneyTypography.TabularStyle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = CuciMoneyColors.InkOnLight,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Individual Visual Cards Showcase
                if (activeAccounts.isNotEmpty()) {
                    item {
                        Text(
                            text = "KARTU DOMPET (${activeBook?.name?.uppercase() ?: "PERSONAL"})",
                            color = CuciMoneyColors.InkMutedDark,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(activeAccounts, key = { "dompet_card_${it.id}" }) { acc ->
                                CuciVisualWalletCard(
                                    account = acc,
                                    bookTransactions = monthTrxs,
                                    cardStyles = uiState.cardStyles,
                                    periodText = periodText,
                                    visible = uiState.visibility,
                                    onClick = { onOpenAccountDetail(acc) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                if (liability > 0L) {
                    item {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 4.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CuciMoneyColors.SurfaceDark)
                                .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(16.dp))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Total Aset", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp)
                                Text(
                                    CuciMoneyHelpers.formatRp(asset, uiState.visibility),
                                    color = CuciMoneyColors.SemanticInDark,
                                    style = CuciMoneyTypography.TabularStyle,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Kewajiban / Kredit", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp)
                                Text(
                                    CuciMoneyHelpers.formatRp(liability, uiState.visibility),
                                    color = CuciMoneyColors.SemanticOutDark,
                                    style = CuciMoneyTypography.TabularStyle,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                // Registered Accounts Grouped List
                if (activeAccounts.isEmpty()) {
                    item {
                        CuciStatePanel(
                            title = "Belum ada akun di buku ini",
                            description = "Tambahkan rekening bank, e-wallet, atau tunai untuk melacak saldo.",
                            ctaLabel = "Tambah Akun",
                            onCtaClick = onOpenAddAccount,
                            onLightSurface = false,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }
                } else {
                    CuciMoneyHelpers.ACC_GROUP_ORDER.forEach { catGroup ->
                        val list = grouped[catGroup].orEmpty()
                        if (list.isNotEmpty()) {
                            item(key = "acc_grp_$catGroup") {
                                val catTotal = list.sumOf { it.balance }
                                Column(
                                    modifier = Modifier
                                        .padding(horizontal = 20.dp, vertical = 5.dp)
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(CuciMoneyColors.SurfaceDark)
                                        .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(22.dp))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = catGroup.uppercase(),
                                            color = CuciMoneyColors.InkMutedDark,
                                            fontFamily = CuciMoneyTypography.Family,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp
                                        )
                                        Text(
                                            text = CuciMoneyHelpers.formatRp(catTotal, uiState.visibility),
                                            color = CuciMoneyColors.InkOnDark,
                                            style = CuciMoneyTypography.TabularStyle,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    list.forEach { acc ->
                                        val style = CuciMoneyHelpers.resolveCardStyle(acc, uiState.cardStyles)
                                        HorizontalDivider(color = CuciMoneyColors.BorderDark)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 60.dp)
                                                .clickable { onOpenAccountDetail(acc) }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(style.accentColor.copy(alpha = 0.16f))
                                                    .border(1.dp, style.accentColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = CuciMoneyHelpers.accountIconVector(acc),
                                                    contentDescription = acc.name,
                                                    tint = style.accentColor,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = acc.name,
                                                    color = CuciMoneyColors.InkOnDark,
                                                    fontFamily = CuciMoneyTypography.Family,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${CuciMoneyHelpers.accountTypeLabel(acc.type)} · •••• ${CuciMoneyHelpers.accountDigits(acc)}",
                                                    color = CuciMoneyColors.InkMutedDark,
                                                    style = CuciMoneyTypography.TabularStyle,
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = CuciMoneyHelpers.formatRp(acc.balance, uiState.visibility),
                                                color = CuciMoneyColors.InkOnDark,
                                                style = CuciMoneyTypography.TabularStyle,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(CuciMoneyColors.SurfaceDark)
                                .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(16.dp))
                                .clickable { onOpenAddAccount() }
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Add, null, tint = CuciMoneyColors.AccentLime, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Tambah Akun",
                                color = CuciMoneyColors.AccentLime,
                                fontFamily = CuciMoneyTypography.Family,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AccountDetailModal(
    uiState: CuciMoneyUiState,
    account: CuciAccountEntity,
    initialMonth: Int,
    initialYear: Int,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onSelectCardStyle: (String) -> Unit,
    onOpenTrxDetail: (CuciTransactionEntity) -> Unit
) {
    var detailMonth by remember(account.id) { mutableIntStateOf(initialMonth) }
    var detailYear by remember(account.id) { mutableIntStateOf(initialYear) }
    var detailTab by remember { mutableStateOf("analysis") }

    val bookId = CuciMoneyHelpers.activeBook(uiState)?.id ?: uiState.currentBookId
    val catById = remember(uiState.categories) { uiState.categories.associateBy { it.id } }

    val monthPrefix = remember(detailYear, detailMonth) {
        String.format("%04d-%02d", detailYear, detailMonth + 1)
    }
    val monthTrx = remember(uiState.transactions, bookId, account.id, monthPrefix) {
        uiState.transactions
            .filter { it.bookId == bookId && it.accountId == account.id && it.date.startsWith(monthPrefix) }
            .sortedByDescending { it.date }
    }
    val income = monthTrx.filter { it.direction == "in" }.sumOf { it.amount }
    val expense = monthTrx.filter { it.direction == "out" }.sumOf { it.amount }
    val total = income + expense

    val currentStyle = CuciMoneyHelpers.resolveCardStyle(account, uiState.cardStyles)

    val chartData = remember(uiState.transactions, bookId, account.id, account.balance, detailMonth, detailYear) {
        val labels = mutableListOf<String>()
        val netFlows = mutableListOf<Long>()
        for (i in 5 downTo 0) {
            var m = detailMonth - i
            var y = detailYear
            while (m < 0) { m += 12; y-- }
            while (m > 11) { m -= 12; y++ }
            val prefix = String.format("%04d-%02d", y, m + 1)
            val mTrx = uiState.transactions.filter { it.bookId == bookId && it.accountId == account.id && it.date.startsWith(prefix) }
            val inc = mTrx.filter { it.direction == "in" }.sumOf { it.amount }
            val exp = mTrx.filter { it.direction == "out" }.sumOf { it.amount }
            labels.add(CuciMoneyHelpers.MONTH_SHORT[m])
            netFlows.add(inc - exp)
        }
        val running = LongArray(6)
        var bal = account.balance
        for (i in 5 downTo 0) {
            running[i] = bal.coerceAtLeast(0L)
            bal -= netFlows[i]
        }
        labels to running.toList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CuciMoneyColors.BgObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CuciHeaderIconButton(onClick = onClose) {
                Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
            }
            Text("Detail Akun", color = CuciMoneyColors.InkOnDark, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            CuciHeaderIconButton(onClick = onEdit) {
                Icon(Icons.Outlined.Edit, "Edit akun", tint = CuciMoneyColors.AccentLime, modifier = Modifier.size(18.dp))
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            // Visual Card Preview inside Detail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                CuciVisualWalletCard(
                    account = account,
                    bookTransactions = monthTrx,
                    cardStyles = uiState.cardStyles,
                    periodText = "${CuciMoneyHelpers.MONTH_SHORT[detailMonth].uppercase()} $detailYear",
                    visible = uiState.visibility,
                    onClick = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Gaya Kartu Visual Picker
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Text(
                    text = "GAYA KARTU VISUAL",
                    color = CuciMoneyColors.InkMutedDark,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CuciCardStyle.entries.forEach { styleOption ->
                        val sel = currentStyle == styleOption
                        Row(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.SurfaceDark)
                                .border(
                                    1.dp,
                                    if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.BorderDark,
                                    RoundedCornerShape(999.dp)
                                )
                                .clickable { onSelectCardStyle(styleOption.id) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(styleOption.accentColor)
                            )
                            Text(
                                text = styleOption.label.substringBefore(" ("),
                                color = if (sel) CuciMoneyColors.InkOnLight else CuciMoneyColors.InkOnDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Month Stat Card
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CuciMoneyColors.SurfaceDark)
                    .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CuciCircleNavButton(onClick = {
                        if (detailMonth == 0) { detailMonth = 11; detailYear-- } else detailMonth--
                    }) {
                        Icon(Icons.Outlined.ChevronLeft, null, tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "${CuciMoneyHelpers.MONTH_SHORT[detailMonth].uppercase()} $detailYear",
                        color = CuciMoneyColors.InkOnDark,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    CuciCircleNavButton(onClick = {
                        if (detailMonth == 11) { detailMonth = 0; detailYear++ } else detailMonth++
                    }) {
                        Icon(Icons.Outlined.ChevronRight, null, tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(16.dp))
                    }
                }
                HorizontalDivider(color = CuciMoneyColors.BorderDark)
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.weight(1f).padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("PEMASUKAN", color = CuciMoneyColors.InkMutedDark, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            CuciMoneyHelpers.formatRp(income, uiState.visibility),
                            color = CuciMoneyColors.SemanticInDark,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            if (total > 0) "${(income * 100 / total)}%" else "—",
                            color = CuciMoneyColors.InkMutedDark,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 11.sp
                        )
                    }
                    Box(modifier = Modifier.width(1.dp).height(72.dp).background(CuciMoneyColors.BorderDark))
                    Column(
                        modifier = Modifier.weight(1f).padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("PENGELUARAN", color = CuciMoneyColors.InkMutedDark, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            CuciMoneyHelpers.formatRp(expense, uiState.visibility),
                            color = CuciMoneyColors.SemanticOutDark,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            if (total > 0) "${(expense * 100 / total)}%" else "—",
                            color = CuciMoneyColors.InkMutedDark,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Tab switcher
            Row(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.SurfaceDark)
                    .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("analysis" to "Analisis", "detail" to "Riwayat (${monthTrx.size})").forEach { (key, label) ->
                    val sel = detailTab == key
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) CuciMoneyColors.AccentLime else Color.Transparent)
                            .clickable { detailTab = key }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (sel) CuciMoneyColors.InkOnLight else CuciMoneyColors.InkMutedDark,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (detailTab == "analysis") {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(CuciMoneyColors.SurfaceDark)
                        .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(18.dp))
                        .padding(16.dp)
                ) {
                    Text(
                        text = "TREN SALDO 6 BULAN",
                        color = CuciMoneyColors.InkMutedDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    AccountBalanceLineChart(
                        labels = chartData.first,
                        values = chartData.second
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(CuciMoneyColors.SurfaceDark)
                        .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(18.dp))
                        .padding(horizontal = 8.dp)
                ) {
                    if (monthTrx.isEmpty()) {
                        CuciEmptyState(icon = "Belum ada transaksi", text = "Belum ada transaksi tercatat di akun ini pada bulan ini.")
                    } else {
                        monthTrx.forEachIndexed { idx, t ->
                            if (idx > 0) HorizontalDivider(color = CuciMoneyColors.BorderDark)
                            val cat = catById[t.categoryId]
                            val isIn = t.direction == "in"
                            val sign = if (isIn) "+" else "−"
                            CuciTransactionRow(
                                icon = CuciMoneyHelpers.categoryIconVector(cat?.emoji),
                                iconBg = if (isIn) CuciMoneyColors.IncomeDim else CuciMoneyColors.ExpenseDim,
                                title = t.title,
                                subtitle = "${cat?.name ?: "Lainnya"} · ${CuciMoneyHelpers.formatDayMonthShort(t.date)}",
                                amountText = "$sign ${CuciMoneyHelpers.formatRp(t.amount, uiState.visibility)}",
                                amountColor = if (isIn) CuciMoneyColors.SemanticInDark else CuciMoneyColors.SemanticOutDark,
                                onLightSurface = false,
                                onClick = { onOpenTrxDetail(t) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountBalanceLineChart(
    labels: List<String>,
    values: List<Long>
) {
    val maxVal = (values.maxOrNull() ?: 1L).coerceAtLeast(1L)
    val minVal = (values.minOrNull() ?: 0L).coerceAtMost(0L)
    val range = (maxVal - minVal).coerceAtLeast(1L).toFloat()

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val padH = 12.dp.toPx()
            val padV = 14.dp.toPx()
            val gW = size.width - padH * 2
            val gH = size.height - padV * 2
            val n = values.size.coerceAtLeast(2)

            for (g in 0..3) {
                val y = padV + (g / 3f) * gH
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(padH, y),
                    end = Offset(size.width - padH, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            fun px(i: Int) = padH + (i.toFloat() / (n - 1)) * gW
            fun py(v: Long) = padV + gH * (1f - ((v - minVal).toFloat() / range))

            val area = Path().apply {
                moveTo(px(0), py(values[0]))
                for (i in 1 until values.size) lineTo(px(i), py(values[i]))
                lineTo(px(values.lastIndex), padV + gH)
                lineTo(px(0), padV + gH)
                close()
            }
            drawPath(
                path = area,
                brush = Brush.verticalGradient(
                    colors = listOf(CuciMoneyColors.AccentLime.copy(alpha = 0.30f), Color.Transparent),
                    startY = padV,
                    endY = padV + gH
                )
            )

            val line = Path().apply {
                moveTo(px(0), py(values[0]))
                for (i in 1 until values.size) lineTo(px(i), py(values[i]))
            }
            drawPath(
                path = line,
                color = CuciMoneyColors.AccentLime,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            for (i in values.indices) {
                drawCircle(
                    color = CuciMoneyColors.AccentLime,
                    radius = 4.dp.toPx(),
                    center = Offset(px(i), py(values[i]))
                )
                drawCircle(
                    color = CuciMoneyColors.BgObsidian,
                    radius = 2.dp.toPx(),
                    center = Offset(px(i), py(values[i]))
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            labels.forEach { lbl ->
                Text(lbl, color = CuciMoneyColors.InkMutedDark, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddEditAccountModal(
    editingAccount: CuciAccountEntity?,
    currentBookAccountIds: Set<Long>,
    cardStyles: Map<Long, String>,
    onClose: () -> Unit,
    onSave: (
        name: String,
        type: String,
        icon: String?,
        balance: Long,
        notes: String,
        useInBook: Boolean,
        includeAsset: Boolean,
        cardStyleId: String
    ) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember(editingAccount?.id) { mutableStateOf(editingAccount?.name ?: "") }
    var balanceText by remember(editingAccount?.id) { mutableStateOf(editingAccount?.balance?.toString() ?: "") }
    var notes by remember(editingAccount?.id) { mutableStateOf(editingAccount?.notes ?: "") }
    var selectedType by remember(editingAccount?.id) { mutableStateOf(editingAccount?.type ?: "bank") }
    var customIcon by remember(editingAccount?.id) {
        mutableStateOf(CuciMoneyHelpers.normalizeAccountCustomIconKey(editingAccount?.icon))
    }
    var selectedCardStyleId by remember(editingAccount?.id) {
        mutableStateOf(
            editingAccount?.let { CuciMoneyHelpers.resolveCardStyle(it, cardStyles).id }
                ?: CuciCardStyle.SEABANK.id
        )
    }
    var useInBook by remember(editingAccount?.id) {
        mutableStateOf(
            if (editingAccount != null) editingAccount.id in currentBookAccountIds && editingAccount.useInBook
            else true
        )
    }
    var includeAsset by remember(editingAccount?.id) { mutableStateOf(editingAccount?.includeAsset ?: true) }
    var showIconPicker by remember { mutableStateOf(false) }

    val typeDef = CuciMoneyHelpers.ACCOUNT_TYPES.firstOrNull { it.id == selectedType }
    val previewIcon = CuciMoneyHelpers.accountIconVector(customIcon, selectedType)
    val previewBalance = balanceText.toLongOrNull() ?: 0L

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CuciMoneyColors.BgObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CuciHeaderIconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = if (editingAccount != null) "Edit Dompet" else "Tambah Dompet",
                    color = CuciMoneyColors.InkOnDark,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (editingAccount != null && onDelete != null) {
                    CuciHeaderIconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.DeleteOutline, "Hapus", tint = CuciMoneyColors.SemanticOutDark, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Spacer(modifier = Modifier.size(44.dp))
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                // Preview Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CuciMoneyColors.SurfaceDark)
                        .border(1.dp, CuciMoneyColors.BorderDark)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(CuciMoneyColors.PrimaryDim)
                            .clickable { showIconPicker = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = previewIcon,
                            contentDescription = "Ubah ikon akun",
                            tint = CuciMoneyColors.AccentLime,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = name.ifBlank { "Akun Baru" },
                            color = CuciMoneyColors.InkOnDark,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${typeDef?.label ?: "Bank"} · Ketuk ikon untuk ubah",
                            color = CuciMoneyColors.InkMutedDark,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = CuciMoneyHelpers.formatRp(previewBalance, true),
                        color = CuciMoneyColors.AccentLime,
                        style = CuciMoneyTypography.TabularStyle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                // Name Input Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Nama Akun", color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.width(12.dp))
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = CuciMoneyColors.InkOnDark,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End
                        ),
                        cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterEnd) {
                                if (name.isEmpty()) {
                                    Text("Misal: SeaBank, DANA", color = CuciMoneyColors.InkMutedDark, fontSize = 14.sp)
                                }
                                inner()
                            }
                        }
                    )
                }
                HorizontalDivider(color = CuciMoneyColors.BorderDark)

                // Balance Input Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Saldo Awal (Rp)", color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.width(12.dp))
                    BasicTextField(
                        value = balanceText,
                        onValueChange = { v -> balanceText = v.filter { it.isDigit() || it == '-' }.take(13) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = CuciMoneyTypography.TabularStyle.copy(
                            color = CuciMoneyColors.InkOnDark,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End
                        ),
                        cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterEnd) {
                                if (balanceText.isEmpty()) {
                                    Text("0", color = CuciMoneyColors.InkMutedDark, fontSize = 14.sp)
                                }
                                inner()
                            }
                        }
                    )
                }
                HorizontalDivider(color = CuciMoneyColors.BorderDark)

                // Gaya Kartu Visual Selector
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Text(
                        text = "GAYA KARTU VISUAL",
                        color = CuciMoneyColors.InkMutedDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CuciCardStyle.entries.forEach { st ->
                            val sel = selectedCardStyleId == st.id
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.SurfaceDark)
                                    .border(
                                        1.dp,
                                        if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.BorderDark,
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable { selectedCardStyleId = st.id }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(st.accentColor)
                                )
                                Text(
                                    text = st.label,
                                    color = if (sel) CuciMoneyColors.InkOnLight else CuciMoneyColors.InkOnDark,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = CuciMoneyColors.BorderDark)

                // Account Type Grid
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Text(
                        text = "TIPE AKUN",
                        color = CuciMoneyColors.InkMutedDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        maxItemsInEachRow = 3,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CuciMoneyHelpers.ACCOUNT_TYPES.forEach { t ->
                            val sel = selectedType == t.id
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (sel) CuciMoneyColors.PrimaryDim else CuciMoneyColors.SurfaceDark)
                                    .border(
                                        1.5.dp,
                                        if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.BorderDark,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable {
                                        selectedType = t.id
                                        customIcon = null
                                    }
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = t.icon,
                                    contentDescription = t.label,
                                    tint = if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkOnDark,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = t.label,
                                    color = if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkOnDark,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = CuciMoneyColors.BorderDark)

                // Notes
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Text("CATATAN KECIL", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 68.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CuciMoneyColors.SurfaceDark)
                            .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        BasicTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            textStyle = TextStyle(color = CuciMoneyColors.InkOnDark, fontSize = 13.sp),
                            cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (notes.isEmpty()) {
                                    Text("Contoh: untuk tabungan darurat", color = CuciMoneyColors.InkMutedDark, fontSize = 13.sp)
                                }
                                inner()
                            }
                        )
                    }
                }
                HorizontalDivider(color = CuciMoneyColors.BorderDark)

                // Toggles
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Gunakan dalam buku saat ini", color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Ditampilkan & disertakan dalam statistik", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp)
                    }
                    Switch(
                        checked = useInBook,
                        onCheckedChange = { useInBook = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CuciMoneyColors.InkOnLight,
                            checkedTrackColor = CuciMoneyColors.AccentLime
                        )
                    )
                }
                HorizontalDivider(color = CuciMoneyColors.BorderDark)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Termasuk dalam perhitungan aset", color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Masuk dalam aset atau liabilitas", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp)
                    }
                    Switch(
                        checked = includeAsset,
                        onCheckedChange = { includeAsset = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CuciMoneyColors.InkOnLight,
                            checkedTrackColor = CuciMoneyColors.AccentLime
                        )
                    )
                }
            }

            // Footer buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CuciMoneyColors.SurfaceDark)
                    .border(1.dp, CuciMoneyColors.BorderDark)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.SurfaceDark2)
                        .clickable { onClose() }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Batal", color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(2f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.AccentLime)
                        .clickable {
                            onSave(
                                name.trim(),
                                selectedType,
                                customIcon,
                                balanceText.toLongOrNull() ?: 0L,
                                notes.trim(),
                                useInBook,
                                includeAsset,
                                selectedCardStyleId
                            )
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (editingAccount != null) "Simpan Perubahan" else "Tambahkan Dompet",
                        color = CuciMoneyColors.InkOnLight,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        if (showIconPicker) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB8050706))
                    .clickable { showIconPicker = false },
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .background(CuciMoneyColors.SurfaceDark)
                        .clickable(enabled = false) {}
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("PILIH IKON AKUN", color = CuciMoneyColors.InkMutedDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (customIcon != null) {
                                Text(
                                    text = "Reset",
                                    color = CuciMoneyColors.AccentLime,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CuciMoneyColors.PrimaryDim)
                                        .clickable { customIcon = null; showIconPicker = false }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Icon(
                                Icons.Outlined.Close,
                                null,
                                tint = CuciMoneyColors.InkMutedDark,
                                modifier = Modifier.size(20.dp).clickable { showIconPicker = false }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CuciMoneyHelpers.ACC_ICON_GROUPS.forEach { grp ->
                            item {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = grp.groupIcon,
                                        contentDescription = null,
                                        tint = CuciMoneyColors.InkMutedDark,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(grp.label, color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    grp.icons.forEach { ic ->
                                        val isSel = customIcon == ic.key
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isSel) CuciMoneyColors.PrimaryDim else CuciMoneyColors.SurfaceDark2)
                                                .border(
                                                    1.5.dp,
                                                    if (isSel) CuciMoneyColors.AccentLime else Color.Transparent,
                                                    RoundedCornerShape(10.dp)
                                                )
                                                .clickable {
                                                    customIcon = ic.key
                                                    showIconPicker = false
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = ic.icon,
                                                contentDescription = ic.label,
                                                tint = if (isSel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkOnDark,
                                                modifier = Modifier.size(20.dp)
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
    }
}
