package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.kg.KnowledgeGraphRepository
import com.ecosystemku.assistant.data.local.ChatDao
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.local.ChatSessionEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import com.ecosystemku.assistant.data.local.KnowledgeGraphDao
import com.ecosystemku.assistant.data.local.KronikDao
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import com.ecosystemku.assistant.data.local.LinkkuDao
import com.ecosystemku.assistant.data.local.RemReminderDao
import com.ecosystemku.assistant.data.local.UserMemoryDao
import com.ecosystemku.assistant.data.local.UserMemoryEntity
import com.ecosystemku.assistant.data.network.MemoryProfileData
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap

class RemPromptBuilderOptimizationTest {

    private inline fun <reified T : Any> daoProxy(
        crossinline handler: (methodName: String, args: Array<out Any?>) -> Any?
    ): T {
        return Proxy.newProxyInstance(
            T::class.java.classLoader,
            arrayOf(T::class.java)
        ) { _, method, args ->
            handler(method.name, args ?: emptyArray())
        } as T
    }

    @Test
    fun buildPersonalizedPromptUsesTargetedQueriesAndCachesTurnContextAcrossSteps() = runBlocking {
        val callCounts = ConcurrentHashMap<String, Int>()
        fun record(name: String) {
            callCounts[name] = (callCounts[name] ?: 0) + 1
        }

        val currentUserMsg = ChatMessageEntity(
            id = 42L,
            role = "user",
            content = "Tolong cek saldo Personal dan catat kopi 25rb",
            createdAt = 1_700_000_000_000L,
            sessionId = 7L
        )
        val session = ChatSessionEntity(
            id = 7L,
            title = "Keuangan",
            rollingSummary = "Membahas pengeluaran harian."
        )

        val chatDao = daoProxy<ChatDao> { name, _ ->
            record("chat.$name")
            when (name) {
                "getAll", "getBySessionAsc" -> error("Full-scan query $name should not be called by RemPromptBuilder")
                "getSessionById" -> session
                "getMessageById", "getLatestBySessionAndRole" -> currentUserMsg
                "getLatestContextTraceBySessionAndRoleExcludingId" -> null
                "getLatestCreatedAtBySessionAndRoleExcludingId" -> 1_699_999_000_000L
                "getLatestCreatedAtByRoleExcludingId" -> null
                "countBySessionAndRole" -> 2
                "countByRole" -> 2
                "getEarliestCreatedAtByRole" -> 1_699_999_000_000L
                else -> null
            }
        }
        val memoryDao = daoProxy<UserMemoryDao> { name, _ ->
            record("mem.$name")
            when (name) {
                "getTopMemories" -> listOf(
                    UserMemoryEntity(
                        id = 1L,
                        category = "preferensi",
                        factKey = "minuman_favorit",
                        factValue = "kopi susu",
                        confidence = 0.9f,
                        updatedAt = 1L
                    )
                )
                "getLatestSummaries" -> emptyList<Any>()
                else -> emptyList<Any>()
            }
        }
        val kgDao = daoProxy<KnowledgeGraphDao> { name, _ ->
            record("kg.$name")
            emptyList<Any>()
        }
        val kronikDao = daoProxy<KronikDao> { name, _ ->
            record("kronik.$name")
            when (name) {
                "countVisible" -> 3
                "getVisibleEntries" -> listOf(
                    KronikEntryEntity(
                        id = "k1",
                        title = "Catatan Minggu Ini",
                        content = "Lumayan produktif",
                        date = "2026-12-12"
                    )
                )
                else -> emptyList<Any>()
            }
        }
        val linkkuDao = daoProxy<LinkkuDao> { name, _ ->
            record("linkku.$name")
            emptyList<Any>()
        }
        val reminderDao = daoProxy<RemReminderDao> { name, _ ->
            record("rem.$name")
            emptyList<Any>()
        }

        val builder = RemPromptBuilder(
            chatDao = chatDao,
            userMemoryDao = memoryDao,
            kgRepository = KnowledgeGraphRepository(kgDao),
            kronikDao = kronikDao,
            linkkuDao = linkkuDao,
            remReminderDao = reminderDao,
            skillRegistry = null
        )

        val turnCache = PromptTurnCache()
        val baseReq = PromptBuildRequest(
            sessionId = 7L,
            currentUserMsgId = 42L,
            profileName = "Wisnu",
            memoryProfile = MemoryProfileData(),
            kgMicroQuestionsEnabled = false,
            skillsEnabled = false,
            totalKronikCount = 3,
            cuciMoneyState = CuciMoneyUiState(),
            idekuState = IdekuUiState(),
            dailyOsState = DailyOsUiState(),
            useNativeTools = true,
            turnCache = turnCache
        )

        val step0 = builder.buildPersonalizedPromptWithMeta(baseReq)
        assertTrue(step0.systemPrompt.contains("Mode Tool Calling Native Aktif"))
        assertFalse(step0.systemPrompt.contains("Protokol Tag Teks Modul & Aksi"))
        assertFalse(step0.systemPrompt.contains("[KRONIK:ADD|"))
        assertTrue(step0.systemPrompt.contains("ATURAN IZIN EKSPLISIT (ANTI-INISIATIF SIMPAN)"))
        assertTrue(step0.systemPrompt.contains("[EXPR:happy]"))
        assertTrue(step0.systemPrompt.contains("minuman_favorit: kopi susu"))
        assertTrue(step0.systemPrompt.contains("Jurnal Kronik Tuan (3 entri aktif; gunakan pencarian kronik jika butuh detail)"))
        // Focused on CuciMoney+ ("saldo Personal") -> must NOT load 60 Kronik entries
        assertEquals(0, callCounts["kronik.getVisibleEntries"] ?: 0)
        assertEquals(1, callCounts["mem.getTopMemories"])

        val step1 = builder.buildPersonalizedPromptWithMeta(
            baseReq.copy(
                useNativeTools = false,
                searchContextOverride = "Saldo Personal: Rp 500.000\n",
                forbidMoreSearch = true,
                actionRetryCorrection = "Gunakan data saldo di atas."
            )
        )
        assertFalse(step1.systemPrompt.contains("Mode Tool Calling Native Aktif"))
        assertTrue(step1.systemPrompt.contains("Protokol Tag Teks Modul & Aksi"))
        assertTrue(step1.systemPrompt.contains("[KRONIK:ADD|"))
        assertTrue(step1.systemPrompt.contains("Saldo Personal: Rp 500.000"))
        assertTrue(step1.systemPrompt.contains("Batas pencarian tercapai."))
        assertTrue(step1.systemPrompt.contains("Gunakan data saldo di atas."))

        // Cached across step 0 -> step 1: zero extra DB reads!
        assertEquals(1, callCounts["mem.getTopMemories"])
        assertEquals(1, callCounts["mem.searchFtsActive"])
        assertEquals(1, callCounts["chat.getSessionById"])
        assertEquals(1, callCounts["kg.getAllNodes"])
        assertEquals(1, callCounts["linkku.getPublicLinks"])
        assertEquals(1, callCounts["rem.getActive"])
    }

