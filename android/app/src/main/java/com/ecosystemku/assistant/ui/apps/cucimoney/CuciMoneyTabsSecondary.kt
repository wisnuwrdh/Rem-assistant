package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.CuciMasterBudgetEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private data class CatAggregate(
    val categoryId: Long,
    val name: String,
    val icon: ImageVector,
    val total: Long,
    val color: Color
)

internal data class MonthlyTrendPoint(
    val label: String,
    val income: Long,
    val expense: Long
)

internal fun buildCashflowTrendPoints(
    bookTrxs: List<CuciTransactionEntity>,
    period: CuciAnalysisPeriod,
    viewYear: Int,
    viewMonth: Int,
    nowYear: Int
): List<MonthlyTrendPoint> {
    fun sumMonth(y: Int, m: Int): MonthlyTrendPoint {
        val prefix = String.format("%04d-%02d", y, m + 1)
        val trxs = bookTrxs.filter { it.date.startsWith(prefix) }
        return MonthlyTrendPoint(
            label = CuciMoneyHelpers.MONTH_SHORT[m],
            income = trxs.filter { it.direction == "in" }.sumOf { it.amount },
            expense = trxs.filter { it.direction == "out" }.sumOf { it.amount }
        )
    }

    return when (period) {
        CuciAnalysisPeriod.MONTH -> {
            (5 downTo 0).map { offset ->
                val cal = Calendar.getInstance()
                cal.set(viewYear, viewMonth, 1)
                cal.add(Calendar.MONTH, -offset)
                sumMonth(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
            }
        }
        CuciAnalysisPeriod.YEAR -> {
            (0..11).map { monthIdx -> sumMonth(viewYear, monthIdx) }
        }
        CuciAnalysisPeriod.ALL -> {
            val years = bookTrxs.mapNotNull { it.date.take(4).toIntOrNull() }.distinct().sorted()
            if (years.size >= 2) {
                years.map { y ->
                    val prefix = String.format("%04d-", y)
                    val trxs = bookTrxs.filter { it.date.startsWith(prefix) }
                    MonthlyTrendPoint(
                        label = y.toString(),
                        income = trxs.filter { it.direction == "in" }.sumOf { it.amount },
                        expense = trxs.filter { it.direction == "out" }.sumOf { it.amount }
                    )
                }
            } else {
                val targetYear = years.firstOrNull() ?: nowYear
                (0..11).map { monthIdx -> sumMonth(targetYear, monthIdx) }
            }
        }
    }
}

@Composable
internal fun AnalisisTabContent(
    uiState: CuciMoneyUiState,
    period: CuciAnalysisPeriod,
    activeTab: CuciAnalysisTab,
    viewMonth: Int,
    viewYear: Int,
    onBack: () -> Unit,
    onSelectPeriod: (CuciAnalysisPeriod) -> Unit,
    onSelectTab: (CuciAnalysisTab) -> Unit,
    onChangePeriodOffset: (Int) -> Unit,
    onToggleVisibility: () -> Unit,
    onOpenCatDetail: (categoryId: Long, direction: String) -> Unit,
    onOpenBudgetDetail: (month: Int, year: Int) -> Unit,
    onOpenSetupBudget: (month: Int, year: Int) -> Unit,
    onRetryLoad: () -> Unit
) {
    val activeBook = CuciMoneyHelpers.activeBook(uiState)
    val bookId = activeBook?.id ?: uiState.currentBookId
    val bookTrxs = remember(uiState.transactions, bookId) {
        uiState.transactions.filter { it.bookId == bookId && it.transferPair == null }
    }

    val (nowYear, nowMonth) = CuciMoneyHelpers.currentYearMonth()
    val canAdvance = when (period) {
        CuciAnalysisPeriod.MONTH -> !(viewYear == nowYear && viewMonth == nowMonth)
        CuciAnalysisPeriod.YEAR -> viewYear < nowYear
        CuciAnalysisPeriod.ALL -> false
    }

    val periodLabel = when (period) {
        CuciAnalysisPeriod.MONTH -> "${CuciMoneyHelpers.MONTH_NAMES[viewMonth]} $viewYear"
        CuciAnalysisPeriod.YEAR -> "Tahun $viewYear"
        CuciAnalysisPeriod.ALL -> "Semua Waktu"
    }

    val curPrefix = remember(period, viewYear, viewMonth) {
        when (period) {
            CuciAnalysisPeriod.MONTH -> String.format("%04d-%02d", viewYear, viewMonth + 1)
            CuciAnalysisPeriod.YEAR -> String.format("%04d-", viewYear)
            CuciAnalysisPeriod.ALL -> ""
        }
    }

    val filteredTrxs = remember(bookTrxs, curPrefix) {
        if (curPrefix.isEmpty()) bookTrxs else bookTrxs.filter { it.date.startsWith(curPrefix) }
    }

    val totalIn = remember(filteredTrxs) { filteredTrxs.filter { it.direction == "in" }.sumOf { it.amount } }
    val totalOut = remember(filteredTrxs) { filteredTrxs.filter { it.direction == "out" }.sumOf { it.amount } }
    val net = totalIn - totalOut

    val catById = remember(uiState.categories) { uiState.categories.associateBy { it.id } }

    val trendPoints = remember(bookTrxs, period, viewYear, viewMonth, nowYear) {
        buildCashflowTrendPoints(
            bookTrxs = bookTrxs,
            period = period,
            viewYear = viewYear,
            viewMonth = viewMonth,
            nowYear = nowYear
        )
    }

    val defaultSelectedIdx = when {
        trendPoints.isEmpty() -> 0
        period == CuciAnalysisPeriod.YEAR && viewYear == nowYear -> nowMonth.coerceIn(0, trendPoints.lastIndex)
        period == CuciAnalysisPeriod.ALL && trendPoints.size == 12 -> {
            val singleYear = bookTrxs.firstOrNull()?.date?.take(4)?.toIntOrNull() ?: nowYear
            if (singleYear == nowYear) nowMonth.coerceIn(0, trendPoints.lastIndex) else trendPoints.lastIndex
        }
        else -> trendPoints.lastIndex
    }
    var selectedPointIdx by remember(period, viewYear, viewMonth, trendPoints.size) {
        mutableIntStateOf(defaultSelectedIdx)
    }

    val targetMonth = if (period == CuciAnalysisPeriod.MONTH) viewMonth else nowMonth
    val targetYear = if (period == CuciAnalysisPeriod.MONTH) viewYear else nowYear
    val activeBudget = remember(uiState.masterBudgets, bookId, targetMonth, targetYear) {
        uiState.masterBudgets.firstOrNull {
            it.bookId == bookId && it.month == targetMonth && it.year == targetYear
        }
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
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali ke Buku", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = "Analisis",
                    color = CuciMoneyColors.InkOnDark,
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                CuciHeaderIconButton(onClick = onToggleVisibility) {
                    Icon(
                        imageVector = if (uiState.visibility) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        contentDescription = "Ubah visibilitas nominal",
                        tint = CuciMoneyColors.InkOnDark,
                        modifier = Modifier.size(18.dp)
                    )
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
                // Filter Pills: Semua | Pengeluaran | Pemasukan | Budget
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            CuciAnalysisTab.ALL to "Semua",
                            CuciAnalysisTab.EXPENSE to "Pengeluaran",
                            CuciAnalysisTab.INCOME to "Pemasukan",
                            CuciAnalysisTab.BUDGET to "Budget"
                        ).forEach { (tab, label) ->
                            val sel = activeTab == tab
                            Box(
                                modifier = Modifier
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.SurfaceDark)
                                    .border(
                                        1.dp,
                                        if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.BorderDark,
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable { onSelectTab(tab) }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (sel) CuciMoneyColors.InkOnLight else CuciMoneyColors.InkMutedDark,
                                    fontFamily = CuciMoneyTypography.Family,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Compact Period Switcher + Stepper
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(CuciMoneyColors.SurfaceDark)
                                .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(999.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(
                                CuciAnalysisPeriod.MONTH to "Bulan",
                                CuciAnalysisPeriod.YEAR to "Tahun",
                                CuciAnalysisPeriod.ALL to "Semua"
                            ).forEach { (p, lbl) ->
                                val sel = period == p
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (sel) CuciMoneyColors.SurfaceDark2 else Color.Transparent)
                                        .clickable { onSelectPeriod(p) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lbl,
                                        color = if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkMutedDark,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (period != CuciAnalysisPeriod.ALL) {
                                CuciCircleNavButton(onClick = { onChangePeriodOffset(-1) }) {
                                    Icon(Icons.Outlined.ChevronLeft, null, tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                text = periodLabel,
                                color = CuciMoneyColors.InkOnDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            if (canAdvance) {
                                CuciCircleNavButton(onClick = { onChangePeriodOffset(1) }) {
                                    Icon(Icons.Outlined.ChevronRight, null, tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                if (activeTab == CuciAnalysisTab.BUDGET) {
                    item {
                        if (activeBudget == null) {
                            CuciStatePanel(
                                title = "Belum Ada Master Budget",
                                description = "Atur batas pengeluaran untuk ${CuciMoneyHelpers.MONTH_NAMES[targetMonth]} $targetYear agar keuangan lebih terkontrol.",
                                ctaLabel = "Atur Master Budget",
                                onCtaClick = { onOpenSetupBudget(targetMonth, targetYear) },
                                onLightSurface = false,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        } else {
                            val spent = computeBudgetSpent(activeBudget, uiState.transactions)
                            val pct = if (activeBudget.limitAmount > 0L) ((spent * 100.0) / activeBudget.limitAmount).toInt() else 0
                            val clamped = pct.coerceIn(0, 100)
                            val remaining = activeBudget.limitAmount - spent
                            val (ringColor, statusLabel) = when {
                                pct < 70 -> CuciMoneyColors.AccentLime to "Aman"
                                pct <= 100 -> CuciMoneyColors.SemanticWarn to "Waspada"
                                else -> CuciMoneyColors.SemanticOutDark to "Melebihi"
                            }
                            val daysLeft = if (activeBudget.endDate.isNotBlank()) {
                                CuciMoneyHelpers.daysLeftUntil(activeBudget.endDate)
                            } else {
                                val cal = Calendar.getInstance()
                                (CuciMoneyHelpers.daysInMonth(targetYear, targetMonth) - cal.get(Calendar.DAY_OF_MONTH)).coerceAtLeast(1)
                            }
                            val idealPerDay = if (remaining > 0 && (daysLeft ?: 0) > 0) remaining / (daysLeft ?: 1) else 0L

                            Column(
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(CuciMoneyColors.SurfaceDark)
                                    .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(22.dp))
                                    .clickable { onOpenBudgetDetail(targetMonth, targetYear) }
                                    .padding(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Master Budget ${CuciMoneyHelpers.MONTH_NAMES[targetMonth]}",
                                            color = CuciMoneyColors.InkOnDark,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        if (activeBudget.note.isNotBlank()) {
                                            Text(
                                                text = activeBudget.note,
                                                color = CuciMoneyColors.InkMutedDark,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ringColor)
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = statusLabel,
                                            color = CuciMoneyColors.InkOnLight,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            drawCircle(
                                                color = Color.White.copy(alpha = 0.10f),
                                                style = Stroke(width = 9.dp.toPx())
                                            )
                                            drawArc(
                                                color = ringColor,
                                                startAngle = -90f,
                                                sweepAngle = (clamped / 100f) * 360f,
                                                useCenter = false,
                                                style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                                            )
                                        }
                                        Text(
                                            text = "$pct%",
                                            color = CuciMoneyColors.InkOnDark,
                                            style = CuciMoneyTypography.TabularStyle,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(18.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        BudgetMetricLine("Terpakai", CuciMoneyHelpers.formatRp(spent, uiState.visibility), CuciMoneyColors.InkOnDark)
                                        BudgetMetricLine("Batas", CuciMoneyHelpers.formatRp(activeBudget.limitAmount, uiState.visibility), CuciMoneyColors.InkOnDark)
                                        BudgetMetricLine(
                                            label = if (remaining >= 0) "Sisa" else "Lebih",
                                            value = CuciMoneyHelpers.formatRp(abs(remaining), uiState.visibility),
                                            color = if (remaining >= 0) CuciMoneyColors.SemanticInDark else CuciMoneyColors.SemanticOutDark
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))
                                HorizontalDivider(color = CuciMoneyColors.BorderDark)
                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Ideal sisa per hari", color = CuciMoneyColors.InkMutedDark, fontSize = 12.sp)
                                        Text(
                                            text = CuciMoneyHelpers.formatRp(idealPerDay, uiState.visibility),
                                            color = CuciMoneyColors.AccentLime,
                                            style = CuciMoneyTypography.TabularStyle,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(CuciMoneyColors.AccentLime)
                                            .clickable { onOpenSetupBudget(targetMonth, targetYear) }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Atur Batas", color = CuciMoneyColors.InkOnLight, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Hero Summary sesuai Tab (Selisih Bersih / Pengeluaran / Pemasukan)
                    item {
                        val (heroTitle, heroAmount, isNegativeHero) = when (activeTab) {
                            CuciAnalysisTab.EXPENSE -> Triple(
                                "Total Pengeluaran · $periodLabel",
                                totalOut,
                                false
                            )
                            CuciAnalysisTab.INCOME -> Triple(
                                "Total Pemasukan · $periodLabel",
                                totalIn,
                                false
                            )
                            else -> Triple(
                                "Selisih Bersih · $periodLabel",
                                abs(net),
                                net < 0
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = heroTitle,
                                color = CuciMoneyColors.InkMutedDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = (if (isNegativeHero && uiState.visibility) "-" else "") + CuciMoneyHelpers.formatHero(heroAmount, uiState.visibility),
                                    color = CuciMoneyColors.InkOnDark,
                                    style = CuciMoneyTypography.TabularStyle,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.8).sp
                                )
                                if (uiState.visibility && heroAmount < 100_000_000L) {
                                    Text(
                                        text = ",00",
                                        color = CuciMoneyColors.InkMutedDark,
                                        style = CuciMoneyTypography.TabularStyle,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(bottom = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Dual Spline Chart
                    item {
                        DualSplineCashflowChart(
                            points = trendPoints,
                            selectedIdx = selectedPointIdx,
                            activeTab = activeTab,
                            visible = uiState.visibility,
                            onSelectPoint = { selectedPointIdx = it }
                        )
                    }

                    // Metric Pair: Total Masuk & Total Keluar
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(CuciMoneyColors.SurfaceDark)
                                    .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(22.dp))
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CuciMoneyColors.AccentLime),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Outlined.NorthEast, null, tint = CuciMoneyColors.InkOnLight, modifier = Modifier.size(18.dp))
                                }
                                Column {
                                    Text(
                                        text = CuciMoneyHelpers.formatRp(totalIn, uiState.visibility),
                                        color = CuciMoneyColors.InkOnDark,
                                        style = CuciMoneyTypography.TabularStyle,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text("Total Masuk", color = CuciMoneyColors.InkMutedDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(CuciMoneyColors.SurfaceDark)
                                    .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(22.dp))
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CuciMoneyColors.AccentPeriwinkle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Outlined.ShoppingBag, null, tint = CuciMoneyColors.InkOnLight, modifier = Modifier.size(18.dp))
                                }
                                Column {
                                    Text(
                                        text = CuciMoneyHelpers.formatRp(totalOut, uiState.visibility),
                                        color = CuciMoneyColors.InkOnDark,
                                        style = CuciMoneyTypography.TabularStyle,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text("Total Keluar", color = CuciMoneyColors.InkMutedDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    // Periwinkle Budget Insight Banner
                    item {
                        val spent = if (activeBudget != null) computeBudgetSpent(activeBudget, uiState.transactions) else totalOut
                        val limit = activeBudget?.limitAmount ?: 0L
                        val budgetPct = if (limit > 0L) ((spent * 100.0) / limit).roundToInt() else 0
                        val remaining = (limit - spent).coerceAtLeast(0L)

                        Row(
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFFCFD6FF), Color(0xFFB4C0FF))
                                    )
                                )
                                .clickable {
                                    if (activeBudget != null) onOpenBudgetDetail(targetMonth, targetYear)
                                    else onOpenSetupBudget(targetMonth, targetYear)
                                }
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (activeBudget != null) "$budgetPct% Budget Terpakai" else "Atur Master Budget",
                                    color = CuciMoneyColors.InkOnLight,
                                    style = CuciMoneyTypography.TabularStyle,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (activeBudget != null) {
                                        "Sisa ${CuciMoneyHelpers.formatRp(remaining, uiState.visibility)} dari batas ${CuciMoneyHelpers.formatCompact(limit, uiState.visibility)}"
                                    } else {
                                        "Tetapkan batas pengeluaran ${CuciMoneyHelpers.MONTH_NAMES[targetMonth]}"
                                    },
                                    color = CuciMoneyColors.InkOnLight.copy(alpha = 0.82f),
                                    style = CuciMoneyTypography.TabularStyle,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(Icons.Outlined.ChevronRight, null, tint = CuciMoneyColors.InkOnLight, modifier = Modifier.size(22.dp))
                        }
                    }

                    // Category Breakdown Card
                    val targetDir = if (activeTab == CuciAnalysisTab.INCOME) "in" else "out"
                    val dirTrxs = filteredTrxs.filter { it.direction == targetDir }
                    val dirTotal = dirTrxs.sumOf { it.amount }
                    val groupedCats = dirTrxs.groupBy { it.categoryId }
                        .entries
                        .map { (cid, list) ->
                            val cat = catById[cid]
                            CatAggregate(
                                categoryId = cid,
                                name = cat?.name ?: "Lainnya",
                                icon = CuciMoneyHelpers.categoryIconVector(cat?.emoji),
                                total = list.sumOf { it.amount },
                                color = Color.Transparent
                            )
                        }
                        .sortedByDescending { it.total }
                        .mapIndexed { idx, item ->
                            item.copy(color = CuciMoneyColors.DonutPalette[idx % CuciMoneyColors.DonutPalette.size])
                        }

                    item {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(CuciMoneyColors.SurfaceDark)
                                .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(22.dp))
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (targetDir == "in") "Sumber Pemasukan" else "Pengeluaran per Kategori",
                                    color = CuciMoneyColors.InkOnDark,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${groupedCats.size} kategori",
                                    color = CuciMoneyColors.InkMutedDark,
                                    fontSize = 12.sp
                                )
                            }

                            if (groupedCats.isEmpty() || dirTotal == 0L) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Belum ada ${if (targetDir == "out") "pengeluaran" else "pemasukan"} pada periode ini.",
                                    color = CuciMoneyColors.InkMutedDark,
                                    fontSize = 13.sp
                                )
                            } else {
                                Spacer(modifier = Modifier.height(12.dp))
                                groupedCats.forEachIndexed { idx, cat ->
                                    val pct = ((cat.total * 100.0) / dirTotal).roundToInt()
                                    val ratio = (cat.total.toFloat() / dirTotal.toFloat()).coerceIn(0f, 1f)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onOpenCatDetail(cat.categoryId, targetDir) }
                                            .padding(vertical = 10.dp)
                                    ) {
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
                                                Icon(
                                                    imageVector = cat.icon,
                                                    contentDescription = null,
                                                    tint = cat.color,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = cat.name,
                                                    color = CuciMoneyColors.InkOnDark,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "${CuciMoneyHelpers.formatRp(cat.total, uiState.visibility)} ($pct%)",
                                                color = CuciMoneyColors.InkOnDark,
                                                style = CuciMoneyTypography.TabularStyle,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color.White.copy(alpha = 0.09f))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(ratio)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(CuciMoneyColors.AccentLime)
                                            )
                                        }
                                    }
                                    if (idx < groupedCats.lastIndex) {
                                        HorizontalDivider(color = CuciMoneyColors.BorderDark)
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
private fun DualSplineCashflowChart(
    points: List<MonthlyTrendPoint>,
    selectedIdx: Int,
    activeTab: CuciAnalysisTab,
    visible: Boolean,
    onSelectPoint: (Int) -> Unit
) {
    val safeIdx = selectedIdx.coerceIn(0, (points.size - 1).coerceAtLeast(0))
    val activePoint = points.getOrNull(safeIdx)
    val maxVal = when (activeTab) {
        CuciAnalysisTab.EXPENSE -> points.maxOfOrNull { it.expense }
        CuciAnalysisTab.INCOME -> points.maxOfOrNull { it.income }
        else -> points.maxOfOrNull { maxOf(it.income, it.expense) }
    }?.coerceAtLeast(1L) ?: 1L

    val incomeColor = CuciMoneyColors.AccentLime
    val expenseColor = CuciMoneyColors.TransferOnDark
    val showIncome = activeTab != CuciAnalysisTab.EXPENSE
    val showExpense = activeTab != CuciAnalysisTab.INCOME
    val activeAccentColor = if (activeTab == CuciAnalysisTab.EXPENSE) expenseColor else incomeColor

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .pointerInput(points.size) {
                    if (points.size >= 2) {
                        detectTapGestures { offset ->
                            val padX = 24.dp.toPx()
                            val gW = (size.width - padX * 2f).coerceAtLeast(1f)
                            val fraction = ((offset.x - padX) / gW).coerceIn(0f, 1f)
                            val idx = (fraction * (points.size - 1))
                                .roundToInt()
                                .coerceIn(0, points.lastIndex)
                            onSelectPoint(idx)
                        }
                    }
                }
        ) {
            val currentSelectedIdx = rememberUpdatedState(safeIdx)
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        if (points.size < 2) {
                            return@drawWithCache onDrawBehind {}
                        }
                        val w = size.width
                        val h = size.height
                        val padX = 24.dp.toPx()
                        val padTop = 36.dp.toPx()
                        val padBottom = 14.dp.toPx()
                        val gW = w - padX * 2f
                        val gH = (h - padTop - padBottom).coerceAtLeast(20f)
                        val bottomY = padTop + gH

                        fun ptX(i: Int) = padX + (i.toFloat() / (points.size - 1)) * gW
                        fun ptY(v: Long) = padTop + gH * (1f - (v.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f))

                        val inPts = points.mapIndexed { i, p -> Offset(ptX(i), ptY(p.income)) }
                        val outPts = points.mapIndexed { i, p -> Offset(ptX(i), ptY(p.expense)) }

                        fun buildSmoothPath(pts: List<Offset>): Path = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            for (i in 1 until pts.size) {
                                val prev = pts[i - 1]
                                val cur = pts[i]
                                val cx = (prev.x + cur.x) / 2f
                                cubicTo(cx, prev.y, cx, cur.y, cur.x, cur.y)
                            }
                        }

                        val inPath = buildSmoothPath(inPts)
                        val outPath = buildSmoothPath(outPts)

                        val isExpenseTab = activeTab == CuciAnalysisTab.EXPENSE
                        val areaPts = if (isExpenseTab) outPts else inPts
                        val areaSourcePath = if (isExpenseTab) outPath else inPath
                        val areaColor = if (isExpenseTab) expenseColor else incomeColor
                        val areaTopAlpha = if (activeTab == CuciAnalysisTab.EXPENSE || activeTab == CuciAnalysisTab.INCOME) 0.22f else 0.16f
                        val areaPath = Path().apply {
                            addPath(areaSourcePath)
                            lineTo(areaPts.last().x, bottomY)
                            lineTo(areaPts.first().x, bottomY)
                            close()
                        }
                        val areaBrush = Brush.verticalGradient(
                            colors = listOf(areaColor.copy(alpha = areaTopAlpha), Color.Transparent),
                            startY = padTop,
                            endY = bottomY
                        )

                        val beamHalfW = 16.dp.toPx()
                        val beamW = 32.dp.toPx()
                        val beamCornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        val beamTopColor = activeAccentColor.copy(alpha = 0.24f)
                        val beamTopYs = points.indices.map { i ->
                            when (activeTab) {
                                CuciAnalysisTab.EXPENSE -> outPts[i].y
                                CuciAnalysisTab.INCOME -> inPts[i].y
                                else -> minOf(inPts[i].y, outPts[i].y)
                            }
                        }
                        val beamBrushes = beamTopYs.map { topY ->
                            Brush.verticalGradient(
                                colors = listOf(beamTopColor, Color.Transparent),
                                startY = topY,
                                endY = bottomY
                            )
                        }
                        val beamTopLefts = points.indices.map { i ->
                            Offset(inPts[i].x - beamHalfW, beamTopYs[i])
                        }
                        val beamSizes = beamTopYs.map { topY ->
                            Size(beamW, (bottomY - topY).coerceAtLeast(0f))
                        }

                        val expenseStrokeColor = if (isExpenseTab) expenseColor else expenseColor.copy(alpha = 0.88f)
                        val expenseStroke = Stroke(
                            width = (if (isExpenseTab) 2.5f else 2f).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        val incomeStroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        val haloRadius = 9.dp.toPx()
                        val dotRadius = 5.dp.toPx()
                        val coreRadius = 2.2.dp.toPx()
                        val expenseHaloColor = expenseColor.copy(alpha = 0.25f)
                        val incomeHaloColor = incomeColor.copy(alpha = 0.25f)

                        onDrawBehind {
                            val idx = currentSelectedIdx.value.coerceIn(0, inPts.lastIndex)

                            // Area fill under primary visible curve
                            drawPath(path = areaPath, brush = areaBrush)

                            // Vertical beam highlight on selected point
                            drawRoundRect(
                                brush = beamBrushes[idx],
                                topLeft = beamTopLefts[idx],
                                size = beamSizes[idx],
                                cornerRadius = beamCornerRadius
                            )

                            if (showExpense) {
                                drawPath(path = outPath, color = expenseStrokeColor, style = expenseStroke)
                            }

                            if (showIncome) {
                                drawPath(path = inPath, color = incomeColor, style = incomeStroke)
                            }

                            if (showExpense) {
                                val markerCenter = outPts[idx]
                                drawCircle(color = expenseHaloColor, radius = haloRadius, center = markerCenter)
                                drawCircle(color = expenseColor, radius = dotRadius, center = markerCenter)
                                drawCircle(color = CuciMoneyColors.BgObsidian, radius = coreRadius, center = markerCenter)
                            }
                            if (showIncome) {
                                val markerCenter = inPts[idx]
                                drawCircle(color = incomeHaloColor, radius = haloRadius, center = markerCenter)
                                drawCircle(color = incomeColor, radius = dotRadius, center = markerCenter)
                                drawCircle(color = CuciMoneyColors.BgObsidian, radius = coreRadius, center = markerCenter)
                            }
                        }
                    }
            )

            // Floating Pill Tooltip
            if (activePoint != null) {
                if (activeTab == CuciAnalysisTab.ALL) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(CuciMoneyColors.SurfaceDark2)
                            .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${activePoint.label}:",
                            color = CuciMoneyColors.InkOnDark,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(incomeColor)
                            )
                            Text(
                                text = CuciMoneyHelpers.formatCompact(activePoint.income, visible),
                                color = incomeColor,
                                style = CuciMoneyTypography.TabularStyle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(expenseColor)
                            )
                            Text(
                                text = CuciMoneyHelpers.formatCompact(activePoint.expense, visible),
                                color = expenseColor,
                                style = CuciMoneyTypography.TabularStyle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                } else {
                    val isExpense = activeTab == CuciAnalysisTab.EXPENSE
                    val pillAmount = if (isExpense) activePoint.expense else activePoint.income
                    val pillPrefix = if (isExpense) "Keluar" else "Masuk"
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isExpense) expenseColor else incomeColor)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${activePoint.label} · $pillPrefix ${CuciMoneyHelpers.formatCompact(pillAmount, visible)}",
                            color = CuciMoneyColors.InkOnLight,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        // Interactive Point Selectors
        val compactLabels = points.size > 6
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compactLabels) 4.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compactLabels) 0.dp else 4.dp)
        ) {
            points.forEachIndexed { idx, pt ->
                val sel = idx == safeIdx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectPoint(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = pt.label,
                        color = if (sel) activeAccentColor else CuciMoneyColors.InkMutedDark,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = if (compactLabels) 10.sp else 12.sp,
                        fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun BudgetMetricLine(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = CuciMoneyColors.InkMutedDark, fontSize = 13.sp)
        Text(
            text = value,
            color = color,
            style = CuciMoneyTypography.TabularStyle,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

internal fun computeBudgetSpent(
    budget: CuciMasterBudgetEntity,
    transactions: List<CuciTransactionEntity>
): Long {
    val monthPrefix = String.format("%04d-%02d", budget.year, budget.month + 1)
    return transactions
        .filter { t ->
            t.bookId == budget.bookId &&
                t.direction == "out" &&
                t.transferPair == null &&
                if (budget.startDate.isNotBlank() && budget.endDate.isNotBlank()) {
                    t.date >= budget.startDate && t.date <= budget.endDate
                } else {
                    t.date.startsWith(monthPrefix)
                }
        }
        .sumOf { it.amount }
}

@Composable
internal fun CategoryTransactionsModal(
    uiState: CuciMoneyUiState,
    categoryId: Long,
    direction: String,
    period: CuciAnalysisPeriod,
    viewMonth: Int,
    viewYear: Int,
    onClose: () -> Unit,
    onOpenTrxDetail: (CuciTransactionEntity) -> Unit
) {
    val bookId = CuciMoneyHelpers.activeBook(uiState)?.id ?: uiState.currentBookId
    val cat = uiState.categories.firstOrNull { it.id == categoryId }
    val accById = remember(uiState.accounts) { uiState.accounts.associateBy { it.id } }

    val prefix = when (period) {
        CuciAnalysisPeriod.MONTH -> String.format("%04d-%02d", viewYear, viewMonth + 1)
        CuciAnalysisPeriod.YEAR -> String.format("%04d-", viewYear)
        CuciAnalysisPeriod.ALL -> ""
    }
    val trxs = remember(uiState.transactions, bookId, categoryId, direction, prefix) {
        uiState.transactions.filter { t ->
            t.bookId == bookId &&
                t.transferPair == null &&
                t.categoryId == categoryId &&
                t.direction == direction &&
                (prefix.isEmpty() || t.date.startsWith(prefix))
        }.sortedByDescending { it.date }
    }
    val total = remember(trxs) { trxs.sumOf { it.amount } }
    val grouped = remember(trxs) { trxs.groupBy { it.date }.toSortedMap(compareByDescending { it }) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CuciMoneyColors.BgObsidian)
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(CuciMoneyColors.SurfaceDark)
                .border(1.dp, CuciMoneyColors.BorderDark)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CuciHeaderIconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = CuciMoneyHelpers.categoryIconVector(cat?.emoji),
                        contentDescription = null,
                        tint = CuciMoneyColors.AccentLime,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = cat?.name ?: "Kategori",
                        color = CuciMoneyColors.InkOnDark,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (direction == "out") "Total Pengeluaran" else "Total Pemasukan",
                color = CuciMoneyColors.InkMutedDark,
                fontSize = 12.sp
            )
            Text(
                text = CuciMoneyHelpers.formatRp(total, uiState.visibility),
                color = if (direction == "out") CuciMoneyColors.SemanticOutDark else CuciMoneyColors.SemanticInDark,
                style = CuciMoneyTypography.TabularStyle,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        if (grouped.isEmpty()) {
            CuciEmptyState(icon = "Belum ada transaksi", text = "Tidak ada transaksi pada kategori ini.")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                grouped.forEach { (dateStr, itemsList) ->
                    item(key = "cat_grp_$dateStr") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(CuciMoneyColors.SurfaceDark)
                                .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(18.dp))
                                .padding(horizontal = 8.dp)
                        ) {
                            Text(
                                text = CuciMoneyHelpers.formatGroupDayLabel(dateStr),
                                color = CuciMoneyColors.InkMutedDark,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                            )
                            itemsList.forEach { t ->
                                HorizontalDivider(color = CuciMoneyColors.BorderDark)
                                val isIn = t.direction == "in"
                                CuciTransactionRow(
                                    icon = CuciMoneyHelpers.categoryIconVector(cat?.emoji),
                                    iconBg = if (isIn) CuciMoneyColors.IncomeDim else CuciMoneyColors.ExpenseDim,
                                    title = t.title,
                                    subtitle = accById[t.accountId]?.name ?: "",
                                    amountText = "${if (isIn) "+" else "−"} ${CuciMoneyHelpers.formatRp(t.amount, uiState.visibility)}",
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
}

@Composable
internal fun BudgetDetailSheet(
    uiState: CuciMoneyUiState,
    month: Int,
    year: Int,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val bookId = CuciMoneyHelpers.activeBook(uiState)?.id ?: uiState.currentBookId
    val budget = uiState.masterBudgets.firstOrNull {
        it.bookId == bookId && it.month == month && it.year == year
    }
    if (budget == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val spent = computeBudgetSpent(budget, uiState.transactions)
    val pct = if (budget.limitAmount > 0) ((spent * 100.0) / budget.limitAmount).toInt() else 0
    val clamped = pct.coerceIn(0, 100)
    val ringColor = when {
        pct < 70 -> CuciMoneyColors.AccentLime
        pct <= 100 -> CuciMoneyColors.SemanticWarn
        else -> CuciMoneyColors.SemanticOutDark
    }
    val monthPrefix = String.format("%04d-%02d", year, month + 1)
    val catById = uiState.categories.associateBy { it.id }
    val expByCat = uiState.transactions
        .filter { t ->
            t.bookId == bookId && t.direction == "out" && t.transferPair == null &&
                if (budget.startDate.isNotBlank() && budget.endDate.isNotBlank()) t.date >= budget.startDate && t.date <= budget.endDate
                else t.date.startsWith(monthPrefix)
        }
        .groupBy { it.categoryId }
        .map { (cid, list) ->
            val cat = catById[cid]
            CatAggregate(
                categoryId = cid,
                name = cat?.name ?: "Lainnya",
                icon = CuciMoneyHelpers.categoryIconVector(cat?.emoji),
                total = list.sumOf { it.amount },
                color = ringColor
            )
        }
        .sortedByDescending { it.total }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rincian Budget ${CuciMoneyHelpers.MONTH_NAMES[month]} $year",
                    color = CuciMoneyColors.InkOnDark,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                CuciHeaderIconButton(onClick = onClose, size = 38.dp) {
                    Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CuciMoneyColors.BgObsidian)
                    .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(color = Color.White.copy(alpha = 0.1f), style = Stroke(width = 7.dp.toPx()))
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = (clamped / 100f) * 360f,
                            useCenter = false,
                            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Text(
                        "$pct%",
                        color = CuciMoneyColors.InkOnDark,
                        style = CuciMoneyTypography.TabularStyle,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        CuciMoneyHelpers.formatRp(spent, uiState.visibility),
                        color = CuciMoneyColors.InkOnDark,
                        style = CuciMoneyTypography.TabularStyle,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "dari ${CuciMoneyHelpers.formatRp(budget.limitAmount, uiState.visibility)}",
                        color = CuciMoneyColors.InkMutedDark,
                        style = CuciMoneyTypography.TabularStyle,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("RINCIAN PER KATEGORI", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(expByCat, key = { it.categoryId }) { cat ->
                    val share = if (budget.limitAmount > 0) (cat.total.toFloat() / budget.limitAmount.toFloat()).coerceIn(0f, 1f) else 0f
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CuciMoneyColors.BgObsidian)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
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
                                Icon(
                                    imageVector = cat.icon,
                                    contentDescription = null,
                                    tint = ringColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    cat.name,
                                    color = CuciMoneyColors.InkOnDark,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                CuciMoneyHelpers.formatRp(cat.total, uiState.visibility),
                                color = CuciMoneyColors.SemanticOutDark,
                                style = CuciMoneyTypography.TabularStyle,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.09f))) {
                            Box(modifier = Modifier.fillMaxWidth(share).height(5.dp).clip(RoundedCornerShape(3.dp)).background(ringColor))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.ExpenseDim)
                        .clickable { onDelete() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.DeleteOutline, null, tint = CuciMoneyColors.SemanticOutDark, modifier = Modifier.size(16.dp))
                        Text("Hapus", color = CuciMoneyColors.SemanticOutDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(2f)
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.AccentLime)
                        .clickable { onEdit() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Edit, null, tint = CuciMoneyColors.InkOnLight, modifier = Modifier.size(16.dp))
                        Text("Edit Budget", color = CuciMoneyColors.InkOnLight, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SetupMasterBudgetModal(
    existing: CuciMasterBudgetEntity?,
    month: Int,
    year: Int,
    onClose: () -> Unit,
    onSave: (limitAmount: Long, startDate: String, endDate: String, note: String) -> Unit
) {
    val defaultStart = remember(month, year) { String.format("%04d-%02d-01", year, month + 1) }
    val defaultEnd = remember(month, year) {
        String.format("%04d-%02d-%02d", year, month + 1, CuciMoneyHelpers.daysInMonth(year, month))
    }

    var amountText by remember(existing) { mutableStateOf(existing?.limitAmount?.toString() ?: "") }
    var startDate by remember(existing) { mutableStateOf(existing?.startDate?.ifBlank { defaultStart } ?: defaultStart) }
    var endDate by remember(existing) { mutableStateOf(existing?.endDate?.ifBlank { defaultEnd } ?: defaultEnd) }
    var note by remember(existing) { mutableStateOf(existing?.note ?: "") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8050706))
            .clickable { onClose() },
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
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = if (existing == null) "Atur Master Budget" else "Edit Master Budget",
                color = CuciMoneyColors.InkOnDark,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "${CuciMoneyHelpers.MONTH_NAMES[month]} $year",
                color = CuciMoneyColors.AccentLime,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))

            Text("BATAS PENGELUARAN BULANAN (RP)", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.BgObsidian)
                    .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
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
                        if (amountText.isEmpty()) Text("Contoh: 5000000", color = CuciMoneyColors.InkMutedDark, fontSize = 14.sp)
                        inner()
                    }
                )
            }
            val parsedAmt = amountText.toLongOrNull() ?: 0L
            if (parsedAmt > 0) {
                Text(
                    CuciMoneyHelpers.formatRp(parsedAmt, true),
                    color = CuciMoneyColors.AccentLime,
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("TANGGAL MULAI", color = CuciMoneyColors.InkMutedDark, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CuciMoneyColors.BgObsidian)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        BasicTextField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            singleLine = true,
                            textStyle = CuciMoneyTypography.TabularStyle.copy(color = CuciMoneyColors.InkOnDark, fontSize = 12.sp),
                            cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("TANGGAL AKHIR", color = CuciMoneyColors.InkMutedDark, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CuciMoneyColors.BgObsidian)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        BasicTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            singleLine = true,
                            textStyle = CuciMoneyTypography.TabularStyle.copy(color = CuciMoneyColors.InkOnDark, fontSize = 12.sp),
                            cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("CATATAN (OPSIONAL)", color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CuciMoneyColors.BgObsidian)
                    .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                BasicTextField(
                    value = note,
                    onValueChange = { note = it },
                    singleLine = true,
                    textStyle = TextStyle(color = CuciMoneyColors.InkOnDark, fontSize = 13.sp),
                    cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (note.isEmpty()) Text("Misal: Fokus hemat akhir tahun", color = CuciMoneyColors.InkMutedDark, fontSize = 13.sp)
                        inner()
                    }
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.SurfaceDark2)
                        .clickable { onClose() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Batal", color = CuciMoneyColors.InkOnDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(2f)
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.AccentLime)
                        .clickable { onSave(parsedAmt, startDate.trim(), endDate.trim(), note.trim()) }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Perbarui Batas Budget", color = CuciMoneyColors.InkOnLight, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

private enum class CuciLainnyaIcon {
    BUKU,
    AKUN,
    TRANSAKSI,
    CARI,
    BUDGET,
    TABUNGAN,
    KATEGORI,
    ANGGOTA,
    EXPORT_CSV,
    BACKUP,
    RESTORE,
    RESET
}

private data class LainnyaTileItem(
    val icon: CuciLainnyaIcon,
    val label: String,
    val count: String? = null,
    val danger: Boolean = false,
    val onClick: () -> Unit
)

@Composable
private fun CuciLainnyaSvgIcon(icon: CuciLainnyaIcon, tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val s = size.minDimension / 24f
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val c = tint
            when (icon) {
                CuciLainnyaIcon.BUKU -> {
                    val spine = Path().apply {
                        moveTo(4f * s, 19.5f * s)
                        cubicTo(4f * s, 18.1f * s, 5.1f * s, 17f * s, 6.5f * s, 17f * s)
                        lineTo(20f * s, 17f * s)
                    }
                    val cover = Path().apply {
                        moveTo(6.5f * s, 2f * s)
                        lineTo(20f * s, 2f * s)
                        lineTo(20f * s, 22f * s)
                        lineTo(6.5f * s, 22f * s)
                        cubicTo(5.1f * s, 22f * s, 4f * s, 20.9f * s, 4f * s, 19.5f * s)
                        lineTo(4f * s, 4.5f * s)
                        cubicTo(4f * s, 3.1f * s, 5.1f * s, 2f * s, 6.5f * s, 2f * s)
                        close()
                    }
                    onDrawBehind {
                        drawPath(cover, c, style = stroke)
                        drawPath(spine, c, style = stroke)
                    }
                }
                CuciLainnyaIcon.AKUN -> {
                    val stemStart = Offset(12f * s, 2f * s)
                    val stemEnd = Offset(12f * s, 22f * s)
                    val dollar = Path().apply {
                        moveTo(16.5f * s, 5.5f * s)
                        lineTo(9.5f * s, 5.5f * s)
                        cubicTo(7.6f * s, 5.5f * s, 6f * s, 7f * s, 6f * s, 8.75f * s)
                        cubicTo(6f * s, 10.5f * s, 7.6f * s, 12f * s, 9.5f * s, 12f * s)
                        lineTo(14.5f * s, 12f * s)
                        cubicTo(16.4f * s, 12f * s, 18f * s, 13.5f * s, 18f * s, 15.25f * s)
                        cubicTo(18f * s, 17f * s, 16.4f * s, 18.5f * s, 14.5f * s, 18.5f * s)
                        lineTo(6.5f * s, 18.5f * s)
                    }
                    onDrawBehind {
                        drawLine(c, stemStart, stemEnd, strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawPath(dollar, c, style = stroke)
                    }
                }
                CuciLainnyaIcon.TRANSAKSI -> {
                    val p1 = Path().apply {
                        moveTo(16f * s, 3f * s); lineTo(20f * s, 7f * s); lineTo(16f * s, 11f * s)
                    }
                    val p2 = Path().apply {
                        moveTo(8f * s, 21f * s); lineTo(4f * s, 17f * s); lineTo(8f * s, 13f * s)
                    }
                    val topStart = Offset(20f * s, 7f * s)
                    val topEnd = Offset(4f * s, 7f * s)
                    val botStart = Offset(4f * s, 17f * s)
                    val botEnd = Offset(20f * s, 17f * s)
                    onDrawBehind {
                        drawPath(p1, c, style = stroke)
                        drawLine(c, topStart, topEnd, strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawPath(p2, c, style = stroke)
                        drawLine(c, botStart, botEnd, strokeWidth = stroke.width, cap = StrokeCap.Round)
                    }
                }
                CuciLainnyaIcon.CARI -> {
                    val lensCenter = Offset(11f * s, 11f * s)
                    val lensRadius = 7.5f * s
                    val handleStart = Offset(16.65f * s, 16.65f * s)
                    val handleEnd = Offset(21f * s, 21f * s)
                    onDrawBehind {
                        drawCircle(c, radius = lensRadius, center = lensCenter, style = stroke)
                        drawLine(c, handleStart, handleEnd, strokeWidth = stroke.width, cap = StrokeCap.Round)
                    }
                }
                CuciLainnyaIcon.BUDGET -> {
                    val bolt = Path().apply {
                        moveTo(13f * s, 2f * s)
                        lineTo(3f * s, 14f * s)
                        lineTo(12f * s, 14f * s)
                        lineTo(11f * s, 22f * s)
                        lineTo(21f * s, 10f * s)
                        lineTo(12f * s, 10f * s)
                        close()
                    }
                    onDrawBehind {
                        drawPath(bolt, c, style = stroke)
                    }
                }
                CuciLainnyaIcon.TABUNGAN -> {
                    val targetCenter = Offset(12f * s, 12f * s)
                    val rOuter = 9f * s
                    val rMid = 5f * s
                    val rInner = 1.4f * s
                    onDrawBehind {
                        drawCircle(c, radius = rOuter, center = targetCenter, style = stroke)
                        drawCircle(c, radius = rMid, center = targetCenter, style = stroke)
                        drawCircle(c, radius = rInner, center = targetCenter)
                    }
                }
                CuciLainnyaIcon.KATEGORI -> {
                    val box = Size(7f * s, 7f * s)
                    val r = CornerRadius(1.5f * s, 1.5f * s)
                    val tl = Offset(3f * s, 3f * s)
                    val tr = Offset(14f * s, 3f * s)
                    val bl = Offset(3f * s, 14f * s)
                    val br = Offset(14f * s, 14f * s)
                    onDrawBehind {
                        drawRoundRect(c, tl, box, r, style = stroke)
                        drawRoundRect(c, tr, box, r, style = stroke)
                        drawRoundRect(c, bl, box, r, style = stroke)
                        drawRoundRect(c, br, box, r, style = stroke)
                    }
                }
                CuciLainnyaIcon.ANGGOTA -> {
                    val headCenter = Offset(12f * s, 7f * s)
                    val headRadius = 4f * s
                    val body = Path().apply {
                        moveTo(19f * s, 21f * s)
                        lineTo(19f * s, 19f * s)
                        cubicTo(19f * s, 16.8f * s, 17.2f * s, 15f * s, 15f * s, 15f * s)
                        lineTo(9f * s, 15f * s)
                        cubicTo(6.8f * s, 15f * s, 5f * s, 16.8f * s, 5f * s, 19f * s)
                        lineTo(5f * s, 21f * s)
                    }
                    onDrawBehind {
                        drawCircle(c, radius = headRadius, center = headCenter, style = stroke)
                        drawPath(body, c, style = stroke)
                    }
                }
                CuciLainnyaIcon.EXPORT_CSV -> {
                    val shaftStart = Offset(7f * s, 17f * s)
                    val shaftEnd = Offset(17f * s, 7f * s)
                    val arrow = Path().apply {
                        moveTo(7f * s, 7f * s)
                        lineTo(17f * s, 7f * s)
                        lineTo(17f * s, 17f * s)
                    }
                    onDrawBehind {
                        drawLine(c, shaftStart, shaftEnd, strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawPath(arrow, c, style = stroke)
                    }
                }
                CuciLainnyaIcon.BACKUP -> {
                    val shaftStart = Offset(12f * s, 19f * s)
                    val shaftEnd = Offset(12f * s, 5f * s)
                    val arrow = Path().apply {
                        moveTo(5f * s, 12f * s); lineTo(12f * s, 5f * s); lineTo(19f * s, 12f * s)
                    }
                    onDrawBehind {
                        drawLine(c, shaftStart, shaftEnd, strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawPath(arrow, c, style = stroke)
                    }
                }
                CuciLainnyaIcon.RESTORE -> {
                    val shaftStart = Offset(12f * s, 5f * s)
                    val shaftEnd = Offset(12f * s, 19f * s)
                    val arrow = Path().apply {
                        moveTo(19f * s, 12f * s); lineTo(12f * s, 19f * s); lineTo(5f * s, 12f * s)
                    }
                    onDrawBehind {
                        drawLine(c, shaftStart, shaftEnd, strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawPath(arrow, c, style = stroke)
                    }
                }
                CuciLainnyaIcon.RESET -> {
                    val rimStart = Offset(3f * s, 6f * s)
                    val rimEnd = Offset(21f * s, 6f * s)
                    val lid = Path().apply {
                        moveTo(8f * s, 6f * s)
                        lineTo(8f * s, 4f * s)
                        cubicTo(8f * s, 3.4f * s, 8.4f * s, 3f * s, 9f * s, 3f * s)
                        lineTo(15f * s, 3f * s)
                        cubicTo(15.6f * s, 3f * s, 16f * s, 3.4f * s, 16f * s, 4f * s)
                        lineTo(16f * s, 6f * s)
                    }
                    val bin = Path().apply {
                        moveTo(5f * s, 6f * s)
                        lineTo(6f * s, 19.5f * s)
                        cubicTo(6f * s, 20.3f * s, 6.7f * s, 21f * s, 7.5f * s, 21f * s)
                        lineTo(16.5f * s, 21f * s)
                        cubicTo(17.3f * s, 21f * s, 18f * s, 20.3f * s, 18f * s, 19.5f * s)
                        lineTo(19f * s, 6f * s)
                    }
                    onDrawBehind {
                        drawLine(c, rimStart, rimEnd, strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawPath(lid, c, style = stroke)
                        drawPath(bin, c, style = stroke)
                    }
                }
            }
        }
    )
}

@Composable
internal fun LainnyaTabContent(
    uiState: CuciMoneyUiState,
    onBack: () -> Unit,
    onOpenBooks: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenAllTransactions: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenBudget: () -> Unit,
    onOpenTabungan: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenMembers: () -> Unit,
    onExportCsv: () -> Unit,
    onBackupJson: () -> Unit,
    onRestoreJson: () -> Unit,
    onResetData: () -> Unit
) {
    val activeBook = CuciMoneyHelpers.activeBook(uiState)
    val bookId = activeBook?.id ?: uiState.currentBookId
    val nonSavingsAccCount = uiState.accounts.count { !it.isSavings }
    val bookTrxCount = uiState.transactions.count { it.bookId == bookId }

    val tiles = listOf(
        LainnyaTileItem(CuciLainnyaIcon.BUKU, "Buku", "${uiState.books.size}", onClick = onOpenBooks),
        LainnyaTileItem(CuciLainnyaIcon.AKUN, "Akun", "$nonSavingsAccCount", onClick = onOpenAccounts),
        LainnyaTileItem(CuciLainnyaIcon.TRANSAKSI, "Transaksi", "$bookTrxCount", onClick = onOpenAllTransactions),
        LainnyaTileItem(CuciLainnyaIcon.CARI, "Cari", onClick = onOpenSearch),
        LainnyaTileItem(CuciLainnyaIcon.BUDGET, "Budget", onClick = onOpenBudget),
        LainnyaTileItem(CuciLainnyaIcon.TABUNGAN, "Tabungan", "${uiState.wishlists.size}", onClick = onOpenTabungan),
        LainnyaTileItem(CuciLainnyaIcon.KATEGORI, "Kategori", "${uiState.categories.size}", onClick = onOpenCategories),
        LainnyaTileItem(CuciLainnyaIcon.ANGGOTA, "Anggota", "${uiState.members.size}", onClick = onOpenMembers),
        LainnyaTileItem(CuciLainnyaIcon.EXPORT_CSV, "Export CSV", onClick = onExportCsv),
        LainnyaTileItem(CuciLainnyaIcon.BACKUP, "Backup", onClick = onBackupJson),
        LainnyaTileItem(CuciLainnyaIcon.RESTORE, "Restore", onClick = onRestoreJson),
        LainnyaTileItem(CuciLainnyaIcon.RESET, "Reset Data", danger = true, onClick = onResetData)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CuciMoneyColors.BgObsidian),
        contentPadding = PaddingValues(bottom = 104.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CuciHeaderIconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali ke Buku", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = "Lainnya",
                    color = CuciMoneyColors.InkOnDark,
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.size(44.dp))
            }
        }

        item {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                val cols = if (maxWidth < 310.dp) 2 else 3
                val rows = tiles.chunked(cols)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { rowTiles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowTiles.forEach { tile ->
                                val tint = if (tile.danger) CuciMoneyColors.SemanticOutDark else CuciMoneyColors.AccentLime
                                val borderColor = if (tile.danger) CuciMoneyColors.SemanticOutDark.copy(alpha = 0.32f) else CuciMoneyColors.BorderDark
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 106.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(CuciMoneyColors.SurfaceDark)
                                        .border(1.dp, borderColor, RoundedCornerShape(22.dp))
                                        .clickable { tile.onClick() }
                                        .padding(horizontal = 10.dp, vertical = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    CuciLainnyaSvgIcon(
                                        icon = tile.icon,
                                        tint = tint,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = tile.label,
                                        color = if (tile.danger) CuciMoneyColors.SemanticOutDark else CuciMoneyColors.InkOnDark,
                                        fontFamily = CuciMoneyTypography.Family,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    if (tile.count != null) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = tile.count,
                                            color = CuciMoneyColors.AccentLime,
                                            style = CuciMoneyTypography.TabularStyle,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            repeat(cols - rowTiles.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
