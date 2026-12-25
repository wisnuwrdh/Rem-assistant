package com.ecosystemku.assistant.ui.asisten

import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciBookEntity
import com.ecosystemku.assistant.data.local.CuciCategoryEntity
import com.ecosystemku.assistant.data.local.CuciMasterBudgetEntity
import com.ecosystemku.assistant.data.local.CuciMemberEntity
import com.ecosystemku.assistant.data.local.CuciMoneyDao
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.CuciWishlistEntity
import com.ecosystemku.assistant.domain.asisten.RemSessionStore
import com.ecosystemku.assistant.domain.asisten.SubAppSnapshotLoader
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyActions
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHistoryHelpers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.util.Locale

/**
 * Membangun implementasi aksi sub-aplikasi keuangan [CuciMoneyActions].
 */
internal fun buildCuciMoneyActions(deps: SubAppActionDeps): CuciMoneyActions {
    val cuciMoneyDao = deps.db.cuciMoneyDao()
    val cuciPrefs = deps.cuciPrefs

    fun saveLastAccForBook(bookId: Long, accId: Long) {
        RemSessionStore.saveLastAccForBook(cuciPrefs, bookId, accId)
        deps.onRefreshCuciPrefs()
    }

    return CuciMoneyActions(
        onToggleVisibility = {
            val next = !deps.currentCuciMoneyState().visibility
            cuciPrefs.edit().putBoolean("cm_vis", next).apply()
            deps.onRefreshCuciPrefs()
        },
        onSelectBook = { bookId ->
            cuciPrefs.edit().putLong("cm_book_id", bookId).apply()
            deps.onRefreshCuciPrefs()
        },
        onCreateBook = { name ->
            val clean = name.trim()
            if (clean.isEmpty()) {
                false
            } else {
                cuciMoneyDao.upsertBook(
                    CuciBookEntity(
                        id = CuciMoneyHelpers.generateId(),
                        name = clean,
                        accountIdsJson = "[]"
                    )
                )
                true
            }
        },
        onDeleteBook = { bookId ->
            val books = cuciMoneyDao.getAllBooks()
            val curBookId = SubAppSnapshotLoader.resolveActiveBookId(
                books,
                deps.currentCuciMoneyState().currentBookId
            )
            val bookTrxs = cuciMoneyDao.getTransactionsByBook(bookId)
            when {
                books.size <= 1 -> "Minimal harus ada 1 buku"
                bookId == curBookId -> "Tidak dapat menghapus buku yang sedang aktif"
                bookTrxs.any { it.savingsPot != null } -> "Buku ini memiliki transaksi tabungan wishlist"
                else -> {
                    bookTrxs.forEach { t -> reverseBalanceDelta(cuciMoneyDao, t) }
                    cuciMoneyDao.deleteTransactionsByBook(bookId)
                    cuciMoneyDao.deleteMasterBudgetsByBook(bookId)
                    cuciMoneyDao.deleteBookById(bookId)
                    null
                }
            }
        },
        onToggleBudgetCollapsed = {
            val next = !deps.currentCuciMoneyState().budgetCollapsed
            cuciPrefs.edit().putBoolean("cm_budget_collapsed", next).apply()
            deps.onRefreshCuciPrefs()
        },
        onSaveTransaction = { editId, type, amount, title, categoryId, accountId, toAccountId, date, memberId ->
            val bookId = deps.currentCuciMoneyState().currentBookId
            if (amount <= 0L) return@CuciMoneyActions "Nominal harus lebih dari 0"

            if (editId != null) {
                val oldTrx = cuciMoneyDao.getTransactionById(editId)
                if (oldTrx?.savingsPot != null) {
                    return@CuciMoneyActions "Transaksi tabungan wishlist tidak dapat diedit"
                }
                if (oldTrx != null) {
                    reverseAndDeleteTransaction(cuciMoneyDao, oldTrx)
                }
            }

            if (type == "transfer") {
                val targetId = toAccountId ?: return@CuciMoneyActions "Pilih akun tujuan"
                if (targetId == accountId) return@CuciMoneyActions "Akun asal dan tujuan tidak boleh sama"
                val pair = CuciMoneyHelpers.buildTransferPair(
                    bookId = bookId,
                    amount = amount,
                    title = title,
                    fromAccountId = accountId,
                    toAccountId = targetId,
                    date = date,
                    memberId = memberId
                )
                cuciMoneyDao.executeTransferPair(pair.outTrx, pair.inTrx)
                saveLastAccForBook(bookId, accountId)
                null
            } else {
                val dir = if (type == "income") "in" else "out"
                val trx = CuciTransactionEntity(
                    id = CuciMoneyHelpers.generateId(),
                    bookId = bookId,
                    title = title,
                    amount = amount,
                    direction = dir,
                    categoryId = categoryId,
                    accountId = accountId,
                    date = date,
                    memberId = memberId,
                    transferPair = null,
                    createdAt = System.currentTimeMillis()
                )
                cuciMoneyDao.upsertTransaction(trx)
                cuciMoneyDao.adjustAccountBalance(accountId, if (dir == "in") amount else -amount)
                saveLastAccForBook(bookId, accountId)
                null
            }
        },
        onDeleteTransaction = { trxId ->
            val trx = cuciMoneyDao.getTransactionById(trxId) ?: return@CuciMoneyActions "Transaksi tidak ditemukan"
            if (trx.savingsPot != null) {
                return@CuciMoneyActions "Transaksi tabungan wishlist hanya dapat dikelola di menu Tabungan"
            }
            reverseAndDeleteTransaction(cuciMoneyDao, trx)
            null
        },
        onSaveAccount = { editId, name, type, icon, balance, notes, useInBook, includeAsset ->
            if (name.isBlank()) return@CuciMoneyActions "Nama akun wajib diisi"
            val activeBookId = deps.currentCuciMoneyState().currentBookId
            val existing = editId?.let { cuciMoneyDao.getAccountById(it) }
            val accId = existing?.id ?: CuciMoneyHelpers.generateId()
            cuciMoneyDao.upsertAccount(
                CuciAccountEntity(
                    id = accId,
                    name = name.trim(),
                    type = type,
                    icon = icon,
                    balance = balance,
                    notes = notes.trim(),
                    useInBook = useInBook,
                    includeAsset = includeAsset,
                    isSavings = existing?.isSavings ?: false
                )
            )
            val activeBook = cuciMoneyDao.getBookById(activeBookId)
            if (activeBook != null) {
                val ids = CuciMoneyHelpers.parseAccountIds(activeBook.accountIdsJson).toMutableList()
                if (useInBook && accId !in ids) ids.add(accId)
                else if (!useInBook) ids.removeAll { it == accId }
                cuciMoneyDao.upsertBook(activeBook.copy(accountIdsJson = CuciMoneyHelpers.encodeAccountIds(ids)))
            }
            null
        },
        onDeleteAccount = { accId ->
            val books = cuciMoneyDao.getAllBooks()
            books.forEach { b ->
                val ids = CuciMoneyHelpers.parseAccountIds(b.accountIdsJson)
                if (accId in ids) {
                    cuciMoneyDao.upsertBook(b.copy(accountIdsJson = CuciMoneyHelpers.encodeAccountIds(ids.filter { it != accId })))
                }
            }
            cuciMoneyDao.deleteAccountById(accId)
        },
        onSaveCategory = { editId, name, emoji, type ->
            val clean = name.trim()
            if (clean.isEmpty()) return@CuciMoneyActions null
            val existing = editId?.let { cuciMoneyDao.getCategoryById(it) }
            val id = existing?.id ?: CuciMoneyHelpers.generateId()
            val sortOrder = existing?.sortOrder ?: cuciMoneyDao.getAllCategories().size
            cuciMoneyDao.upsertCategory(
                CuciCategoryEntity(
                    id = id,
                    name = clean,
                    type = existing?.type ?: type,
                    emoji = emoji.ifBlank { "pin" },
                    sortOrder = sortOrder
                )
            )
            id
        },
        onDeleteCategory = { catId ->
            cuciMoneyDao.deleteCategoryById(catId)
        },
        onMoveCategory = { id, delta, filterType ->
            val all = cuciMoneyDao.getAllCategories().sortedBy { it.sortOrder }.toMutableList()
            val filtered = all.filter { it.type == filterType || it.type == "both" }
            val posInFiltered = filtered.indexOfFirst { it.id == id }
            val targetPos = posInFiltered + delta
            if (posInFiltered != -1 && targetPos in filtered.indices) {
                val a = filtered[posInFiltered]
                val b = filtered[targetPos]
                cuciMoneyDao.upsertCategories(
                    listOf(
                        a.copy(sortOrder = b.sortOrder),
                        b.copy(sortOrder = a.sortOrder)
                    )
                )
            }
        },
        onSaveMember = { editId, name, emoji ->
            val clean = name.trim()
            if (clean.isNotEmpty()) {
                val existing = editId?.let { cuciMoneyDao.getMemberById(it) }
                val id = existing?.id ?: "m_${CuciMoneyHelpers.generateId()}"
                val sortOrder = existing?.sortOrder ?: cuciMoneyDao.getAllMembers().size
                cuciMoneyDao.upsertMember(
                    CuciMemberEntity(
                        id = id,
                        name = clean,
                        emoji = emoji.ifBlank { "person" },
                        sortOrder = sortOrder
                    )
                )
            }
        },
        onDeleteMember = { memberId ->
            if (memberId != "m1") {
                cuciMoneyDao.deleteMemberById(memberId)
            }
        },
        onMoveMember = { id, delta ->
            val all = cuciMoneyDao.getAllMembers().sortedBy { it.sortOrder }
            val idx = all.indexOfFirst { it.id == id }
            val target = idx + delta
            if (idx != -1 && target in all.indices) {
                val a = all[idx]
                val b = all[target]
                cuciMoneyDao.upsertMembers(
                    listOf(
                        a.copy(sortOrder = b.sortOrder),
                        b.copy(sortOrder = a.sortOrder)
                    )
                )
            }
        },
        onSaveMasterBudget = { month, year, limitAmount, startDate, endDate, note ->
            if (limitAmount <= 0L) return@CuciMoneyActions "Nominal budget harus lebih dari 0"
            val bookId = deps.currentCuciMoneyState().currentBookId
            val existing = cuciMoneyDao.getAllMasterBudgets().firstOrNull {
                it.bookId == bookId && it.month == month && it.year == year
            }
            cuciMoneyDao.upsertMasterBudget(
                CuciMasterBudgetEntity(
                    id = existing?.id ?: CuciMoneyHelpers.generateId(),
                    bookId = bookId,
                    month = month,
                    year = year,
                    limitAmount = limitAmount,
                    startDate = startDate,
                    endDate = endDate,
                    note = note
                )
            )
            null
        },
        onDeleteMasterBudget = { month, year ->
            val bookId = deps.currentCuciMoneyState().currentBookId
            val existing = cuciMoneyDao.getAllMasterBudgets().firstOrNull {
                it.bookId == bookId && it.month == month && it.year == year
            }
            if (existing != null) cuciMoneyDao.deleteMasterBudgetById(existing.id)
        },
        onSaveWishlist = { editId, title, price, priority, image ->
            val existing = editId?.let { cuciMoneyDao.getWishlistById(it) }
            val id = existing?.id ?: "wish_${CuciMoneyHelpers.generateId()}"
            cuciMoneyDao.upsertWishlist(
                CuciWishlistEntity(
                    id = id,
                    title = title.trim(),
                    price = price,
                    priority = priority,
                    image = image,
                    status = existing?.status ?: "Belum",
                    saved = existing?.saved ?: 0L,
                    realizedAt = existing?.realizedAt,
                    realizedAmount = existing?.realizedAmount ?: 0L,
                    historyJson = existing?.historyJson ?: "[]",
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                )
            )
        },
        onDeleteWishlist = { wishId ->
            val wish = cuciMoneyDao.getWishlistById(wishId) ?: return@CuciMoneyActions "Wishlist tidak ditemukan"
            if (wish.saved > 0L) {
                return@CuciMoneyActions "Kembalikan saldo tabungan terlebih dahulu sebelum menghapus"
            }
            cuciMoneyDao.deleteWishlistById(wishId)
            null
        },
        onDepositWishlist = { wishId, accountId, amount ->
            RemSessionStore.depositToWishlist(
                cuciPrefs = cuciPrefs,
                db = deps.db,
                wishId = wishId,
                accountId = accountId,
                amount = amount,
                bookIdOverride = deps.currentCuciMoneyState().currentBookId
            )
        },
        onWithdrawWishlist = { wishId, accountId, realize, markDone ->
            RemSessionStore.withdrawWishlist(
                cuciPrefs = cuciPrefs,
                db = deps.db,
                wishId = wishId,
                accountId = accountId,
                realize = realize,
                markDone = markDone,
                bookIdOverride = deps.currentCuciMoneyState().currentBookId
            )
        },
        onExportCsv = {
            val base = deps.currentCuciMoneyState()
            val resolvedBookId = SubAppSnapshotLoader.resolveActiveBookId(
                cuciMoneyDao.getAllBooks(),
                base.currentBookId
            )
            val bookTrx = cuciMoneyDao.getTransactionsByBook(resolvedBookId)
            CuciMoneyHelpers.buildCsvExport(
                bookTrx,
                cuciMoneyDao.getAllCategories(),
                cuciMoneyDao.getAllAccounts()
            )
        },
        onExportBackupJson = {
            val base = deps.currentCuciMoneyState()
            val books = cuciMoneyDao.getAllBooks()
            CuciMoneyHelpers.buildBackupJson(
                base.copy(
                    books = books,
                    accounts = cuciMoneyDao.getAllAccounts(),
                    categories = cuciMoneyDao.getAllCategories(),
                    members = cuciMoneyDao.getAllMembers(),
                    transactions = cuciMoneyDao.getAllTransactions(),
                    masterBudgets = cuciMoneyDao.getAllMasterBudgets(),
                    wishlists = cuciMoneyDao.getAllWishlists(),
                    currentBookId = SubAppSnapshotLoader.resolveActiveBookId(books, base.currentBookId)
                )
            )
        },
        onImportBackupJson = { raw ->
            runCatching {
                val wrapper = CuciMoneyHelpers.parseBackupJson(raw)
                val books = wrapper.db.books.map {
                    CuciBookEntity(it.id, it.name, CuciMoneyHelpers.encodeAccountIds(it.accountIds))
                }.ifEmpty { CuciMoneyHelpers.DEFAULT_BOOKS }
                val accounts = wrapper.db.accounts.map {
                    CuciAccountEntity(it.id, it.name, it.type, it.icon, it.balance, it.notes, it.useInBook, it.includeAsset, it.isSavings)
                }.ifEmpty { CuciMoneyHelpers.DEFAULT_ACCOUNTS }
                val categories = wrapper.db.categories.mapIndexed { idx, c ->
                    CuciCategoryEntity(c.id, c.name, c.type, c.emoji, idx)
                }.ifEmpty { CuciMoneyHelpers.DEFAULT_CATEGORIES }
                val members = wrapper.db.members.mapIndexed { idx, m ->
                    CuciMemberEntity(m.id, m.name, m.emoji, idx)
                }.ifEmpty { CuciMoneyHelpers.DEFAULT_MEMBERS }
                val transactions = wrapper.db.transactions.map {
                    CuciTransactionEntity(it.id, it.bookId, it.title, it.amount, it.direction, it.categoryId, it.accountId, it.date, it.memberId, it.transferPair, it.savingsPot, it.createdAt)
                }
                val budgets = wrapper.masterBudgets.map {
                    CuciMasterBudgetEntity(it.id, it.bookId, it.month, it.year, it.limit, it.startDate, it.endDate, it.note)
                }
                val nowMs = System.currentTimeMillis()
                val wishlists = wrapper.savings.pots.values.map { p ->
                    CuciWishlistEntity(
                        id = p.wishId.ifBlank { "wish_${CuciMoneyHelpers.generateId()}" },
                        title = p.snap?.title ?: "Wishlist",
                        price = p.snap?.price ?: 0L,
                        priority = p.priority.ifBlank { "Nanti" },
                        image = p.snap?.image ?: "bag",
                        status = p.status?.takeIf { it.isNotBlank() }
                            ?: if (p.realizedAt != null) "Selesai" else "Belum",
                        saved = p.saved,
                        realizedAt = p.realizedAt,
                        realizedAmount = p.realizedAmount,
                        historyJson = CuciMoneyHelpers.encodeWishlistHistory(p.history),
                        createdAt = if (p.createdAt > 0L) p.createdAt else nowMs
                    )
                }
                cuciMoneyDao.replaceAllData(books, accounts, categories, members, transactions, budgets, wishlists)
                val validBookIds = books.map { it.id }.toSet()
                val targetBookId = wrapper.prefs?.currentBookId?.takeIf { it in validBookIds } ?: books.first().id
                cuciPrefs.edit().apply {
                    putLong("cm_book_id", targetBookId)
                    wrapper.prefs?.visibility?.let { putBoolean("cm_vis", it) }
                    wrapper.prefs?.budgetCollapsed?.let { putBoolean("cm_budget_collapsed", it) }
                    wrapper.prefs?.let { p ->
                        val encoded = runCatching { CuciMoneyHelpers.json.encodeToString(p.lastAccByBook) }.getOrDefault("{}")
                        putString("cm_last_acc", encoded)
                    }
                }.apply()
                deps.onRefreshCuciPrefs()
                transactions.size
            }
        },
        onResetAllData = deps.onResetCuciMoney,
        onSetAccountCardStyle = { accountId, styleId ->
            val raw = cuciPrefs.getString("cm_card_styles", "{}").orEmpty()
            val current = runCatching {
                CuciMoneyHelpers.json.decodeFromString<Map<Long, String>>(raw)
            }.getOrDefault(emptyMap()).toMutableMap()
            current[accountId] = styleId
            val encoded = runCatching {
                CuciMoneyHelpers.json.encodeToString(current)
            }.getOrDefault("{}")
            cuciPrefs.edit().putString("cm_card_styles", encoded).apply()
            deps.onRefreshCuciPrefs()
        },
        onRetryLoad = {
            deps.onRefreshCuciPrefs()
        },
        onLoadBookDateRange = { bookId, startDate, endDate ->
            cuciMoneyDao.getTransactionsByBookAndDateRange(bookId, startDate, endDate)
        },
        onLoadAccountHistoryThroughToday = { bookId, accountId, startDate ->
            // Use max ISO date so any future-dated transactions already reflected in account.balance are reversed accurately.
            cuciMoneyDao.getTransactionsByAccountAndDateRange(
                bookId = bookId,
                accountId = accountId,
                startDate = startDate,
                endDate = CuciMoneyHistoryHelpers.ACCOUNT_HISTORY_MAX_DATE
            )
        },
        onLoadCategoryTransactions = { bookId, categoryId, direction, startDate, endDate ->
            cuciMoneyDao.getTransactionsByBookCategoryAndDateRange(
                bookId = bookId,
                categoryId = categoryId,
                direction = direction,
                startDate = startDate,
                endDate = endDate
            )
        },
        onSearchBookTransactions = { bookId, query ->
            val q = query.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) {
                cuciMoneyDao.searchTransactionsInBook(bookId, "", 200)
            } else {
                val matchingCatIds = cuciMoneyDao.getAllCategories()
                    .filter { it.name.lowercase(Locale.ROOT).contains(q) }
                    .map { it.id }
                val matchingAccIds = cuciMoneyDao.getAllAccounts()
                    .filter { it.name.lowercase(Locale.ROOT).contains(q) }
                    .map { it.id }
                cuciMoneyDao.searchTransactionsInBookMatchingRefs(
                    bookId = bookId,
                    query = q,
                    categoryIds = matchingCatIds,
                    accountIds = matchingAccIds,
                    limit = 200
                )
            }
        },
        onLoadBookTransactionCount = { bookId ->
            cuciMoneyDao.countTransactionsByBook(bookId)
        },
        onLoadCategoryUsageCounts = { bookId ->
            cuciMoneyDao.countTransactionsByCategoryInBook(bookId)
                .associate { it.categoryId to it.count }
        },
        onLoadAllBookTransactions = { bookId ->
            cuciMoneyDao.getTransactionsByBookAll(bookId)
        },
        onLoadTransferPair = { pairId ->
            withContext(Dispatchers.IO) {
                cuciMoneyDao.getTransactionsByPair(pairId)
            }
        },
        onLoadAccountCurveHistoryThroughToday = { accountId, startDate ->
            withContext(Dispatchers.IO) {
                cuciMoneyDao.getTransactionsByAccountGlobalAndDateRange(
                    accountId = accountId,
                    startDate = startDate,
                    endDate = CuciMoneyHistoryHelpers.ACCOUNT_HISTORY_MAX_DATE
                )
            }
        },
        onLoadGlobalCategoryUsageCounts = {
            withContext(Dispatchers.IO) {
                cuciMoneyDao.countTransactionsByCategoryAllBooks()
                    .associate { it.categoryId to it.count }
            }
        }
    )
}

private suspend fun reverseBalanceDelta(dao: CuciMoneyDao, trx: CuciTransactionEntity) {
    val rev = if (trx.direction == "in") -trx.amount else trx.amount
    dao.adjustAccountBalance(trx.accountId, rev)
}

private suspend fun reverseAndDeleteTransaction(dao: CuciMoneyDao, trx: CuciTransactionEntity) {
    if (trx.transferPair != null) {
        val pairs = dao.getTransactionsByPair(trx.transferPair)
        pairs.forEach { reverseBalanceDelta(dao, it) }
        dao.deleteTransactionsByPair(trx.transferPair)
    } else {
        reverseBalanceDelta(dao, trx)
        dao.deleteTransactionById(trx.id)
    }
}
