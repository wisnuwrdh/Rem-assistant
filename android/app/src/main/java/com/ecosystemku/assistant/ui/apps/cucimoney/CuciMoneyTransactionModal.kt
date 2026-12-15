package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciCategoryEntity
import com.ecosystemku.assistant.data.local.CuciMemberEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.ui.components.RemDatePickerDialog
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
internal fun AddEditTransactionModal(
    uiState: CuciMoneyUiState,
    editTrx: CuciTransactionEntity?,
    initialTrxType: String = "expense",
    onClose: () -> Unit,
    onToast: (String, String) -> Unit,
    onSave: suspend (
        editId: Long?,
        type: String,
        amount: Long,
        title: String,
        categoryId: Long,
        accountId: Long,
        toAccountId: Long?,
        date: String,
        memberId: String
    ) -> String?,
    onSaveCategory: suspend (editId: Long?, name: String, emoji: String, type: String) -> Long?,
    onSaveMember: suspend (editId: String?, name: String, emoji: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val activeBook = CuciMoneyHelpers.activeBook(uiState)
    val bookAccIds = remember(activeBook) {
        activeBook?.let { CuciMoneyHelpers.parseAccountIds(it.accountIdsJson).toSet() } ?: emptySet()
    }
    val bookAccounts = remember(uiState.accounts, bookAccIds) {
        val filtered = uiState.accounts.filter { !it.isSavings && it.id in bookAccIds }
        filtered.ifEmpty { uiState.accounts.filter { !it.isSavings } }
    }

    val initialPair = remember(editTrx, uiState.transactions) {
        if (editTrx?.transferPair != null) {
            uiState.transactions.firstOrNull { it.transferPair == editTrx.transferPair && it.id != editTrx.id }
        } else null
    }

    val resolvedInitialType = when {
        editTrx == null -> initialTrxType
        editTrx.transferPair != null -> "transfer"
        editTrx.direction == "in" -> "income"
        else -> "expense"
    }

    var trxType by remember(editTrx, initialTrxType) { mutableStateOf(resolvedInitialType) }
    var expr by remember(editTrx) { mutableStateOf(editTrx?.amount?.toString() ?: "") }
    var note by remember(editTrx) {
        val catName = uiState.categories.firstOrNull { it.id == editTrx?.categoryId }?.name
        val prefill = if (editTrx != null && editTrx.transferPair == null && editTrx.title != catName) editTrx.title else ""
        mutableStateOf(prefill)
    }

    val defaultCatId = remember(uiState.categories, resolvedInitialType) {
        val target = if (resolvedInitialType == "income") "income" else "expense"
        uiState.categories.firstOrNull { it.type == target || it.type == "both" }?.id ?: 1L
    }
    var selectedCatId by remember(editTrx) {
        mutableLongStateOf(editTrx?.categoryId ?: defaultCatId)
    }

    val lastAcc = uiState.lastAccByBook[uiState.currentBookId]
    val fallbackAccId = bookAccounts.firstOrNull { it.id == lastAcc }?.id ?: bookAccounts.firstOrNull()?.id ?: 1L
    var fromAccId by remember(editTrx) {
        mutableLongStateOf(
            when {
                editTrx == null -> fallbackAccId
                editTrx.transferPair != null && editTrx.direction == "in" -> initialPair?.accountId ?: fallbackAccId
                else -> editTrx.accountId
            }
        )
    }
    var toAccId by remember(editTrx) {
        val secondAcc = bookAccounts.firstOrNull { it.id != fromAccId }?.id ?: fallbackAccId
        mutableLongStateOf(
            when {
                editTrx?.transferPair != null && editTrx.direction == "out" -> initialPair?.accountId ?: secondAcc
                editTrx?.transferPair != null && editTrx.direction == "in" -> editTrx.accountId
                else -> secondAcc
            }
        )
    }

    var selectedDate by remember(editTrx) { mutableStateOf(editTrx?.date ?: CuciMoneyHelpers.todayDateStr()) }
    var selectedMemberId by remember(editTrx) {
        mutableStateOf(editTrx?.memberId ?: uiState.members.firstOrNull()?.id ?: "m1")
    }

    var showWalletFor by remember { mutableStateOf<String?>(null) } // "from" or "to"
    var showDatePicker by remember { mutableStateOf(false) }
    var showMemberPicker by remember { mutableStateOf(false) }
    var showNewCatModal by remember { mutableStateOf(false) }
    var showNewMemberModal by remember { mutableStateOf(false) }

    val filteredCats = remember(uiState.categories, trxType) {
        if (trxType == "transfer") emptyList()
        else uiState.categories.filter { it.type == trxType || it.type == "both" }.sortedBy { it.sortOrder }
    }
    val selectedCat = uiState.categories.firstOrNull { it.id == selectedCatId }
    val fromAcc = bookAccounts.firstOrNull { it.id == fromAccId } ?: bookAccounts.firstOrNull()
    val toAcc = bookAccounts.firstOrNull { it.id == toAccId } ?: bookAccounts.firstOrNull()
    val member = uiState.members.firstOrNull { it.id == selectedMemberId } ?: uiState.members.firstOrNull()

    val computedAmount = CuciMoneyHelpers.evalCalcExpression(expr)
    val modeColor = when (trxType) {
        "income" -> CuciMoneyColors.SemanticInDark
        "transfer" -> CuciMoneyColors.AccentSky
        else -> CuciMoneyColors.SemanticOutDark
    }

    val middleScrollState = rememberScrollState()

    fun submit(keepOpen: Boolean) {
        val amt = CuciMoneyHelpers.evalCalcExpression(expr)
        if (amt <= 0L) {
            onToast("Masukkan nominal lebih dari 0 lewat keypad.", "err")
            return
        }
        if (trxType == "transfer" && fromAccId == toAccId) {
            onToast("Akun asal dan tujuan transfer harus berbeda.", "err")
            return
        }
        val finalCatId = if (trxType == "transfer") {
            12L
        } else {
            filteredCats.firstOrNull { it.id == selectedCatId }?.id ?: filteredCats.firstOrNull()?.id ?: 12L
        }
        val finalTitle = when {
            note.isNotBlank() -> note.trim()
            trxType == "transfer" -> "Transfer ${fromAcc?.name ?: ""} → ${toAcc?.name ?: ""}"
            else -> uiState.categories.firstOrNull { it.id == finalCatId }?.name ?: "Transaksi"
        }
        scope.launch {
            val err = onSave(
                editTrx?.id,
                trxType,
                amt,
                finalTitle,
                finalCatId,
                fromAccId,
                if (trxType == "transfer") toAccId else null,
                selectedDate,
                selectedMemberId
            )
            if (err != null) {
                onToast(err, "err")
            } else {
                onToast(if (editTrx != null) "Transaksi diperbarui" else "Transaksi disimpan", "ok")
                if (keepOpen && editTrx == null) {
                    expr = ""
                    note = ""
                } else {
                    onClose()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CuciMoneyColors.BgObsidian)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header + 3-Tab Segmented Control
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (editTrx != null) "Edit Transaksi" else "Catat Transaksi",
                        color = CuciMoneyColors.InkOnDark,
                        fontFamily = CuciMoneyTypography.Family,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    CuciHeaderIconButton(onClick = onClose, size = 40.dp) {
                        Icon(Icons.Outlined.Close, "Tutup dialog", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val segFontSize = if (maxWidth < 330.dp) 11.sp else 12.sp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CuciMoneyColors.SurfaceDark)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(16.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            "expense" to "Pengeluaran",
                            "income" to "Pemasukan",
                            "transfer" to "Transfer"
                        ).forEach { (id, lbl) ->
                            val sel = trxType == id
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (sel) CuciMoneyColors.AccentLime else Color.Transparent)
                                    .clickable {
                                        trxType = id
                                        if (id != "transfer") {
                                            val first = uiState.categories.firstOrNull { it.type == id || it.type == "both" }
                                            if (first != null && uiState.categories.filter { it.type == id || it.type == "both" }.none { it.id == selectedCatId }) {
                                                selectedCatId = first.id
                                            }
                                        }
                                    }
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) CuciMoneyColors.InkOnLight else CuciMoneyColors.InkMutedDark,
                                    fontFamily = CuciMoneyTypography.Family,
                                    fontSize = segFontSize,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Middle scrollable area: Category grid (responsive 4/3 cols) OR Transfer Pair
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(middleScrollState)
                    .padding(horizontal = 16.dp)
            ) {
                if (trxType == "transfer") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Transfer Antar Akun",
                        color = CuciMoneyColors.InkMutedDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TransferAccountCard(
                            modifier = Modifier.weight(1f),
                            label = "Dari Akun",
                            acc = fromAcc,
                            balanceColor = CuciMoneyColors.AccentLime,
                            onClick = { showWalletFor = "from" }
                        )
                        CuciHeaderIconButton(
                            onClick = {
                                val tmp = fromAccId
                                fromAccId = toAccId
                                toAccId = tmp
                            },
                            size = 44.dp
                        ) {
                            Icon(Icons.Outlined.SwapHoriz, "Tukar akun asal dan tujuan", tint = CuciMoneyColors.AccentSky, modifier = Modifier.size(18.dp))
                        }
                        TransferAccountCard(
                            modifier = Modifier.weight(1f),
                            label = "Ke Akun",
                            acc = toAcc,
                            balanceColor = CuciMoneyColors.AccentSky,
                            onClick = { showWalletFor = "to" }
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                } else {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        val cols = if (maxWidth < 310.dp) 3 else 4
                        val totalItems = filteredCats.size + 1 // +1 for "Tambah" tile
                        val rowsCount = (totalItems + cols - 1) / cols
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (r in 0 until rowsCount) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (c in 0 until cols) {
                                        val idx = r * cols + c
                                        if (idx < filteredCats.size) {
                                            val cat = filteredCats[idx]
                                            val isSel = cat.id == selectedCatId
                                            val activeBg = if (trxType == "income") {
                                                CuciMoneyColors.SemanticInDark.copy(alpha = 0.14f)
                                            } else {
                                                CuciMoneyColors.SemanticOutDark.copy(alpha = 0.14f)
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 62.dp)
                                                    .clip(RoundedCornerShape(13.dp))
                                                    .background(if (isSel) activeBg else CuciMoneyColors.SurfaceDark)
                                                    .border(
                                                        1.2.dp,
                                                        if (isSel) modeColor else CuciMoneyColors.BorderDark,
                                                        RoundedCornerShape(13.dp)
                                                    )
                                                    .clickable { selectedCatId = cat.id }
                                                    .padding(vertical = 7.dp, horizontal = 4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = CuciMoneyHelpers.categoryIconVector(cat.emoji),
                                                    contentDescription = cat.name,
                                                    tint = if (isSel) modeColor else CuciMoneyColors.InkMutedDark,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.height(3.dp))
                                                Text(
                                                    text = cat.name,
                                                    color = if (isSel) CuciMoneyColors.InkOnDark else CuciMoneyColors.InkMutedDark,
                                                    fontFamily = CuciMoneyTypography.Family,
                                                    fontSize = 10.5.sp,
                                                    lineHeight = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        } else if (idx == filteredCats.size) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 62.dp)
                                                    .clip(RoundedCornerShape(13.dp))
                                                    .background(CuciMoneyColors.SurfaceDark)
                                                    .border(1.dp, CuciMoneyColors.AccentLime.copy(alpha = 0.55f), RoundedCornerShape(13.dp))
                                                    .clickable { showNewCatModal = true }
                                                    .padding(vertical = 7.dp, horizontal = 4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Add,
                                                    contentDescription = "Tambah kategori",
                                                    tint = CuciMoneyColors.AccentLime,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.height(3.dp))
                                                Text(
                                                    text = "Tambah",
                                                    color = CuciMoneyColors.AccentLime,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // Bottom Calculator Panel (in-place expression & amount updates, zero scroll reset)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(CuciMoneyColors.SurfaceDark)
                    .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Note input
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.BgObsidian)
                        .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = note,
                        onValueChange = { note = it },
                        singleLine = true,
                        textStyle = TextStyle(color = CuciMoneyColors.InkOnDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (note.isEmpty()) {
                                Text(
                                    text = if (trxType == "transfer") "Catatan transfer (opsional)" else "${selectedCat?.name ?: "Catatan"} (opsional)",
                                    color = CuciMoneyColors.InkMutedDark,
                                    fontSize = 13.5.sp
                                )
                            }
                            inner()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Wallet pill + In-Place Expression & Evaluated Amount
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.BgObsidian)
                        .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CuciMoneyColors.SurfaceDark2)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(10.dp))
                            .clickable { showWalletFor = "from" }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = CuciMoneyHelpers.accountIconVector(fromAcc),
                            contentDescription = null,
                            tint = CuciMoneyColors.AccentLime,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (trxType == "transfer") {
                                "${fromAcc?.name ?: "-"} → ${toAcc?.name ?: "-"}"
                            } else {
                                fromAcc?.name ?: "Dompet"
                            },
                            color = CuciMoneyColors.InkOnDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (expr.any { it in listOf('+', '−', '×', '÷') }) {
                            Text(
                                text = expr,
                                color = CuciMoneyColors.InkMutedDark,
                                style = CuciMoneyTypography.TabularStyle,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = CuciMoneyHelpers.formatRp(computedAmount, true),
                            color = modeColor,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Meta Chip Row: Member, Date, Save+Next, Save
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CuciMoneyColors.BgObsidian)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(12.dp))
                            .clickable { showMemberPicker = true }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = CuciMoneyHelpers.memberIconVector(member?.emoji),
                            contentDescription = null,
                            tint = CuciMoneyColors.AccentLime,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = member?.name ?: "Saya",
                            color = CuciMoneyColors.InkOnDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CuciMoneyColors.BgObsidian)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(12.dp))
                            .clickable { showDatePicker = true }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Outlined.CalendarToday, null, tint = CuciMoneyColors.AccentLime, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = CuciMoneyHelpers.formatDayMonthShort(selectedDate),
                            color = CuciMoneyColors.InkOnDark,
                            style = CuciMoneyTypography.TabularStyle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    if (editTrx == null) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CuciMoneyColors.PrimaryDim)
                                .border(1.dp, CuciMoneyColors.AccentLime, RoundedCornerShape(12.dp))
                                .clickable { submit(keepOpen = true) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Add, "Simpan dan lanjut catat", tint = CuciMoneyColors.AccentLime, modifier = Modifier.size(18.dp))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CuciMoneyColors.AccentLime)
                            .clickable { submit(keepOpen = false) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Check, "Simpan transaksi", tint = CuciMoneyColors.InkOnLight, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 4x4 Calculator Keypad
                val rows = listOf(
                    listOf("7", "8", "9", "÷"),
                    listOf("4", "5", "6", "×"),
                    listOf("1", "2", "3", "−"),
                    listOf("000", "0", "⌫", "+")
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEach { r ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            r.forEach { key ->
                                val isOp = key in listOf("÷", "×", "−", "+")
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isOp) CuciMoneyColors.PrimaryDim else CuciMoneyColors.BgObsidian)
                                        .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(12.dp))
                                        .clickable {
                                            when (key) {
                                                "⌫" -> if (expr.isNotEmpty()) expr = expr.dropLast(1)
                                                "÷", "×", "−", "+" -> {
                                                    if (expr.isNotEmpty() && expr.last() !in listOf('÷', '×', '−', '+')) {
                                                        expr += key
                                                    } else if (expr.isNotEmpty()) {
                                                        expr = expr.dropLast(1) + key
                                                    }
                                                }
                                                "000" -> if (expr.isNotEmpty() && expr.last().isDigit()) expr += "000"
                                                else -> if (expr.length < 24) expr += key
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (key == "⌫") {
                                        Icon(Icons.AutoMirrored.Outlined.Backspace, "Hapus digit", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                                    } else {
                                        Text(
                                            text = key,
                                            color = if (isOp) CuciMoneyColors.AccentLime else CuciMoneyColors.InkOnDark,
                                            style = CuciMoneyTypography.TabularStyle,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showWalletFor != null) {
            WalletPickerModal(
                accounts = bookAccounts,
                selectedId = if (showWalletFor == "to") toAccId else fromAccId,
                onSelect = { accId ->
                    if (showWalletFor == "to") toAccId = accId else fromAccId = accId
                    showWalletFor = null
                },
                onClose = { showWalletFor = null }
            )
        }

        if (showDatePicker) {
            CuciDatePickerDialog(
                initialDate = selectedDate,
                onSelect = { selectedDate = it; showDatePicker = false },
                onClose = { showDatePicker = false }
            )
        }

        if (showMemberPicker) {
            MemberModal(
                members = uiState.members,
                selectedMemberId = selectedMemberId,
                managerMode = false,
                onSelect = { selectedMemberId = it; showMemberPicker = false },
                onAddClick = { showMemberPicker = false; showNewMemberModal = true },
                onEditClick = {},
                onMove = { _, _ -> },
                onDelete = {},
                onClose = { showMemberPicker = false }
            )
        }

        if (showNewCatModal) {
            val catType = if (trxType == "income") "income" else "expense"
            CategoryCreateEditModal(
                existing = null,
                defaultType = catType,
                onSave = { name, emoji ->
                    scope.launch {
                        val newId = onSaveCategory(null, name, emoji, catType)
                        if (newId != null) selectedCatId = newId
                        showNewCatModal = false
                    }
                },
                onDelete = null,
                onClose = { showNewCatModal = false }
            )
        }

        if (showNewMemberModal) {
            MemberCreateEditModal(
                existing = null,
                onSave = { name, emoji ->
                    scope.launch {
                        onSaveMember(null, name, emoji)
                        showNewMemberModal = false
                    }
                },
                onDelete = null,
                onClose = { showNewMemberModal = false }
            )
        }
    }
}

@Composable
private fun TransferAccountCard(
    modifier: Modifier,
    label: String,
    acc: CuciAccountEntity?,
    balanceColor: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(CuciMoneyColors.SurfaceDark)
            .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(12.dp)
    ) {
        Text(label, color = CuciMoneyColors.InkMutedDark, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = acc?.name ?: "Pilih Akun",
            color = CuciMoneyColors.InkOnDark,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = CuciMoneyHelpers.formatRp(acc?.balance ?: 0L, true),
            color = balanceColor,
            style = CuciMoneyTypography.TabularStyle,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun CuciDatePickerDialog(
    initialDate: String,
    onSelect: (String) -> Unit,
    onClose: () -> Unit
) {
    val initDate = remember(initialDate) {
        runCatching { LocalDate.parse(initialDate) }.getOrNull() ?: LocalDate.now()
    }
    RemDatePickerDialog(
        initialDate = initDate,
        title = "Pilih Tanggal",
        onDismiss = onClose,
        onConfirm = { picked -> onSelect(picked.toString()) }
    )
}

@Composable
internal fun WalletPickerModal(
    accounts: List<CuciAccountEntity>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
    onClose: () -> Unit
) {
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
                .heightIn(max = 460.dp)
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
                Text("PILIH AKUN", color = CuciMoneyColors.InkMutedDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                CuciHeaderIconButton(onClick = onClose, size = 36.dp) {
                    Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(accounts, key = { it.id }) { acc ->
                    val sel = acc.id == selectedId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) CuciMoneyColors.PrimaryDim else CuciMoneyColors.BgObsidian)
                            .border(1.dp, if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                            .clickable { onSelect(acc.id) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = CuciMoneyHelpers.accountIconVector(acc),
                            contentDescription = acc.name,
                            tint = if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkMutedDark,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(acc.name, color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(CuciMoneyHelpers.accountTypeLabel(acc.type), color = CuciMoneyColors.InkMutedDark, fontSize = 11.sp)
                        }
                        Text(
                            CuciMoneyHelpers.formatRp(acc.balance, true),
                            color = CuciMoneyColors.AccentLime,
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

@Composable
internal fun CategoryModal(
    categories: List<CuciCategoryEntity>,
    transactions: List<CuciTransactionEntity>,
    managerMode: Boolean,
    onSelect: (CuciCategoryEntity) -> Unit,
    onAddClick: (type: String) -> Unit,
    onEditClick: (CuciCategoryEntity) -> Unit,
    onMove: (id: Long, delta: Int, filterType: String) -> Unit,
    onDelete: (CuciCategoryEntity) -> Unit,
    onClose: () -> Unit
) {
    var filterType by remember { mutableStateOf("expense") }
    val filtered = remember(categories, filterType) {
        categories.filter { it.type == filterType || it.type == "both" }.sortedBy { it.sortOrder }
    }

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
                .heightIn(max = 580.dp)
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
                    text = if (managerMode) "Kelola Kategori" else "Pilih Kategori",
                    color = CuciMoneyColors.InkOnDark,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CuciMoneyColors.AccentLime)
                            .clickable { onAddClick(filterType) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+ Tambah", color = CuciMoneyColors.InkOnLight, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    CuciHeaderIconButton(onClick = onClose, size = 38.dp) {
                        Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.BgObsidian)
                    .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("expense" to "Pengeluaran", "income" to "Pemasukan").forEach { (id, lbl) ->
                    val sel = filterType == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) CuciMoneyColors.AccentLime else Color.Transparent)
                            .clickable { filterType = id }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            lbl,
                            color = if (sel) CuciMoneyColors.InkOnLight else CuciMoneyColors.InkMutedDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { cat ->
                    val usedCount = transactions.count { it.categoryId == cat.id }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CuciMoneyColors.BgObsidian)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                            .clickable { if (managerMode) onEditClick(cat) else onSelect(cat) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CuciMoneyColors.SurfaceDark2),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = CuciMoneyHelpers.categoryIconVector(cat.emoji),
                                contentDescription = cat.name,
                                tint = CuciMoneyColors.AccentLime,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cat.name, color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("$usedCount transaksi", color = CuciMoneyColors.InkMutedDark, fontSize = 11.5.sp)
                        }
                        if (managerMode) {
                            Box(
                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).clickable { onMove(cat.id, -1, filterType) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.ArrowUpward, "Naikkan", tint = CuciMoneyColors.InkMutedDark, modifier = Modifier.size(18.dp))
                            }
                            Box(
                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).clickable { onMove(cat.id, 1, filterType) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.ArrowDownward, "Turunkan", tint = CuciMoneyColors.InkMutedDark, modifier = Modifier.size(18.dp))
                            }
                            Box(
                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).clickable { onDelete(cat) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, "Hapus", tint = CuciMoneyColors.SemanticOutDark, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryCreateEditModal(
    existing: CuciCategoryEntity?,
    defaultType: String,
    onSave: (name: String, emoji: String) -> Unit,
    onDelete: (() -> Unit)?,
    onClose: () -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var selectedIconKey by remember(existing) {
        mutableStateOf(CuciMoneyHelpers.normalizeCategoryIconKey(existing?.emoji))
    }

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
                .heightIn(max = 560.dp)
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
                    text = if (existing == null) "Kategori Baru" else "Edit Kategori",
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
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.PrimaryDim)
                        .border(1.dp, CuciMoneyColors.AccentLime, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CuciMoneyHelpers.categoryIconVector(selectedIconKey),
                        contentDescription = null,
                        tint = CuciMoneyColors.AccentLime,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.BgObsidian)
                        .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        textStyle = TextStyle(color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (name.isEmpty()) Text("Nama kategori...", color = CuciMoneyColors.InkMutedDark, fontSize = 14.sp)
                            inner()
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CuciMoneyHelpers.CAT_ICON_GROUPS.forEach { grp ->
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
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            grp.icons.forEach { ic ->
                                val sel = selectedIconKey == ic.key
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) CuciMoneyColors.PrimaryDim else CuciMoneyColors.BgObsidian)
                                        .border(1.5.dp, if (sel) CuciMoneyColors.AccentLime else Color.Transparent, RoundedCornerShape(10.dp))
                                        .clickable { selectedIconKey = ic.key },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ic.icon,
                                        contentDescription = ic.label,
                                        tint = if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkOnDark,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.AccentLime)
                    .clickable { if (name.isNotBlank()) onSave(name.trim(), selectedIconKey) }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Kategori", color = CuciMoneyColors.InkOnLight, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
internal fun MemberModal(
    members: List<CuciMemberEntity>,
    selectedMemberId: String,
    managerMode: Boolean,
    onSelect: (String) -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (CuciMemberEntity) -> Unit,
    onMove: (id: String, delta: Int) -> Unit,
    onDelete: (CuciMemberEntity) -> Unit,
    onClose: () -> Unit
) {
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
                .heightIn(max = 500.dp)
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
                    text = if (managerMode) "Kelola Anggota" else "Pilih Anggota",
                    color = CuciMoneyColors.InkOnDark,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CuciMoneyColors.AccentLime)
                            .clickable { onAddClick() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+ Tambah", color = CuciMoneyColors.InkOnLight, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    CuciHeaderIconButton(onClick = onClose, size = 38.dp) {
                        Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(members.sortedBy { it.sortOrder }, key = { it.id }) { m ->
                    val sel = !managerMode && m.id == selectedMemberId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) CuciMoneyColors.PrimaryDim else CuciMoneyColors.BgObsidian)
                            .border(1.dp, if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.BorderDark, RoundedCornerShape(14.dp))
                            .clickable { if (managerMode) onEditClick(m) else onSelect(m.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CuciMoneyColors.SurfaceDark2),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = CuciMoneyHelpers.memberIconVector(m.emoji),
                                contentDescription = m.name,
                                tint = if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkMutedDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(m.name, color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (managerMode) {
                            Box(
                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).clickable { onMove(m.id, -1) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.ArrowUpward, "Naikkan", tint = CuciMoneyColors.InkMutedDark, modifier = Modifier.size(18.dp))
                            }
                            Box(
                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).clickable { onMove(m.id, 1) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.ArrowDownward, "Turunkan", tint = CuciMoneyColors.InkMutedDark, modifier = Modifier.size(18.dp))
                            }
                            if (m.id != "m1") {
                                Box(
                                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).clickable { onDelete(m) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, "Hapus", tint = CuciMoneyColors.SemanticOutDark, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MemberCreateEditModal(
    existing: CuciMemberEntity?,
    onSave: (name: String, emoji: String) -> Unit,
    onDelete: (() -> Unit)?,
    onClose: () -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var selectedIconKey by remember(existing) {
        mutableStateOf(CuciMoneyHelpers.normalizeMemberIconKey(existing?.emoji))
    }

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
                .heightIn(max = 520.dp)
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
                    text = if (existing == null) "Anggota Baru" else "Edit Anggota",
                    color = CuciMoneyColors.InkOnDark,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (existing != null && existing.id != "m1" && onDelete != null) {
                        CuciHeaderIconButton(onClick = onDelete, size = 36.dp) {
                            Icon(Icons.Outlined.DeleteOutline, "Hapus", tint = CuciMoneyColors.SemanticOutDark, modifier = Modifier.size(18.dp))
                        }
                    }
                    CuciHeaderIconButton(onClick = onClose, size = 36.dp) {
                        Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.PrimaryDim)
                        .border(1.dp, CuciMoneyColors.AccentLime, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CuciMoneyHelpers.memberIconVector(selectedIconKey),
                        contentDescription = null,
                        tint = CuciMoneyColors.AccentLime,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.BgObsidian)
                        .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        textStyle = TextStyle(color = CuciMoneyColors.InkOnDark, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (name.isEmpty()) Text("Nama anggota...", color = CuciMoneyColors.InkMutedDark, fontSize = 14.sp)
                            inner()
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CuciMoneyHelpers.MEMBER_ICON_GROUPS.forEach { grp ->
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
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            grp.icons.forEach { ic ->
                                val sel = selectedIconKey == ic.key
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) CuciMoneyColors.PrimaryDim else CuciMoneyColors.BgObsidian)
                                        .border(1.5.dp, if (sel) CuciMoneyColors.AccentLime else Color.Transparent, RoundedCornerShape(10.dp))
                                        .clickable { selectedIconKey = ic.key },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ic.icon,
                                        contentDescription = ic.label,
                                        tint = if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkOnDark,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.AccentLime)
                    .clickable { if (name.isNotBlank()) onSave(name.trim(), selectedIconKey) }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Simpan Anggota", color = CuciMoneyColors.InkOnLight, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
