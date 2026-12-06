package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.data.local.KontenKuDao
import com.ecosystemku.assistant.data.skills.ActiveRemSkill
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KontenKuSearchEngineTest {

    @Test
    fun searchKontenHandlesEmptyAndPunctuationQueriesWithoutFtsCrash() = runBlocking {
        val dao = FakeKontenKuDao(
            initialItems = listOf(
                ContentItemEntity(
                    id = 1L,
                    title = "Cara Atur Gaji Pertama",
                    platform = "TikTok",
                    format = "Video",
                    pillar = "Finansial Pemula",
                    funnel = "TOFU",
                    hook = "Jangan tunggu gaji naik baru nabung",
                    body = "Langkah 50/30/20 sederhana.",
                    updatedAt = 2_000L
                ),
                ContentItemEntity(
                    id = 2L,
                    title = "Ide Setup Meja Kerja",
                    platform = "Instagram",
                    format = "Reels",
                    pillar = "Produktivitas",
                    funnel = "TOFU",
                    hook = "Meja rapi bikin fokus",
                    body = "Tips pencahayaan.",
                    updatedAt = 1_000L
                )
            )
        )

        val emptyResults = LocalArchiveSearchEngine.rankKontenItems(
            rawQuery = "",
            kontenKuDao = dao,
            kontenKuState = KontenKuUiState(),
            nowMs = 5_000L
        )
        assertEquals(2, emptyResults.size)
        assertEquals(0, dao.ftsQueriesReceived.size)

        val punctResults = LocalArchiveSearchEngine.rankKontenItems(
            rawQuery = "??? !!! () \"\"",
            kontenKuDao = dao,
            kontenKuState = KontenKuUiState(),
            nowMs = 5_000L
        )
        assertEquals(2, punctResults.size)
        assertEquals(0, dao.ftsQueriesReceived.size)
    }

    @Test
    fun searchKontenSanitizesSpecialCharsAndPrioritizesTitlePillarHookViaHybridScorer() = runBlocking {
        val now = 1_750_000_000_000L
        val titleHookMatch = ContentItemEntity(
            id = 10L,
            title = "Hook Atur Gaji Anak Kos",
            platform = "TikTok",
            format = "Video",
            pillar = "Atur Gaji",
            funnel = "TOFU",
            hook = "3 detik hook atur gaji biar tidak boncos",
            body = "Skrip ringkas pembagian pos bulanan.",
            updatedAt = now - 86_400_000L
        )
        val bodyOnlyMatch = ContentItemEntity(
            id = 11L,
            title = "Rutinitas Minggu Sore",
            platform = "Instagram",
            format = "Carousel",
            pillar = "Daily Life",
            funnel = "MOFU",
            hook = "Checklist reset mingguan",
            body = "Kadang bahas sekilas soal gaji dan pembukuan.",
            updatedAt = now
        )
        val unrelated = ContentItemEntity(
            id = 12L,
            title = "Review Kamera Mirrorles",
            platform = "YouTube",
            format = "Shorts",
            pillar = "Gear",
            funnel = "TOFU",
            hook = "Worth it gak di 2026?",
            body = "Tes low light dan autofokus.",
            updatedAt = now
        )
        val dao = FakeKontenKuDao(
            initialItems = listOf(bodyOnlyMatch, unrelated, titleHookMatch),
            initialHooks = listOf(
                ContentHookEntity(
                    id = 1L,
                    patternType = "CURIOSITY",
                    hookText = "Hook gaji 5 juta tapi tabungan tetap aman",
                    notes = "Cocok untuk TOFU TikTok"
                )
            )
        )

        val ranked = LocalArchiveSearchEngine.rankKontenItems(
            rawQuery = "hook! (gaji)?",
            kontenKuDao = dao,
            kontenKuState = KontenKuUiState(),
            nowMs = now
        )

        assertTrue(dao.ftsQueriesReceived.isNotEmpty())
        dao.ftsQueriesReceived.forEach { fts ->
            assertFalse(fts.contains("!"))
            assertFalse(fts.contains("("))
            assertFalse(fts.contains(")"))
            assertFalse(fts.contains("?"))
        }
        assertTrue(ranked.isNotEmpty())
        assertEquals(10L, ranked.first().id)
        assertTrue(ranked.none { it.id == 12L })

        val formatted = LocalArchiveSearchEngine.searchKontenScope(
            rawQuery = "hook! (gaji)?",
            kontenKuDao = dao,
            kontenKuState = KontenKuUiState(),
            nowMs = now
        )
        assertTrue(formatted.contains("Hook Atur Gaji Anak Kos"))
        assertTrue(formatted.contains("Hook gaji 5 juta tapi tabungan tetap aman"))
    }

    @Test
    fun searchKontenWorksGracefullyWhenDaoIsNullUsingUiState() = runBlocking {
        val state = KontenKuUiState(
            items = listOf(
                ContentItemEntity(
                    id = 21L,
                    title = "Breakdown Funnel BOFU",
                    platform = "Threads",
                    format = "Thread",
                    pillar = "Edukasi Produk",
                    funnel = "BOFU",
                    hook = "Kenapa banyak orang gagal closing di DM?",
                    body = "Gunakan CTA bertahap.",
                    updatedAt = 10_000L
                )
            )
        )
        val formatted = LocalArchiveSearchEngine.searchKontenScope(
            rawQuery = "funnel bofu",
            kontenKuDao = null,
            kontenKuState = state,
            nowMs = 20_000L
        )
        assertTrue(formatted.contains("Breakdown Funnel BOFU"))
    }

    @Test
    fun promptBuilderDetectsKontenFocusDomainAndSelectiveBudgeting() {
        val domains = RemPromptBuilder.detectFocusedDomains("Tolong buatin hook reels tiktok tentang atur gaji")
        assertTrue(RemPromptBuilder.FocusDomain.KONTEN in domains)

        val skillDomains = RemPromptBuilder.mapSkillModulesToDomains(listOf("kontenku", "ideku"))
        assertTrue(RemPromptBuilder.FocusDomain.KONTEN in skillDomains)
        assertTrue(RemPromptBuilder.FocusDomain.IDEKU in skillDomains)

        val (selective, resolved) = RemPromptBuilder.resolveEffectiveFocus(
            userMessage = "Ayo siapkan naskah baru",
            activeSkills = listOf(
                ActiveRemSkill(
                    id = "kontenku-strategist",
                    title = "KontenKu Strategist",
                    body = "Panduan",
                    modules = listOf("kontenku", "ideku")
                )
            )
        )
        assertTrue(selective)
        assertTrue(RemPromptBuilder.FocusDomain.KONTEN in resolved)

        val request = PromptBuildRequest(
            sessionId = 1L,
            profileName = "Tuan",
            memoryProfile = com.ecosystemku.assistant.data.network.MemoryProfileData(),
            kgMicroQuestionsEnabled = false,
            skillsEnabled = true,
            totalKronikCount = 0,
            cuciMoneyState = com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState(),
            idekuState = com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState(),
            dailyOsState = com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState(),
            kontenKuState = KontenKuUiState(
                profile = ContentProfileEntity(brandTone = "Santai dan tegas")
            )
        )
        assertEquals("Santai dan tegas", request.kontenKuState.profile.brandTone)
    }

    private class FakeKontenKuDao(
        initialItems: List<ContentItemEntity> = emptyList(),
        initialHooks: List<ContentHookEntity> = emptyList()
    ) : KontenKuDao {
        private val items = initialItems.associateBy { it.id }.toMutableMap()
        private val hooks = initialHooks.associateBy { it.id }.toMutableMap()
        val ftsQueriesReceived = mutableListOf<String>()

        override fun observeProfile(): Flow<ContentProfileEntity?> = flowOf(null)
        override suspend fun getProfileOnce(): ContentProfileEntity? = null
        override suspend fun upsertProfile(profile: ContentProfileEntity) {}
        override suspend fun deleteAllProfiles() {}

        override fun observeItems(): Flow<List<ContentItemEntity>> = flowOf(items.values.toList())
        override suspend fun getAllItemsOnce(): List<ContentItemEntity> = items.values.toList()
        override suspend fun getItemById(id: Long): ContentItemEntity? = items[id]
        override suspend fun insertItem(item: ContentItemEntity): Long = item.id
        override suspend fun updateItem(item: ContentItemEntity) { items[item.id] = item }
        override suspend fun deleteItemById(id: Long) { items.remove(id) }
        override suspend fun deleteAllItems() { items.clear() }

        override suspend fun searchItemsFts(ftsQuery: String, limit: Int): List<ContentItemEntity> {
            require(ftsQuery.isNotBlank()) { "FTS query must not be blank" }
            require(!Regex("[!()?\":]").containsMatchIn(ftsQuery)) { "Unsafe FTS4 chars in $ftsQuery" }
            ftsQueriesReceived.add(ftsQuery)
            val terms = ftsQuery.split(" OR ").map { it.trim().removeSuffix("*").lowercase() }.filter { it.isNotEmpty() }
            return items.values.filter { item ->
                val hay = "${item.title} ${item.pillar} ${item.hook} ${item.body} ${item.learningNote}".lowercase()
                terms.any { hay.contains(it) }
            }.take(limit)
        }

        override fun observeHooks(): Flow<List<ContentHookEntity>> = flowOf(hooks.values.toList())
        override suspend fun getAllHooksOnce(): List<ContentHookEntity> = hooks.values.toList()
        override suspend fun insertHook(hook: ContentHookEntity): Long = hook.id
        override suspend fun deleteHookById(id: Long) { hooks.remove(id) }
        override suspend fun deleteAllHooks() { hooks.clear() }
    }
}
