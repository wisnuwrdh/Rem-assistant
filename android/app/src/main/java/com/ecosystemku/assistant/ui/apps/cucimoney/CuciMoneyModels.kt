package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.ecosystemku.assistant.data.local.BoundedLruCache
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciBackupAccountDto
import com.ecosystemku.assistant.data.local.CuciBackupBookDto
import com.ecosystemku.assistant.data.local.CuciBackupCategoryDto
import com.ecosystemku.assistant.data.local.CuciBackupDbDto
import com.ecosystemku.assistant.data.local.CuciBackupMasterBudgetDto
import com.ecosystemku.assistant.data.local.CuciBackupMemberDto
import com.ecosystemku.assistant.data.local.CuciBackupPotDto
import com.ecosystemku.assistant.data.local.CuciBackupPotSnapDto
import com.ecosystemku.assistant.data.local.CuciBackupPrefsDto
import com.ecosystemku.assistant.data.local.CuciBackupSavingsDto
import com.ecosystemku.assistant.data.local.CuciBackupTransactionDto
import com.ecosystemku.assistant.data.local.CuciBackupWrapperDto
import com.ecosystemku.assistant.data.local.CuciBookEntity
import com.ecosystemku.assistant.data.local.CuciCategoryEntity
import com.ecosystemku.assistant.data.local.CuciMasterBudgetEntity
import com.ecosystemku.assistant.data.local.CuciMemberEntity
import com.ecosystemku.assistant.data.local.CuciSavingsHistoryDto
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.CuciWishlistEntity
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.random.Random

enum class CuciTab { BUKU, DOMPET, ANALISIS, LAINNYA, TABUNGAN }
enum class CuciAnalysisPeriod { MONTH, YEAR, ALL }
enum class CuciAnalysisTab { ALL, EXPENSE, INCOME, BUDGET }

enum class CuciCardStyle(
    val id: String,
    val label: String,
    val accentColor: Color
) {
    SEABANK("theme-seabank", "SeaBank (Oranye Gelombang)", Color(0xFFFF7A1A)),
    DANA("theme-dana", "DANA (Tiket Biru)", Color(0xFF2F9BF5)),
    GOPAY("theme-gopay", "GoPay (Dompet Cyan)", Color(0xFF00AED6)),
    SHOPEEPAY("theme-shopeepay", "ShopeePay (Coral)", Color(0xFFEE4D2D)),
    BNI("theme-bni", "BNI (Teal & Oranye)", Color(0xFFF15A23)),
    DANA_CASH("theme-danacash", "Dana Cash (Uang Kertas)", Color(0xFF12A874)),
    LIME("lime", "Lime Volt (Debit)", Color(0xFFB8F85B)),
    SKY("sky", "Sky Ice (Debit)", Color(0xFF93C5FD)),
    MATTE("matte", "Obsidian Matte", Color(0xFF9CA8A2));

    companion object {
        fun fromId(id: String?): CuciCardStyle? = entries.firstOrNull { it.id == id }
    }
}

