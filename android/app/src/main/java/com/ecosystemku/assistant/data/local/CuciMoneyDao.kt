package com.ecosystemku.assistant.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.util.Locale

data class CuciCategoryCountRow(
    val categoryId: Long,
    val count: Int
)

@Dao
interface CuciMoneyDao {

    // ── Observe Flows ───────────────────────────────────────────────────────
    @Query("SELECT * FROM cuci_books ORDER BY id ASC")
    fun observeBooks(): Flow<List<CuciBookEntity>>

    @Query("SELECT * FROM cuci_accounts ORDER BY isSavings ASC, id ASC")
    fun observeAccounts(): Flow<List<CuciAccountEntity>>

    @Query("SELECT * FROM cuci_categories ORDER BY sortOrder ASC, id ASC")
    fun observeCategories(): Flow<List<CuciCategoryEntity>>

    @Query("SELECT * FROM cuci_members ORDER BY sortOrder ASC, id ASC")
    fun observeMembers(): Flow<List<CuciMemberEntity>>

    @Query("SELECT * FROM cuci_transactions ORDER BY date DESC, createdAt DESC")
    fun observeTransactions(): Flow<List<CuciTransactionEntity>>

    @Query(
        """
        SELECT * FROM cuci_transactions
        WHERE bookId = :bookId AND date >= :minDate
        ORDER BY date DESC, createdAt DESC
        """
    )
    fun observeTransactionsForBookSince(
        bookId: Long,
        minDate: String
    ): Flow<List<CuciTransactionEntity>>

    @Query("SELECT * FROM cuci_master_budgets ORDER BY year DESC, month DESC")
    fun observeMasterBudgets(): Flow<List<CuciMasterBudgetEntity>>

    @Query("SELECT * FROM cuci_wishlists ORDER BY createdAt DESC")
    fun observeWishlists(): Flow<List<CuciWishlistEntity>>

    // ── Suspend Getters ─────────────────────────────────────────────────────
    @Query("SELECT * FROM cuci_books ORDER BY id ASC")
    suspend fun getAllBooks(): List<CuciBookEntity>

    @Query("SELECT * FROM cuci_books WHERE id = :id LIMIT 1")
    suspend fun getBookById(id: Long): CuciBookEntity?

    @Query("SELECT * FROM cuci_accounts ORDER BY isSavings ASC, id ASC")
    suspend fun getAllAccounts(): List<CuciAccountEntity>

