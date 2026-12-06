package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.data.local.KontenKuDao
import com.ecosystemku.assistant.data.network.LlmToolCallDto
import com.ecosystemku.assistant.data.network.LlmToolCallFunctionDto
import com.ecosystemku.assistant.data.network.SseTagParser
import com.ecosystemku.assistant.data.network.ToolCallMapper
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuHelpers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KontenKuActionDispatcherTest {

    @Test
    fun resolveKontenTargetDetectsAmbiguousPartialMatchesAndResolvesExactIdOrTitle() {
        val itemA = ContentItemEntity(id = 101L, title = "Tips Gaji A", platform = "TikTok")
        val itemB = ContentItemEntity(id = 102L, title = "Tips Gaji B", platform = "Instagram")
        val itemC = ContentItemEntity(id = 103L, title = "Review Setup Meja", platform = "YouTube")
        val items = listOf(itemA, itemB, itemC)

        val ambiguous = RemActionDispatcher.resolveKontenTarget("Tips Gaji", items)
        assertTrue(ambiguous is TargetResolution.Ambiguous)
        assertEquals(2, (ambiguous as TargetResolution.Ambiguous).candidates.size)

        val exactTitle = RemActionDispatcher.resolveKontenTarget("Tips Gaji A", items) as TargetResolution.Found
        assertEquals(101L, exactTitle.item.id)

        val exactId = RemActionDispatcher.resolveKontenTarget("102", items) as TargetResolution.Found
        assertEquals("Tips Gaji B", exactId.item.title)

        assertEquals(TargetResolution.NotFound, RemActionDispatcher.resolveKontenTarget("Topik Lain", items))
    }

    @Test
    fun dispatchKontenActionsMutatesDaoForUnambiguousActionsAndReportsAmbiguityWithoutMutating() = runBlocking {
        val dao = FakeKontenKuDao(
            initialItems = listOf(
                ContentItemEntity(id = 1L, title = "Tips Gaji A", platform = "TikTok"),
                ContentItemEntity(id = 2L, title = "Tips Gaji B", platform = "Instagram")
            )
        )

        val ambiguousSummaries = mutableListOf<String>()
        val ambiguousHints = mutableListOf<String>()
        val ambigBanner = RemActionDispatcher.dispatchKontenActions(
            actions = listOf(
                SseTagParser.KontenChatAction.SetStatus(target = "Tips Gaji", status = "READY")
            ),
            kontenKuDao = dao,
            executedSummaries = ambiguousSummaries,
            ambiguousHints = ambiguousHints
        )
        assertNull(ambigBanner)
        assertTrue(ambiguousSummaries.isEmpty())
        assertEquals(1, ambiguousHints.size)
        assertEquals("IDEA", dao.getItemById(1L)?.status)
        assertEquals("IDEA", dao.getItemById(2L)?.status)

        val summaries = mutableListOf<String>()
        val hints = mutableListOf<String>()
        val banner = RemActionDispatcher.dispatchKontenActions(
            actions = listOf(
                SseTagParser.KontenChatAction.AddDraft(
                    title = "Nabung Tanpa Stres",
                    platform = "Threads",
                    format = "Thread",
                    pillar = "Finansial",
                    funnel = "MOFU",
                    hook = "Banyak yang gagal nabung karena urutan salah",
                    body = "Sisihkan di awal gajian.",
                    cta = "Reply kalau mau templatenya",
                    scheduledDate = "2026-12-21"
                ),
                SseTagParser.KontenChatAction.EditDraft(
                    target = "1",
                    hook = "Hook baru A",
                    funnel = "BOFU"
                ),
                SseTagParser.KontenChatAction.SetStatus(target = "Tips Gaji A", status = "READY"),
                SseTagParser.KontenChatAction.Schedule(target = "Tips Gaji A", scheduledDate = "2026-12-22"),
                SseTagParser.KontenChatAction.AddHook(
                    patternType = "CURIOSITY",
                    hookText = "3 kesalahan saat baru gajian",
                    sourceUrl = "https://example.com",
                    notes = "Coba di Reels"
                ),
                SseTagParser.KontenChatAction.LogLearning(
                    target = "Tips Gaji A",
                    learningNote = "Penonton suka contoh angka",
                    actualNote = "Save rate 4%"
                ),
                SseTagParser.KontenChatAction.LogReview(
                    kept = listOf("Hook angka"),
                    stopped = listOf("CTA terlalu panjang"),
                    iterate = listOf("Tes carousel"),
                    summary = "Pilar Finansial paling kuat"
                )
            ),
            kontenKuDao = dao,
            executedSummaries = summaries,
            ambiguousHints = hints
        )

        assertTrue(hints.isEmpty())
        assertTrue(banner?.startsWith("KontenKu:") == true)
        assertEquals(7, summaries.size)

        val item1 = dao.getItemById(1L)!!
        assertEquals("Hook baru A", item1.hook)
        assertEquals("BOFU", item1.funnel)
        assertEquals("READY", item1.status)
        assertEquals("2026-12-22", item1.scheduledDate)
        assertEquals("Penonton suka contoh angka", item1.learningNote)
        assertEquals("Save rate 4%", item1.actualNote)

        val allItems = dao.getAllItemsOnce()
        assertEquals(3, allItems.size)
        val created = allItems.first { it.title == "Nabung Tanpa Stres" }
        assertEquals("rem_chat", created.origin)
        assertEquals("Threads", created.platform)

        assertEquals(1, dao.getAllHooksOnce().size)
        val reviews = KontenKuHelpers.decodeReviews(dao.getProfileOnce()?.reviewsJson)
        assertEquals(1, reviews.size)
        assertEquals("Pilar Finansial paling kuat", reviews.single().summary)
    }

    @Test
    fun orchestratorMutationGuardBlocksKontenActionsInReadOnlyTemporaryMode() {
        val tagParsed = SseTagParser.parseFinal(
            "Oke dicatat. [KONTEN:ADD_DRAFT|Ide Konten Baru|TikTok|Video|Edukasi|TOFU|Hook|||]"
        )
        assertTrue(tagParsed.hasAnyWriteAction())
        assertTrue(RemChatOrchestrator.hasWriteActions(tagParsed))
        assertTrue(RemChatOrchestrator.isWriteBlockedInTemporary(isReadOnlyTemporary = true, parsed = tagParsed))
        assertFalse(RemChatOrchestrator.isWriteBlockedInTemporary(isReadOnlyTemporary = false, parsed = tagParsed))

        val nativeMapped = ToolCallMapper.mapToolCalls(
            listOf(
                LlmToolCallDto(
                    id = "k_native",
                    function = LlmToolCallFunctionDto(
                        name = "manage_konten",
                        arguments = """{"action":"add_hook","pattern":"STORY","hook_text":"Dulu gaji numpang lewat"}"""
                    )
                )
            )
        )
        val mergedNative = ToolCallMapper.mergeIntoParsedFinal(SseTagParser.parseFinal("Dicoba ya."), nativeMapped)
        assertTrue(RemChatOrchestrator.hasWriteActions(mergedNative))
        assertTrue(RemChatOrchestrator.isWriteBlockedInTemporary(isReadOnlyTemporary = true, parsed = mergedNative))

        val searchOnly = SseTagParser.parseFinal("[SEARCH:konten|gaji]")
        assertFalse(RemChatOrchestrator.hasWriteActions(searchOnly))
        assertFalse(RemChatOrchestrator.isWriteBlockedInTemporary(isReadOnlyTemporary = true, parsed = searchOnly))
    }

    private class FakeKontenKuDao(
        initialItems: List<ContentItemEntity> = emptyList()
    ) : KontenKuDao {
        private var profile: ContentProfileEntity? = null
        private val items = initialItems.associateBy { it.id }.toMutableMap()
        private val hooks = mutableMapOf<Long, ContentHookEntity>()
        private var nextItemId = (initialItems.maxOfOrNull { it.id } ?: 0L) + 1L
        private var nextHookId = 1L

        override fun observeProfile(): Flow<ContentProfileEntity?> = flowOf(profile)
        override suspend fun getProfileOnce(): ContentProfileEntity? = profile
        override suspend fun upsertProfile(profile: ContentProfileEntity) {
            this.profile = profile
        }
        override suspend fun deleteAllProfiles() {
            profile = null
        }

        override fun observeItems(): Flow<List<ContentItemEntity>> = flowOf(items.values.toList())
        override suspend fun getAllItemsOnce(): List<ContentItemEntity> = items.values.toList()
        override suspend fun getItemById(id: Long): ContentItemEntity? = items[id]
        override suspend fun insertItem(item: ContentItemEntity): Long {
            val id = if (item.id > 0L) item.id else nextItemId++
            items[id] = item.copy(id = id)
            return id
        }
        override suspend fun updateItem(item: ContentItemEntity) {
            items[item.id] = item
        }
        override suspend fun deleteItemById(id: Long) {
            items.remove(id)
        }
        override suspend fun deleteAllItems() {
            items.clear()
        }
        override suspend fun searchItemsFts(ftsQuery: String, limit: Int): List<ContentItemEntity> = emptyList()

        override fun observeHooks(): Flow<List<ContentHookEntity>> = flowOf(hooks.values.toList())
        override suspend fun getAllHooksOnce(): List<ContentHookEntity> = hooks.values.toList()
        override suspend fun insertHook(hook: ContentHookEntity): Long {
            val id = if (hook.id > 0L) hook.id else nextHookId++
            hooks[id] = hook.copy(id = id)
            return id
        }
        override suspend fun deleteHookById(id: Long) {
            hooks.remove(id)
        }
        override suspend fun deleteAllHooks() {
            hooks.clear()
        }
    }
}
