package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.local.CuciBookEntity
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuUiState
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuUiState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubAppSnapshotLoaderTest {

    @Test
    fun resolveTurnSubAppContext_cachesWithinTurnAndReloadsAfterInvalidation() = runBlocking {
        // Review Focus #2: step 0 loads context, write tool invalidates cache, step 1 sees updated tx count
        var calls = 0
        val provider = object : SubAppContextProvider {
            override suspend fun loadContext(): SubAppContextSnapshot {
                calls++
                return SubAppContextSnapshot(
                    totalKronikCount = calls,
                    cuciMoneyState = CuciMoneyUiState(currentBookId = calls.toLong()),
                    linkkuState = LinkkuUiState(),
                    idekuState = IdekuUiState(),
                    dailyOsState = DailyOsUiState(),
                    kontenKuState = KontenKuUiState()
                )
            }
        }
        val cache = PromptTurnCache()
        val first = resolveTurnSubAppContext(cache, provider)
        val second = resolveTurnSubAppContext(cache, provider)
        assertEquals(1, calls)
        assertEquals(first, second)

        cache.invalidateSubAppContext()
        val afterWrite = resolveTurnSubAppContext(cache, provider)
        assertEquals(2, calls)
        assertEquals(2, afterWrite.totalKronikCount)
        assertEquals(2L, afterWrite.cuciMoneyState.currentBookId)
    }

    @Test
    fun invalidateSubAppContext_clearsModulesSliceAndKey() {
        val cache = PromptTurnCache()
        cache.modulesKey = true to setOf(RemPromptBuilder.FocusDomain.CUCI)
        cache.modulesSlice = CachedModulesSlice(
            modulesSection = "stale",
            preMatchedKronikTraces = emptyList()
        )
        cache.invalidateSubAppContext()
        assertNull(cache.subAppContext)
        assertNull(cache.modulesKey)
        assertNull(cache.modulesSlice)
        assertNull(cache.candidateJournals)
    }

    @Test
    fun resolveActiveBookId_fallsBackToFirstBookWhenSavedMissing() {
        val books = listOf(CuciBookEntity(id = 7L, name = "Utama"), CuciBookEntity(id = 8L, name = "Tabungan"))
        assertEquals(8L, SubAppSnapshotLoader.resolveActiveBookId(books, savedBookId = 8L))
        assertEquals(7L, SubAppSnapshotLoader.resolveActiveBookId(books, savedBookId = 999L))
        assertEquals(1L, SubAppSnapshotLoader.resolveActiveBookId(emptyList(), savedBookId = 999L))
    }
}