    @Query("SELECT * FROM cuci_accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: Long): CuciAccountEntity?

    @Query("SELECT * FROM cuci_categories ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllCategories(): List<CuciCategoryEntity>

    @Query("SELECT * FROM cuci_categories WHERE id = :id LIMIT 1")
    suspend fun getCategoryById(id: Long): CuciCategoryEntity?

    @Query("SELECT * FROM cuci_members ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllMembers(): List<CuciMemberEntity>

    @Query("SELECT * FROM cuci_members WHERE id = :id LIMIT 1")
    suspend fun getMemberById(id: String): CuciMemberEntity?

    @Query("SELECT * FROM cuci_transactions ORDER BY date DESC, createdAt DESC")
    suspend fun getAllTransactions(): List<CuciTransactionEntity>

    @Query("SELECT * FROM cuci_transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: Long): CuciTransactionEntity?

    @Query("SELECT * FROM cuci_transactions WHERE transferPair = :pairId")
    suspend fun getTransactionsByPair(pairId: Long): List<CuciTransactionEntity>

    @Query("SELECT * FROM cuci_transactions WHERE bookId = :bookId")
    suspend fun getTransactionsByBook(bookId: Long): List<CuciTransactionEntity>

    @Query(
        """
        SELECT * FROM cuci_transactions
        WHERE bookId = :bookId
        ORDER BY date DESC, createdAt DESC
        """
    )
    suspend fun getTransactionsByBookAll(bookId: Long): List<CuciTransactionEntity>

    @Query(
        """
        SELECT * FROM cuci_transactions
        WHERE bookId = :bookId AND date >= :startDate AND date <= :endDate
        ORDER BY date DESC, createdAt DESC
        """
    )
    suspend fun getTransactionsByBookAndDateRange(
        bookId: Long,
        startDate: String,
        endDate: String
    ): List<CuciTransactionEntity>

    @Query(
        """
        SELECT * FROM cuci_transactions
        WHERE bookId = :bookId AND accountId = :accountId AND date >= :startDate AND date <= :endDate
        ORDER BY date DESC, createdAt DESC
        """
    )
    suspend fun getTransactionsByAccountAndDateRange(
        bookId: Long,
        accountId: Long,
        startDate: String,
        endDate: String
    ): List<CuciTransactionEntity>

    @Query(
        """
        SELECT * FROM cuci_transactions
        WHERE accountId = :accountId AND date >= :startDate AND date <= :endDate
        ORDER BY date DESC, createdAt DESC
        """
    )
    suspend fun getTransactionsByAccountGlobalAndDateRange(
        accountId: Long,
        startDate: String,
        endDate: String
    ): List<CuciTransactionEntity>

    @Query(
        """
        SELECT * FROM cuci_transactions
        WHERE bookId = :bookId
          AND categoryId = :categoryId
          AND direction = :direction
          AND transferPair IS NULL
          AND (:startDate IS NULL OR date >= :startDate)
          AND (:endDate IS NULL OR date <= :endDate)
        ORDER BY date DESC, createdAt DESC
        """
    )
    suspend fun getTransactionsByBookCategoryAndDateRange(
        bookId: Long,
        categoryId: Long,
        direction: String,
        startDate: String?,
        endDate: String?
    ): List<CuciTransactionEntity>

    @Query(
        """
        SELECT * FROM cuci_transactions
        WHERE bookId = :bookId
          AND (
            :pattern = ''
            OR LOWER(title) LIKE :pattern ESCAPE '\'
            OR (:hasCatFilter = 1 AND categoryId IN (:categoryIds))
            OR (:hasAccFilter = 1 AND accountId IN (:accountIds))
          )
        ORDER BY date DESC, createdAt DESC
        LIMIT :limit
        """
    )
    suspend fun searchTransactionsInBookRaw(
        bookId: Long,
        pattern: String,
        hasCatFilter: Int,
        categoryIds: List<Long>,
        hasAccFilter: Int,
        accountIds: List<Long>,
        limit: Int
    ): List<CuciTransactionEntity>

    suspend fun searchTransactionsInBook(
        bookId: Long,
        query: String,
        limit: Int = 200
    ): List<CuciTransactionEntity> = searchTransactionsInBookMatchingRefs(
        bookId = bookId,
        query = query,
        categoryIds = emptyList(),
        accountIds = emptyList(),
        limit = limit
    )

    suspend fun searchTransactionsInBookMatchingRefs(
        bookId: Long,
        query: String,
        categoryIds: List<Long>,
        accountIds: List<Long>,
        limit: Int = 200
    ): List<CuciTransactionEntity> {
        val clean = query.trim().lowercase(Locale.ROOT)
        val pattern = if (clean.isEmpty()) "" else "%${escapeLikePattern(clean)}%"
        return searchTransactionsInBookRaw(
            bookId = bookId,
            pattern = pattern,
            hasCatFilter = if (categoryIds.isEmpty()) 0 else 1,
            categoryIds = if (categoryIds.isEmpty()) listOf(-1L) else categoryIds,
            hasAccFilter = if (accountIds.isEmpty()) 0 else 1,
            accountIds = if (accountIds.isEmpty()) listOf(-1L) else accountIds,
            limit = limit
        )
    }

    @Query("SELECT COUNT(*) FROM cuci_transactions WHERE bookId = :bookId")
    suspend fun countTransactionsByBook(bookId: Long): Int

    @Query(
        """
        SELECT categoryId, COUNT(*) AS count
        FROM cuci_transactions
        WHERE bookId = :bookId
        GROUP BY categoryId
        """
    )
    suspend fun countTransactionsByCategoryInBook(bookId: Long): List<CuciCategoryCountRow>

    @Query(
        """
        SELECT categoryId, COUNT(*) AS count
        FROM cuci_transactions
        GROUP BY categoryId
        """
    )
    suspend fun countTransactionsByCategoryAllBooks(): List<CuciCategoryCountRow>

    @Query("SELECT * FROM cuci_master_budgets ORDER BY year DESC, month DESC")
    suspend fun getAllMasterBudgets(): List<CuciMasterBudgetEntity>

    @Query("SELECT * FROM cuci_wishlists ORDER BY createdAt DESC")
    suspend fun getAllWishlists(): List<CuciWishlistEntity>

    @Query("SELECT * FROM cuci_wishlists WHERE id = :id LIMIT 1")
    suspend fun getWishlistById(id: String): CuciWishlistEntity?

    // ── Upserts ─────────────────────────────────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBook(book: CuciBookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBooks(books: List<CuciBookEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: CuciAccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccounts(accounts: List<CuciAccountEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CuciCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CuciCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMember(member: CuciMemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMembers(members: List<CuciMemberEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(transaction: CuciTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactions(transactions: List<CuciTransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMasterBudget(budget: CuciMasterBudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMasterBudgets(budgets: List<CuciMasterBudgetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWishlist(wishlist: CuciWishlistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWishlists(wishlists: List<CuciWishlistEntity>)

    // ── Balance Adjustment ──────────────────────────────────────────────────
    @Query("UPDATE cuci_accounts SET balance = balance + :delta WHERE id = :accountId")
    suspend fun adjustAccountBalance(accountId: Long, delta: Long)

    @Transaction
    suspend fun executeTransferPair(
        outTrx: CuciTransactionEntity,
        inTrx: CuciTransactionEntity
    ) {
        upsertTransactions(listOf(outTrx, inTrx))
        adjustAccountBalance(outTrx.accountId, -outTrx.amount)
        adjustAccountBalance(inTrx.accountId, inTrx.amount)
    }

    // ── Deletes ─────────────────────────────────────────────────────────────
    @Query("DELETE FROM cuci_books WHERE id = :id")
    suspend fun deleteBookById(id: Long)

    @Query("DELETE FROM cuci_accounts WHERE id = :id")
    suspend fun deleteAccountById(id: Long)

    @Query("DELETE FROM cuci_categories WHERE id = :id")
    suspend fun deleteCategoryById(id: Long)

    @Query("DELETE FROM cuci_members WHERE id = :id")
    suspend fun deleteMemberById(id: String)

    @Query("DELETE FROM cuci_transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: Long)

    @Query("DELETE FROM cuci_transactions WHERE transferPair = :pairId")
    suspend fun deleteTransactionsByPair(pairId: Long)

    @Query("DELETE FROM cuci_transactions WHERE bookId = :bookId")
    suspend fun deleteTransactionsByBook(bookId: Long)

    @Query("DELETE FROM cuci_master_budgets WHERE id = :id")
    suspend fun deleteMasterBudgetById(id: Long)

    @Query("DELETE FROM cuci_master_budgets WHERE bookId = :bookId")
    suspend fun deleteMasterBudgetsByBook(bookId: Long)

    @Query("DELETE FROM cuci_wishlists WHERE id = :id")
    suspend fun deleteWishlistById(id: String)

    @Query("DELETE FROM cuci_books")
    suspend fun clearAllBooks()

    @Query("DELETE FROM cuci_accounts")
    suspend fun clearAllAccounts()

    @Query("DELETE FROM cuci_categories")
    suspend fun clearAllCategories()

    @Query("DELETE FROM cuci_members")
    suspend fun clearAllMembers()

    @Query("DELETE FROM cuci_transactions")
    suspend fun clearAllTransactions()

    @Query("DELETE FROM cuci_master_budgets")
    suspend fun clearAllMasterBudgets()

    @Query("DELETE FROM cuci_wishlists")
    suspend fun clearAllWishlists()

    @Transaction
    suspend fun replaceAllData(
        books: List<CuciBookEntity>,
        accounts: List<CuciAccountEntity>,
        categories: List<CuciCategoryEntity>,
        members: List<CuciMemberEntity>,
        transactions: List<CuciTransactionEntity>,
        budgets: List<CuciMasterBudgetEntity>,
        wishlists: List<CuciWishlistEntity>
    ) {
        clearAllTransactions()
        clearAllMasterBudgets()
        clearAllWishlists()
        clearAllMembers()
        clearAllCategories()
        clearAllAccounts()
        clearAllBooks()

        if (books.isNotEmpty()) upsertBooks(books)
        if (accounts.isNotEmpty()) upsertAccounts(accounts)
        if (categories.isNotEmpty()) upsertCategories(categories)
        if (members.isNotEmpty()) upsertMembers(members)
        if (transactions.isNotEmpty()) upsertTransactions(transactions)
        if (budgets.isNotEmpty()) upsertMasterBudgets(budgets)
        if (wishlists.isNotEmpty()) upsertWishlists(wishlists)
    }
}

private fun escapeLikePattern(raw: String): String =
    raw.replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")
