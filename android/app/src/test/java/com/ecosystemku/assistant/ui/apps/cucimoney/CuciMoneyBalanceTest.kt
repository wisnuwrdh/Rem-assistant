package com.ecosystemku.assistant.ui.apps.cucimoney

import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CuciMoneyBalanceTest {

    @Test
    fun buildTransferPairCreatesBalancedOutAndInTransactions() {
        val pair = CuciMoneyHelpers.buildTransferPair(
            pairId = 1000L,
            bookId = 1L,
            amount = 250_000L,
            title = "Top Up E-Wallet",
            fromAccountId = 2L,
            toAccountId = 3L,
            date = "2026-11-25",
            memberId = "m1",
            createdAt = 5000L
        )

        assertEquals(1000L, pair.outTrx.id)
        assertEquals("out", pair.outTrx.direction)
        assertEquals(2L, pair.outTrx.accountId)
        assertEquals(250_000L, pair.outTrx.amount)
        assertEquals(1000L, pair.outTrx.transferPair)
        assertEquals(12L, pair.outTrx.categoryId)

        assertEquals(1001L, pair.inTrx.id)
        assertEquals("in", pair.inTrx.direction)
        assertEquals(3L, pair.inTrx.accountId)
        assertEquals(250_000L, pair.inTrx.amount)
        assertEquals(1000L, pair.inTrx.transferPair)
        assertEquals(12L, pair.inTrx.categoryId)
    }

    @Test
    fun buildTransferPairRejectsSameAccountOrNonPositiveAmount() {
        assertThrows(IllegalArgumentException::class.java) {
            CuciMoneyHelpers.buildTransferPair(
                pairId = 10L,
                bookId = 1L,
                amount = 50_000L,
                title = "Invalid",
                fromAccountId = 2L,
                toAccountId = 2L,
                date = "2026-11-25"
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            CuciMoneyHelpers.buildTransferPair(
                pairId = 10L,
                bookId = 1L,
                amount = 0L,
                title = "Zero",
                fromAccountId = 1L,
                toAccountId = 2L,
                date = "2026-11-25"
            )
        }
    }

    @Test
    fun applyTransferPairBalancesUpdatesBothAccountsAndPreservesNetTotal() {
        val accounts = listOf(
            CuciAccountEntity(id = 1L, name = "Dompet", balance = 500_000L),
            CuciAccountEntity(id = 2L, name = "BCA", balance = 1_500_000L),
            CuciAccountEntity(id = 3L, name = "OVO", balance = 100_000L)
        )
        val pair = CuciMoneyHelpers.buildTransferPair(
            pairId = 200L,
            bookId = 1L,
            amount = 300_000L,
            title = "Transfer BCA -> OVO",
            fromAccountId = 2L,
            toAccountId = 3L,
            date = "2026-11-25"
        )

        val updated = CuciMoneyHelpers.applyTransferPairBalances(accounts, pair)
        assertEquals(500_000L, updated.first { it.id == 1L }.balance)
        assertEquals(1_200_000L, updated.first { it.id == 2L }.balance)
        assertEquals(400_000L, updated.first { it.id == 3L }.balance)
        assertEquals(accounts.sumOf { it.balance }, updated.sumOf { it.balance })

        val reverted = CuciMoneyHelpers.applyTransferPairBalances(updated, pair, revert = true)
        assertEquals(1_500_000L, reverted.first { it.id == 2L }.balance)
        assertEquals(100_000L, reverted.first { it.id == 3L }.balance)
    }

    @Test
    fun applyTransactionBalanceDeltaHandlesIncomeExpenseAndRevert() {
        val accounts = listOf(CuciAccountEntity(id = 1L, name = "Dompet", balance = 100_000L))
        val expense = CuciTransactionEntity(1L, 1L, "Kopi", 25_000L, "out", 2L, 1L, "2026-11-25")
        val income = CuciTransactionEntity(2L, 1L, "Bonus", 75_000L, "in", 9L, 1L, "2026-11-25")

        val afterExpense = CuciMoneyHelpers.applyTransactionBalanceDelta(accounts, expense)
        assertEquals(75_000L, afterExpense.single().balance)

        val afterIncome = CuciMoneyHelpers.applyTransactionBalanceDelta(afterExpense, income)
        assertEquals(150_000L, afterIncome.single().balance)

        val afterRevertExpense = CuciMoneyHelpers.applyTransactionBalanceDelta(afterIncome, expense, revert = true)
        assertEquals(175_000L, afterRevertExpense.single().balance)
    }
}
