package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import kotlin.math.max
import com.ecosystemku.assistant.data.local.CuciCategoryEntity
import java.time.YearMonth

@Composable
internal fun AccountDetailModal(
    uiState: CuciMoneyUiState,
    account: CuciAccountEntity,
    initialMonth: Int,
    initialYear: Int,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onSelectCardStyle: (String) -> Unit,
    onOpenTrxDetail: (CuciTransactionEntity) -> Unit,
    onLoadAccountHistoryThroughToday: suspend (bookId: Long, accountId: Long, startDate: String) -> List<CuciTransactionEntity>,
    onLoadAccountCurveHistoryThroughToday: suspend (accountId: Long, startDate: String) -> List<CuciTransactionEntity>
) {
    var detailMonth by remember(account.id) { mutableIntStateOf(initialMonth) }
    var detailYear by remember(account.id) { mutableIntStateOf(initialYear) }
    var detailTab by remember { mutableStateOf("analysis") }

    val bookId = CuciMoneyHelpers.activeBook(uiState)?.id ?: uiState.currentBookId
    val catById = remember(uiState.categories) { uiState.categories.associateBy { it.id } }

    val sixMonthStartDate = remember(detailYear, detailMonth) {
        CuciMoneyHistoryHelpers.sixMonthStartDate(detailYear, detailMonth)
    }
    var accountHistory by remember(bookId, account.id) {
        mutableStateOf<List<CuciTransactionEntity>?>(null)
    }
    var curveHistory by remember(account.id) {
        mutableStateOf<List<CuciTransactionEntity>?>(null)
    }
    LaunchedEffect(bookId, account.id, sixMonthStartDate, uiState.mutationVersion) {
        accountHistory = onLoadAccountHistoryThroughToday(bookId, account.id, sixMonthStartDate)
    }
    LaunchedEffect(account.id, sixMonthStartDate, uiState.mutationVersion) {
        curveHistory = onLoadAccountCurveHistoryThroughToday(account.id, sixMonthStartDate)
    }
    val fallbackHistory = remember(uiState.transactions, bookId, account.id) {
        uiState.transactions.filter { it.bookId == bookId && it.accountId == account.id }
    }
    val fallbackCurveHistory = remember(uiState.transactions, account.id) {
        uiState.transactions.filter { it.accountId == account.id }
    }
    val effectiveHistory = accountHistory ?: fallbackHistory
    val effectiveCurveHistory = curveHistory ?: fallbackCurveHistory

    val monthPrefix = remember(detailYear, detailMonth) {
        String.format("%04d-%02d", detailYear, detailMonth + 1)
    }
    val monthTrx = remember(effectiveHistory, monthPrefix) {
        effectiveHistory
            .filter { it.date.startsWith(monthPrefix) }
            .sortedByDescending { it.date }
    }
    val income = monthTrx.filter { it.direction == "in" }.sumOf { it.amount }
    val expense = monthTrx.filter { it.direction == "out" }.sumOf { it.amount }
    val total = income + expense

    val currentStyle = CuciMoneyHelpers.resolveCardStyle(account, uiState.cardStyles)

    val chartData = remember(effectiveCurveHistory, account.id, account.balance, detailMonth, detailYear) {
        val curve = CuciMoneyHistoryHelpers.computeAccountSixMonthCurve(
            currentBalance = account.balance,
            accountId = account.id,
            transactionsThroughToday = effectiveCurveHistory,
            referenceMonth = YearMonth.of(detailYear, detailMonth + 1)
        )
        val labels = curve.map { (ym, _) -> CuciMoneyHelpers.MONTH_SHORT[ym.monthValue - 1] }
        val values = curve.map { (_, bal) -> bal }
        labels to values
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


            AccountDetailStatsSection(
                uiState = uiState,
                detailMonth = detailMonth,
                detailYear = detailYear,
                detailTab = detailTab,
                income = income,
                expense = expense,
                total = total,
                chartData = chartData,
                monthTrx = monthTrx,
                catById = catById,
                onPrevMonth = {
                    if (detailMonth == 0) { detailMonth = 11; detailYear-- } else detailMonth--
                },
                onNextMonth = {
                    if (detailMonth == 11) { detailMonth = 0; detailYear++ } else detailMonth++
                },
                onSelectTab = { detailTab = it },
                onOpenTrxDetail = onOpenTrxDetail
            )
        }
    }
}

