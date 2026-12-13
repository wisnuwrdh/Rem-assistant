package com.ecosystemku.assistant.domain.asisten

import android.test.mock.MockContext
import com.ecosystemku.assistant.data.kg.KnowledgeGraphRepository
import com.ecosystemku.assistant.data.local.ChatDao
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.local.ChatSessionEntity
import com.ecosystemku.assistant.data.local.KnowledgeGraphDao
import com.ecosystemku.assistant.data.local.KronikDao
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import com.ecosystemku.assistant.data.local.LinkkuDao
import com.ecosystemku.assistant.data.local.RemReminderDao
import com.ecosystemku.assistant.data.local.SkillDao
import com.ecosystemku.assistant.data.local.UserMemoryDao
import com.ecosystemku.assistant.data.local.UserMemoryEntity
import com.ecosystemku.assistant.data.network.MemoryProfileData
import com.ecosystemku.assistant.data.skills.RemSkillRegistry
import com.ecosystemku.assistant.data.skills.SkillFileStore
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap

class RemPromptBuilderOptimizationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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
        val skillDao = daoProxy<SkillDao> { name, _ ->
            record("skill.$name")
            emptyList<Any>()
        }

        val builder = RemPromptBuilder(
            chatDao = chatDao,
            userMemoryDao = memoryDao,
            kgRepository = KnowledgeGraphRepository(kgDao),
            kronikDao = kronikDao,
            linkkuDao = linkkuDao,
            remReminderDao = reminderDao,
            skillRegistry = RemSkillRegistry(
                context = MockContext(),
                skillDao = skillDao,
                fileStore = SkillFileStore(tempFolder.newFolder("skills"))
            )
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
        assertTrue(step1.systemPrompt.contains("Saldo Personal: Rp 500.000"))
        assertTrue(step1.systemPrompt.contains("Batas pencarian tercapai."))
        assertTrue(step1.systemPrompt.contains("Gunakan data saldo di atas."))

        // Cached across step 0 -> step 1: zero extra DB reads!
        assertEquals(1, callCounts["mem.getTopMemories"])
        assertEquals(1, callCounts["chat.getSessionById"])
        assertEquals(1, callCounts["kg.getAllNodes"])
        assertEquals(1, callCounts["linkku.getPublicLinks"])
        assertEquals(1, callCounts["rem.getActive"])
    }
}
