package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import kotlin.math.max

/**
 * Ticket silhouette with semi-circular side notches at 68% height (DANA visual card).
 */
private val DanaTicketShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val r = (w * 0.048f).coerceAtLeast(16f)
    val notchR = (h * 0.048f).coerceAtLeast(10f)
    val notchY = h * 0.68f

    moveTo(r, 0f)
    lineTo(w - r, 0f)
    arcTo(Rect(w - 2 * r, 0f, w, 2 * r), -90f, 90f, false)
    lineTo(w, notchY - notchR)
    arcTo(
        Rect(w - notchR, notchY - notchR, w + notchR, notchY + notchR),
        -90f,
        -180f,
        false
    )
    lineTo(w, h - r)
    arcTo(Rect(w - 2 * r, h - 2 * r, w, h), 0f, 90f, false)
    lineTo(r, h)
    arcTo(Rect(0f, h - 2 * r, 2 * r, h), 90f, 90f, false)
    lineTo(0f, notchY + notchR)
    arcTo(
        Rect(-notchR, notchY - notchR, notchR, notchY + notchR),
        90f,
        -180f,
        false
    )
    lineTo(0f, r)
    arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
    close()
}

@Composable
internal fun AllWalletsHeroCard(
    accounts: List<CuciAccountEntity>,
    cardStyles: Map<Long, String>,
    periodText: String,
    totalIn: Long,
    totalOut: Long,
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val totalBal = accounts.sumOf { it.balance }
    val cardShape = RoundedCornerShape(20.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(420f / 245f)
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF161D1B), Color(0xFF0C100F))
                )
            )
            .border(1.dp, Color(0x29FFFFFF), cardShape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.876f
            val cy = size.height * 0.18f
            drawCircle(
                color = Color.White.copy(alpha = 0.06f),
                radius = size.minDimension * 0.21f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.05f),
                radius = size.minDimension * 0.35f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top row: 6-dot rosette + Title + Period Pill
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
                    Canvas(modifier = Modifier.size(26.dp)) {
                        val s = size.minDimension / 64f
                        val r = 9f * s
                        drawCircle(Color(0xFFFF7A1A), r, Offset(32f * s, 19f * s))
                        drawCircle(Color(0xFF2F9BF5), r, Offset(43f * s, 26f * s))
                        drawCircle(Color(0xFFEE4D2D), r, Offset(43f * s, 39f * s))
                        drawCircle(Color(0xFF12A874), r, Offset(32f * s, 45f * s))
                        drawCircle(Color(0xFFB8F85B), r, Offset(21f * s, 39f * s))
                        drawCircle(Color(0xFF93C5FD), r, Offset(21f * s, 26f * s))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Semua Dompet",
                            color = Color.White,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${accounts.size} AKUN",
                            color = Color.White.copy(alpha = 0.78f),
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                    }
                }
                PeriodPillBadge(text = periodText)
            }

            // Middle row: Total combined balance + compact in/out
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Total Saldo Gabungan",
                        color = Color.White.copy(alpha = 0.85f),
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = CuciMoneyHelpers.formatRp(totalBal, visible),
                        color = Color.White,
                        style = CuciMoneyTypography.TabularStyle,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "↑ ${CuciMoneyHelpers.formatCompact(totalIn, visible)}",
                        color = CuciMoneyColors.SemanticInDark,
                        style = CuciMoneyTypography.TabularStyle,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "↓ ${CuciMoneyHelpers.formatCompact(totalOut, visible)}",
                        color = CuciMoneyColors.SemanticOutDark,
                        style = CuciMoneyTypography.TabularStyle,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Bottom composition bar + 2-column legend (up to 4 accounts)
            Column {
                if (accounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        accounts.forEach { acc ->
                            val style = CuciMoneyHelpers.resolveCardStyle(acc, cardStyles)
                            val weight = max(acc.balance, 100_000L).toFloat()
                            Box(
                                modifier = Modifier
                                    .weight(weight)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(style.accentColor)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(7.dp))
                    val legendItems = accounts.take(4)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        legendItems.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { acc ->
                                    val style = CuciMoneyHelpers.resolveCardStyle(acc, cardStyles)
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(style.accentColor)
                                        )
                                        Text(
                                            text = acc.name,
                                            color = CuciMoneyColors.InkMutedDark,
                                            fontFamily = CuciMoneyTypography.Family,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = CuciMoneyHelpers.formatLegendCompact(acc.balance, visible),
                                            color = Color.White,
                                            style = CuciMoneyTypography.TabularStyle,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Belum ada akun terdaftar",
                        color = CuciMoneyColors.InkMutedDark,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
internal fun CuciVisualWalletCard(
    account: CuciAccountEntity,
    bookTransactions: List<CuciTransactionEntity>,
    cardStyles: Map<Long, String>,
    periodText: String,
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = CuciMoneyHelpers.resolveCardStyle(account, cardStyles)
    val accTrxs = bookTransactions.filter { it.accountId == account.id }
    val accIn = accTrxs.filter { it.direction == "in" }.sumOf { it.amount }
    val accOut = accTrxs.filter { it.direction == "out" }.sumOf { it.amount }
    val typeLabel = CuciMoneyHelpers.accountTypeLabel(account.type)

    val sizedModifier = modifier
        .width(282.dp)
        .heightIn(min = 178.dp)
        .aspectRatio(420f / 265f)

    when (style) {
        CuciCardStyle.DANA -> DanaTicketCard(
            account = account,
            typeLabel = typeLabel,
            periodText = periodText,
            accIn = accIn,
            accOut = accOut,
            visible = visible,
            onClick = onClick,
            modifier = sizedModifier
        )
        CuciCardStyle.GOPAY -> GoPayBrandCard(
            account = account,
            typeLabel = typeLabel,
            periodText = periodText,
            accIn = accIn,
            accOut = accOut,
            visible = visible,
            onClick = onClick,
            modifier = sizedModifier
        )
        CuciCardStyle.BNI -> BniBrandCard(
            account = account,
            typeLabel = typeLabel,
            periodText = periodText,
            accIn = accIn,
            accOut = accOut,
            visible = visible,
            onClick = onClick,
            modifier = sizedModifier
        )
        CuciCardStyle.DANA_CASH -> DanaCashBanknoteCard(
            account = account,
            typeLabel = typeLabel,
            periodText = periodText,
            accIn = accIn,
            accOut = accOut,
            visible = visible,
            onClick = onClick,
            modifier = sizedModifier
        )
        CuciCardStyle.SEABANK, CuciCardStyle.SHOPEEPAY -> WaveBrandCard(
            account = account,
            typeLabel = typeLabel,
            periodText = periodText,
            accIn = accIn,
            accOut = accOut,
            visible = visible,
            isSeaBank = style == CuciCardStyle.SEABANK,
            onClick = onClick,
            modifier = sizedModifier
        )
        CuciCardStyle.LIME, CuciCardStyle.SKY, CuciCardStyle.MATTE -> StandardDebitCard(
            account = account,
            typeLabel = typeLabel,
            style = style,
            visible = visible,
            onClick = onClick,
            modifier = sizedModifier
        )
    }
}

@Composable
private fun DanaTicketCard(
    account: CuciAccountEntity,
    typeLabel: String,
    periodText: String,
    accIn: Long,
    accOut: Long,
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(DanaTicketShape)
            .clickable(onClick = onClick)
    ) {
        // Top 68% blue ticket body
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.68f)
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF1582DF), Color(0xFF0B6FCB), Color(0xFF0858A6))
                    )
                )
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val w = size.width
                        val h = size.height
                        val wave = Path().apply {
                            moveTo(w * 0.50f, h * 0.22f)
                            cubicTo(w * 0.62f, h * 0.03f, w * 0.74f, h * 0.40f, w * 0.88f, h * 0.17f)
                            cubicTo(w * 0.94f, h * 0.08f, w * 0.99f, h * 0.10f, w * 1.05f, h * 0.17f)
                            lineTo(w * 1.05f, h * 1.05f)
                            cubicTo(w * 0.99f, h * 0.98f, w * 0.94f, h * 0.97f, w * 0.88f, h * 1.05f)
                            cubicTo(w * 0.74f, h * 1.24f, w * 0.62f, h * 0.88f, w * 0.50f, h * 1.08f)
                            close()
                        }
                        val waveColor = Color.White.copy(alpha = 0.09f)
                        onDrawBehind {
                            drawPath(wave, waveColor)
                        }
                    }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        // DANA white squircle + blue wave ribbon
                        Spacer(
                            modifier = Modifier
                                .size(24.dp)
                                .drawWithCache {
                                    val s = size.minDimension / 32f
                                    val cornerRadius = CornerRadius(9f * s, 9f * s)
                                    val ribbon = Path().apply {
                                        moveTo(7f * s, 13f * s)
                                        cubicTo(11f * s, 10f * s, 15f * s, 15f * s, 19f * s, 12f * s)
                                        cubicTo(21f * s, 10.5f * s, 23f * s, 10.5f * s, 25f * s, 11.5f * s)
                                        lineTo(25f * s, 19.5f * s)
                                        cubicTo(23f * s, 18.5f * s, 21f * s, 18.5f * s, 19f * s, 20f * s)
                                        cubicTo(15f * s, 23f * s, 11f * s, 18f * s, 7f * s, 21f * s)
                                        close()
                                    }
                                    val ribbonColor = Color(0xFF0B6FCB)
                                    onDrawBehind {
                                        drawRoundRect(
                                            color = Color.White,
                                            cornerRadius = cornerRadius
                                        )
                                        drawPath(ribbon, ribbonColor)
                                    }
                                }
                        )
                        Text(
                            text = account.name,
                            color = Color.White,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    PeriodPillBadge(text = periodText)
                }

                Column {
                    Text(
                        text = "Saldo $typeLabel",
                        color = Color.White.copy(alpha = 0.88f),
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = CuciMoneyHelpers.formatRp(account.balance, visible),
                        color = Color.White,
                        style = CuciMoneyTypography.TabularStyle,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Bottom 32% crisp white ticket stub
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.32f)
                .background(Color.White)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Outlined.ArrowUpward, null, tint = Color(0xFF525C57), modifier = Modifier.size(10.dp))
                    Text(
                        text = "Pemasukan",
                        color = Color(0xFF525C57),
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = CuciMoneyHelpers.formatRp(accIn, visible),
                    color = Color(0xFF0A7D56),
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Dashed vertical divider
            Spacer(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight(0.60f)
                    .drawWithCache {
                        val strokeWidth = 1.dp.toPx()
                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        val lineColor = Color(0xFFC7D7E8)
                        val endOffset = Offset(0f, size.height)
                        onDrawBehind {
                            drawLine(
                                color = lineColor,
                                start = Offset.Zero,
                                end = endOffset,
                                strokeWidth = strokeWidth,
                                pathEffect = dashEffect
                            )
                        }
                    }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Outlined.ArrowDownward, null, tint = Color(0xFF525C57), modifier = Modifier.size(10.dp))
                    Text(
                        text = "Pengeluaran",
                        color = Color(0xFF525C57),
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = CuciMoneyHelpers.formatRp(accOut, visible),
                    color = Color(0xFFC92A37),
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DanaCashBanknoteCard(
    account: CuciAccountEntity,
    typeLabel: String,
    periodText: String,
    accIn: Long,
    accOut: Long,
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    val goldColor = Color(0xFFF5D27A)

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0E8F64), Color(0xFF0B7F5B), Color(0xFF064E3B))
                )
            )
            .clickable(onClick = onClick)
    ) {
        // Guilloche rings & security lines
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val ringCenter = Offset(w * 0.83f, h * 0.415f)
                    val ringRadii = floatArrayOf(h * 0.12f, h * 0.21f, h * 0.30f)
                    val stroke = Stroke(width = 1.dp.toPx())
                    val ringColor = goldColor.copy(alpha = 0.16f)
                    val lineColor = Color.White.copy(alpha = 0.08f)
                    val securityLines = listOf(0.62f, 0.67f).map { yf ->
                        Path().apply {
                            moveTo(0f, h * yf)
                            cubicTo(w * 0.25f, h * (yf - 0.06f), w * 0.5f, h * (yf + 0.06f), w, h * yf)
                        }
                    }
                    onDrawBehind {
                        ringRadii.forEach { radius ->
                            drawCircle(
                                color = ringColor,
                                radius = radius,
                                center = ringCenter,
                                style = stroke
                            )
                        }
                        securityLines.forEach { p ->
                            drawPath(p, lineColor, style = stroke)
                        }
                    }
                }
        )

        // Inner gold banknote hairline frame
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
                .border(1.dp, goldColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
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
                    // Gold Rp Coin Emblem
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF5C84C))
                            .border(1.dp, Color(0x66064E3B), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Rp",
                            color = Color(0xFF064E3B),
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.name,
                            color = Color.White,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = typeLabel.uppercase(),
                            color = goldColor,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        )
                    }
                }
                PeriodPillBadge(
                    text = periodText,
                    textColor = goldColor,
                    borderColor = goldColor.copy(alpha = 0.5f)
                )
            }

            Column {
                Text(
                    text = "Total Saldo",
                    color = Color.White.copy(alpha = 0.86f),
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = CuciMoneyHelpers.formatRp(account.balance, visible),
                    color = Color(0xFFFFF8E1),
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x8F02281E))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Outlined.ArrowUpward, null, tint = Color(0xFFE2E8F0), modifier = Modifier.size(10.dp))
                            Text("Masuk", color = Color(0xFFE2E8F0), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = CuciMoneyHelpers.formatRp(accIn, visible),
                            color = Color(0xFF86EFAC),
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x8F02281E))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Outlined.ArrowDownward, null, tint = Color(0xFFE2E8F0), modifier = Modifier.size(10.dp))
                            Text("Keluar", color = Color(0xFFE2E8F0), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = CuciMoneyHelpers.formatRp(accOut, visible),
                            color = Color(0xFFFECACA),
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WaveBrandCard(
    account: CuciAccountEntity,
    typeLabel: String,
    periodText: String,
    accIn: Long,
    accOut: Long,
    visible: Boolean,
    isSeaBank: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    val gradient = if (isSeaBank) {
        listOf(Color(0xFFD14A00), Color(0xFFC64500), Color(0xFFA63600))
    } else {
        listOf(Color(0xFFD63A1C), Color(0xFFC93518), Color(0xFFA6260E))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(colors = gradient))
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .clickable(onClick = onClick)
    ) {
        // Wave SVG decoration
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val fillPath = Path().apply {
                        moveTo(-0.05f * w, 0.51f * h)
                        cubicTo(0.22f * w, 0.28f * h, 0.46f * w, 0.62f * h, 0.75f * w, 0.415f * h)
                        cubicTo(0.87f * w, 0.33f * h, 0.95f * w, 0.27f * h, 1.06f * w, 0.32f * h)
                        lineTo(1.06f * w, 1.06f * h)
                        lineTo(-0.05f * w, 1.06f * h)
                        close()
                    }
                    val linePath = Path().apply {
                        moveTo(-0.05f * w, 0.445f * h)
                        cubicTo(0.22f * w, 0.225f * h, 0.46f * w, 0.56f * h, 0.75f * w, 0.347f * h)
                        cubicTo(0.87f * w, 0.264f * h, 0.96f * w, 0.218f * h, 1.06f * w, 0.27f * h)
                    }
                    val fillColor = Color.White.copy(alpha = 0.10f)
                    val lineColor = Color.White.copy(alpha = 0.20f)
                    val lineStroke = Stroke(width = 1.dp.toPx())
                    onDrawBehind {
                        drawPath(fillPath, fillColor)
                        drawPath(linePath, lineColor, style = lineStroke)
                    }
                }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSeaBank) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFB93D00))
                                .border(1.5.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("S", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("S", color = Color(0xFFC93518), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Text(
                        text = account.name,
                        color = Color.White,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PeriodPillBadge(text = periodText)
                    NfcWaveIcon(tint = Color.White.copy(alpha = 0.9f))
                }
            }

            Column {
                Text(
                    text = "Saldo $typeLabel",
                    color = Color.White.copy(alpha = 0.88f),
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = CuciMoneyHelpers.formatRp(account.balance, visible),
                    color = Color.White,
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            CardIncomeOutTray(
                accIn = accIn,
                accOut = accOut,
                visible = visible,
                bgColor = Color(0x8F0B0D0C)
            )
        }
    }
}

@Composable
private fun CardIncomeOutTray(
    accIn: Long,
    accOut: Long,
    visible: Boolean,
    bgColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Outlined.ArrowUpward, null, tint = Color(0xFFE2E8F0), modifier = Modifier.size(10.dp))
                Text("Pemasukan", color = Color(0xFFE2E8F0), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = CuciMoneyHelpers.formatRp(accIn, visible),
                color = Color(0xFF86EFAC),
                style = CuciMoneyTypography.TabularStyle,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(24.dp)
                .background(Color.White.copy(alpha = 0.18f))
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Outlined.ArrowDownward, null, tint = Color(0xFFE2E8F0), modifier = Modifier.size(10.dp))
                Text("Pengeluaran", color = Color(0xFFE2E8F0), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = CuciMoneyHelpers.formatRp(accOut, visible),
                color = Color(0xFFFECACA),
                style = CuciMoneyTypography.TabularStyle,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GoPayBrandCard(
    account: CuciAccountEntity,
    typeLabel: String,
    periodText: String,
    accIn: Long,
    accOut: Long,
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    val brandCyan = Color(0xFF00AED6)

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF006D92), Color(0xFF005777), Color(0xFF003F57))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.20f), shape)
            .clickable(onClick = onClick)
    ) {
        // GoPay subtle geometric arc motif on right edge
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.92f
            val cy = h * 0.26f
            drawCircle(
                color = brandCyan.copy(alpha = 0.22f),
                radius = h * 0.42f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.12f),
                radius = h * 0.56f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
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
                    GoPayWalletEmblem(badgeColor = brandCyan)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.name,
                            color = Color.White,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "GOPAY",
                            color = Color(0xFFA5F3FC),
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PeriodPillBadge(text = periodText)
                    NfcWaveIcon(tint = Color.White.copy(alpha = 0.9f))
                }
            }

            Column {
                Text(
                    text = "Saldo $typeLabel",
                    color = Color.White.copy(alpha = 0.88f),
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = CuciMoneyHelpers.formatRp(account.balance, visible),
                    color = Color.White,
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            CardIncomeOutTray(
                accIn = accIn,
                accOut = accOut,
                visible = visible,
                bgColor = Color(0x99031922)
            )
        }
    }
}

