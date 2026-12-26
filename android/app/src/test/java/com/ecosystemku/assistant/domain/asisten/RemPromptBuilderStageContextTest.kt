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
import com.ecosystemku.assistant.live2d.CostumeOption
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState
import com.ecosystemku.assistant.ui.asisten.StagePromptContextFormatter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class RemPromptBuilderStageContextTest {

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
            id = 42L,
            role = "user",
            content = "Kamu lagi pakai kostum apa?",
            createdAt = 1_700_000_000_000L,
            sessionId = 7L
        )
        val session = ChatSessionEntity(
            id = 7L,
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
            when (name) {
                "countVisible" -> 0
                else -> emptyList<Any>()
            }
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

    private fun baseRequest(): PromptBuildRequest = PromptBuildRequest(
        sessionId = 7L,
        currentUserMsgId = 42L,
        profileName = "Wisnu",
        memoryProfile = MemoryProfileData(),
        kgMicroQuestionsEnabled = false,
        skillsEnabled = false,
        totalKronikCount = 0,
        cuciMoneyState = CuciMoneyUiState(),
        idekuState = IdekuUiState(),
        dailyOsState = DailyOsUiState(),
        useNativeTools = true
    )

    @Test
    fun stageContextOmittedWhenAllStageLabelsAreNullEvenIfHidden() = runBlocking {
        val builder = createBuilder()
        val prompt = builder.buildPersonalizedPrompt(
            baseRequest().copy(
                activeCostumeName = null,
                activeParticleLabel = null,
                stageWallpaperLabel = null,
                isStageHidden = true
            )
        )

        assertFalse(prompt.contains("## Kondisi Panggung Saat Ini"))
    }

    @Test
    fun stageContextRendersAllFieldsAndAppearsAfterStaticPrefix() = runBlocking {
        val builder = createBuilder()
        val prompt = builder.buildPersonalizedPrompt(
            baseRequest().copy(
                activeCostumeName = "Swimsuit",
                activeParticleLabel = "Kunang-kunang (Sedang)",
                stageWallpaperLabel = "kustom (redup 35%)",
                isStageHidden = false,
                availableCostumeNames = listOf("Maid", "Swimsuit", "Wedding Dress", "Maid")
            )
        )

        val stageIdx = prompt.indexOf("## Kondisi Panggung Saat Ini")
        val toolsIdx = prompt.indexOf("## Mode Tool Calling Native Aktif")
        val timeIdx = prompt.indexOf("## Konteks Waktu Saat Ini")

        assertTrue(stageIdx > toolsIdx && toolsIdx >= 0)
        assertTrue(stageIdx > timeIdx && timeIdx >= 0)
        assertTrue(
            prompt.contains("- kostum Swimsuit, partikel Kunang-kunang (Sedang), latar kustom (redup 35%), panggung tampil.")
        )
        assertTrue(
            prompt.contains("- Kostum tersedia: Maid, Swimsuit, Wedding Dress.")
        )
        assertTrue(
            prompt.contains("- Sebutkan detail panggung hanya jika relevan atau ditanya Tuan (jangan diulang tiap balasan). Hanya ubah kostum/partikel/panggung jika Tuan meminta secara eksplisit.")
        )
    }

    @Test
    fun stageContextMarksHiddenStageAndHandlesPartialFields() = runBlocking {
        val builder = createBuilder()
        val prompt = builder.buildPersonalizedPrompt(
            baseRequest().copy(
                activeCostumeName = "Maid",
                activeParticleLabel = null,
                stageWallpaperLabel = null,
                isStageHidden = true
            )
        )

        assertTrue(prompt.contains("## Kondisi Panggung Saat Ini"))
        assertTrue(prompt.contains("- kostum Maid, panggung sedang disembunyikan."))
        assertFalse(prompt.contains("partikel "))
        assertFalse(prompt.contains("latar "))
    }

    @Test
    fun stageContextIgnoresBlankStrings() {
        val section = RemPromptBuilder.formatStageContextSection(
            activeCostumeName = "   ",
            activeParticleLabel = "",
            stageWallpaperLabel = "  ",
            isStageHidden = false
        )

        assertEquals("", section)
    }

    @Test
    fun resolveCostumeNameUsesDisplayNameWithSafeFallback() {
        val costumes = listOf(
            CostumeOption(
                id = "maid",
                displayName = "Maid",
                isBuiltIn = true,
                modelUrl = "./characters/rem/Character.model3.json"
            ),
            CostumeOption(
                id = "swimsuit",
                displayName = "Swimsuit",
                isBuiltIn = true,
                modelUrl = "./characters/rem_swimsuit/Character.model3.json"
            ),
            CostumeOption(
                id = "blank_name",
                displayName = "   ",
                isBuiltIn = false,
                modelUrl = "/costumes/blank_name/Character.model3.json"
            )
        )

        assertEquals("Swimsuit", StagePromptContextFormatter.resolveCostumeName("swimsuit", costumes))
        assertEquals("summer_dress", StagePromptContextFormatter.resolveCostumeName(" summer_dress ", costumes))
        assertEquals("blank_name", StagePromptContextFormatter.resolveCostumeName("blank_name", costumes))
        assertNull(StagePromptContextFormatter.resolveCostumeName("   ", costumes))
    }

    @Test
    fun resolveParticleLabelHandlesNoneUnknownAndActiveEffects() {
        assertEquals("Mati", StagePromptContextFormatter.resolveParticleLabel("none", "high"))
        assertEquals("Mati", StagePromptContextFormatter.resolveParticleLabel("unknown_fx", "low"))
        assertEquals("Kunang-kunang (Lebat)", StagePromptContextFormatter.resolveParticleLabel("fireflies", "high"))
    }

    @Test
    fun resolveWallpaperLabelHandlesDefaultRoundingAndBounds() {
        assertEquals("bawaan", StagePromptContextFormatter.resolveWallpaperLabel(null, 0.35f))
        assertEquals("bawaan", StagePromptContextFormatter.resolveWallpaperLabel("   ", 0.35f))
        assertEquals("kustom (redup 35%)", StagePromptContextFormatter.resolveWallpaperLabel("wp_1.jpg", 0.35f))
        assertEquals("kustom (redup 29%)", StagePromptContextFormatter.resolveWallpaperLabel("wp_1.jpg", 0.29f))
        assertEquals("kustom (redup 0%)", StagePromptContextFormatter.resolveWallpaperLabel("wp_1.jpg", -0.2f))
        assertEquals("kustom (redup 80%)", StagePromptContextFormatter.resolveWallpaperLabel("wp_1.jpg", 1.5f))
    }

    @Test
    fun resolveCostumeNameAppendsDescriptionWithoutTrailingPeriod() {
        val costumes = listOf(
            CostumeOption(
                id = "wedding_dress",
                displayName = "Wedding Dress",
                isBuiltIn = false,
                modelUrl = "/costumes/wedding_dress/Character.model3.json",
                description = "Gaun pengantin putih berenda panjang."
            ),
            CostumeOption(
                id = "no_desc",
                displayName = "Casual",
                isBuiltIn = false,
                modelUrl = "/costumes/no_desc/Character.model3.json",
                description = "   "
            )
        )

        assertEquals(
            "Wedding Dress (Gaun pengantin putih berenda panjang)",
            StagePromptContextFormatter.resolveCostumeName("wedding_dress", costumes)
        )
        assertEquals("Casual", StagePromptContextFormatter.resolveCostumeName("no_desc", costumes))
    }
}