    @Test
    fun selectRelevantMemoriesPrioritizesQueryMatchesAndCoreIdentityOrGoals() {
        val coreGoal = UserMemoryEntity(
            id = 1L,
            category = "tujuan",
            factKey = "target_utama",
            factValue = "Meluncurkan produk digital pertama tahun ini",
            confidence = 0.95f,
            updatedAt = 100L
        )
        val coreIdentity = UserMemoryEntity(
            id = 2L,
            category = "identitas",
            factKey = "profesi",
            factValue = "Desainer grafis freelance",
            confidence = 0.95f,
            updatedAt = 100L
        )
        val fillers = (3..22).map { idx ->
            UserMemoryEntity(
                id = idx.toLong(),
                category = "preferensi",
                factKey = "pref_$idx",
                factValue = "Preferensi filler nomor $idx",
                confidence = 0.8f,
                updatedAt = idx.toLong()
            )
        }
        val ftsRelevant = UserMemoryEntity(
            id = 99L,
            category = "catatan",
            factKey = "pengalaman_klien",
            factValue = "Pernah kesulitan saat klien menawar harga desain",
            confidence = 0.7f,
            updatedAt = 50L
        )
        val ftsDup = coreGoal.copy(id = 100L, factKey = "TARGET_UTAMA")

        val selected = RemPromptBuilder.selectRelevantMemories(
            queryText = "klien menawar harga desain kemahalan",
            ftsMatches = listOf(ftsRelevant, ftsDup),
            topMemories = listOf(coreGoal, coreIdentity) + fillers,
            maxCount = 20,
            nowMs = 200L
        )

        assertEquals(20, selected.size)
        assertEquals("pengalaman_klien", selected.first().factKey)
        assertTrue(selected.any { it.factKey.equals("target_utama", ignoreCase = true) })
        assertTrue(selected.any { it.factKey == "profesi" })
        assertEquals(1, selected.count { it.factKey.equals("target_utama", ignoreCase = true) })
    }

