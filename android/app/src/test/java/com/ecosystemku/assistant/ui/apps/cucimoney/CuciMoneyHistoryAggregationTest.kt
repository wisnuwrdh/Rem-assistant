package com.ecosystemku.assistant.ui.apps.cucimoney

import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

class CuciMoneyHistoryAggregationTest {

    @Test
    fun computeAccountSixMonthCurve_staysExactWhenViewingPastMonthWithNewerTransactions() {
        // Review Focus #5: currentBalance=1_000_000 today (2026-12); +200k in 2026-12, -300k in 2026-11
        // End of 2026-11 balance MUST be 800_000, end of 2026-10 MUST be 1_100_000
        val trxs = listOf(
            CuciTransactionEntity(
                id = 1L,
                bookId = 1L,
                title = "Gaji",
                amount = 200_000L,
                direction = "in",
                categoryId = 1L,
                accountId = 5L,
                date = "2026-12-05"
            ),
            CuciTransactionEntity(
                id = 2L,
                bookId = 1L,
                title = "Belanja",
                amount = 300_000L,
                direction = "out",
                categoryId = 2L,
                accountId = 5L,
                date = "2026-11-10"
            )
        )
        val curve = CuciMoneyHistoryHelpers.computeAccountSixMonthCurve(
            currentBalance = 1_000_000L,
            accountId = 5L,
            transactionsThroughToday = trxs,
            referenceMonth = YearMonth.of(2026, 11)
        )
        assertEquals(6, curve.size)
        assertEquals(YearMonth.of(2026, 6), curve.first().first)
        assertEquals(YearMonth.of(2026, 11), curve.last().first)
        assertEquals(800_000L, curve.last().second) // 2026-11 end balance
        assertEquals(1_100_000L, curve[curve.size - 2].second) // 2026-10 end balance
    }

    @Test
    fun computeWindowStartDate_coversAtLeast90DaysAnchoredToMonthStart() {
        assertEquals(
            "2026-09-01",
            CuciMoneyHistoryHelpers.computeWindowStartDate(LocalDate.of(2026, 12, 25))
        )

        val febBoundary = LocalDate.of(2026, 5, 1)
        val start = LocalDate.parse(CuciMoneyHistoryHelpers.computeWindowStartDate(febBoundary))
        assertEquals(1, start.dayOfMonth)
        assertTrue(ChronoUnit.DAYS.between(start, febBoundary) >= 90L)
    }

    @Test
    fun computeAccountSixMonthCurve_ignoresOtherAccountsAndPreservesTransfersAndNegatives() {
        val trxs = listOf(
            CuciTransactionEntity(
                id = 10L,
                bookId = 1L,
                title = "Transfer keluar",
                amount = 150_000L,
                direction = "out",
                categoryId = 12L,
                accountId = 5L,
                date = "2026-12-02",
                transferPair = 10L
            ),
            CuciTransactionEntity(
                id = 11L,
                bookId = 1L,
                title = "Transfer masuk akun lain",
                amount = 150_000L,
                direction = "in",
                categoryId = 12L,
                accountId = 99L,
                date = "2026-12-02",
                transferPair = 10L
            ),
            CuciTransactionEntity(
                id = 12L,
                bookId = 1L,
                title = "Kredit besar",
                amount = 200_000L,
                direction = "out",
                categoryId = 4L,
                accountId = 5L,
                date = "2026-10-15"
            ),
            CuciTransactionEntity(
                id = 13L,
                bookId = 1L,
                title = "Tanggal tidak valid",
                amount = 999_999L,
                direction = "in",
                categoryId = 9L,
                accountId = 5L,
                date = "invalid"
            )
        )
        // currentBalance = -100_000 after Dec -150k transfer out -> Nov end = +50_000
        // Oct had -200k -> Sep end = +250_000
        val curve = CuciMoneyHistoryHelpers.computeAccountSixMonthCurve(
            currentBalance = -100_000L,
            accountId = 5L,
            transactionsThroughToday = trxs,
            referenceMonth = YearMonth.of(2026, 12)
        )
        assertEquals(6, curve.size)
        assertEquals(-100_000L, curve[5].second) // 2026-12
        assertEquals(50_000L, curve[4].second) // 2026-11
        assertEquals(50_000L, curve[3].second) // 2026-10
        assertEquals(250_000L, curve[2].second) // 2026-09
    }

    @Test
    fun dateRangeHelpers_returnExactIsoBounds() {
        assertEquals(
            "2026-02-01" to "2026-02-28",
            CuciMoneyHistoryHelpers.monthDateRange(2026, 1)
        )
        assertEquals(
            "2024-02-01" to "2024-02-29",
            CuciMoneyHistoryHelpers.monthDateRange(2024, 1)
        )
        assertEquals(
            "2026-01-01" to "2026-12-31",
            CuciMoneyHistoryHelpers.yearDateRange(2026)
        )
        assertEquals(
            "2026-06-01",
            CuciMoneyHistoryHelpers.sixMonthStartDate(2026, 10)
        )
    }

    @Test
    fun computeAccountSixMonthCurve_includesCrossBookTransactionsForSharedAccount() {
        // Shared accountId = 5L mutated across bookId = 1L and bookId = 2L
        // currentBalance = 1_200_000L today (2026-12):
        // Dec global net = +300k (book 1) - 200k (book 2) = +100k -> Nov end = 1_100_000L
        // Nov global net = -100k (book 1) + 500k (book 2) = +400k -> Oct end = 700_000L
        val globalTrxs = listOf(
            CuciTransactionEntity(
                id = 21L,
                bookId = 1L,
                title = "Gaji Book 1",
                amount = 300_000L,
                direction = "in",
                categoryId = 9L,
                accountId = 5L,
                date = "2026-12-05"
            ),
            CuciTransactionEntity(
                id = 22L,
                bookId = 2L,
                title = "Operasional Book 2",
                amount = 200_000L,
                direction = "out",
                categoryId = 4L,
                accountId = 5L,
                date = "2026-12-12"
            ),
            CuciTransactionEntity(
                id = 23L,
                bookId = 1L,
                title = "Makan Book 1",
                amount = 100_000L,
                direction = "out",
                categoryId = 1L,
                accountId = 5L,
                date = "2026-11-10"
            ),
            CuciTransactionEntity(
                id = 24L,
                bookId = 2L,
                title = "Invoice Book 2",
                amount = 500_000L,
                direction = "in",
                categoryId = 10L,
                accountId = 5L,
                date = "2026-11-20"
            )
        )
        val curve = CuciMoneyHistoryHelpers.computeAccountSixMonthCurve(
            currentBalance = 1_200_000L,
            accountId = 5L,
            transactionsThroughToday = globalTrxs,
            referenceMonth = YearMonth.of(2026, 11)
        )
        assertEquals(6, curve.size)
        assertEquals(1_100_000L, curve.last().second) // 2026-11 end balance
        assertEquals(700_000L, curve[curve.size - 2].second) // 2026-10 end balance
    }
}
