package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciMasterBudgetEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import kotlin.math.abs
import com.ecosystemku.assistant.data.local.CuciCategoryEntity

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
    onRetryLoad: () -> Unit,
    onLoadBookDateRange: suspend (bookId: Long, startDate: String, endDate: String) -> List<CuciTransactionEntity>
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
    val activeBudget = remember(uiState.masterBudgets, bookId, viewMonth, viewYear) {
        uiState.masterBudgets.firstOrNull {
            it.bookId == bookId && it.month == viewMonth && it.year == viewYear
        }
    }
    val (monthStart, monthEnd) = remember(viewYear, viewMonth) {
        CuciMoneyHistoryHelpers.monthDateRange(viewYear, viewMonth)
    }
    val effectiveStart = remember(monthStart, activeBudget?.startDate, activeBudget?.endDate) {
        val bStart = activeBudget?.startDate.orEmpty()
        val bEnd = activeBudget?.endDate.orEmpty()
        if (bStart.isNotBlank() && bEnd.isNotBlank() && bStart < monthStart) bStart else monthStart
    }
    val effectiveEnd = remember(monthEnd, activeBudget?.startDate, activeBudget?.endDate) {
        val bStart = activeBudget?.startDate.orEmpty()
        val bEnd = activeBudget?.endDate.orEmpty()
        if (bStart.isNotBlank() && bEnd.isNotBlank() && bEnd > monthEnd) bEnd else monthEnd
    }
    val windowStart = uiState.windowStartDate.ifBlank { CuciMoneyHistoryHelpers.computeWindowStartDate() }
    val needsRangeFetch = effectiveStart < windowStart
    var loadedRangeTrxs by remember(bookId) {
        mutableStateOf<List<CuciTransactionEntity>?>(null)
    }
    LaunchedEffect(bookId, effectiveStart, effectiveEnd, needsRangeFetch, uiState.mutationVersion) {
        loadedRangeTrxs = if (needsRangeFetch) {
            onLoadBookDateRange(bookId, effectiveStart, effectiveEnd)
        } else {
            null
        }
    }
    val sourceTrxs = if (needsRangeFetch) (loadedRangeTrxs ?: uiState.transactions) else uiState.transactions

    val allBookTrxs = remember(sourceTrxs, bookId) {
        sourceTrxs.filter { it.bookId == bookId }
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
            BukuHeroBalanceSection(
                uiState = uiState,
                balance = balance,
                monthIncome = monthIncome,
                monthExpense = monthExpense,
                viewMonth = viewMonth,
                viewYear = viewYear,
                isCurrentMonth = isCurrentMonth,
                onChangeMonth = onChangeMonth
            )
        }

        bukuQuickActionsAndCarouselItems(
            uiState = uiState,
            bookAccounts = bookAccounts,
            monthTrxs = monthTrxs,
            periodLabel = periodLabel,
            onOpenTransfer = onOpenTransfer,
            onOpenTabungan = onOpenTabungan,
            onOpenLainnya = onOpenLainnya,
            onOpenAddAccount = onOpenAddAccount,
            onOpenAccountDetail = onOpenAccountDetail
        )

        item {
            BukuRecentTransactionsSheet(
                uiState = uiState,
                activeBudget = activeBudget,
                monthExpense = monthExpense,
                viewMonth = viewMonth,
                viewYear = viewYear,
                displayTrxs = displayTrxs,
                catById = catById,
                accById = accById,
                onOpenBudgetDetail = onOpenBudgetDetail,
                onOpenSetupBudget = onOpenSetupBudget,
                onOpenAllTransactions = onOpenAllTransactions,
                onOpenRecordTrx = onOpenRecordTrx,
                onOpenTrxDetail = onOpenTrxDetail,
                onRetryLoad = onRetryLoad,
                budgetAndPairTrxs = sourceTrxs
            )
        }
    }
}

@Composable
private fun BukuHeroBalanceSection(
    uiState: CuciMoneyUiState,
    balance: Long,
    monthIncome: Long,
    monthExpense: Long,
    viewMonth: Int,
    viewYear: Int,
    isCurrentMonth: Boolean,
    onChangeMonth: (Int) -> Unit
) {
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

@Composable
private fun BukuRecentTransactionsSheet(
    uiState: CuciMoneyUiState,
    activeBudget: CuciMasterBudgetEntity?,
    monthExpense: Long,
    viewMonth: Int,
    viewYear: Int,
    displayTrxs: List<CuciTransactionEntity>,
    catById: Map<Long, CuciCategoryEntity>,
    accById: Map<Long, CuciAccountEntity>,
    onOpenBudgetDetail: (month: Int, year: Int) -> Unit,
    onOpenSetupBudget: (month: Int, year: Int) -> Unit,
    onOpenAllTransactions: () -> Unit,
    onOpenRecordTrx: () -> Unit,
    onOpenTrxDetail: (CuciTransactionEntity) -> Unit,
    onRetryLoad: () -> Unit,
    budgetAndPairTrxs: List<CuciTransactionEntity>
) {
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
                    computeBudgetSpent(activeBudget, budgetAndPairTrxs)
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
                                val pair = budgetAndPairTrxs.firstOrNull {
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
                dompetRegisteredAccountsItems(
                    uiState = uiState,
                    activeAccounts = activeAccounts,
                    grouped = grouped,
                    onOpenAccountDetail = onOpenAccountDetail,
                    onOpenAddAccount = onOpenAddAccount
                )
            }
        }
    }
}

private fun LazyListScope.dompetRegisteredAccountsItems(
    uiState: CuciMoneyUiState,
    activeAccounts: List<CuciAccountEntity>,
    grouped: Map<String, List<CuciAccountEntity>>,
    onOpenAccountDetail: (CuciAccountEntity) -> Unit,
    onOpenAddAccount: () -> Unit
) {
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

private fun LazyListScope.bukuQuickActionsAndCarouselItems(
    uiState: CuciMoneyUiState,
    bookAccounts: List<CuciAccountEntity>,
    monthTrxs: List<CuciTransactionEntity>,
    periodLabel: String,
    onOpenTransfer: () -> Unit,
    onOpenTabungan: () -> Unit,
    onOpenLainnya: () -> Unit,
    onOpenAddAccount: () -> Unit,
    onOpenAccountDetail: (CuciAccountEntity) -> Unit
) {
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
}