@Composable
private fun GoPayWalletEmblem(badgeColor: Color) {
    Canvas(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .border(1.2.dp, Color.White.copy(alpha = 0.88f), CircleShape)
    ) {
        drawCircle(color = badgeColor)
        val s = size.minDimension / 32f
        // Upper folded wallet flap
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(6.5f * s, 7.5f * s),
            size = Size(14.5f * s, 7.5f * s),
            cornerRadius = CornerRadius(4.2f * s, 4.2f * s)
        )
        // Main wallet body
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(6.5f * s, 11.2f * s),
            size = Size(19.0f * s, 13.3f * s),
            cornerRadius = CornerRadius(4.6f * s, 4.6f * s)
        )
        // Horizontal flap fold slot
        drawRoundRect(
            color = badgeColor,
            topLeft = Offset(10.0f * s, 11.1f * s),
            size = Size(11.4f * s, 2.0f * s),
            cornerRadius = CornerRadius(1.0f * s, 1.0f * s)
        )
        // Keyhole circle + slot on the right side
        drawCircle(
            color = badgeColor,
            radius = 1.65f * s,
            center = Offset(21.4f * s, 17.5f * s)
        )
        drawRoundRect(
            color = badgeColor,
            topLeft = Offset(20.55f * s, 18.1f * s),
            size = Size(1.7f * s, 2.9f * s),
            cornerRadius = CornerRadius(0.85f * s, 0.85f * s)
        )
    }
}