@Composable
private fun AccountDetailStatsSection(
    uiState: CuciMoneyUiState,
    detailMonth: Int,
    detailYear: Int,
    detailTab: String,
    income: Long,
    expense: Long,
    total: Long,
    chartData: Pair<List<String>, List<Long>>,
    monthTrx: List<CuciTransactionEntity>,
    catById: Map<Long, CuciCategoryEntity>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectTab: (String) -> Unit,
    onOpenTrxDetail: (CuciTransactionEntity) -> Unit
) {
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
                    onPrevMonth()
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
                    onNextMonth()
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
                        .clickable { onSelectTab(key) }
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
                AddEditAccountFormFields(
                    name = name,
                    balanceText = balanceText,
                    notes = notes,
                    selectedType = selectedType,
                    customIcon = customIcon,
                    selectedCardStyleId = selectedCardStyleId,
                    useInBook = useInBook,
                    includeAsset = includeAsset,
                    typeDef = typeDef,
                    previewIcon = previewIcon,
                    previewBalance = previewBalance,
                    onOpenIconPicker = { showIconPicker = true },
                    onNameChange = { name = it },
                    onBalanceTextChange = { balanceText = it },
                    onSelectCardStyle = { selectedCardStyleId = it },
                    onSelectType = { typeId ->
                        selectedType = typeId
                        customIcon = null
                    },
                    onNotesChange = { notes = it },
                    onUseInBookChange = { useInBook = it },
                    onIncludeAssetChange = { includeAsset = it }
                )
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
            AccountIconPickerOverlay(
                customIcon = customIcon,
                onSelectIcon = { key ->
                    customIcon = key
                    showIconPicker = false
                },
                onDismiss = { showIconPicker = false }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEditAccountFormFields(
    name: String,
    balanceText: String,
    notes: String,
    selectedType: String,
    customIcon: String?,
    selectedCardStyleId: String,
    useInBook: Boolean,
    includeAsset: Boolean,
    typeDef: CuciAccountTypeDef?,
    previewIcon: ImageVector,
    previewBalance: Long,
    onOpenIconPicker: () -> Unit,
    onNameChange: (String) -> Unit,
    onBalanceTextChange: (String) -> Unit,
    onSelectCardStyle: (String) -> Unit,
    onSelectType: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onUseInBookChange: (Boolean) -> Unit,
    onIncludeAssetChange: (Boolean) -> Unit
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
                    .clickable(onClick = onOpenIconPicker),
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
                onValueChange = onNameChange,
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
                onValueChange = { v -> onBalanceTextChange(v.filter { it.isDigit() || it == '-' }.take(13)) },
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
                            .clickable { onSelectCardStyle(st.id) }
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
                                onSelectType(t.id)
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
                    onValueChange = onNotesChange,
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
                onCheckedChange = onUseInBookChange,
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
                onCheckedChange = onIncludeAssetChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = CuciMoneyColors.InkOnLight,
                    checkedTrackColor = CuciMoneyColors.AccentLime
                )
            )
        }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountIconPickerOverlay(
    customIcon: String?,
    onSelectIcon: (String?) -> Unit,
    onDismiss: () -> Unit
) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB8050706))
                .clickable(onClick = onDismiss),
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
                                    .clickable { onSelectIcon(null) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Icon(
                            Icons.Outlined.Close,
                            null,
                            tint = CuciMoneyColors.InkMutedDark,
                            modifier = Modifier.size(20.dp).clickable(onClick = onDismiss)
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
                                                onSelectIcon(ic.key)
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