data class CuciMoneyUiState(
    val books: List<CuciBookEntity> = emptyList(),
    val accounts: List<CuciAccountEntity> = emptyList(),
    val categories: List<CuciCategoryEntity> = emptyList(),
    val members: List<CuciMemberEntity> = emptyList(),
    val transactions: List<CuciTransactionEntity> = emptyList(),
    val masterBudgets: List<CuciMasterBudgetEntity> = emptyList(),
    val wishlists: List<CuciWishlistEntity> = emptyList(),
    val currentBookId: Long = 1L,
    val visibility: Boolean = true,
    val budgetCollapsed: Boolean = false,
    val lastAccByBook: Map<Long, Long> = emptyMap(),
    val cardStyles: Map<Long, String> = emptyMap(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val mutationVersion: Long = 0L,
    val windowStartDate: String = ""
)

data class CuciMoneyActions(
    val onToggleVisibility: () -> Unit,
    val onSelectBook: (Long) -> Unit,
    val onCreateBook: suspend (String) -> Boolean,
    val onDeleteBook: suspend (Long) -> String?,
    val onToggleBudgetCollapsed: () -> Unit,
    val onSaveTransaction: suspend (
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
    val onDeleteTransaction: suspend (Long) -> String?,
    val onSaveAccount: suspend (
        editId: Long?,
        name: String,
        type: String,
        icon: String?,
        balance: Long,
        notes: String,
        useInBook: Boolean,
        includeAsset: Boolean
    ) -> String?,
    val onDeleteAccount: suspend (Long) -> Unit,
    val onSaveCategory: suspend (
        editId: Long?,
        name: String,
        emoji: String,
        type: String
    ) -> Long?,
    val onDeleteCategory: suspend (Long) -> Unit,
    val onMoveCategory: suspend (id: Long, delta: Int, filterType: String) -> Unit,
    val onSaveMember: suspend (editId: String?, name: String, emoji: String) -> Unit,
    val onDeleteMember: suspend (String) -> Unit,
    val onMoveMember: suspend (id: String, delta: Int) -> Unit,
    val onSaveMasterBudget: suspend (
        month: Int,
        year: Int,
        limitAmount: Long,
        startDate: String,
        endDate: String,
        note: String
    ) -> String?,
    val onDeleteMasterBudget: suspend (month: Int, year: Int) -> Unit,
    val onSaveWishlist: suspend (
        editId: String?,
        title: String,
        price: Long,
        priority: String,
        image: String
    ) -> Unit,
    val onDeleteWishlist: suspend (String) -> String?,
    val onDepositWishlist: suspend (
        wishId: String,
        accountId: Long,
        amount: Long
    ) -> String?,
    val onWithdrawWishlist: suspend (
        wishId: String,
        accountId: Long,
        realize: Boolean,
        markDone: Boolean
    ) -> String?,
    val onExportCsv: suspend () -> String,
    val onExportBackupJson: suspend () -> String,
    val onImportBackupJson: suspend (String) -> Result<Int>,
    val onResetAllData: suspend () -> Unit,
    val onSetAccountCardStyle: (accountId: Long, styleId: String) -> Unit = { _, _ -> },
    val onRetryLoad: () -> Unit = {},
    val onLoadBookDateRange: suspend (bookId: Long, startDate: String, endDate: String) -> List<CuciTransactionEntity> = { _, _, _ -> emptyList() },
    val onLoadAccountHistoryThroughToday: suspend (bookId: Long, accountId: Long, startDate: String) -> List<CuciTransactionEntity> = { _, _, _ -> emptyList() },
    val onLoadCategoryTransactions: suspend (
        bookId: Long,
        categoryId: Long,
        direction: String,
        startDate: String?,
        endDate: String?
    ) -> List<CuciTransactionEntity> = { _, _, _, _, _ -> emptyList() },
    val onSearchBookTransactions: suspend (bookId: Long, query: String) -> List<CuciTransactionEntity> = { _, _ -> emptyList() },
    val onLoadBookTransactionCount: suspend (bookId: Long) -> Int = { 0 },
    val onLoadCategoryUsageCounts: suspend (bookId: Long) -> Map<Long, Int> = { emptyMap() },
    val onLoadAllBookTransactions: suspend (bookId: Long) -> List<CuciTransactionEntity> = { emptyList() },
    val onLoadTransferPair: suspend (pairId: Long) -> List<CuciTransactionEntity> = { emptyList() },
    val onLoadAccountCurveHistoryThroughToday: suspend (accountId: Long, startDate: String) -> List<CuciTransactionEntity> = { _, _ -> emptyList() },
    val onLoadGlobalCategoryUsageCounts: suspend () -> Map<Long, Int> = { emptyMap() }
)

object CuciMoneyColors {
    // Redesign Obsidian + Lime tokens (matching cucimoney-redesign.html)
    val BgObsidian = Color(0xFF0B0D0C)
    val SurfaceDark = Color(0xFF161918)
    val SurfaceDark2 = Color(0xFF1E2220)
    val SheetLight = Color(0xFFFFFFFF)
    val SheetLightMuted = Color(0xFFF4F6F5)

    val AccentLime = Color(0xFFB8F85B)
    val AccentLimeStrong = Color(0xFFA3EC38)
    val AccentSky = Color(0xFFBCE0FD)
    val AccentPeriwinkle = Color(0xFFC4CCFF)

    val InkOnDark = Color(0xFFF4F6F4)
    val InkMutedDark = Color(0xFF9CA8A2)
    val InkOnLight = Color(0xFF0B0D0C)
    val InkMutedLight = Color(0xFF525C57)

    val SemanticInDark = Color(0xFF4ADE80)
    val SemanticOutDark = Color(0xFFFB7185)
    val SemanticInLight = Color(0xFF0D7A52)
    val SemanticOutLight = Color(0xFFC81E42)
    val SemanticWarn = Color(0xFFF59E0B)
    val TransferOnLight = Color(0xFF2B59C3)
    val TransferOnDark = Color(0xFF93C5FD)

    val BorderDark = Color(0x17FFFFFF)
    val BorderDarkStrong = Color(0x2EFFFFFF)
    val BorderLight = Color(0x140B0D0C)

    // Backward-compatible aliases mapped to the Obsidian + Lime system
    val Bg = BgObsidian
    val Card = SurfaceDark
    val Card2 = SurfaceDark2
    val Hover = Color(0xFF252A27)
    val Primary = AccentLime
    val PrimaryDark = AccentLimeStrong
    val PrimaryDim = Color(0x24B8F85B)
    val Income = SemanticInDark
    val IncomeDim = Color(0x244ADE80)
    val Expense = SemanticOutDark
    val ExpenseDim = Color(0x24FB7185)
    val Transfer = AccentSky
    val TransferCyan = TransferOnDark
    val Warning = SemanticWarn
    val TextMain = InkOnDark
    val TextMuted = InkMutedDark
    val TextLight = Color(0xFF7B8781)
    val Border = BorderDark
    val BorderStrong = BorderDarkStrong

    val DonutPalette = listOf(
        AccentLime,
        SemanticOutDark,
        SemanticWarn,
        AccentPeriwinkle,
        AccentSky,
        Color(0xFFFF7A1A),
        SemanticInDark,
        Color(0xFFF472B6),
        Color(0xFF2DD4BF),
        Color(0xFFFACC15)
    )
}

object CuciMoneyTypography {
    // Plus Jakarta Sans fallback via SansSerif; tabular figures enforced with "tnum"
    val Family: FontFamily = FontFamily.SansSerif
    val TabularStyle = TextStyle(
        fontFamily = Family,
        fontFeatureSettings = "tnum"
    )
}

object CuciMoneyHelpers {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val idLocale = Locale("in", "ID")

    val MONTH_NAMES = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )

    val MONTH_SHORT = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )

    val ACCOUNT_TYPES = CuciMoneyIcons.ACCOUNT_TYPES

    val ACC_GROUP_ORDER = listOf("Tunai", "Bank", "Akun Virtual", "Kredit", "Investasi", "Lainnya")

    val DEFAULT_CATEGORIES = listOf(
        CuciCategoryEntity(1L, "Makanan", "expense", "restaurant", 0),
        CuciCategoryEntity(2L, "Minuman", "expense", "coffee", 1),
        CuciCategoryEntity(3L, "Transport", "expense", "car", 2),
        CuciCategoryEntity(4L, "Belanja", "expense", "shopping_bag", 3),
        CuciCategoryEntity(5L, "Hiburan", "expense", "gamepad", 4),
        CuciCategoryEntity(6L, "Kesehatan", "expense", "health", 5),
        CuciCategoryEntity(7L, "Pendidikan", "expense", "school", 6),
        CuciCategoryEntity(8L, "Tagihan", "expense", "bolt", 7),
        CuciCategoryEntity(9L, "Gaji", "income", "work", 8),
        CuciCategoryEntity(10L, "Freelance", "income", "laptop", 9),
        CuciCategoryEntity(11L, "Investasi", "income", "trending_up", 10),
        CuciCategoryEntity(12L, "Lainnya", "both", "pin", 11)
    )

    val DEFAULT_BOOKS = listOf(
        CuciBookEntity(1L, "Personal", "[1,2]"),
        CuciBookEntity(2L, "Bisnis", "[]")
    )

    val DEFAULT_ACCOUNTS = listOf(
        CuciAccountEntity(1L, "Dompet", "cash", null, 0L, "", true, true, false),
        CuciAccountEntity(2L, "BCA", "bank", null, 0L, "", true, true, false)
    )

    val DEFAULT_MEMBERS = listOf(
        CuciMemberEntity("m1", "diri sendiri", "person", 0)
    )

    val ACC_ICON_GROUPS = CuciMoneyIcons.ACC_ICON_GROUPS

    val CAT_ICON_GROUPS = CuciMoneyIcons.CAT_ICON_GROUPS

    val MEMBER_ICON_GROUPS = CuciMoneyIcons.MEMBER_ICON_GROUPS

    val SV_ICONS = CuciMoneyIcons.SV_ICONS

    val SV_PRIORITIES = listOf("Penting", "Nanti", "Kapan-kapan")

    fun svPriorityColor(priority: String): Color = when (priority) {
        "Penting" -> CuciMoneyColors.Expense
        "Nanti" -> CuciMoneyColors.Warning
        else -> CuciMoneyColors.Primary
    }

    fun svPriorityRank(priority: String): Int = when (priority) {
        "Penting" -> 0
        "Nanti" -> 1
        "Kapan-kapan" -> 2
        else -> 3
    }

    fun svIconVector(key: String?): ImageVector = CuciMoneyIcons.resolveWishlistIcon(key)

    private val accountIdsCache = BoundedLruCache<String, List<Long>>(64)
    private val fmtShortDate = DateTimeFormatter.ofPattern("d MMM yyyy", idLocale)
    private val fmtDayMonth = DateTimeFormatter.ofPattern("d MMM", idLocale)
    private val fmtGroupDay = DateTimeFormatter.ofPattern("EEE, d MMM", idLocale)
    private val fmtLongDate = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", idLocale)

    private val nf0 = ThreadLocal.withInitial {
        NumberFormat.getNumberInstance(idLocale).apply { maximumFractionDigits = 0 }
    }
    private val nf1 = ThreadLocal.withInitial {
        NumberFormat.getNumberInstance(idLocale).apply { maximumFractionDigits = 1 }
    }
    private val nf2 = ThreadLocal.withInitial {
        NumberFormat.getNumberInstance(idLocale).apply { maximumFractionDigits = 2 }
    }

    fun generateId(): Long = System.currentTimeMillis() * 1000L + Random.nextInt(100, 999)

    fun parseAccountIds(raw: String): List<Long> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return accountIdsCache.getOrPut(raw) {
            runCatching { json.decodeFromString<List<Long>>(raw) }.getOrDefault(emptyList())
        }
    }

    fun encodeAccountIds(ids: List<Long>): String = runCatching {
        json.encodeToString(ids.distinct())
    }.getOrDefault("[]")

    fun parseWishlistHistory(raw: String): List<CuciSavingsHistoryDto> = runCatching {
        json.decodeFromString<List<CuciSavingsHistoryDto>>(raw)
    }.getOrDefault(emptyList())

    fun encodeWishlistHistory(items: List<CuciSavingsHistoryDto>): String = runCatching {
        json.encodeToString(items)
    }.getOrDefault("[]")

    fun accountIconVector(acc: CuciAccountEntity?): ImageVector =
        CuciMoneyIcons.resolveAccountIcon(acc)

    fun accountIconVector(customIcon: String?, typeId: String): ImageVector =
        CuciMoneyIcons.resolveAccountIcon(customIcon, typeId)

    fun categoryIconVector(raw: String?): ImageVector =
        CuciMoneyIcons.resolveCategoryIcon(raw)

    fun memberIconVector(raw: String?): ImageVector =
        CuciMoneyIcons.resolveMemberIcon(raw)

    fun normalizeCategoryIconKey(raw: String?): String =
        CuciMoneyIcons.normalizeCategoryIconKey(raw)

    fun normalizeMemberIconKey(raw: String?): String =
        CuciMoneyIcons.normalizeMemberIconKey(raw)

    fun normalizeAccountCustomIconKey(raw: String?): String? =
        CuciMoneyIcons.normalizeAccountCustomIconKey(raw)

    fun accountTypeLabel(typeId: String): String =
        ACCOUNT_TYPES.firstOrNull { it.id == typeId }?.label
            ?: if (typeId == "saving") "Tabungan" else typeId

    fun accountGroup(typeId: String): String =
        ACCOUNT_TYPES.firstOrNull { it.id == typeId }?.group ?: "Lainnya"

    fun resolveCardStyle(
        acc: CuciAccountEntity,
        customStyles: Map<Long, String>
    ): CuciCardStyle {
        CuciCardStyle.fromId(customStyles[acc.id])?.let { return it }
        val lower = acc.name.lowercase(idLocale)
        return when {
            "seabank" in lower -> CuciCardStyle.SEABANK
            "gopay" in lower || "go-pay" in lower -> CuciCardStyle.GOPAY
            "bni" in lower || "tapcash" in lower -> CuciCardStyle.BNI
            "dana cash" in lower || "tunai" in lower || "kas" in lower || "dompet" in lower -> CuciCardStyle.DANA_CASH
            "dana" in lower -> CuciCardStyle.DANA
            "shopee" in lower -> CuciCardStyle.SHOPEEPAY
            acc.type == "cash" -> CuciCardStyle.DANA_CASH
            acc.type == "ewallet" || acc.type == "digital" -> CuciCardStyle.DANA
            acc.type == "credit" -> CuciCardStyle.SKY
            acc.type == "investment" -> CuciCardStyle.MATTE
            acc.type == "bank" -> CuciCardStyle.LIME
            else -> CuciCardStyle.MATTE
        }
    }

    fun accountDigits(acc: CuciAccountEntity): String {
        val tail = abs(acc.id % 10000L)
        return String.format(Locale.US, "%04d", tail)
    }

    fun todayDateStr(): String = LocalDate.now().toString()

    fun yesterdayDateStr(): String = LocalDate.now().minusDays(1).toString()

    fun formatRp(amount: Long, visible: Boolean = true): String {
        if (!visible) return "Rp ••••••"
        val sign = if (amount < 0) "-" else ""
        return "${sign}Rp ${nf0.get()!!.format(abs(amount))}"
    }

    fun formatCompact(amount: Long, visible: Boolean = true): String {
        if (!visible) return "Rp ••••"
        val a = abs(amount).toDouble()
        val sign = if (amount < 0) "-" else ""
        return when {
            a >= 1_000_000_000.0 -> "${sign}Rp ${nf1.get()!!.format(a / 1_000_000_000.0)} M"
            a >= 1_000_000.0 -> "${sign}Rp ${nf1.get()!!.format(a / 1_000_000.0)} jt"
            a >= 1_000.0 -> "${sign}Rp ${(a / 1_000.0).roundToLong()} rb"
            else -> formatRp(amount, true)
        }
    }

    fun formatLegendCompact(amount: Long, visible: Boolean = true): String {
        if (!visible) return "•••"
        val a = abs(amount)
        return when {
            a >= 1_000_000L -> "${nf1.get()!!.format(a / 1_000_000.0)}jt"
            a >= 1_000L -> "${nf0.get()!!.format((a / 1_000.0).roundToLong())}rb"
            else -> nf0.get()!!.format(a)
        }
    }

    fun formatHero(amount: Long, visible: Boolean = true): String {
        if (!visible) return "Rp ••••••"
        val a = abs(amount).toDouble()
        val sign = if (amount < 0) "-" else ""
        return when {
            a >= 1_000_000_000.0 -> "${sign}Rp ${nf2.get()!!.format(a / 1_000_000_000.0)} M"
            a >= 100_000_000.0 -> "${sign}Rp ${nf1.get()!!.format(a / 1_000_000.0)} jt"
            else -> formatRp(amount, true)
        }
    }

    fun formatDateShort(dateStr: String): String {
        if (dateStr.isBlank()) return ""
        return runCatching {
            LocalDate.parse(dateStr).format(fmtShortDate)
        }.getOrDefault(dateStr)
    }

    fun formatDayMonthShort(dateStr: String): String {
        if (dateStr == todayDateStr()) return "Today"
        if (dateStr == yesterdayDateStr()) return "Kemarin"
        return runCatching {
            LocalDate.parse(dateStr).format(fmtDayMonth)
        }.getOrDefault(dateStr)
    }

    fun formatGroupDayLabel(dateStr: String): String = runCatching {
        LocalDate.parse(dateStr).format(fmtGroupDay).uppercase(idLocale)
    }.getOrDefault(dateStr)

    fun formatLongDate(dateStr: String): String = runCatching {
        LocalDate.parse(dateStr).format(fmtLongDate)
    }.getOrDefault(dateStr)

    fun currentYearMonth(): Pair<Int, Int> {
        val now = LocalDate.now()
        return now.year to (now.monthValue - 1)
    }

    fun yearMonthPrefix(year: Int, month: Int): String =
        String.format(Locale.US, "%04d-%02d-", year, month + 1)

    fun daysInMonth(year: Int, month: Int): Int {
        val cal = Calendar.getInstance()
        cal.set(year, month, 1)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun daysLeftUntil(endDate: String): Int? = runCatching {
        val today = LocalDate.now()
        val end = LocalDate.parse(endDate)
        if (today.isAfter(end)) return null
        ChronoUnit.DAYS.between(today, end).toInt().coerceAtLeast(0)
    }.getOrNull()

    fun activeBook(state: CuciMoneyUiState): CuciBookEntity? =
        state.books.firstOrNull { it.id == state.currentBookId } ?: state.books.firstOrNull()

    fun bookAccounts(state: CuciMoneyUiState, bookId: Long): List<CuciAccountEntity> {
        val book = state.books.firstOrNull { it.id == bookId } ?: activeBook(state)
        val ids = book?.let { parseAccountIds(it.accountIdsJson).toSet() } ?: emptySet()
        val filtered = state.accounts.filter { !it.isSavings && it.id in ids }
        return filtered.ifEmpty { state.accounts.filter { !it.isSavings } }
    }

    fun activeBookBalance(state: CuciMoneyUiState): Long {
        val book = activeBook(state) ?: return 0L
        val ids = parseAccountIds(book.accountIdsJson).toSet()
        return state.accounts.filter { it.id in ids }.sumOf { it.balance }
    }

    fun activeBookTodayExpense(state: CuciMoneyUiState): Long {
        val book = activeBook(state) ?: return 0L
        val today = todayDateStr()
        return state.transactions
            .filter { it.bookId == book.id && it.date == today && it.direction == "out" && it.transferPair == null }
            .sumOf { it.amount }
    }

    data class CuciTransferPair(
        val pairId: Long,
        val outTrx: CuciTransactionEntity,
        val inTrx: CuciTransactionEntity
    )

    fun buildTransferPair(
        pairId: Long = generateId(),
        bookId: Long,
        amount: Long,
        title: String,
        fromAccountId: Long,
        toAccountId: Long,
        date: String,
        memberId: String = "m1",
        createdAt: Long = System.currentTimeMillis()
    ): CuciTransferPair {
        require(amount > 0L) { "Nominal harus lebih dari 0" }
        require(fromAccountId != toAccountId) { "Akun asal dan tujuan tidak boleh sama" }
        val outTrx = CuciTransactionEntity(
            id = pairId,
            bookId = bookId,
            title = title,
            amount = amount,
            direction = "out",
            categoryId = 12L,
            accountId = fromAccountId,
            date = date,
            memberId = memberId,
            transferPair = pairId,
            createdAt = createdAt
        )
        val inTrx = CuciTransactionEntity(
            id = pairId + 1L,
            bookId = bookId,
            title = title,
            amount = amount,
            direction = "in",
            categoryId = 12L,
            accountId = toAccountId,
            date = date,
            memberId = memberId,
            transferPair = pairId,
            createdAt = createdAt + 1L
        )
        return CuciTransferPair(pairId = pairId, outTrx = outTrx, inTrx = inTrx)
    }

    fun applyTransactionBalanceDelta(
        accounts: List<CuciAccountEntity>,
        trx: CuciTransactionEntity,
        revert: Boolean = false
    ): List<CuciAccountEntity> {
        val sign = if (trx.direction == "in") 1L else -1L
        val delta = if (revert) -sign * trx.amount else sign * trx.amount
        return accounts.map { acc ->
            if (acc.id == trx.accountId) acc.copy(balance = acc.balance + delta) else acc
        }
    }

    fun applyTransferPairBalances(
        accounts: List<CuciAccountEntity>,
        pair: CuciTransferPair,
        revert: Boolean = false
    ): List<CuciAccountEntity> {
        val afterOut = applyTransactionBalanceDelta(accounts, pair.outTrx, revert = revert)
        return applyTransactionBalanceDelta(afterOut, pair.inTrx, revert = revert)
    }

    /**
     * Safe arithmetic parser for the calculator keyboard (supports +, -, ×, ÷, decimals).
     */
    fun evalCalcExpression(raw: String): Long {
        val normalized = raw
            .replace('×', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace(",", "")
            .trim()
            .trimEnd('+', '-', '*', '/')
        if (normalized.isEmpty()) return 0L

        return runCatching {
            var pos = 0
            fun skipWs() {
                while (pos < normalized.length && normalized[pos].isWhitespace()) pos++
            }
            fun parseNumber(): Double {
                skipWs()
                val start = pos
                while (pos < normalized.length && (normalized[pos].isDigit() || normalized[pos] == '.')) pos++
                if (start == pos) return 0.0
                return normalized.substring(start, pos).toDoubleOrNull() ?: 0.0
            }
            fun parseFactor(): Double {
                skipWs()
                if (pos < normalized.length && normalized[pos] == '-') {
                    pos++
                    return -parseFactor()
                }
                if (pos < normalized.length && normalized[pos] == '+') {
                    pos++
                    return parseFactor()
                }
                return parseNumber()
            }
            fun parseTerm(): Double {
                var v = parseFactor()
                while (true) {
                    skipWs()
                    if (pos >= normalized.length) break
                    val op = normalized[pos]
                    if (op == '*' || op == '/') {
                        pos++
                        val rhs = parseFactor()
                        v = if (op == '*') v * rhs else if (rhs != 0.0) v / rhs else 0.0
                    } else break
                }
                return v
            }
            fun parseExpr(): Double {
                var v = parseTerm()
                while (true) {
                    skipWs()
                    if (pos >= normalized.length) break
                    val op = normalized[pos]
                    if (op == '+' || op == '-') {
                        pos++
                        val rhs = parseTerm()
                        v = if (op == '+') v + rhs else v - rhs
                    } else break
                }
                return v
            }
            val res = parseExpr()
            if (res.isNaN() || res.isInfinite()) 0L else abs(res.roundToLong())
        }.getOrDefault(0L)
    }

    fun buildCsvExport(
        bookTrx: List<CuciTransactionEntity>,
        categories: List<CuciCategoryEntity>,
        accounts: List<CuciAccountEntity>
    ): String {
        val catById = categories.associateBy { it.id }
        val accById = accounts.associateBy { it.id }
        return buildString {
            append("Tanggal,Kategori,Deskripsi,Jumlah,Tipe,Akun\n")
            bookTrx.forEach { t ->
                val catName = (catById[t.categoryId]?.name ?: "Lainnya").replace("\"", "\"\"")
                val titleEsc = t.title.replace("\"", "\"\"")
                val tipe = when {
                    t.transferPair != null -> "Transfer"
                    t.direction == "in" -> "Pemasukan"
                    else -> "Pengeluaran"
                }
                val accName = (accById[t.accountId]?.name ?: "").replace("\"", "\"\"")
                append("${t.date},\"$catName\",\"$titleEsc\",${t.amount},$tipe,\"$accName\"\n")
            }
        }
    }

    fun buildBackupJson(state: CuciMoneyUiState): String {
        val nowIso = Instant.now().toString()
        val pots = mutableMapOf<String, CuciBackupPotDto>()
        state.wishlists.forEach { w ->
            val hist = parseWishlistHistory(w.historyJson)
            pots[w.id] = CuciBackupPotDto(
                wishId = w.id,
                saved = w.saved,
                history = hist,
                snap = CuciBackupPotSnapDto(w.title, w.price, w.image),
                realizedAt = w.realizedAt,
                realizedAmount = w.realizedAmount,
                priority = w.priority,
                status = w.status,
                createdAt = w.createdAt
            )
        }
        val wrapper = CuciBackupWrapperDto(
            version = 1,
            app = "cucimoney",
            exportedAt = nowIso,
            db = CuciBackupDbDto(
                books = state.books.map { CuciBackupBookDto(it.id, it.name, parseAccountIds(it.accountIdsJson)) },
                accounts = state.accounts.map {
                    CuciBackupAccountDto(it.id, it.name, it.type, it.icon, it.balance, it.notes, it.useInBook, it.includeAsset, it.isSavings)
                },
                categories = state.categories.map { CuciBackupCategoryDto(it.id, it.name, it.type, it.emoji) },
                transactions = state.transactions.map {
                    CuciBackupTransactionDto(it.id, it.bookId, it.title, it.amount, it.direction, it.categoryId, it.accountId, it.date, it.memberId, it.transferPair, it.savingsPot, it.createdAt)
                },
                members = state.members.map { CuciBackupMemberDto(it.id, it.name, it.emoji) }
            ),
            masterBudgets = state.masterBudgets.map {
                CuciBackupMasterBudgetDto(it.id, it.bookId, it.month, it.year, it.limitAmount, it.startDate, it.endDate, it.note)
            },
            savings = CuciBackupSavingsDto(pots = pots),
            prefs = CuciBackupPrefsDto(
                currentBookId = state.currentBookId,
                visibility = state.visibility,
                budgetCollapsed = state.budgetCollapsed,
                lastAccByBook = state.lastAccByBook
            )
        )
        return json.encodeToString(wrapper)
    }

    fun parseBackupJson(raw: String): CuciBackupWrapperDto =
        json.decodeFromString<CuciBackupWrapperDto>(raw)
}

object CuciMoneyHistoryHelpers {
    const val ACCOUNT_HISTORY_MAX_DATE = "9999-12-31"
    private const val MIN_WINDOW_DAYS = 90L

    /**
     * Returns the ISO start date (`YYYY-MM-01`) anchored to the first day of a month
     * at least 90 days before [today].
     */
    fun computeWindowStartDate(today: LocalDate = LocalDate.now()): String =
        today.minusDays(MIN_WINDOW_DAYS).withDayOfMonth(1).toString()

    fun monthDateRange(year: Int, monthZeroBased: Int): Pair<String, String> {
        val ym = YearMonth.of(year, monthZeroBased + 1)
        return ym.atDay(1).toString() to ym.atEndOfMonth().toString()
    }

    fun yearDateRange(year: Int): Pair<String, String> =
        YearMonth.of(year, 1).atDay(1).toString() to YearMonth.of(year, 12).atEndOfMonth().toString()

    fun sixMonthStartDate(year: Int, monthZeroBased: Int): String =
        YearMonth.of(year, monthZeroBased + 1).minusMonths(5).atDay(1).toString()

    /**
     * Reconstructs the 6-month end-of-month running balance curve ending at [referenceMonth]
     * by walking backward from [currentBalance] using all transactions for [accountId]
     * from the curve start through today (and any future-dated entries already applied to balance).
     */
    fun computeAccountSixMonthCurve(
        currentBalance: Long,
        accountId: Long,
        transactionsThroughToday: List<CuciTransactionEntity>,
        referenceMonth: YearMonth
    ): List<Pair<YearMonth, Long>> {
        val months = (5 downTo 0).map { referenceMonth.minusMonths(it.toLong()) }
        val netByMonth = mutableMapOf<YearMonth, Long>()
        var netAfterReference = 0L

        for (t in transactionsThroughToday) {
            if (t.accountId != accountId) continue
            val ym = parseYearMonth(t.date) ?: continue
            val delta = if (t.direction == "in") t.amount else -t.amount
            if (ym.isAfter(referenceMonth)) {
                netAfterReference += delta
            } else {
                netByMonth[ym] = (netByMonth[ym] ?: 0L) + delta
            }
        }

        val balances = LongArray(months.size)
        var runningBalance = currentBalance - netAfterReference
        for (i in months.lastIndex downTo 0) {
            balances[i] = runningBalance
            runningBalance -= netByMonth[months[i]] ?: 0L
        }
        return months.mapIndexed { idx, ym -> ym to balances[idx] }
    }

    private fun parseYearMonth(dateStr: String): YearMonth? {
        if (dateStr.length < 7) return null
        return runCatching { YearMonth.parse(dateStr.take(7)) }.getOrNull()
    }
}