@Composable
private fun BniBrandCard(
    account: CuciAccountEntity,
    typeLabel: String,
    periodText: String,
    accIn: Long,
    accOut: Long,
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    val bniOrange = Color(0xFFF15A23)

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF005E6A), Color(0xFF004954), Color(0xFF00323A))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .clickable(onClick = onClick)
    ) {
        // Subtle diagonal BNI 46 orange-and-teal ribbon accent on the right
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val ribbon = Path().apply {
                        moveTo(w * 0.72f, 0f)
                        lineTo(w, 0f)
                        lineTo(w, h * 0.62f)
                        cubicTo(w * 0.84f, h * 0.56f, w * 0.74f, h * 0.30f, w * 0.72f, 0f)
                        close()
                    }
                    val arcStroke = Path().apply {
                        moveTo(w * 0.65f, 0f)
                        cubicTo(w * 0.69f, h * 0.34f, w * 0.82f, h * 0.62f, w * 1.02f, h * 0.70f)
                    }
                    val ribbonColor = bniOrange.copy(alpha = 0.16f)
                    val arcColor = Color.White.copy(alpha = 0.10f)
                    val arcStyle = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                    onDrawBehind {
                        drawPath(ribbon, ribbonColor)
                        drawPath(arcStroke, arcColor, style = arcStyle)
                    }
                }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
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
                    BniSquareEmblem(orangeColor = bniOrange)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.name,
                            color = Color.White,
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "BNI",
                            color = Color(0xFFFFB599),
                            fontFamily = CuciMoneyTypography.Family,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PeriodPillBadge(text = periodText)
                    NfcWaveIcon(tint = Color.White.copy(alpha = 0.9f))
                }
            }

            Column {
                Text(
                    text = "Saldo $typeLabel",
                    color = Color.White.copy(alpha = 0.88f),
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = CuciMoneyHelpers.formatRp(account.balance, visible),
                    color = Color.White,
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            CardIncomeOutTray(
                accIn = accIn,
                accOut = accOut,
                visible = visible,
                bgColor = Color(0x9902181C)
            )
        }
    }
}

