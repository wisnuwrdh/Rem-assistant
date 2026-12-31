package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.kg.KnowledgeGraphRepository
import com.ecosystemku.assistant.data.local.ChatDao
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.local.ChatSessionEntity
import com.ecosystemku.assistant.data.local.KnowledgeGraphDao
import com.ecosystemku.assistant.data.local.KronikDao
import com.ecosystemku.assistant.data.local.LinkkuDao
import com.ecosystemku.assistant.data.local.RemReminderDao
import com.ecosystemku.assistant.data.local.UserMemoryDao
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

class RemPromptBuilderCustomStyleTest {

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

    private fun createBuilder(): RemPromptBuilder {
        val currentUserMsg = ChatMessageEntity(
            id = 99L,
            role = "user",
            content = "Halo Rem",
            createdAt = 1_700_000_000_000L,
            sessionId = 3L
        )
        val session = ChatSessionEntity(
            id = 3L,
            title = "Obrolan"
        )
        val chatDao = daoProxy<ChatDao> { name, args ->
            when (name) {
                "getSessionById" -> session
                "getMessageById" -> currentUserMsg
                "getLatestBySessionAndRole" -> if (args.getOrNull(1) == "assistant") null else currentUserMsg
                "getLatestContextTraceBySessionAndRoleExcludingId" -> null
                "getLatestCreatedAtBySessionAndRoleExcludingId" -> 1_699_999_000_000L
                "getLatestCreatedAtByRoleExcludingId" -> null
                "countBySessionAndRole" -> 1
                "countByRole" -> 1
                "getEarliestCreatedAtByRole" -> 1_700_000_000_000L
                else -> null
            }
        }
        val memoryDao = daoProxy<UserMemoryDao> { _, _ -> emptyList<Any>() }
        val kgDao = daoProxy<KnowledgeGraphDao> { _, _ -> emptyList<Any>() }
        val kronikDao = daoProxy<KronikDao> { name, _ ->
            if (name == "countVisible") 0 else emptyList<Any>()
        }
        val linkkuDao = daoProxy<LinkkuDao> { _, _ -> emptyList<Any>() }
        val reminderDao = daoProxy<RemReminderDao> { _, _ -> emptyList<Any>() }

        return RemPromptBuilder(
            chatDao = chatDao,
            userMemoryDao = memoryDao,
            kgRepository = KnowledgeGraphRepository(kgDao),
            kronikDao = kronikDao,
            linkkuDao = linkkuDao,
            remReminderDao = reminderDao,
            skillRegistry = null
        )
    }

    private fun baseRequest(customStyle: String = ""): PromptBuildRequest = PromptBuildRequest(
        sessionId = 3L,
        currentUserMsgId = 99L,
        profileName = "Wisnu",
        memoryProfile = MemoryProfileData(),
        kgMicroQuestionsEnabled = false,
        skillsEnabled = false,
        totalKronikCount = 0,
        cuciMoneyState = CuciMoneyUiState(),
        idekuState = IdekuUiState(),
        dailyOsState = DailyOsUiState(),
        useNativeTools = true,
        customStyleInstructions = customStyle
    )

    @Test
    fun blankInstructionsKeepExactBaseSystemPrompt() {
        assertEquals(
            RemPromptBuilder.BASE_SYSTEM_PROMPT,
            RemPromptBuilder.assembleBaseSystemPrompt("")
        )
        assertEquals(
            RemPromptBuilder.BASE_SYSTEM_PROMPT,
            RemPromptBuilder.assembleBaseSystemPrompt("   \n\t  ")
        )
        assertEquals(
            RemPromptBuilder.BASE_SYSTEM_PROMPT,
            RemPromptBuilder.assembleBaseSystemPrompt(null)
        )
    }

    @Test
    fun baseSystemPromptCombinesPersonaAndProtocolCleanly() {
        assertTrue(RemPromptBuilder.BASE_PERSONA_PROMPT.contains("## Identitas & Kisah Diri"))
        assertTrue(RemPromptBuilder.BASE_PERSONA_PROMPT.contains("## Respons"))
        assertFalse(RemPromptBuilder.BASE_PERSONA_PROMPT.contains("## Aturan Modul, Pencarian, & Perangkat"))
        assertTrue(RemPromptBuilder.BASE_PROTOCOL_PROMPT.startsWith("## Aturan Modul, Pencarian, & Perangkat"))
        assertTrue(RemPromptBuilder.BASE_PROTOCOL_PROMPT.contains("## Ekspresi Visual"))
        assertEquals(
            "${RemPromptBuilder.BASE_PERSONA_PROMPT}\n\n${RemPromptBuilder.BASE_PROTOCOL_PROMPT}",
            RemPromptBuilder.BASE_SYSTEM_PROMPT
        )
    }

    @Test
    fun customInstructionsAreInsertedBetweenPersonaAndProtocol() {
        val note = "Bicara lebih blak-blakan, santai, dan jangan terlalu formal."
        val assembled = RemPromptBuilder.assembleBaseSystemPrompt("  $note  ")

        val personaEnd = assembled.indexOf("## Respons")
        val headerIdx = assembled.indexOf("## Instruksi Gaya & Persona Tambahan dari Tuan")
        val noteIdx = assembled.indexOf(note)
        val protocolIdx = assembled.indexOf("## Aturan Modul, Pencarian, & Perangkat")

        assertTrue(personaEnd in 0 until headerIdx)
        assertTrue(headerIdx < noteIdx)
        assertTrue(noteIdx < protocolIdx)
        assertTrue(assembled.contains("tanpa mengubah aturan protokol teknis"))
    }

    @Test
    fun normalizeTrimsNormalizesLineEndingsAndCapsLength() {
        val overLimit = "a".repeat(RemPromptBuilder.MAX_CUSTOM_STYLE_CHARS + 250)
        val normalized = RemPromptBuilder.normalizeCustomStyleInstructions("  line1\r\nline2\rline3  ")
        assertEquals("line1\nline2\nline3", normalized)
        assertEquals(
            RemPromptBuilder.MAX_CUSTOM_STYLE_CHARS,
            RemPromptBuilder.normalizeCustomStyleInstructions(overLimit).length
        )
    }

    @Test
    fun buildPersonalizedPromptIncludesCustomStyleWhenProvided() = runBlocking {
        val builder = createBuilder()
        val marker = "Gunakan nada santai dan celetukan jujur singkat."

        val withoutStyle = builder.buildPersonalizedPrompt(baseRequest(""))
        val withStyle = builder.buildPersonalizedPrompt(baseRequest(marker))

        assertFalse(withoutStyle.contains("## Instruksi Gaya & Persona Tambahan dari Tuan"))
        assertTrue(withStyle.contains("## Instruksi Gaya & Persona Tambahan dari Tuan"))
        assertTrue(withStyle.contains(marker))
        assertTrue(withStyle.indexOf(marker) < withStyle.indexOf("## Aturan Modul, Pencarian, & Perangkat"))
    }
}
