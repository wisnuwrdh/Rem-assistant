package com.ecosystemku.assistant.ui.asisten

import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciBookEntity
import com.ecosystemku.assistant.data.local.CuciCategoryEntity
import com.ecosystemku.assistant.data.local.CuciMasterBudgetEntity
import com.ecosystemku.assistant.data.local.CuciMemberEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.CuciWishlistEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubAppSliceHelpersTest {

    @Test
    fun assembleCuciMoneyUiState_preservesValidBookAndFallsBackWhenDeleted() {
        val bundle = CuciMoneyPrimaryDbBundle(
            books = listOf(CuciBookEntity(id = 10L, name = "Bisnis")),
            accounts = emptyList(),
            categories = emptyList(),
            members = emptyList()
        )
        val prefs = CuciMoneyPrefsSnapshot(currentBookId = 999L, visibility = false)
        val state = SubAppSliceHelpers.assembleCuciMoneyState(bundle, emptyList(), emptyList(), emptyList(), prefs)
        assertEquals(10L, state.currentBookId)
        assertFalse(state.visibility)

        val validBundle = bundle.copy(
            books = listOf(
                CuciBookEntity(id = 10L, name = "Bisnis"),
                CuciBookEntity(id = 25L, name = "Personal")
            )
        )
        val preserved = SubAppSliceHelpers.assembleCuciMoneyState(
            validBundle,
            emptyList(),
            emptyList(),
            emptyList(),
            CuciMoneyPrefsSnapshot(currentBookId = 25L, visibility = true)
        )
        assertEquals(25L, preserved.currentBookId)
        assertTrue(preserved.visibility)
    }

    @Test
    fun assembleCuciMoneyUiState_propagatesTypedBundleAndPrefsAndEmptyFallback() {
        val account = CuciAccountEntity(id = 1L, name = "Dompet", balance = 50_000L)
        val category = CuciCategoryEntity(id = 2L, name = "Makan")
        val member = CuciMemberEntity(id = "m1", name = "Saya")
        val trx = CuciTransactionEntity(
            id = 3L,
            bookId = 10L,
            title = "Kopi",
            amount = 15_000L,
            direction = "out",
            categoryId = 2L,
            accountId = 1L,
            date = "2026-12-25"
        )
        val budget = CuciMasterBudgetEntity(id = 4L, bookId = 10L, month = 11, year = 2026, limitAmount = 1_000_000L)
        val wishlist = CuciWishlistEntity(id = "w1", title = "Keyboard", price = 500_000L)
        val prefs = CuciMoneyPrefsSnapshot(
            currentBookId = 10L,
            visibility = false,
            budgetCollapsed = true,
            lastAccByBook = mapOf(10L to 1L),
            cardStyles = mapOf(1L to "matte")
        )
        val state = SubAppSliceHelpers.assembleCuciMoneyState(
            primary = CuciMoneyPrimaryDbBundle(
                books = listOf(CuciBookEntity(id = 10L, name = "Utama")),
                accounts = listOf(account),
                categories = listOf(category),
                members = listOf(member)
            ),
            transactions = listOf(trx),
            masterBudgets = listOf(budget),
            wishlists = listOf(wishlist),
            prefs = prefs
        )
        assertEquals(listOf(account), state.accounts)
        assertEquals(listOf(category), state.categories)
        assertEquals(listOf(member), state.members)
        assertEquals(listOf(trx), state.transactions)
        assertEquals(listOf(budget), state.masterBudgets)
        assertEquals(listOf(wishlist), state.wishlists)
        assertEquals(10L, state.currentBookId)
        assertFalse(state.visibility)
        assertTrue(state.budgetCollapsed)
        assertEquals(mapOf(10L to 1L), state.lastAccByBook)
        assertEquals(mapOf(1L to "matte"), state.cardStyles)

        val emptyState = SubAppSliceHelpers.assembleCuciMoneyState(
            primary = CuciMoneyPrimaryDbBundle(emptyList(), emptyList(), emptyList(), emptyList()),
            transactions = emptyList(),
            masterBudgets = emptyList(),
            wishlists = emptyList(),
            prefs = CuciMoneyPrefsSnapshot(currentBookId = 77L)
        )
        assertEquals(1L, emptyState.currentBookId)
    }
}
