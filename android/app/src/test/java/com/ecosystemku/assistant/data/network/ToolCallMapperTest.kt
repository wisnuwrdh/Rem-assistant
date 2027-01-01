package com.ecosystemku.assistant.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCallMapperTest {

    @Test
    fun mapToolCallsParsesSearchAndCuciAndDailyOsCalls() {
        val calls = listOf(
            LlmToolCallDto(
                id = "call_1",
                function = LlmToolCallFunctionDto(
                    name = "search_archive",
                    arguments = """{"scope":"cuci","query":"book=Personal;month=2026-10;dir=out"}"""
                )
            ),
            LlmToolCallDto(
                id = "call_2",
                function = LlmToolCallFunctionDto(
                    name = "manage_cucimoney",
                    arguments = """{"action":"add","direction":"out","amount":25000,"title":"Kopi Susu","category":"Makan","account":"BCA"}"""
                )
            ),
            LlmToolCallDto(
                id = "call_3",
                function = LlmToolCallFunctionDto(
                    name = "manage_dailyos",
                    arguments = """{"action":"check","target":"Minum Air","item":"Gelaspagi"}"""
                )
            )
        )

        val mapped = ToolCallMapper.mapToolCalls(calls)
        assertEquals(1, mapped.searchActions.size)
        assertEquals("cuci", mapped.searchActions.first().scope)
        assertEquals("book=Personal;month=2026-10;dir=out", mapped.searchActions.first().query)

        assertEquals(1, mapped.cuciActions.size)
        val trx = mapped.cuciActions.first() as SseTagParser.CuciChatAction.AddTransaction
        assertEquals(25000L, trx.amount)
        assertEquals("Kopi Susu", trx.title)
        assertEquals("out", trx.direction)

        assertEquals(1, mapped.dailyOsActions.size)
        val chk = mapped.dailyOsActions.first() as SseTagParser.DailyOsChatAction.CheckItem
        assertEquals("Minum Air", chk.query)
        assertEquals("Gelaspagi", chk.item)
    }

    @Test
    fun mapToolCallsHandlesMemoryKgIdekuAndMalformedJsonGracefully() {
        val calls = listOf(
            LlmToolCallDto(
                id = "bad",
                function = LlmToolCallFunctionDto(name = "manage_cucimoney", arguments = "{broken json")
            ),
            LlmToolCallDto(
                id = "mem",
                function = LlmToolCallFunctionDto(
                    name = "manage_memory_kg",
                    arguments = """{"action":"memory_set","category":"preferensi","fact_key":"Minuman Favorit","fact_value":"Kopi hitam"}"""
                )
            ),
            LlmToolCallDto(
                id = "ide",
                function = LlmToolCallFunctionDto(
                    name = "manage_ideku",
                    arguments = """{"action":"add","type":"Wishlist","title":"Headphone","price":"1500000","priority":"Penting"}"""
                )
            )
        )

        val mapped = ToolCallMapper.mapToolCalls(calls)
        assertTrue(mapped.cuciActions.isEmpty())
        assertEquals(1, mapped.memoryActions.size)
        val mem = mapped.memoryActions.first() as SseTagParser.MemoryChatAction.SetMemory
        assertEquals("minuman_favorit", mem.factKey)
        assertEquals("Kopi hitam", mem.factValue)

        assertEquals(1, mapped.idekuActions.size)
        val wish = mapped.idekuActions.first() as SseTagParser.IdekuChatAction.AddItem
        assertEquals("Wishlist", wish.type)
        assertEquals(1500000L, wish.price)
        assertEquals("Penting", wish.priority)
    }

    @Test
    fun mergeIntoParsedFinalPreservesUiExpressionAndChoicesAlongsideNativeTools() {
        val base = SseTagParser.parseFinal("Siap Tuan, sudah Rem catat! [CHOICES:single|Lihat Ringkasan|Tutup] [EXPR:happy]")
        val mapped = ToolCallMapper.mapToolCalls(
            listOf(
                LlmToolCallDto(
                    id = "call_link",
                    function = LlmToolCallFunctionDto(
                        name = "manage_linkku",
                        arguments = """{"url":"kotlinlang.org","title":"Kotlin Docs","tags":"dev,android"}"""
                    )
                )
            )
        )

        val merged = ToolCallMapper.mergeIntoParsedFinal(base, mapped)
        assertEquals("happy", merged.expression)
        assertEquals(listOf("Lihat Ringkasan", "Tutup"), merged.choices?.items)
        assertEquals(1, merged.linkkuActions.size)
        val link = merged.linkkuActions.first() as SseTagParser.LinkkuChatAction.AddLink
        assertEquals("https://kotlinlang.org", link.url)
        assertEquals(listOf("dev", "android"), link.tags)
    }

    @Test
    fun mapToolCallsSupportsTransferLinkkuEditDelAndDailyOsEditHabit() {
        val calls = listOf(
            LlmToolCallDto(
                id = "trf_ok",
                function = LlmToolCallFunctionDto(
                    name = "manage_cucimoney",
                    arguments = """{"action":"transfer","amount":150000,"account":"BCA","to_account":"OVO","book":"Personal","title":"Top Up OVO","date":"2026-11-25"}"""
                )
            ),
            LlmToolCallDto(
                id = "trf_same",
                function = LlmToolCallFunctionDto(
                    name = "manage_cucimoney",
                    arguments = """{"action":"transfer","amount":50000,"account":"BCA","to_account":"bca"}"""
                )
            ),
            LlmToolCallDto(
                id = "lnk_edit",
                function = LlmToolCallFunctionDto(
                    name = "manage_linkku",
                    arguments = """{"action":"edit","target":"lnk_9","title":"Compose Docs","note":"-","category":"Reading","tags":["android","compose"]}"""
                )
            ),
            LlmToolCallDto(
                id = "lnk_del",
                function = LlmToolCallFunctionDto(
                    name = "manage_linkku",
                    arguments = """{"action":"del","target":"lnk_10"}"""
                )
            ),
            LlmToolCallDto(
                id = "hab_edit",
                function = LlmToolCallFunctionDto(
                    name = "manage_dailyos",
                    arguments = """{"action":"edit_habit","target":"hab_1","title":"Jogging","category":"Olahraga","icon":"walk","active_days":[1,3,5,7]}"""
                )
            ),
            LlmToolCallDto(
                id = "hab_bad_days",
                function = LlmToolCallFunctionDto(
                    name = "manage_dailyos",
                    arguments = """{"action":"edit_habit","target":"hab_1","active_days":"0,8"}"""
                )
            )
        )

        val mapped = ToolCallMapper.mapToolCalls(calls)

        assertEquals(1, mapped.cuciActions.size)
        val trf = mapped.cuciActions.single() as SseTagParser.CuciChatAction.Transfer
        assertEquals(150_000L, trf.amount)
        assertEquals("BCA", trf.fromAccountName)
        assertEquals("OVO", trf.toAccountName)
        assertEquals("Personal", trf.bookName)
        assertEquals("Top Up OVO", trf.title)
        assertEquals("2026-11-25", trf.date)

        assertEquals(2, mapped.linkkuActions.size)
        val editLink = mapped.linkkuActions[0] as SseTagParser.LinkkuChatAction.EditLink
        assertEquals("lnk_9", editLink.target)
        assertEquals("Compose Docs", editLink.title)
        assertEquals("__CLEAR__", editLink.note)
        assertEquals("Reading", editLink.category)
        assertEquals(listOf("android", "compose"), editLink.tags)

        val delLink = mapped.linkkuActions[1] as SseTagParser.LinkkuChatAction.DeleteLink
        assertEquals("lnk_10", delLink.target)

        assertEquals(1, mapped.dailyOsActions.size)
        val editHabit = mapped.dailyOsActions.single() as SseTagParser.DailyOsChatAction.EditHabit
        assertEquals("hab_1", editHabit.target)
        assertEquals("Jogging", editHabit.name)
        assertEquals("Olahraga", editHabit.category)
        assertEquals("walk", editHabit.icon)
        assertEquals(listOf(1, 3, 5, 0), editHabit.activeDays)
    }

    @Test
    fun mapToolCallsMapsReadUrlToUrlSearchAction() {
        val calls = listOf(
            LlmToolCallDto(
                id = "url_1",
                function = LlmToolCallFunctionDto(
                    name = "read_url",
                    arguments = """{"url":"https://developer.android.com/jetpack/compose"}"""
                )
            ),
            LlmToolCallDto(
                id = "url_empty",
                function = LlmToolCallFunctionDto(
                    name = "read_url",
                    arguments = """{"url":""}"""
                )
            )
        )

        val mapped = ToolCallMapper.mapToolCalls(calls)
        assertEquals(1, mapped.searchActions.size)
        assertEquals("url", mapped.searchActions.single().scope)
        assertEquals("https://developer.android.com/jetpack/compose", mapped.searchActions.single().query)
    }

    @Test
    fun mapToolCallsMapsMemorySummarizeAction() {
        val calls = listOf(
            LlmToolCallDto(
                id = "mem_sum",
                function = LlmToolCallFunctionDto(
                    name = "manage_memory_kg",
                    arguments = """{"action":"memory_summarize"}"""
                )
            )
        )
        val mapped = ToolCallMapper.mapToolCalls(calls)
        assertEquals(listOf(SseTagParser.MemoryChatAction.SummarizeProfile), mapped.memoryActions)
    }

    @Test
    fun mapToolCallsMapsDeviceOpenAppAndOpenSettings() {
        val calls = listOf(
            LlmToolCallDto(
                id = "app_1",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"open_app","app_name":"WA Business"}"""
                )
            ),
            LlmToolCallDto(
                id = "set_1",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"open_settings","target":"wifi"}"""
                )
            )
        )
        val mapped = ToolCallMapper.mapToolCalls(calls)
        assertEquals(2, mapped.deviceActions.size)
        assertEquals(SseTagParser.DeviceChatAction.OpenApp("WA Business"), mapped.deviceActions[0])
        assertEquals(SseTagParser.DeviceChatAction.OpenSettings("wifi"), mapped.deviceActions[1])
    }

    @Test
    fun mapToolCallsMapsLoadSkillToSkillsSearchAndToolsForContextScopesManageSkill() {
        val calls = listOf(
            LlmToolCallDto(
                id = "load_1",
                function = LlmToolCallFunctionDto(
                    name = "load_skill",
                    arguments = """{"skill_id":"cucimoney-financial-advisor","query":"master budget"}"""
                )
            ),
            LlmToolCallDto(
                id = "load_2",
                function = LlmToolCallFunctionDto(
                    name = "load_skill",
                    arguments = """{"skill_id":"ideku-execution-strategist"}"""
                )
            )
        )

        val mapped = ToolCallMapper.mapToolCalls(calls)
        assertEquals(2, mapped.searchActions.size)
        assertEquals("skills", mapped.searchActions[0].scope)
        assertEquals("skill=cucimoney-financial-advisor;q=master budget", mapped.searchActions[0].query)
        assertEquals("skills", mapped.searchActions[1].scope)
        assertEquals("skill=ideku-execution-strategist", mapped.searchActions[1].query)

        val defaultTools = RemToolDefinitions.toolsForContext(isTemporary = false, includeManageSkill = false)
        assertEquals(true, defaultTools.any { it.function.name == "load_skill" })
        assertEquals(false, defaultTools.any { it.function.name == "manage_skill" })

        val architectTools = RemToolDefinitions.toolsForContext(isTemporary = false, includeManageSkill = true)
        assertEquals(true, architectTools.any { it.function.name == "manage_skill" })

        val tempTools = RemToolDefinitions.toolsForContext(isTemporary = true, includeManageSkill = true)
        assertEquals(true, tempTools.any { it.function.name == "load_skill" })
        assertEquals(false, tempTools.any { it.function.name == "manage_skill" })
        val tempDeviceTool = tempTools.firstOrNull { it.function.name == "device_action" }
        assertEquals(true, tempDeviceTool != null)
        val tempDeviceParams = tempDeviceTool?.function?.parameters.toString()
        assertEquals(true, tempDeviceParams.contains("set_costume"))
        assertEquals(true, tempDeviceParams.contains("set_particle"))
        assertEquals(true, tempDeviceParams.contains("set_stage"))
        assertEquals(false, tempDeviceParams.contains("alarm"))
        assertEquals(false, tempDeviceParams.contains("open_app"))
    }

    @Test
    fun mapToolCallsMapsEndCallAndMediaControlDeviceActions() {
        val calls = listOf(
            LlmToolCallDto(
                id = "dev_stop",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"stop_media"}"""
                )
            ),
            LlmToolCallDto(
                id = "dev_pause",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"pause_media"}"""
                )
            ),
            LlmToolCallDto(
                id = "dev_next",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"next_media"}"""
                )
            ),
            LlmToolCallDto(
                id = "dev_end_call",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"end_call"}"""
                )
            )
        )

        val mapped = ToolCallMapper.mapToolCalls(calls)
        assertEquals(4, mapped.deviceActions.size)
        assertEquals(SseTagParser.DeviceChatAction.ControlMedia("stop"), mapped.deviceActions[0])
        assertEquals(SseTagParser.DeviceChatAction.ControlMedia("pause"), mapped.deviceActions[1])
        assertEquals(SseTagParser.DeviceChatAction.ControlMedia("next"), mapped.deviceActions[2])
        assertEquals(SseTagParser.DeviceChatAction.EndCall, mapped.deviceActions[3])
    }

    @Test
    fun mapToolCallsMapsStageControlActions() {
        val calls = listOf(
            LlmToolCallDto(
                id = "st_costume",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"set_costume","target":"baju renang"}"""
                )
            ),
            LlmToolCallDto(
                id = "st_particle",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"set_particle","target":"salju","density":"lebat"}"""
                )
            ),
            LlmToolCallDto(
                id = "st_hide",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"set_stage","target":"sembunyi"}"""
                )
            ),
            LlmToolCallDto(
                id = "st_show",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"show_stage"}"""
                )
            ),
            LlmToolCallDto(
                id = "st_empty_costume",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"set_costume","target":""}"""
                )
            ),
            LlmToolCallDto(
                id = "st_null_costume",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"set_costume","target":null}"""
                )
            ),
            LlmToolCallDto(
                id = "st_null_density",
                function = LlmToolCallFunctionDto(
                    name = "device_action",
                    arguments = """{"action":"set_particle","target":"sakura","density":null}"""
                )
            )
        )

        val mapped = ToolCallMapper.mapToolCalls(calls)
        assertEquals(5, mapped.deviceActions.size)
        assertEquals(SseTagParser.DeviceChatAction.SetStageCostume("baju renang"), mapped.deviceActions[0])
        assertEquals(SseTagParser.DeviceChatAction.SetStageParticle("salju", "lebat"), mapped.deviceActions[1])
        assertEquals(SseTagParser.DeviceChatAction.SetStageHidden(true), mapped.deviceActions[2])
        assertEquals(SseTagParser.DeviceChatAction.SetStageHidden(false), mapped.deviceActions[3])
        assertEquals(SseTagParser.DeviceChatAction.SetStageParticle("sakura", null), mapped.deviceActions[4])
    }
}

