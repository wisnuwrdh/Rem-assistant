package com.ecosystemku.assistant.data.local

import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BoundedLruCacheTest {

    @Test
    fun evictsLeastRecentlyAccessedEntryBeyondCapacity() {
        val cache = BoundedLruCache<String, Int>(maxEntries = 3)
        cache.put("a", 1)
        cache.put("b", 2)
        cache.put("c", 3)

        // Accessing "a" promotes it ahead of "b" and "c" in access order
        assertEquals(1, cache.get("a"))

        cache.put("d", 4)
        assertEquals(3, cache.size())
        assertEquals(1, cache.get("a"))
        assertNull(cache.get("b"))
        assertEquals(3, cache.get("c"))
        assertEquals(4, cache.get("d"))
    }

    @Test
    fun getOrPutMemoizesAndClearEmptiesEntries() {
        val cache = BoundedLruCache<String, String>(maxEntries = 2)
        var evaluations = 0

        val first = cache.getOrPut("key1") {
            evaluations++
            "val1"
        }
        val second = cache.getOrPut("key1") {
            evaluations++
            "should_not_run"
        }

        assertEquals("val1", first)
        assertEquals("val1", second)
        assertEquals(1, evaluations)

        cache.clear()
        assertEquals(0, cache.size())
        assertNull(cache.get("key1"))
    }

    @Test
    fun rejectsNonPositiveMaxEntries() {
        assertThrows(IllegalArgumentException::class.java) {
            BoundedLruCache<String, Int>(0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BoundedLruCache<String, Int>(-5)
        }
    }

    @Test
    fun modelHelpersInitializeAndCacheJsonDecodingInPlainJvmTests() {
        assertEquals(listOf(1, 3, 5), DailyOsHelpers.parseActiveDays("[1,3,5,3,9]"))
        assertEquals(listOf(10L, 20L), CuciMoneyHelpers.parseAccountIds("[10, 20]"))
        assertEquals(listOf("kotlin", "compose"), LinkkuHelpers.parseTags("""[" kotlin ", "", "compose"]"""))
        assertEquals(emptyList<String>(), LinkkuHelpers.parseTags("[]"))
    }
}