    @Test
    fun casualCurhatKeepsSuasanaNearTailOmitsFinanceRulesAndAvoidsFamiliarityRegression() = runBlocking {
        val dayMs = 24L * 60L * 60L * 1000L
        val nowMs = System.currentTimeMillis()
        var kronikFullLoadCount = 0

        val curhatMsg = ChatMessageEntity(
            id = 55L,
            role = "user",
            content = "Hari ini capek banget, mau curhat dikit",
            createdAt = nowMs,
            sessionId = 9L
        )
        val chatDao = daoProxy<ChatDao> { name, args ->
            when (name) {
                "getSessionById" -> ChatSessionEntity(id = 9L, title = "Obrolan")
                "getMessageById" -> curhatMsg
                "getLatestBySessionAndRole" -> if (args.getOrNull(1) == "assistant") null else curhatMsg
                "getLatestContextTraceBySessionAndRoleExcludingId" -> null
                "getLatestCreatedAtBySessionAndRoleExcludingId" -> nowMs - 60_000L
                "getLatestCreatedAtByRoleExcludingId" -> null
                "countBySessionAndRole" -> 1
                "countByRole" -> 12
                "getEarliestCreatedAtByRole" -> nowMs - 40L * dayMs
                else -> null
            }
        }
        val stableMemories = (1..8).map { idx ->
            UserMemoryEntity(
                id = idx.toLong(),
                category = "preferensi",
                factKey = "fakta_$idx",
                factValue = "Nilai stabil $idx",
                confidence = 0.9f,
                updatedAt = nowMs - idx * 1000L
            )
        }
        val memoryDao = daoProxy<UserMemoryDao> { name, _ ->
            when (name) {
                "getTopMemories" -> stableMemories
                "getLatestSummaries" -> emptyList<Any>()
                else -> emptyList<Any>()
            }
        }
        val kgDao = daoProxy<KnowledgeGraphDao> { _, _ -> emptyList<Any>() }
        val kronikDao = daoProxy<KronikDao> { name, _ ->
            when (name) {
                "countVisible" -> 5
                "getVisibleEntries" -> {
                    kronikFullLoadCount++
                    emptyList<Any>()
                }
                else -> emptyList<Any>()
            }
        }
        val linkkuDao = daoProxy<LinkkuDao> { _, _ -> emptyList<Any>() }
        val reminderDao = daoProxy<RemReminderDao> { _, _ -> emptyList<Any>() }

        val builder = RemPromptBuilder(
            chatDao = chatDao,
            userMemoryDao = memoryDao,
            kgRepository = KnowledgeGraphRepository(kgDao),
            kronikDao = kronikDao,
            linkkuDao = linkkuDao,
            remReminderDao = reminderDao,
            skillRegistry = null
        )

        val built = builder.buildPersonalizedPromptWithMeta(
            PromptBuildRequest(
                sessionId = 9L,
                currentUserMsgId = 55L,
                profileName = "Wisnu",
                memoryProfile = MemoryProfileData(),
                kgMicroQuestionsEnabled = false,
                skillsEnabled = false,
                totalKronikCount = 5,
                cuciMoneyState = CuciMoneyUiState(),
                idekuState = IdekuUiState(),
                dailyOsState = DailyOsUiState(),
                useNativeTools = true
            )
        )

        val prompt = built.systemPrompt
        val timeIdx = prompt.indexOf("## Konteks Waktu Saat Ini")
        val memIdx = prompt.indexOf("## Memori Personal Tentang Tuan")
        val suasanaIdx = prompt.indexOf("## Suasana & Kedekatan")
        assertTrue(timeIdx >= 0 && memIdx > timeIdx && suasanaIdx > memIdx)
        assertTrue(prompt.contains("Tahap kedekatan saat ini: Akrab"))
        assertTrue(prompt.contains("Riwayat kebersamaan: sudah sekitar 1 bulan"))
        assertFalse(prompt.contains("ATURAN PENTING KEUANGAN"))
        assertEquals(0, kronikFullLoadCount)
    }