@Composable
private fun BniSquareEmblem(orangeColor: Color) {
    Spacer(
        modifier = Modifier
            .size(27.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(orangeColor)
            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
            .drawWithCache {
                val s = size.minDimension / 32f
                val stroke = Stroke(width = 3.1f * s, cap = StrokeCap.Butt, join = StrokeJoin.Round)
                val innerStroke = Stroke(width = 2.7f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val stemStart = Offset(-1f * s, 10.5f * s)
                val stemEnd = Offset(20.5f * s, 33.5f * s)
                val stemWidth = 3.2f * s
                val crossStart = Offset(3.5f * s, 33.5f * s)
                val crossEnd = Offset(16.5f * s, 19.5f * s)
                val crossWidth = 3.0f * s
                // Outer sweeping '6' curve from top edge to right edge
                val outerSix = Path().apply {
                    moveTo(14.5f * s, -1f * s)
                    cubicTo(11.5f * s, 12f * s, 20f * s, 24.5f * s, 33.5f * s, 21.5f * s)
                }
                // Inner curved bowl of '6'
                val innerSix = Path().apply {
                    moveTo(20.5f * s, 18.5f * s)
                    cubicTo(17.5f * s, 10.5f * s, 24f * s, 5.5f * s, 33.5f * s, 9.5f * s)
                }
                onDrawBehind {
                    // Diagonal '4' stem from left edge down to bottom edge
                    drawLine(
                        color = Color.White,
                        start = stemStart,
                        end = stemEnd,
                        strokeWidth = stemWidth
                    )
                    // Diagonal '4' crossbar from bottom-left up-right
                    drawLine(
                        color = Color.White,
                        start = crossStart,
                        end = crossEnd,
                        strokeWidth = crossWidth
                    )
                    drawPath(outerSix, Color.White, style = stroke)
                    drawPath(innerSix, Color.White, style = innerStroke)
                }
            }
    )
}

@Composable
private fun StandardDebitCard(
    account: CuciAccountEntity,
    typeLabel: String,
    style: CuciCardStyle,
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    val isMatte = style == CuciCardStyle.MATTE
    val fg = if (isMatte) CuciMoneyColors.InkOnDark else CuciMoneyColors.InkOnLight
    val chipColor = if (isMatte) CuciMoneyColors.AccentLime else CuciMoneyColors.InkOnLight
    val badgeBg = if (isMatte) Color.White.copy(alpha = 0.10f) else Color(0x1A0B0D0C)
    val bgBrush = when (style) {
        CuciCardStyle.LIME -> Brush.linearGradient(listOf(Color(0xFFC7FF63), Color(0xFF98E635)))
        CuciCardStyle.SKY -> Brush.linearGradient(listOf(Color(0xFFD5ECFF), Color(0xFFAED8FC)))
        else -> Brush.linearGradient(listOf(CuciMoneyColors.SurfaceDark2, Color(0xFF161A18)))
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(bgBrush)
            .then(
                if (isMatte) Modifier.border(1.dp, CuciMoneyColors.BorderDarkStrong, shape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(chipColor)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeBg)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = typeLabel,
                    color = fg,
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            text = "•••• •••• •••• ${CuciMoneyHelpers.accountDigits(account)}",
            color = fg.copy(alpha = 0.88f),
            style = CuciMoneyTypography.TabularStyle,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Saldo",
                    color = fg.copy(alpha = 0.72f),
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = CuciMoneyHelpers.formatRp(account.balance, visible),
                    color = fg,
                    style = CuciMoneyTypography.TabularStyle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = account.name,
                color = fg,
                fontFamily = CuciMoneyTypography.Family,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 10.dp)
            )
        }
    }
}

