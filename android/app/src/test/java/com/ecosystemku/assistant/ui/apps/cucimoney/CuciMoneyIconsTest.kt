package com.ecosystemku.assistant.ui.apps.cucimoney

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Fastfood
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.ShoppingBag
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CuciMoneyIconsTest {

    @Test
    fun defaultCategoriesAndMembersResolveToExpectedMaterialIcons() {
        val food = CuciMoneyHelpers.DEFAULT_CATEGORIES.first { it.id == 1L }
        val drink = CuciMoneyHelpers.DEFAULT_CATEGORIES.first { it.id == 2L }
        val invest = CuciMoneyHelpers.DEFAULT_CATEGORIES.first { it.id == 11L }
        val other = CuciMoneyHelpers.DEFAULT_CATEGORIES.first { it.id == 12L }

        assertEquals(Icons.Outlined.Restaurant, CuciMoneyHelpers.categoryIconVector(food.emoji))
        assertEquals(Icons.Outlined.Coffee, CuciMoneyHelpers.categoryIconVector(drink.emoji))
        assertEquals(Icons.AutoMirrored.Outlined.TrendingUp, CuciMoneyHelpers.categoryIconVector(invest.emoji))
        assertEquals(Icons.Outlined.PushPin, CuciMoneyHelpers.categoryIconVector(other.emoji))

        val selfMember = CuciMoneyHelpers.DEFAULT_MEMBERS.first()
        assertEquals(Icons.Outlined.Person, CuciMoneyHelpers.memberIconVector(selfMember.emoji))
    }

    @Test
    fun legacyEmojisMapBackwardCompatiblyToMaterialIcons() {
        assertEquals("fastfood", CuciMoneyHelpers.normalizeCategoryIconKey("🍔"))
        assertEquals(Icons.Outlined.Fastfood, CuciMoneyHelpers.categoryIconVector("🍔"))
        assertEquals("coffee", CuciMoneyHelpers.normalizeCategoryIconKey("☕"))
        assertEquals(Icons.Outlined.Coffee, CuciMoneyHelpers.categoryIconVector("☕"))
        assertEquals("pin", CuciMoneyHelpers.normalizeCategoryIconKey("📌"))
        assertEquals(Icons.Outlined.PushPin, CuciMoneyHelpers.categoryIconVector("📌"))

        assertEquals("person", CuciMoneyHelpers.normalizeMemberIconKey("😄"))
        assertEquals(Icons.Outlined.Person, CuciMoneyHelpers.memberIconVector("😄"))

        assertEquals("payments", CuciMoneyHelpers.normalizeAccountCustomIconKey("💵"))
        assertEquals("savings", CuciMoneyHelpers.normalizeAccountCustomIconKey("🐷"))
        assertNull(CuciMoneyHelpers.normalizeAccountCustomIconKey(null))
        assertNull(CuciMoneyHelpers.normalizeAccountCustomIconKey(""))
    }

    @Test
    fun accountAndWishlistIconsFallbackGracefully() {
        assertEquals(Icons.Outlined.AccountBalanceWallet, CuciMoneyHelpers.accountIconVector(null))
        assertEquals(
            Icons.Outlined.Payments,
            CuciMoneyHelpers.accountIconVector(CuciAccountEntity(1L, "Dompet", "cash"))
        )
        assertEquals(
            Icons.Outlined.AccountBalance,
            CuciMoneyHelpers.accountIconVector(CuciAccountEntity(2L, "BCA", "bank"))
        )
        assertEquals(
            Icons.Outlined.Savings,
            CuciMoneyHelpers.accountIconVector(CuciAccountEntity(3L, "Tabungan", "saving", "🐷"))
        )
        assertEquals(Icons.Outlined.ShoppingBag, CuciMoneyHelpers.svIconVector("bag"))
        assertEquals(Icons.Outlined.ShoppingBag, CuciMoneyHelpers.svIconVector("unknown_key"))
        assertEquals(Icons.Outlined.PushPin, CuciMoneyHelpers.categoryIconVector("unknown_emoji"))
        assertEquals(Icons.Outlined.Person, CuciMoneyHelpers.memberIconVector("unknown_emoji"))
    }
}