    @Test
    fun selectLayeredSummariesKeepsRecentRelevantAndOldestMilestoneInChronologicalOrder() {
        val dayMs = 24L * 60L * 60L * 1000L
        val base = 1_700_000_000_000L
        val summaries = (1..12).map { idx ->
            val text = if (idx == 4) {
                "Evaluasi desain produk pertama dan cara menghadapi klien yang menawar harga."
            } else {
                "Ringkasan sesi umum nomor $idx."
            }
            com.ecosystemku.assistant.data.local.ConversationSummaryEntity(
                id = idx.toLong(),
                summaryText = text,
                turnCount = 6,
                createdAt = base + idx * 10L * dayMs
            )
        }

        val layered = RemPromptBuilder.selectLayeredSummaries(
            summaries = summaries,
            queryText = "klien menawar harga desain",
            maxCount = 5
        )
        assertEquals(5, layered.size)
        val ids = layered.map { it.id }
        // Oldest milestone anchor (1), relevant older summary (4), and 2 newest (11, 12) must be kept chronologically
        assertTrue(1L in ids)
        assertTrue(4L in ids)
        assertTrue(11L in ids)
        assertTrue(12L in ids)
        assertEquals(ids, ids.sorted())
        assertEquals("", RemPromptBuilder.formatSummaryMonthPrefix(0L))
        assertTrue(RemPromptBuilder.formatSummaryMonthPrefix(base).matches(Regex("""\[\d{4}-\d{2}] """)))
    }

    @Test
    fun selectRecentDoneTodosSortsByCompletedAtDescendingAndCapsResults() {
        val todos = listOf(
            DailyOsTodoEntity(id = "pending", title = "Belum bayar", done = false, completedAt = "2026-12-31T08:00:00Z", sortOrder = 99),
            DailyOsTodoEntity(id = "legacy_low", title = "Lama tanpa tanggal 1", done = true, completedAt = null, sortOrder = 1),
            DailyOsTodoEntity(id = "legacy_high", title = "Lama tanpa tanggal 2", done = true, completedAt = "", sortOrder = 10),
            DailyOsTodoEntity(id = "old", title = "Selesai lama", done = true, completedAt = "2026-12-10T09:00:00Z", sortOrder = 50),
            DailyOsTodoEntity(id = "mid1", title = "Selesai sedang 1", done = true, completedAt = "2026-12-20T09:00:00Z", sortOrder = 2),
            DailyOsTodoEntity(id = "mid2", title = "Selesai sedang 2", done = true, completedAt = "2026-12-25T09:00:00Z", sortOrder = 3),
            DailyOsTodoEntity(id = "paylater", title = "Bayar paylater 109 ribu", done = true, completedAt = "2026-12-30T10:00:00Z", sortOrder = 0),
            DailyOsTodoEntity(id = "newest", title = "Selesai barusan", done = true, completedAt = "2026-12-31T07:00:00Z", sortOrder = 1)
        )

        val picked = RemPromptBuilder.selectRecentDoneTodos(todos, maxCount = 5)
        assertEquals(listOf("newest", "paylater", "mid2", "mid1", "old"), picked.map { it.id })
        assertTrue(RemPromptBuilder.selectRecentDoneTodos(todos, maxCount = 0).isEmpty())
    }

    @Test
    fun closingRuleAndBasePromptEnforceSourceOfTruthAndAntiFabrication() {
        val baseClosing = RemPromptBuilder.formatClosingModulesRule(includeFinanceRules = false)
        assertTrue(baseClosing.contains("SUMBER KEBENARAN & ANTI-MENGARANG"))
        assertTrue(baseClosing.contains("Dilarang mengarang janji"))
        assertTrue(baseClosing.contains("status modul live"))
        assertTrue(baseClosing.contains("[HISTORIS]"))
        assertTrue(baseClosing.contains("wajib cek arsip dulu"))
        assertFalse(baseClosing.contains("ATURAN PENTING KEUANGAN"))

        val basePrompt = RemPromptBuilder.BASE_SYSTEM_PROMPT
        assertTrue(basePrompt.contains("jangan pernah mengarang atau berasumsi ada janji yang tidak tercatat"))
    }
}
