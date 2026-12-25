package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciCategoryEntity
import com.ecosystemku.assistant.data.local.CuciMemberEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.CuciWishlistEntity
import com.ecosystemku.assistant.ui.apps.SafFileIo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class CuciMoneyHostState(nowYear: Int, nowMonth: Int) {
    var activeTab by mutableStateOf(CuciTab.BUKU)
    var viewMonth by mutableIntStateOf(nowMonth)
    var viewYear by mutableIntStateOf(nowYear)

    var analysisPeriod by mutableStateOf(CuciAnalysisPeriod.MONTH)
    var analysisTab by mutableStateOf(CuciAnalysisTab.ALL)
    var anaMonth by mutableIntStateOf(nowMonth)
    var anaYear by mutableIntStateOf(nowYear)

    var showBookSheet by mutableStateOf(false)
    var showCreateBookPrompt by mutableStateOf(false)
    var showSearchModal by mutableStateOf(false)
    var showAllTrxSheet by mutableStateOf(false)

    var showAddEditTrx by mutableStateOf(false)
    var defaultTrxType by mutableStateOf("expense")
    var editingTrx by mutableStateOf<CuciTransactionEntity?>(null)
    var detailTrx by mutableStateOf<CuciTransactionEntity?>(null)

    var detailAccount by mutableStateOf<CuciAccountEntity?>(null)
    var showAddEditAccount by mutableStateOf(false)
    var editingAccount by mutableStateOf<CuciAccountEntity?>(null)
    var pendingNewAccStyle by mutableStateOf<Pair<String, String>?>(null)

    var catDetailPair by mutableStateOf<Pair<Long, String>?>(null)
    var budgetDetailMonthYear by mutableStateOf<Pair<Int, Int>?>(null)
    var setupBudgetMonthYear by mutableStateOf<Pair<Int, Int>?>(null)

    var showCategoryManager by mutableStateOf(false)
    var editingCategory by mutableStateOf<CuciCategoryEntity?>(null)
    var creatingCatType by mutableStateOf<String?>(null)

    var showMemberManager by mutableStateOf(false)
    var editingMember by mutableStateOf<CuciMemberEntity?>(null)
    var creatingMember by mutableStateOf(false)

    var detailWishlistId by mutableStateOf<String?>(null)
    var editingWishlist by mutableStateOf<CuciWishlistEntity?>(null)
    var creatingWishlist by mutableStateOf(false)
    var depositWishlistId by mutableStateOf<String?>(null)
    var withdrawWishlistState by mutableStateOf<Pair<String, Boolean>?>(null)

    var confirmState by mutableStateOf<CuciConfirmState?>(null)
    var toastState by mutableStateOf<Pair<String, String>?>(null)
}

private data class CuciConfirmState(
    val title: String,
    val message: String,
    val confirmLabel: String = "Ya, Lanjutkan",
    val isDanger: Boolean = false,
    val onConfirm: () -> Unit
)

