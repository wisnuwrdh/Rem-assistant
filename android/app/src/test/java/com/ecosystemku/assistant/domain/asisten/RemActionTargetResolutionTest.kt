package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.data.local.LinkkuLinkEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemActionTargetResolutionTest {

    @Test
    fun linkkuTargetResolutionIsolatesPrivateBookmarksCompletely() {
        val links = listOf(
            LinkkuLinkEntity(
                id = "priv_1",
                url = "https://secret.example.com",
                title = "Catatan Rahasia",
                isPrivate = true
            ),
            LinkkuLinkEntity(
                id = "pub_1",
                url = "https://kotlinlang.org/docs",
                title = "Kotlin Docs",
                isPrivate = false
            ),
            LinkkuLinkEntity(
                id = "pub_2",
                url = "https://developer.android.com/compose",
                title = "Compose Guide",
                isPrivate = false
            ),
            LinkkuLinkEntity(
                id = "pub_3",
                url = "https://developer.android.com/room",
                title = "Room Guide",
                isPrivate = false
            )
        )

        // Private bookmark must never resolve even by exact ID, URL, or title
        assertEquals(TargetResolution.NotFound, RemActionDispatcher.resolveLinkkuPublicTarget("priv_1", links))
        assertEquals(TargetResolution.NotFound, RemActionDispatcher.resolveLinkkuPublicTarget("https://secret.example.com", links))
        assertEquals(TargetResolution.NotFound, RemActionDispatcher.resolveLinkkuPublicTarget("Catatan Rahasia", links))

        // Public bookmark resolves by ID, URL, or exact title
        val byId = RemActionDispatcher.resolveLinkkuPublicTarget("pub_1", links) as TargetResolution.Found
        assertEquals("pub_1", byId.item.id)

        val byUrl = RemActionDispatcher.resolveLinkkuPublicTarget("https://kotlinlang.org/docs/", links) as TargetResolution.Found
        assertEquals("pub_1", byUrl.item.id)

        // Partial match hitting multiple public bookmarks returns Ambiguous
        val ambiguous = RemActionDispatcher.resolveLinkkuPublicTarget("Guide", links)
        assertTrue(ambiguous is TargetResolution.Ambiguous)
        assertEquals(2, (ambiguous as TargetResolution.Ambiguous).candidates.size)
    }

    @Test
    fun dailyOsHabitResolutionPrefersActiveAndDetectsAmbiguity() {
        val habits = listOf(
            DailyOsHabitEntity(id = "hab_1", name = "Olahraga Pagi", archived = false),
            DailyOsHabitEntity(id = "hab_2", name = "Olahraga Malam", archived = false),
            DailyOsHabitEntity(id = "hab_3", name = "Baca Buku", archived = true)
        )

        val byId = RemActionDispatcher.resolveDailyOsHabitTarget("hab_2", habits) as TargetResolution.Found
        assertEquals("Olahraga Malam", byId.item.name)

        val exact = RemActionDispatcher.resolveDailyOsHabitTarget("Olahraga Pagi", habits) as TargetResolution.Found
        assertEquals("hab_1", exact.item.id)

        val ambiguous = RemActionDispatcher.resolveDailyOsHabitTarget("Olahraga", habits)
        assertTrue(ambiguous is TargetResolution.Ambiguous)
        assertEquals(2, (ambiguous as TargetResolution.Ambiguous).candidates.size)

        val archivedFallback = RemActionDispatcher.resolveDailyOsHabitTarget("Baca Buku", habits) as TargetResolution.Found
        assertEquals("hab_3", archivedFallback.item.id)

        assertEquals(TargetResolution.NotFound, RemActionDispatcher.resolveDailyOsHabitTarget("", habits))
    }

    @Test
    fun cuciTransferAccountResolutionIgnoresSavingsAndDetectsAmbiguity() {
        val dompet = CuciAccountEntity(id = 1L, name = "Dompet", isSavings = false)
        val bca = CuciAccountEntity(id = 2L, name = "BCA Personal", isSavings = false)
        val bcaBisnis = CuciAccountEntity(id = 3L, name = "BCA Bisnis", isSavings = false)
        val pot = CuciAccountEntity(id = 4L, name = "Tabungan BCA", isSavings = true)

        val bookAccs = listOf(dompet, bca, pot)
        val allAccs = listOf(dompet, bca, bcaBisnis, pot)

        // Exact/partial match in active book wins without colliding with savings pot or other book
        val bcaRes = RemActionDispatcher.resolveCuciTransferAccount("BCA", bookAccs, allAccs) as TargetResolution.Found
        assertEquals(2L, bcaRes.item.id)

        // Savings pot must never be resolved as a transfer account
        assertEquals(TargetResolution.NotFound, RemActionDispatcher.resolveCuciTransferAccount("Tabungan BCA", bookAccs, allAccs))

        // Ambiguous when searching across all accounts with empty book match
        val ambigRes = RemActionDispatcher.resolveCuciTransferAccount("BCA", listOf(dompet), allAccs)
        assertTrue(ambigRes is TargetResolution.Ambiguous)
        assertEquals(2, (ambigRes as TargetResolution.Ambiguous).candidates.size)
    }

    @Test
    fun orchestratorSuppressChatAudioRespectsExplicitOverride() {
        val baseSnapshot = OrchestratorSnapshot(
            profileName = "Wisnu",
            memoryProfile = com.ecosystemku.assistant.data.network.MemoryProfileData(),
            isMuted = false,
            autoLearnMemory = false,
            kgMicroQuestionsEnabled = false,
            skillsEnabled = false,
            currentExpression = "none",
            totalKronikCount = 0,
            cuciMoneyState = com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState(),
            linkkuState = com.ecosystemku.assistant.ui.apps.linkku.LinkkuUiState(),
            idekuState = com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState(),
            dailyOsState = com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState(),
            deviceLocationOptIn = false,
            toolCallMode = com.ecosystemku.assistant.data.network.ToolCallMode.AUTO,
            maxTokens = 1800,
            isStageHidden = true
        )
        org.junit.Assert.assertFalse(baseSnapshot.suppressChatAudio)
        val suppressedSnapshot = baseSnapshot.copy(suppressChatAudio = true)
        assertTrue(suppressedSnapshot.suppressChatAudio)

        val defaultDispatch = ActionDispatchResult()
        org.junit.Assert.assertFalse(defaultDispatch.didLaunchExternalIntent)
    }
}