@Composable
private fun PeriodPillBadge(
    text: String,
    textColor: Color = Color.White,
    borderColor: Color = Color.White.copy(alpha = 0.26f)
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x3D0B0D0C))
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontFamily = CuciMoneyTypography.Family,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun NfcWaveIcon(tint: Color) {
    Spacer(
        modifier = Modifier
            .size(16.dp)
            .drawWithCache {
                val s = size.minDimension / 24f
                val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val p1 = Path().apply {
                    moveTo(6.5f * s, 9.5f * s)
                    cubicTo(7.6f * s, 11.1f * s, 7.6f * s, 12.9f * s, 6.5f * s, 14.5f * s)
                }
                val p2 = Path().apply {
                    moveTo(10f * s, 7.5f * s)
                    cubicTo(11.8f * s, 10.2f * s, 11.8f * s, 13.8f * s, 10f * s, 16.5f * s)
                }
                val p3 = Path().apply {
                    moveTo(13.5f * s, 5.5f * s)
                    cubicTo(16.1f * s, 9.4f * s, 16.1f * s, 14.6f * s, 13.5f * s, 18.5f * s)
                }
                onDrawBehind {
                    drawPath(p1, tint, style = stroke)
                    drawPath(p2, tint, style = stroke)
                    drawPath(p3, tint, style = stroke)
                }
            }
    )
}