@Composable
fun CuciMoneyScreen(
    uiState: CuciMoneyUiState,
    actions: CuciMoneyActions,
    onBack: () -> Unit,
    onOpenStressTest: (com.ecosystemku.assistant.ui.components.StressPreviewMode, com.ecosystemku.assistant.domain.stresstest.StressTestScenario) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (nowYear, nowMonth) = CuciMoneyHelpers.currentYearMonth()

    val st = remember { CuciMoneyHostState(nowYear, nowMonth) }

    fun showToast(msg: String, type: String = "ok") {
        st.toastState = msg to type
    }

    LaunchedEffect(st.toastState) {
        if (st.toastState != null) {
            delay(2600)
            st.toastState = null
        }
    }

    LaunchedEffect(uiState.accounts, st.pendingNewAccStyle) {
        val pending = st.pendingNewAccStyle ?: return@LaunchedEffect
        val matched = uiState.accounts.lastOrNull { it.name.equals(pending.first, ignoreCase = true) }
        if (matched != null) {
            actions.onSetAccountCardStyle(matched.id, pending.second)
            st.pendingNewAccStyle = null
        }
    }

    // Pending export payloads for SAF writers
    var pendingCsvContent by remember { mutableStateOf<String?>(null) }
    var pendingJsonContent by remember { mutableStateOf<String?>(null) }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val content = pendingCsvContent
        pendingCsvContent = null
        if (uri != null && content != null) {
            scope.launch {
                SafFileIo.writeUtf8(context, uri, content)
                    .onSuccess {
                        showToast("CSV berhasil diekspor", "ok")
                    }.onFailure {
                        showToast("Gagal menulis CSV: ${it.message}", "err")
                    }
            }
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val content = pendingJsonContent
        pendingJsonContent = null
        if (uri != null && content != null) {
            scope.launch {
                SafFileIo.writeUtf8(context, uri, content)
                    .onSuccess {
                        showToast("Backup JSON tersimpan", "ok")
                    }.onFailure {
                        showToast("Gagal menyimpan backup: ${it.message}", "err")
                    }
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = SafFileIo.readUtf8(context, uri).getOrNull()
                if (raw.isNullOrBlank()) {
                    showToast("File backup kosong atau tidak valid", "err")
                } else {
                    st.confirmState = CuciConfirmState(
                        title = "Restore Data?",
                        message = "Semua data CuciMoney+ saat ini akan digantikan oleh file backup ini.",
                        confirmLabel = "Restore",
                        isDanger = true
                    ) {
                        scope.launch {
                            actions.onImportBackupJson(raw)
                                .onSuccess { count -> showToast("Restore berhasil ($count transaksi)", "ok") }
                                .onFailure { showToast("Format backup tidak valid", "err") }
                        }
                    }
                }
            }
        }
    }

    // Handle back navigation through nested modals, sub-tabs, and finally back to Apps Hub
    BackHandler(enabled = true) {
        when {
            st.confirmState != null -> st.confirmState = null
            st.showCreateBookPrompt -> st.showCreateBookPrompt = false
            st.showAddEditTrx -> { st.showAddEditTrx = false; st.editingTrx = null }
            st.showAddEditAccount -> { st.showAddEditAccount = false; st.editingAccount = null }
            st.detailAccount != null -> st.detailAccount = null
            st.catDetailPair != null -> st.catDetailPair = null
            st.setupBudgetMonthYear != null -> st.setupBudgetMonthYear = null
            st.budgetDetailMonthYear != null -> st.budgetDetailMonthYear = null
            st.creatingCatType != null -> { st.creatingCatType = null; st.editingCategory = null }
            st.editingCategory != null -> st.editingCategory = null
            st.showCategoryManager -> st.showCategoryManager = false
            st.creatingMember -> { st.creatingMember = false; st.editingMember = null }
            st.editingMember != null -> st.editingMember = null
            st.showMemberManager -> st.showMemberManager = false
            st.depositWishlistId != null -> st.depositWishlistId = null
            st.withdrawWishlistState != null -> st.withdrawWishlistState = null
            st.creatingWishlist -> { st.creatingWishlist = false; st.editingWishlist = null }
            st.editingWishlist != null -> st.editingWishlist = null
            st.detailWishlistId != null -> st.detailWishlistId = null
            st.detailTrx != null -> st.detailTrx = null
            st.showSearchModal -> st.showSearchModal = false
            st.showAllTrxSheet -> st.showAllTrxSheet = false
            st.showBookSheet -> st.showBookSheet = false
            st.activeTab == CuciTab.TABUNGAN -> st.activeTab = CuciTab.DOMPET
            st.activeTab != CuciTab.BUKU -> st.activeTab = CuciTab.BUKU
            else -> onBack()
        }
    }

    val resolvedDetailAccount = st.detailAccount?.let { cur -> uiState.accounts.firstOrNull { it.id == cur.id } ?: cur }
    val resolvedDetailWishlist = st.detailWishlistId?.let { id -> uiState.wishlists.firstOrNull { it.id == id } }
    val resolvedDepositWishlist = st.depositWishlistId?.let { id -> uiState.wishlists.firstOrNull { it.id == id } }
    val resolvedWithdrawWishlist = st.withdrawWishlistState?.let { (id, realize) ->
        uiState.wishlists.firstOrNull { it.id == id }?.let { it to realize }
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
            // Subtle Top Return Strip to EcosystemKu Apps Hub
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CuciMoneyColors.BgObsidian)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onBack() }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali ke Apps", tint = CuciMoneyColors.InkMutedDark, modifier = Modifier.size(15.dp))
                    Text("Apps", color = CuciMoneyColors.InkMutedDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("CuciMoney+", color = CuciMoneyColors.AccentLime, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(modifier = Modifier.width(52.dp))
            }

            // Main Content + Anchored White Bottom Nav with Protruding Lime FAB
            Box(modifier = Modifier.weight(1f)) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CuciMoneyMainArea(
                        st = st,
                        uiState = uiState,
                        actions = actions,
                        nowYear = nowYear,
                        nowMonth = nowMonth,
                        onOpenStressTest = onOpenStressTest,
                        onLaunchCsv = { payload, name ->
                            pendingCsvContent = payload
                            csvLauncher.launch(name)
                        },
                        onLaunchJson = { payload, name ->
                            pendingJsonContent = payload
                            backupLauncher.launch(name)
                        },
                        onLaunchImport = { mimes -> restoreLauncher.launch(mimes) },
                        showToast = ::showToast
                    )
                }

                CuciMoneyBottomNavBar(st = st)
            }
        }

        CuciMoneyBookAndAccountOverlays(
            st = st,
            uiState = uiState,
            actions = actions,
            resolvedDetailAccount = resolvedDetailAccount,
            showToast = ::showToast
        )

        CuciMoneyCategoryAndMemberOverlays(
            st = st,
            uiState = uiState,
            actions = actions,
            showToast = ::showToast
        )

        CuciMoneyWishlistAndTrxOverlays(
            st = st,
            uiState = uiState,
            actions = actions,
            resolvedDetailWishlist = resolvedDetailWishlist,
            resolvedDepositWishlist = resolvedDepositWishlist,
            resolvedWithdrawWishlist = resolvedWithdrawWishlist,
            onOpenStressTest = onOpenStressTest,
            showToast = ::showToast
        )

        // Toast Banner
        AnimatedVisibility(
            visible = st.toastState != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 48.dp, start = 24.dp, end = 24.dp)
        ) {
            st.toastState?.let { (msg, type) ->
                val bg = if (type == "err") CuciMoneyColors.SemanticOutDark else CuciMoneyColors.AccentLime
                val fg = if (type == "err") Color.White else CuciMoneyColors.InkOnLight
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(msg, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CuciMoneyMainArea(
    st: CuciMoneyHostState,
    uiState: CuciMoneyUiState,
    actions: CuciMoneyActions,
    nowYear: Int,
    nowMonth: Int,
    onOpenStressTest: (com.ecosystemku.assistant.ui.components.StressPreviewMode, com.ecosystemku.assistant.domain.stresstest.StressTestScenario) -> Unit,
    onLaunchCsv: (String, String) -> Unit,
    onLaunchJson: (String, String) -> Unit,
    onLaunchImport: (Array<String>) -> Unit,
    showToast: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    when (st.activeTab) {
        CuciTab.BUKU -> BukuTabContent(
            uiState = uiState,
            viewMonth = st.viewMonth,
            viewYear = st.viewYear,
            onChangeMonth = { delta ->
                var m = st.viewMonth + delta
                var y = st.viewYear
                if (m < 0) { m = 11; y-- }
                if (m > 11) { m = 0; y++ }
                if (y < nowYear || (y == nowYear && m <= nowMonth)) {
                    st.viewMonth = m
                    st.viewYear = y
                }
            },
            onOpenSearch = { st.showSearchModal = true },
            onOpenBookSheet = { st.showBookSheet = true },
            onToggleVisibility = actions.onToggleVisibility,
            onOpenTransfer = {
                st.editingTrx = null
                st.defaultTrxType = "transfer"
                st.showAddEditTrx = true
            },
            onOpenTabungan = { st.activeTab = CuciTab.TABUNGAN },
            onOpenLainnya = { st.activeTab = CuciTab.LAINNYA },
            onOpenAddAccount = {
                st.editingAccount = null
                st.showAddEditAccount = true
            },
            onOpenAccountDetail = { st.detailAccount = it },
            onOpenAllTransactions = { st.showAllTrxSheet = true },
            onOpenBudgetDetail = { m, y -> st.budgetDetailMonthYear = m to y },
            onOpenSetupBudget = { m, y -> st.setupBudgetMonthYear = m to y },
            onOpenTrxDetail = { st.detailTrx = it },
            onOpenRecordTrx = {
                st.editingTrx = null
                st.defaultTrxType = "expense"
                st.showAddEditTrx = true
            },
            onRetryLoad = actions.onRetryLoad,
            onLoadBookDateRange = actions.onLoadBookDateRange
        )

        CuciTab.DOMPET -> DompetTabContent(
            uiState = uiState,
            onBack = { st.activeTab = CuciTab.BUKU },
            onToggleVisibility = actions.onToggleVisibility,
            onOpenAccountDetail = { st.detailAccount = it },
            onOpenAddAccount = {
                st.editingAccount = null
                st.showAddEditAccount = true
            },
            onOpenTabungan = { st.activeTab = CuciTab.TABUNGAN },
            onRetryLoad = actions.onRetryLoad
        )

        CuciTab.ANALISIS -> AnalisisTabContent(
            uiState = uiState,
            period = st.analysisPeriod,
            activeTab = st.analysisTab,
            viewMonth = st.anaMonth,
            viewYear = st.anaYear,
            onBack = { st.activeTab = CuciTab.BUKU },
            onSelectPeriod = { st.analysisPeriod = it },
            onSelectTab = { st.analysisTab = it },
            onChangePeriodOffset = { delta ->
                when (st.analysisPeriod) {
                    CuciAnalysisPeriod.MONTH -> {
                        var m = st.anaMonth + delta
                        var y = st.anaYear
                        if (m < 0) { m = 11; y-- }
                        if (m > 11) { m = 0; y++ }
                        if (y < nowYear || (y == nowYear && m <= nowMonth)) {
                            st.anaMonth = m
                            st.anaYear = y
                        }
                    }
                    CuciAnalysisPeriod.YEAR -> {
                        val y = st.anaYear + delta
                        if (y <= nowYear) st.anaYear = y
                    }
                    CuciAnalysisPeriod.ALL -> Unit
                }
            },
            onToggleVisibility = actions.onToggleVisibility,
            onOpenCatDetail = { cid, dir -> st.catDetailPair = cid to dir },
            onOpenBudgetDetail = { m, y -> st.budgetDetailMonthYear = m to y },
            onOpenSetupBudget = { m, y -> st.setupBudgetMonthYear = m to y },
            onRetryLoad = actions.onRetryLoad,
            onLoadBookDateRange = actions.onLoadBookDateRange,
            onLoadAllBookTransactions = actions.onLoadAllBookTransactions
        )

        CuciTab.TABUNGAN -> TabunganViewContent(
            uiState = uiState,
            onBack = { st.activeTab = CuciTab.DOMPET },
            onToggleVisibility = actions.onToggleVisibility,
            onOpenNewWishlist = {
                st.editingWishlist = null
                st.creatingWishlist = true
            },
            onOpenDetail = { st.detailWishlistId = it.id },
            onOpenDeposit = { st.depositWishlistId = it.id },
            onOpenWithdraw = { w, realize -> st.withdrawWishlistState = w.id to realize },
            onOpenEditWishlist = {
                st.editingWishlist = it
                st.creatingWishlist = true
            },
            onOpenStressTest = { target ->
                onOpenStressTest(
                    com.ecosystemku.assistant.ui.components.StressPreviewMode.WISHLIST,
                    com.ecosystemku.assistant.domain.stresstest.StressTestScenario(
                        title = "Beli ${target.title}",
                        bookNameOrId = uiState.currentBookId.toString(),
                        excludeWishlistTitleOrId = target.id,
                        oneTimeSpendRupiah = (target.price - target.saved).coerceAtLeast(0L)
                    )
                )
            },
            onRetryLoad = actions.onRetryLoad
        )

        CuciTab.LAINNYA -> LainnyaTabContent(
            uiState = uiState,
            onBack = { st.activeTab = CuciTab.BUKU },
            onOpenBooks = { st.showBookSheet = true },
            onOpenAccounts = { st.activeTab = CuciTab.DOMPET },
            onOpenAllTransactions = { st.showAllTrxSheet = true },
            onOpenSearch = { st.showSearchModal = true },
            onOpenBudget = {
                st.analysisTab = CuciAnalysisTab.BUDGET
                st.activeTab = CuciTab.ANALISIS
            },
            onOpenTabungan = { st.activeTab = CuciTab.TABUNGAN },
            onOpenCategories = { st.showCategoryManager = true },
            onOpenMembers = { st.showMemberManager = true },
            onExportCsv = {
                scope.launch {
                    val csv = actions.onExportCsv()
                    onLaunchCsv(csv, "cucimoney_transaksi_${CuciMoneyHelpers.todayDateStr()}.csv")
                }
            },
            onBackupJson = {
                scope.launch {
                    val json = actions.onExportBackupJson()
                    onLaunchJson(json, "cucimoney_backup_${CuciMoneyHelpers.todayDateStr()}.json")
                }
            },
            onRestoreJson = {
                onLaunchImport(arrayOf("application/json", "*/*"))
            },
            onResetData = {
                st.confirmState = CuciConfirmState(
                    title = "Reset Semua Data?",
                    message = "Semua buku, akun, transaksi, budget, dan tabungan akan dikembalikan ke data awal.",
                    confirmLabel = "Reset Data",
                    isDanger = true
                ) {
                    scope.launch {
                        actions.onResetAllData()
                        showToast("Data berhasil direset", "ok")
                    }
                }
            },
            onLoadBookTransactionCount = actions.onLoadBookTransactionCount
        )
    }
}

@Composable
private fun BoxScope.CuciMoneyBottomNavBar(
    st: CuciMoneyHostState
) {
    // White Bottom Navigation Bar + Centered Protruding Lime FAB
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CuciMoneyColors.SheetLight)
                .border(1.dp, CuciMoneyColors.BorderLight)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavItem(
                icon = Icons.Outlined.MenuBook,
                label = "Buku",
                selected = st.activeTab == CuciTab.BUKU,
                modifier = Modifier.weight(1f)
            ) { st.activeTab = CuciTab.BUKU }

            BottomNavItem(
                icon = Icons.Outlined.AccountBalanceWallet,
                label = "Dompet",
                selected = st.activeTab == CuciTab.DOMPET || st.activeTab == CuciTab.TABUNGAN,
                modifier = Modifier.weight(1f)
            ) { st.activeTab = CuciTab.DOMPET }

            // Center spacer slot for protruding FAB
            Spacer(modifier = Modifier.width(68.dp))

            BottomNavItem(
                icon = Icons.Outlined.BarChart,
                label = "Analisis",
                selected = st.activeTab == CuciTab.ANALISIS,
                modifier = Modifier.weight(1f)
            ) { st.activeTab = CuciTab.ANALISIS }

            BottomNavItem(
                icon = Icons.Outlined.GridView,
                label = "Lainnya",
                selected = st.activeTab == CuciTab.LAINNYA,
                modifier = Modifier.weight(1f)
            ) { st.activeTab = CuciTab.LAINNYA }
        }

        // Protruding Centered Lime FAB (+)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-18).dp)
                .size(56.dp)
                .shadow(elevation = 10.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(CuciMoneyColors.AccentLime)
                .border(4.dp, CuciMoneyColors.SheetLight, CircleShape)
                .clickable {
                    st.editingTrx = null
                    st.defaultTrxType = "expense"
                    st.showAddEditTrx = true
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = "Catat transaksi baru",
                tint = CuciMoneyColors.InkOnLight,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
private fun CuciMoneyBookAndAccountOverlays(
    st: CuciMoneyHostState,
    uiState: CuciMoneyUiState,
    actions: CuciMoneyActions,
    resolvedDetailAccount: CuciAccountEntity?,
    showToast: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    if (st.showBookSheet) {
        BookSelectorSheet(
            uiState = uiState,
            onClose = { st.showBookSheet = false },
            onSelect = { id ->
                actions.onSelectBook(id)
                st.showBookSheet = false
            },
            onAddBook = { st.showCreateBookPrompt = true },
            onDeleteBook = { book ->
                st.confirmState = CuciConfirmState(
                    title = "Hapus Buku \"${book.name}\"?",
                    message = "Semua transaksi dan budget di buku ini akan dihapus dan saldo akun disesuaikan.",
                    confirmLabel = "Hapus Buku",
                    isDanger = true
                ) {
                    scope.launch {
                        val err = actions.onDeleteBook(book.id)
                        if (err != null) showToast(err, "err")
                        else showToast("Buku dihapus", "ok")
                    }
                }
            }
        )
    }

    if (st.showCreateBookPrompt) {
        CuciPromptDialog(
            title = "Buku Baru",
            placeholder = "Nama buku (misal: Liburan)",
            onClose = { st.showCreateBookPrompt = false },
            onConfirm = { name ->
                scope.launch {
                    val ok = actions.onCreateBook(name)
                    if (ok) {
                        showToast("Buku \"$name\" dibuat", "ok")
                        st.showCreateBookPrompt = false
                    } else {
                        showToast("Nama buku tidak boleh kosong", "err")
                    }
                }
            }
        )
    }

    if (st.showSearchModal) {
        SearchTransactionsModal(
            uiState = uiState,
            onClose = { st.showSearchModal = false },
            onOpenTrxDetail = { st.detailTrx = it },
            onSearchBookTransactions = actions.onSearchBookTransactions
        )
    }

    if (st.showAllTrxSheet) {
        AllTransactionsSheet(
            uiState = uiState,
            onClose = { st.showAllTrxSheet = false },
            onOpenTrxDetail = { st.detailTrx = it },
            onLoadAllBookTransactions = actions.onLoadAllBookTransactions
        )
    }

    if (resolvedDetailAccount != null) {
        AccountDetailModal(
            uiState = uiState,
            account = resolvedDetailAccount,
            initialMonth = st.viewMonth,
            initialYear = st.viewYear,
            onClose = { st.detailAccount = null },
            onEdit = {
                st.editingAccount = resolvedDetailAccount
                st.showAddEditAccount = true
            },
            onSelectCardStyle = { styleId ->
                actions.onSetAccountCardStyle(resolvedDetailAccount.id, styleId)
            },
            onOpenTrxDetail = { st.detailTrx = it },
            onLoadAccountHistoryThroughToday = actions.onLoadAccountHistoryThroughToday,
            onLoadAccountCurveHistoryThroughToday = actions.onLoadAccountCurveHistoryThroughToday
        )
    }

    if (st.showAddEditAccount) {
        val activeBook = CuciMoneyHelpers.activeBook(uiState)
        val bookAccIds = activeBook?.let { CuciMoneyHelpers.parseAccountIds(it.accountIdsJson).toSet() } ?: emptySet()
        AddEditAccountModal(
            editingAccount = st.editingAccount,
            currentBookAccountIds = bookAccIds,
            cardStyles = uiState.cardStyles,
            onClose = { st.showAddEditAccount = false; st.editingAccount = null },
            onSave = { name, type, icon, bal, notes, useInBook, includeAsset, cardStyleId ->
                scope.launch {
                    val existingId = st.editingAccount?.id
                    val err = actions.onSaveAccount(existingId, name, type, icon, bal, notes, useInBook, includeAsset)
                    if (err != null) {
                        showToast(err, "err")
                    } else {
                        if (existingId != null) {
                            actions.onSetAccountCardStyle(existingId, cardStyleId)
                        } else {
                            st.pendingNewAccStyle = name to cardStyleId
                        }
                        showToast(if (st.editingAccount != null) "Dompet diperbarui" else "Dompet ditambahkan", "ok")
                        st.showAddEditAccount = false
                        st.editingAccount = null
                    }
                }
            },
            onDelete = st.editingAccount?.let { acc ->
                {
                    st.confirmState = CuciConfirmState(
                        title = "Hapus Akun \"${acc.name}\"?",
                        message = "Akun akan dihapus permanen. Transaksi lama tetap ada.",
                        confirmLabel = "Hapus",
                        isDanger = true
                    ) {
                        scope.launch {
                            actions.onDeleteAccount(acc.id)
                            st.showAddEditAccount = false
                            st.editingAccount = null
                            st.detailAccount = null
                            showToast("Akun dihapus", "ok")
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun CuciMoneyCategoryAndMemberOverlays(
    st: CuciMoneyHostState,
    uiState: CuciMoneyUiState,
    actions: CuciMoneyActions,
    showToast: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    st.catDetailPair?.let { (cid, dir) ->
        CategoryTransactionsModal(
            uiState = uiState,
            categoryId = cid,
            direction = dir,
            period = st.analysisPeriod,
            viewMonth = st.anaMonth,
            viewYear = st.anaYear,
            onClose = { st.catDetailPair = null },
            onOpenTrxDetail = { st.detailTrx = it },
            onLoadCategoryTransactions = actions.onLoadCategoryTransactions
        )
    }

    st.budgetDetailMonthYear?.let { (bm, by) ->
        BudgetDetailSheet(
            uiState = uiState,
            month = bm,
            year = by,
            onClose = { st.budgetDetailMonthYear = null },
            onEdit = {
                st.budgetDetailMonthYear = null
                st.setupBudgetMonthYear = bm to by
            },
            onDelete = {
                st.confirmState = CuciConfirmState(
                    title = "Hapus Budget?",
                    message = "Master budget bulan ${CuciMoneyHelpers.MONTH_NAMES[bm]} $by akan dihapus.",
                    confirmLabel = "Hapus",
                    isDanger = true
                ) {
                    scope.launch {
                        actions.onDeleteMasterBudget(bm, by)
                        st.budgetDetailMonthYear = null
                        showToast("Budget dihapus", "ok")
                    }
                }
            },
            onLoadBookDateRange = actions.onLoadBookDateRange
        )
    }

    st.setupBudgetMonthYear?.let { (bm, by) ->
        val bookId = CuciMoneyHelpers.activeBook(uiState)?.id ?: uiState.currentBookId
        val existing = uiState.masterBudgets.firstOrNull { it.bookId == bookId && it.month == bm && it.year == by }
        SetupMasterBudgetModal(
            existing = existing,
            month = bm,
            year = by,
            onClose = { st.setupBudgetMonthYear = null },
            onSave = { limit, start, end, note ->
                scope.launch {
                    val err = actions.onSaveMasterBudget(bm, by, limit, start, end, note)
                    if (err != null) showToast(err, "err")
                    else {
                        showToast("Master budget disimpan", "ok")
                        st.setupBudgetMonthYear = null
                    }
                }
            }
        )
    }

    if (st.showCategoryManager) {
        var categoryUsageCounts by remember { mutableStateOf<Map<Long, Int>?>(null) }
        LaunchedEffect(uiState.mutationVersion) {
            categoryUsageCounts = actions.onLoadGlobalCategoryUsageCounts()
        }
        CategoryModal(
            categories = uiState.categories,
            transactions = uiState.transactions,
            managerMode = true,
            onSelect = {},
            onAddClick = { t ->
                st.editingCategory = null
                st.creatingCatType = t
            },
            onEditClick = { cat ->
                st.editingCategory = cat
                st.creatingCatType = cat.type
            },
            onMove = { id, delta, filterType ->
                scope.launch { actions.onMoveCategory(id, delta, filterType) }
            },
            onDelete = { cat ->
                val counts = categoryUsageCounts
                val used = if (counts != null) counts[cat.id] ?: 0 else uiState.transactions.count { it.categoryId == cat.id }
                st.confirmState = CuciConfirmState(
                    title = "Hapus Kategori \"${cat.name}\"?",
                    message = if (used > 0) "Ada $used transaksi menggunakan kategori ini." else "Kategori akan dihapus.",
                    confirmLabel = "Hapus",
                    isDanger = true
                ) {
                    scope.launch {
                        actions.onDeleteCategory(cat.id)
                        showToast("Kategori dihapus", "ok")
                    }
                }
            },
            onClose = { st.showCategoryManager = false },
            usageCounts = categoryUsageCounts
        )
    }

    st.creatingCatType?.let { cType ->
        CategoryCreateEditModal(
            existing = st.editingCategory,
            defaultType = cType,
            onSave = { name, emoji ->
                scope.launch {
                    actions.onSaveCategory(st.editingCategory?.id, name, emoji, cType)
                    st.creatingCatType = null
                    st.editingCategory = null
                    showToast("Kategori disimpan", "ok")
                }
            },
            onDelete = st.editingCategory?.let { cat ->
                {
                    st.confirmState = CuciConfirmState(
                        title = "Hapus Kategori \"${cat.name}\"?",
                        message = "Kategori akan dihapus dari daftar.",
                        confirmLabel = "Hapus",
                        isDanger = true
                    ) {
                        scope.launch {
                            actions.onDeleteCategory(cat.id)
                            st.creatingCatType = null
                            st.editingCategory = null
                            showToast("Kategori dihapus", "ok")
                        }
                    }
                }
            },
            onClose = { st.creatingCatType = null; st.editingCategory = null }
        )
    }

    if (st.showMemberManager) {
        MemberModal(
            members = uiState.members,
            selectedMemberId = "",
            managerMode = true,
            onSelect = {},
            onAddClick = { st.editingMember = null; st.creatingMember = true },
            onEditClick = { m -> st.editingMember = m; st.creatingMember = true },
            onMove = { id, delta -> scope.launch { actions.onMoveMember(id, delta) } },
            onDelete = { m ->
                st.confirmState = CuciConfirmState(
                    title = "Hapus Anggota \"${m.name}\"?",
                    message = "Anggota akan dihapus dari daftar.",
                    confirmLabel = "Hapus",
                    isDanger = true
                ) {
                    scope.launch {
                        actions.onDeleteMember(m.id)
                        showToast("Anggota dihapus", "ok")
                    }
                }
            },
            onClose = { st.showMemberManager = false }
        )
    }

    if (st.creatingMember) {
        MemberCreateEditModal(
            existing = st.editingMember,
            onSave = { name, emoji ->
                scope.launch {
                    actions.onSaveMember(st.editingMember?.id, name, emoji)
                    st.creatingMember = false
                    st.editingMember = null
                    showToast("Anggota disimpan", "ok")
                }
            },
            onDelete = st.editingMember?.takeIf { it.id != "m1" }?.let { m ->
                {
                    scope.launch {
                        actions.onDeleteMember(m.id)
                        st.creatingMember = false
                        st.editingMember = null
                        showToast("Anggota dihapus", "ok")
                    }
                }
            },
            onClose = { st.creatingMember = false; st.editingMember = null }
        )
    }
}

@Composable
private fun CuciMoneyWishlistAndTrxOverlays(
    st: CuciMoneyHostState,
    uiState: CuciMoneyUiState,
    actions: CuciMoneyActions,
    resolvedDetailWishlist: CuciWishlistEntity?,
    resolvedDepositWishlist: CuciWishlistEntity?,
    resolvedWithdrawWishlist: Pair<CuciWishlistEntity, Boolean>?,
    onOpenStressTest: (com.ecosystemku.assistant.ui.components.StressPreviewMode, com.ecosystemku.assistant.domain.stresstest.StressTestScenario) -> Unit,
    showToast: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    if (resolvedDetailWishlist != null) {
        WishlistDetailSheet(
            item = resolvedDetailWishlist,
            visible = uiState.visibility,
            onClose = { st.detailWishlistId = null },
            onEdit = {
                st.editingWishlist = resolvedDetailWishlist
                st.creatingWishlist = true
            },
            onDeposit = { st.depositWishlistId = resolvedDetailWishlist.id },
            onWithdraw = { realize -> st.withdrawWishlistState = resolvedDetailWishlist.id to realize },
            onStressTest = if (resolvedDetailWishlist.status != "Selesai" && resolvedDetailWishlist.price > 0L) {
                {
                    val target = resolvedDetailWishlist
                    st.detailWishlistId = null
                    onOpenStressTest(
                        com.ecosystemku.assistant.ui.components.StressPreviewMode.WISHLIST,
                        com.ecosystemku.assistant.domain.stresstest.StressTestScenario(
                            title = "Beli ${target.title}",
                            bookNameOrId = uiState.currentBookId.toString(),
                            excludeWishlistTitleOrId = target.id,
                            oneTimeSpendRupiah = (target.price - target.saved).coerceAtLeast(0L)
                        )
                    )
                }
            } else null
        )
    }

    if (st.creatingWishlist) {
        WishlistFormSheet(
            existing = st.editingWishlist,
            onClose = { st.creatingWishlist = false; st.editingWishlist = null },
            onSave = { title, price, priority, image ->
                scope.launch {
                    actions.onSaveWishlist(st.editingWishlist?.id, title, price, priority, image)
                    st.creatingWishlist = false
                    st.editingWishlist = null
                    showToast("Wishlist disimpan", "ok")
                }
            },
            onDelete = st.editingWishlist?.let { w ->
                {
                    scope.launch {
                        val err = actions.onDeleteWishlist(w.id)
                        if (err != null) {
                            showToast(err, "err")
                        } else {
                            st.creatingWishlist = false
                            st.editingWishlist = null
                            st.detailWishlistId = null
                            showToast("Wishlist dihapus", "ok")
                        }
                    }
                }
            }
        )
    }

    if (resolvedDepositWishlist != null) {
        WishlistDepositSheet(
            uiState = uiState,
            item = resolvedDepositWishlist,
            onClose = { st.depositWishlistId = null },
            onDeposit = { accId, amt ->
                scope.launch {
                    val err = actions.onDepositWishlist(resolvedDepositWishlist.id, accId, amt)
                    if (err != null) showToast(err, "err")
                    else {
                        showToast("Setoran tabungan berhasil", "ok")
                        st.depositWishlistId = null
                    }
                }
            }
        )
    }

    if (resolvedWithdrawWishlist != null) {
        val (wItem, defRealize) = resolvedWithdrawWishlist
        WishlistWithdrawSheet(
            uiState = uiState,
            item = wItem,
            realizeDefault = defRealize,
            onClose = { st.withdrawWishlistState = null },
            onConfirm = { accId, realize, markDone ->
                scope.launch {
                    val err = actions.onWithdrawWishlist(wItem.id, accId, realize, markDone)
                    if (err != null) showToast(err, "err")
                    else {
                        showToast(if (realize) "Tabungan dicairkan!" else "Dana dikembalikan ke akun", "ok")
                        st.withdrawWishlistState = null
                    }
                }
            }
        )
    }

    st.detailTrx?.let { trx ->
        TransactionDetailDialog(
            uiState = uiState,
            trx = trx,
            onClose = { st.detailTrx = null },
            onEdit = {
                if (trx.savingsPot != null) {
                    showToast("Transaksi tabungan wishlist hanya bisa dikelola dari menu Tabungan", "err")
                } else {
                    st.detailTrx = null
                    st.editingTrx = trx
                    st.showAddEditTrx = true
                }
            },
            onDelete = {
                if (trx.savingsPot != null) {
                    showToast("Transaksi tabungan wishlist tidak dapat dihapus langsung", "err")
                } else {
                    st.confirmState = CuciConfirmState(
                        title = "Hapus Transaksi?",
                        message = "Saldo akun akan disesuaikan otomatis.",
                        confirmLabel = "Hapus",
                        isDanger = true
                    ) {
                        scope.launch {
                            val err = actions.onDeleteTransaction(trx.id)
                            if (err != null) showToast(err, "err")
                            else {
                                st.detailTrx = null
                                showToast("Transaksi dihapus", "ok")
                            }
                        }
                    }
                }
            },
            onLoadTransferPair = actions.onLoadTransferPair
        )
    }

    if (st.showAddEditTrx) {
        AddEditTransactionModal(
            uiState = uiState,
            editTrx = st.editingTrx,
            initialTrxType = st.defaultTrxType,
            onClose = { st.showAddEditTrx = false; st.editingTrx = null },
            onToast = ::showToast,
            onSave = actions.onSaveTransaction,
            onSaveCategory = actions.onSaveCategory,
            onSaveMember = actions.onSaveMember,
            onLoadTransferPair = actions.onLoadTransferPair
        )
    }

    st.confirmState?.let { c ->
        CuciConfirmDialog(
            state = c,
            onDismiss = { st.confirmState = null }
        )
    }
}

@Composable
private fun BottomNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tint = if (selected) CuciMoneyColors.InkOnLight else CuciMoneyColors.InkMutedLight
    Column(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = tint,
            fontFamily = CuciMoneyTypography.Family,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun BookSelectorSheet(
    uiState: CuciMoneyUiState,
    onClose: () -> Unit,
    onSelect: (Long) -> Unit,
    onAddBook: () -> Unit,
    onDeleteBook: (com.ecosystemku.assistant.data.local.CuciBookEntity) -> Unit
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
                Text("Buku Keuangan", color = CuciMoneyColors.InkOnDark, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                CuciHeaderIconButton(onClick = onClose, size = 36.dp) {
                    Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uiState.books, key = { it.id }) { book ->
                    val sel = book.id == uiState.currentBookId
                    val accIds = CuciMoneyHelpers.parseAccountIds(book.accountIdsJson).toSet()
                    val bal = uiState.accounts.filter { it.id in accIds }.sumOf { it.balance }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (sel) CuciMoneyColors.PrimaryDim else CuciMoneyColors.BgObsidian)
                            .border(1.dp, if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.BorderDark, RoundedCornerShape(16.dp))
                            .clickable { onSelect(book.id) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.MenuBook,
                            null,
                            tint = if (sel) CuciMoneyColors.AccentLime else CuciMoneyColors.InkMutedDark,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(book.name, color = CuciMoneyColors.InkOnDark, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = "${accIds.size} akun · ${CuciMoneyHelpers.formatRp(bal, uiState.visibility)}",
                                color = CuciMoneyColors.InkMutedDark,
                                style = CuciMoneyTypography.TabularStyle,
                                fontSize = 11.5.sp
                            )
                        }
                        if (sel) {
                            Text("Aktif", color = CuciMoneyColors.AccentLime, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        } else if (uiState.books.size > 1) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onDeleteBook(book) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, "Hapus buku", tint = CuciMoneyColors.SemanticOutDark, modifier = Modifier.size(18.dp))
                            }
                        }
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
                    .clickable { onAddBook() }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("+ Buat Buku Baru", color = CuciMoneyColors.InkOnLight, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun TransactionDetailDialog(
    uiState: CuciMoneyUiState,
    trx: CuciTransactionEntity,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onLoadTransferPair: suspend (pairId: Long) -> List<CuciTransactionEntity> = { emptyList() }
) {
    val pairId = trx.transferPair
    val isTransfer = pairId != null
    val cat = uiState.categories.firstOrNull { it.id == trx.categoryId }
    val acc = uiState.accounts.firstOrNull { it.id == trx.accountId }
    val member = uiState.members.firstOrNull { it.id == trx.memberId }
    val windowPair = remember(uiState.transactions, pairId, trx.id) {
        if (pairId != null) {
            uiState.transactions.firstOrNull { it.transferPair == pairId && it.id != trx.id }
        } else null
    }
    var loadedPair by remember(pairId, trx.id) { mutableStateOf<List<CuciTransactionEntity>?>(null) }
    LaunchedEffect(pairId, uiState.mutationVersion) {
        loadedPair = if (pairId != null) onLoadTransferPair(pairId) else null
    }
    val pair = loadedPair?.firstOrNull { it.id != trx.id } ?: windowPair
    val pairAcc = pair?.let { p -> uiState.accounts.firstOrNull { it.id == p.accountId } }

    val color = when {
        isTransfer -> CuciMoneyColors.AccentSky
        trx.direction == "in" -> CuciMoneyColors.SemanticInDark
        else -> CuciMoneyColors.SemanticOutDark
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8050706))
            .clickable { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(22.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(CuciMoneyColors.SurfaceDark)
                .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(28.dp))
                .clickable(enabled = false) {}
                .padding(20.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (isTransfer) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.SwapHoriz, null, tint = CuciMoneyColors.AccentSky, modifier = Modifier.size(20.dp))
                        Text("Transfer", color = CuciMoneyColors.InkOnDark, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = CuciMoneyHelpers.categoryIconVector(cat?.emoji),
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(cat?.name ?: "Transaksi", color = CuciMoneyColors.InkOnDark, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                CuciHeaderIconButton(onClick = onClose, size = 36.dp) {
                    Icon(Icons.Outlined.Close, "Tutup", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = CuciMoneyHelpers.formatRp(trx.amount, uiState.visibility),
                color = color,
                style = CuciMoneyTypography.TabularStyle,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = CuciMoneyColors.BorderDark)
            Spacer(modifier = Modifier.height(12.dp))

            DetailRow("Catatan", trx.title)
            if (isTransfer && pairAcc != null) {
                val fromName = if (trx.direction == "out") acc?.name else pairAcc.name
                val toName = if (trx.direction == "in") acc?.name else pairAcc.name
                DetailRow("Dari → Ke", "${fromName ?: "-"} → ${toName ?: "-"}")
            } else {
                DetailRow("Dompet", acc?.name ?: "-", leadingIcon = CuciMoneyHelpers.accountIconVector(acc))
            }
            DetailRow("Tanggal", CuciMoneyHelpers.formatLongDate(trx.date))
            DetailRow("Anggota", member?.name ?: "-", leadingIcon = CuciMoneyHelpers.memberIconVector(member?.emoji))

            Spacer(modifier = Modifier.height(16.dp))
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
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.AccentLime)
                        .clickable { onEdit() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Edit, null, tint = CuciMoneyColors.InkOnLight, modifier = Modifier.size(16.dp))
                        Text("Edit", color = CuciMoneyColors.InkOnLight, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, leadingIcon: ImageVector? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = CuciMoneyColors.InkMutedDark, fontSize = 12.sp)
        Row(
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = CuciMoneyColors.AccentLime,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                value,
                color = CuciMoneyColors.InkOnDark,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun SearchTransactionsModal(
    uiState: CuciMoneyUiState,
    onClose: () -> Unit,
    onOpenTrxDetail: (CuciTransactionEntity) -> Unit,
    onSearchBookTransactions: suspend (bookId: Long, query: String) -> List<CuciTransactionEntity>
) {
    var query by remember { mutableStateOf("") }
    val bookId = CuciMoneyHelpers.activeBook(uiState)?.id ?: uiState.currentBookId
    val catById = remember(uiState.categories) { uiState.categories.associateBy { it.id } }
    val accById = remember(uiState.accounts) { uiState.accounts.associateBy { it.id } }

    var searchResults by remember(bookId) { mutableStateOf<List<CuciTransactionEntity>?>(null) }
    LaunchedEffect(bookId, query, uiState.mutationVersion) {
        if (query.isNotBlank()) {
            delay(200L)
        }
        searchResults = onSearchBookTransactions(bookId, query)
    }

    val fallbackResults = remember(uiState.transactions, bookId, query, catById, accById) {
        val q = query.trim().lowercase()
        uiState.transactions
            .filter { t ->
                t.bookId == bookId && (q.isEmpty() ||
                    t.title.lowercase().contains(q) ||
                    (catById[t.categoryId]?.name?.lowercase()?.contains(q) == true) ||
                    (accById[t.accountId]?.name?.lowercase()?.contains(q) == true))
            }
            .sortedByDescending { it.date }
            .take(200)
    }
    val results = searchResults ?: fallbackResults

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CuciMoneyColors.BgObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CuciHeaderIconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.SurfaceDark)
                    .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, null, tint = CuciMoneyColors.InkMutedDark, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = CuciMoneyColors.InkOnDark, fontSize = 14.sp),
                    cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("Ketik kopi, gaji, tagihan...", color = CuciMoneyColors.InkMutedDark, fontSize = 13.sp)
                        inner()
                    }
                )
            }
        }
        if (results.isEmpty()) {
            CuciEmptyState(icon = "Tidak ada hasil", text = "Tidak ada transaksi yang cocok dengan \"$query\".")
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(results, key = { it.id }) { t ->
                    val cat = catById[t.categoryId]
                    val acc = accById[t.accountId]
                    val isIn = t.direction == "in"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CuciMoneyColors.SurfaceDark)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(16.dp))
                    ) {
                        CuciTransactionRow(
                            icon = CuciMoneyHelpers.categoryIconVector(cat?.emoji),
                            isTransfer = t.transferPair != null,
                            iconBg = if (t.transferPair != null) Color(0x24BCE0FD) else if (isIn) CuciMoneyColors.IncomeDim else CuciMoneyColors.ExpenseDim,
                            title = t.title,
                            subtitle = "${cat?.name ?: "Lainnya"} · ${CuciMoneyHelpers.formatDateShort(t.date)} · ${acc?.name ?: ""}",
                            amountText = "${if (t.transferPair != null) "" else if (isIn) "+ " else "- "}${CuciMoneyHelpers.formatRp(t.amount, uiState.visibility)}",
                            amountColor = if (t.transferPair != null) CuciMoneyColors.AccentSky else if (isIn) CuciMoneyColors.SemanticInDark else CuciMoneyColors.SemanticOutDark,
                            onLightSurface = false,
                            onClick = { onOpenTrxDetail(t) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllTransactionsSheet(
    uiState: CuciMoneyUiState,
    onClose: () -> Unit,
    onOpenTrxDetail: (CuciTransactionEntity) -> Unit,
    onLoadAllBookTransactions: suspend (bookId: Long) -> List<CuciTransactionEntity>
) {
    val bookId = CuciMoneyHelpers.activeBook(uiState)?.id ?: uiState.currentBookId
    val catById = remember(uiState.categories) { uiState.categories.associateBy { it.id } }
    val accById = remember(uiState.accounts) { uiState.accounts.associateBy { it.id } }
    var loadedAllTrxs by remember(bookId) { mutableStateOf<List<CuciTransactionEntity>?>(null) }
    LaunchedEffect(bookId, uiState.mutationVersion) {
        loadedAllTrxs = onLoadAllBookTransactions(bookId)
    }
    val fallbackTrxs = remember(uiState.transactions, bookId) {
        uiState.transactions.filter { it.bookId == bookId }.sortedWith(
            compareByDescending<CuciTransactionEntity> { it.date }.thenByDescending { it.createdAt }
        )
    }
    val allTrxs = loadedAllTrxs ?: fallbackTrxs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CuciMoneyColors.BgObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CuciHeaderIconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali", tint = CuciMoneyColors.InkOnDark, modifier = Modifier.size(18.dp))
            }
            Text("Semua Transaksi (${allTrxs.size})", color = CuciMoneyColors.InkOnDark, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
        if (allTrxs.isEmpty()) {
            CuciEmptyState(icon = "Belum ada transaksi", text = "Belum ada catatan transaksi di buku ini.")
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(allTrxs, key = { it.id }) { t ->
                    val cat = catById[t.categoryId]
                    val acc = accById[t.accountId]
                    val isIn = t.direction == "in"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CuciMoneyColors.SurfaceDark)
                            .border(1.dp, CuciMoneyColors.BorderDark, RoundedCornerShape(16.dp))
                    ) {
                        CuciTransactionRow(
                            icon = CuciMoneyHelpers.categoryIconVector(cat?.emoji),
                            isTransfer = t.transferPair != null,
                            iconBg = if (t.transferPair != null) Color(0x24BCE0FD) else if (isIn) CuciMoneyColors.IncomeDim else CuciMoneyColors.ExpenseDim,
                            title = t.title,
                            subtitle = "${cat?.name ?: "Lainnya"} · ${CuciMoneyHelpers.formatDateShort(t.date)} · ${acc?.name ?: ""}",
                            amountText = "${if (t.transferPair != null) "" else if (isIn) "+ " else "- "}${CuciMoneyHelpers.formatRp(t.amount, uiState.visibility)}",
                            amountColor = if (t.transferPair != null) CuciMoneyColors.AccentSky else if (isIn) CuciMoneyColors.SemanticInDark else CuciMoneyColors.SemanticOutDark,
                            onLightSurface = false,
                            onClick = { onOpenTrxDetail(t) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CuciConfirmDialog(
    state: CuciConfirmState,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8050706))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(CuciMoneyColors.SurfaceDark)
                .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(28.dp))
                .clickable(enabled = false) {}
                .padding(20.dp)
        ) {
            Text(state.title, color = CuciMoneyColors.InkOnDark, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(modifier = Modifier.height(8.dp))
            Text(state.message, color = CuciMoneyColors.InkMutedDark, fontSize = 13.sp, lineHeight = 19.sp)
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.SurfaceDark2)
                        .clickable { onDismiss() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Batal", color = CuciMoneyColors.InkOnDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (state.isDanger) CuciMoneyColors.SemanticOutDark else CuciMoneyColors.AccentLime)
                        .clickable {
                            state.onConfirm()
                            onDismiss()
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = state.confirmLabel,
                        color = if (state.isDanger) Color.White else CuciMoneyColors.InkOnLight,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun CuciPromptDialog(
    title: String,
    placeholder: String,
    onClose: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8050706))
            .clickable { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(CuciMoneyColors.SurfaceDark)
                .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(28.dp))
                .clickable(enabled = false) {}
                .padding(20.dp)
        ) {
            Text(title, color = CuciMoneyColors.InkOnDark, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CuciMoneyColors.BgObsidian)
                    .border(1.dp, CuciMoneyColors.BorderDarkStrong, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle = TextStyle(color = CuciMoneyColors.InkOnDark, fontSize = 14.sp),
                    cursorBrush = SolidColor(CuciMoneyColors.AccentLime),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (text.isEmpty()) Text(placeholder, color = CuciMoneyColors.InkMutedDark, fontSize = 13.sp)
                        inner()
                    }
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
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
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CuciMoneyColors.AccentLime)
                        .clickable { onConfirm(text.trim()) }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+ Buat", color = CuciMoneyColors.InkOnLight, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
