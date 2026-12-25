package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import java.util.Calendar
import kotlin.math.roundToInt
import com.ecosystemku.assistant.data.local.CuciCategoryEntity

internal data class CatAggregate(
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
internal fun DualSplineCashflowChart(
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
internal fun AccountBalanceLineChart(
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

internal fun LazyListScope.analisisCategoryBreakdownItems(
    uiState: CuciMoneyUiState,
    activeTab: CuciAnalysisTab,
    filteredTrxs: List<CuciTransactionEntity>,
    catById: Map<Long, CuciCategoryEntity>,
    onOpenCatDetail: (categoryId: Long, direction: String) -> Unit
) {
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