@Composable
internal fun CuciHeaderIconButton(
    onClick: () -> Unit,
    size: Dp = 44.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(CuciMoneyColors.SurfaceDark)
            .border(1.dp, CuciMoneyColors.BorderDark, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
internal fun CuciCircleNavButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(CuciMoneyColors.SurfaceDark2)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
internal fun CuciTransactionRow(
    icon: ImageVector = Icons.Outlined.PushPin,
    iconBg: Color,
    title: String,
    subtitle: String,
    amountText: String,
    amountColor: Color,
    isTransfer: Boolean = false,
    onLightSurface: Boolean = false,
    onClick: () -> Unit
) {
    val titleColor = if (onLightSurface) CuciMoneyColors.InkOnLight else CuciMoneyColors.InkOnDark
    val subColor = if (onLightSurface) CuciMoneyColors.InkMutedLight else CuciMoneyColors.InkMutedDark
    val resolvedIconBg = if (onLightSurface) CuciMoneyColors.SheetLightMuted else iconBg
    val iconBorder = if (onLightSurface) CuciMoneyColors.BorderLight else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(resolvedIconBg)
                .then(
                    if (onLightSurface) Modifier.border(1.dp, iconBorder, RoundedCornerShape(14.dp))
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isTransfer) {
                Icon(
                    imageVector = Icons.Outlined.SwapHoriz,
                    contentDescription = "Transfer",
                    tint = if (onLightSurface) CuciMoneyColors.TransferOnLight else CuciMoneyColors.AccentSky,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (onLightSurface) CuciMoneyColors.InkOnLight else amountColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = titleColor,
                fontFamily = CuciMoneyTypography.Family,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = subColor,
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = amountText,
            color = amountColor,
            style = CuciMoneyTypography.TabularStyle,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            textAlign = TextAlign.End
        )
    }
}

@Composable
internal fun CuciStatePanel(
    title: String,
    description: String,
    ctaLabel: String? = null,
    onCtaClick: (() -> Unit)? = null,
    onLightSurface: Boolean = false,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bg = if (onLightSurface) CuciMoneyColors.SheetLightMuted else CuciMoneyColors.SurfaceDark
    val borderColor = when {
        isError -> CuciMoneyColors.SemanticOutDark.copy(alpha = 0.45f)
        onLightSurface -> CuciMoneyColors.BorderLight
        else -> CuciMoneyColors.BorderDark
    }
    val titleColor = if (onLightSurface) CuciMoneyColors.InkOnLight else CuciMoneyColors.InkOnDark
    val descColor = if (onLightSurface) CuciMoneyColors.InkMutedLight else CuciMoneyColors.InkMutedDark

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(22.dp))
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            color = if (isError && !onLightSurface) CuciMoneyColors.SemanticOutDark else titleColor,
            fontFamily = CuciMoneyTypography.Family,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
        Text(
            text = description,
            color = descColor,
            fontFamily = CuciMoneyTypography.Family,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center
        )
        if (ctaLabel != null && onCtaClick != null) {
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.AccentLime)
                    .clickable(onClick = onCtaClick)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = ctaLabel,
                    color = CuciMoneyColors.InkOnLight,
                    fontFamily = CuciMoneyTypography.Family,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
internal fun CuciLoadingSkeleton(
    onLightSurface: Boolean = false,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "cuci_shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cuci_shimmer_alpha"
    )
    val baseColor = if (onLightSurface) Color(0xFFE6EAE8) else Color(0xFF1F2422)
    val barColor = baseColor.copy(alpha = alpha)
    val labelColor = if (onLightSurface) CuciMoneyColors.InkMutedLight else CuciMoneyColors.InkMutedDark

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.44f)
                .height(20.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(barColor)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(barColor)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(barColor)
        )
        Text(
            text = "Memuat data buku dan transaksi...",
            color = labelColor,
            fontFamily = CuciMoneyTypography.Family,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun CuciEmptyState(icon: String, text: String, onLightSurface: Boolean = false) {
    CuciStatePanel(
        title = icon,
        description = text,
        onLightSurface = onLightSurface,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
    )
}
