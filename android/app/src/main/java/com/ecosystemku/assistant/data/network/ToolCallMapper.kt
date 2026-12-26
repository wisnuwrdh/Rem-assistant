package com.ecosystemku.assistant.data.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class MappedToolCalls(
    val searchActions: List<SseTagParser.SearchQueryAction> = emptyList(),
    val memoryActions: List<SseTagParser.MemoryChatAction> = emptyList(),
    val kgActions: List<SseTagParser.KgChatAction> = emptyList(),
    val kronikActions: List<SseTagParser.KronikChatAction> = emptyList(),
    val linkkuActions: List<SseTagParser.LinkkuChatAction> = emptyList(),
    val cuciActions: List<SseTagParser.CuciChatAction> = emptyList(),
    val idekuActions: List<SseTagParser.IdekuChatAction> = emptyList(),
    val dailyOsActions: List<SseTagParser.DailyOsChatAction> = emptyList(),
    val kontenActions: List<SseTagParser.KontenChatAction> = emptyList(),
    val deviceActions: List<SseTagParser.DeviceChatAction> = emptyList(),
    val skillActions: List<SseTagParser.SkillChatAction> = emptyList()
)

object ToolCallMapper {
    private val json = Json { ignoreUnknownKeys = true }

    fun mapToolCalls(toolCalls: List<LlmToolCallDto>): MappedToolCalls {
        if (toolCalls.isEmpty()) return MappedToolCalls()

        val searchActions = mutableListOf<SseTagParser.SearchQueryAction>()
        val memoryActions = mutableListOf<SseTagParser.MemoryChatAction>()
        val kgActions = mutableListOf<SseTagParser.KgChatAction>()
        val kronikActions = mutableListOf<SseTagParser.KronikChatAction>()
        val linkkuActions = mutableListOf<SseTagParser.LinkkuChatAction>()
        val cuciActions = mutableListOf<SseTagParser.CuciChatAction>()
        val idekuActions = mutableListOf<SseTagParser.IdekuChatAction>()
        val dailyOsActions = mutableListOf<SseTagParser.DailyOsChatAction>()
        val kontenActions = mutableListOf<SseTagParser.KontenChatAction>()
        val deviceActions = mutableListOf<SseTagParser.DeviceChatAction>()
        val skillActions = mutableListOf<SseTagParser.SkillChatAction>()

        toolCalls.forEach { call ->
            val args = parseArgsObject(call.function.arguments) ?: return@forEach
            when (call.function.name.trim()) {
                "search_archive" -> mapSearch(args)?.let(searchActions::add)
                "read_url" -> mapReadUrl(args)?.let(searchActions::add)
                "load_skill" -> mapLoadSkill(args)?.let(searchActions::add)
                "read_document" -> mapReadDocument(args)?.let(searchActions::add)
                "stress_test" -> mapStressTest(args)?.let(searchActions::add)
                "manage_cucimoney" -> mapCuci(args)?.let(cuciActions::add)
                "manage_dailyos" -> mapDailyOs(args)?.let(dailyOsActions::add)
                "manage_kronik" -> mapKronik(args)?.let(kronikActions::add)
                "manage_ideku" -> mapIdeku(args)?.let(idekuActions::add)
                "manage_linkku" -> mapLinkku(args)?.let(linkkuActions::add)
                "manage_konten" -> mapKonten(args)?.let(kontenActions::add)
                "manage_memory_kg" -> {
                    mapMemory(args)?.let(memoryActions::add)
                    mapKg(args)?.let(kgActions::add)
                }
                "manage_skill" -> mapSkill(args)?.let(skillActions::add)
                "device_action" -> mapDevice(args)?.let(deviceActions::add)
            }
        }

        return MappedToolCalls(
            searchActions = searchActions.take(5),
            memoryActions = memoryActions,
            kgActions = kgActions,
            kronikActions = kronikActions,
            linkkuActions = linkkuActions,
            cuciActions = cuciActions,
            idekuActions = idekuActions,
            dailyOsActions = dailyOsActions,
            kontenActions = kontenActions,
            deviceActions = deviceActions,
            skillActions = skillActions
        )
    }

    fun mergeIntoParsedFinal(
        base: SseTagParser.ParsedFinal,
        mapped: MappedToolCalls
    ): SseTagParser.ParsedFinal {
        val mergedSearch = (base.searchActions + mapped.searchActions).take(5)
        return base.copy(
            searchAction = mergedSearch.firstOrNull(),
            searchActions = mergedSearch,
            memoryActions = base.memoryActions + mapped.memoryActions,
            kgActions = base.kgActions + mapped.kgActions,
            kronikActions = base.kronikActions + mapped.kronikActions,
            linkkuActions = base.linkkuActions + mapped.linkkuActions,
            cuciActions = base.cuciActions + mapped.cuciActions,
            idekuActions = base.idekuActions + mapped.idekuActions,
            dailyOsActions = base.dailyOsActions + mapped.dailyOsActions,
            kontenActions = base.kontenActions + mapped.kontenActions,
            deviceActions = base.deviceActions + mapped.deviceActions,
            skillActions = base.skillActions + mapped.skillActions
        )
    }

    private fun parseArgsObject(rawArgs: String): JsonObject? {
        val trimmed = rawArgs.trim()
        if (trimmed.isEmpty()) return JsonObject(emptyMap())
        return runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull()
    }

    private fun JsonObject.str(key: String): String {
        val prim = this[key] as? JsonPrimitive ?: return ""
        if (prim is kotlinx.serialization.json.JsonNull) return ""
        return prim.content.trim()
    }

    private fun JsonObject.rawArrayOrString(key: String): String {
        return when (val el = this[key]) {
            is JsonPrimitive -> el.content.trim()
            is JsonArray -> el.mapNotNull { (it as? JsonPrimitive)?.content?.trim() ?: runCatching { it.jsonPrimitive.content.trim() }.getOrNull() }
                .filter { it.isNotEmpty() }
                .joinToString(",")
            else -> ""
        }
    }

    private fun JsonObject.strList(key: String): List<String> {
        return when (val el = this[key]) {
            is JsonArray -> el.mapNotNull {
                (it as? JsonPrimitive)?.content?.trim() ?: runCatching { it.jsonPrimitive.content.trim() }.getOrNull()
            }.filter { it.isNotEmpty() }.distinct()
            is JsonPrimitive -> SseTagParser.parseKontenReviewList(el.content)
            else -> emptyList()
        }
    }

    private fun JsonObject.longAmount(key: String): Long? {
        val raw = str(key)
        if (raw.isBlank()) return null
        return raw.toLongOrNull()?.takeIf { it > 0L } ?: SseTagParser.parseAmountRupiah(raw)
    }

    private fun mapSearch(args: JsonObject): SseTagParser.SearchQueryAction? {
        val scope = args.str("scope").ifBlank { "all" }
        val query = args.str("query")
        return SseTagParser.parseSearchPayload("$scope|$query")
    }

    private fun mapReadUrl(args: JsonObject): SseTagParser.SearchQueryAction? {
        val rawUrl = args.str("url").ifBlank { args.str("target") }.ifBlank { args.str("query") }
        if (rawUrl.isBlank()) return null
        return SseTagParser.SearchQueryAction(scope = "url", query = rawUrl.take(500))
    }

    private fun mapLoadSkill(args: JsonObject): SseTagParser.SearchQueryAction? {
        val skillId = args.str("skill_id").ifBlank { args.str("id") }.ifBlank { args.str("skill") }
        if (skillId.isBlank()) return null
        val q = args.str("query").ifBlank { args.str("q") }
        val payload = if (q.isNotBlank()) "skill=$skillId;q=$q" else "skill=$skillId"
        return SseTagParser.SearchQueryAction(scope = "skills", query = payload.take(500))
    }

    private fun mapReadDocument(args: JsonObject): SseTagParser.SearchQueryAction {
        val file = args.str("file").ifBlank { args.str("filename") }.ifBlank { args.str("dokumen") }
        val chunk = args.str("chunk").ifBlank { args.str("part") }.ifBlank { args.str("bagian") }.ifBlank { args.str("section") }
        val q = args.str("query").ifBlank { args.str("q") }
        val parts = buildList {
            if (file.isNotBlank()) add("file=${file.replace(';', ' ').trim()}")
            if (chunk.isNotBlank()) add("chunk=${chunk.replace(';', ' ').trim()}")
            if (q.isNotBlank()) add("q=${q.replace(';', ' ').trim()}")
        }
        val payload = if (parts.isEmpty()) "outline" else parts.joinToString(";")
        return SseTagParser.SearchQueryAction(scope = "doc", query = payload.take(240))
    }

    private fun mapStressTest(args: JsonObject): SseTagParser.SearchQueryAction? {
        val title = args.str("title").ifBlank { args.str("judul") }.ifBlank { "Simulasi Keputusan" }
        val fields = buildList {
            add("title=${title.replace(';', ' ').replace('|', ' ').trim()}")
            fun addIfPresent(param: String, vararg aliases: String) {
                val raw = (listOf(param) + aliases.toList())
                    .firstNotNullOfOrNull { k -> args.str(k).takeIf { it.isNotBlank() } }
                    ?: return
                add("$param=${raw.replace(';', ' ').replace('|', ' ').trim()}")
            }
            addIfPresent("book", "buku")
            addIfPresent("spend", "one_time_spend", "beli")
            addIfPresent("monthly_cost", "cicilan", "cost")
            addIfPresent("monthly_income", "income", "pemasukan")
            addIfPresent("delay_months", "delay", "tunda")
            addIfPresent("projects", "added_projects", "proyek")
            addIfPresent("hours", "weekly_hours", "jam")
            addIfPresent("todos", "weekly_todos", "tugas")
            addIfPresent("content_target", "konten_target", "target_konten")
            addIfPresent("exclude_wishlist", "wishlist")
            addIfPresent("horizon")
        }
        return SseTagParser.SearchQueryAction(
            scope = "stress_test",
            query = fields.joinToString(";").take(500)
        )
    }

    private fun mapCuci(args: JsonObject): SseTagParser.CuciChatAction? {
        return when (args.str("action").lowercase()) {
            "add" -> {
                val amount = args.longAmount("amount") ?: return null
                val dirRaw = args.str("direction").lowercase()
                val dir = if (dirRaw in setOf("in", "income", "masuk", "pemasukan")) "in" else "out"
                val title = args.str("title").ifBlank { if (dir == "in") "Pemasukan" else "Pengeluaran" }
                SseTagParser.CuciChatAction.AddTransaction(
                    direction = dir,
                    amount = amount,
                    title = title,
                    categoryName = args.str("category"),
                    accountName = args.str("account"),
                    bookName = args.str("book"),
                    date = SseTagParser.normalizeCuciDate(args.str("date"))
                )
            }
            "edit" -> {
                val target = args.str("target")
                if (target.isBlank()) return null
                val amount = args.longAmount("amount")
                val title = args.str("title")
                val cat = args.str("category")
                val acc = args.str("account")
                val date = SseTagParser.normalizeCuciDate(args.str("date"))
                if (amount == null && title.isBlank() && cat.isBlank() && acc.isBlank() && date.isBlank()) return null
                SseTagParser.CuciChatAction.EditTransaction(
                    target = target,
                    amount = amount,
                    title = title,
                    categoryName = cat,
                    accountName = acc,
                    date = date
                )
            }
            "del", "delete" -> {
                val target = args.str("target")
                if (target.isBlank()) null else SseTagParser.CuciChatAction.DeleteTransaction(target = target)
            }
            "transfer", "trf", "pindah" -> {
                val amount = args.longAmount("amount") ?: return null
                val fromAcc = args.str("account").ifBlank { args.str("from_account") }
                val toAcc = args.str("to_account").ifBlank { args.str("destination") }
                if (amount <= 0L || fromAcc.isBlank() || toAcc.isBlank()) return null
                if (fromAcc.equals(toAcc, ignoreCase = true)) return null
                SseTagParser.CuciChatAction.Transfer(
                    amount = amount,
                    fromAccountName = fromAcc,
                    toAccountName = toAcc,
                    bookName = args.str("book"),
                    title = args.str("title"),
                    date = SseTagParser.normalizeCuciDate(args.str("date"))
                )
            }
            "save_wishlist", "save" -> {
                val wish = args.str("wishlist_query").ifBlank { args.str("target") }.ifBlank { args.str("title") }
                val amount = args.longAmount("amount") ?: return null
                if (wish.isBlank()) return null
                SseTagParser.CuciChatAction.SaveWishlist(
                    wishlistQuery = wish,
                    amount = amount,
                    accountName = args.str("account"),
                    bookName = args.str("book")
                )
            }
            "realize_wishlist", "realize" -> {
                val wish = args.str("wishlist_query").ifBlank { args.str("target") }.ifBlank { args.str("title") }
                if (wish.isBlank()) return null
                SseTagParser.CuciChatAction.RealizeWishlist(
                    wishlistQuery = wish,
                    accountName = args.str("account"),
                    paidAmount = args.longAmount("amount") ?: 0L,
                    bookName = args.str("book")
                )
            }
            else -> null
        }
    }

    private fun mapDailyOs(args: JsonObject): SseTagParser.DailyOsChatAction? {
        return when (args.str("action").lowercase()) {
            "add_habit" -> {
                val name = args.str("title").ifBlank { args.str("target") }
                if (name.isBlank()) null
                else SseTagParser.DailyOsChatAction.AddHabit(
                    name = name,
                    category = args.str("category").ifBlank { "General" },
                    icon = args.str("icon").ifBlank { "star" }
                )
            }
            "add_todo" -> {
                val title = args.str("title").ifBlank { args.str("target") }
                if (title.isBlank()) null
                else {
                    val pri = when (args.str("priority").lowercase()) {
                        "urgent", "soon", "normal" -> args.str("priority").lowercase()
                        else -> "urgent"
                    }
                    val dlRaw = args.str("deadline")
                    val dl = if (Regex("""^\d{4}-\d{2}-\d{2}$""").matches(dlRaw)) dlRaw else ""
                    SseTagParser.DailyOsChatAction.AddTodo(title = title, priority = pri, deadline = dl)
                }
            }
            "check" -> {
                val q = args.str("target").ifBlank { args.str("title") }
                if (q.isBlank()) null else SseTagParser.DailyOsChatAction.CheckItem(query = q, item = args.str("item"))
            }
            "uncheck" -> {
                val q = args.str("target").ifBlank { args.str("title") }
                if (q.isBlank()) null else SseTagParser.DailyOsChatAction.UncheckItem(query = q, item = args.str("item"))
            }
            "edit_todo" -> {
                val target = args.str("target")
                if (target.isBlank()) return null
                val title = args.str("title")
                val pri = when (args.str("priority").lowercase()) {
                    "urgent", "soon", "normal" -> args.str("priority").lowercase()
                    else -> ""
                }
                val dlRaw = args.str("deadline")
                val dl = when {
                    dlRaw.lowercase() in setOf("-", "none", "hapus", "clear") -> "__CLEAR__"
                    Regex("""^\d{4}-\d{2}-\d{2}$""").matches(dlRaw) -> dlRaw
                    else -> ""
                }
                if (title.isBlank() && pri.isBlank() && dl.isBlank()) null
                else SseTagParser.DailyOsChatAction.EditTodo(target = target, title = title, priority = pri, deadline = dl)
            }
            "del_todo" -> {
                val target = args.str("target")
                if (target.isBlank()) null else SseTagParser.DailyOsChatAction.DeleteTodo(target = target)
            }
            "edit_habit", "update_habit" -> {
                val target = args.str("target")
                if (target.isBlank()) return null
                val name = args.str("title").ifBlank { args.str("name") }
                val category = args.str("category")
                val icon = args.str("icon")
                val rawDays = args.rawArrayOrString("active_days")
                val activeDays = if (rawDays.isNotBlank()) {
                    SseTagParser.parseDailyOsActiveDays(rawDays) ?: return null
                } else null
                if (name.isBlank() && category.isBlank() && icon.isBlank() && activeDays == null) null
                else SseTagParser.DailyOsChatAction.EditHabit(
                    target = target,
                    name = name,
                    category = category,
                    icon = icon,
                    activeDays = activeDays
                )
            }
            "archive_habit" -> {
                val target = args.str("target")
                if (target.isBlank()) null else SseTagParser.DailyOsChatAction.ArchiveHabit(target = target, deletePermanently = false)
            }
            "del_habit" -> {
                val target = args.str("target")
                if (target.isBlank()) null else SseTagParser.DailyOsChatAction.ArchiveHabit(target = target, deletePermanently = true)
            }
            else -> null
        }
    }

    private fun mapKronik(args: JsonObject): SseTagParser.KronikChatAction? {
        return when (args.str("action").lowercase()) {
            "add" -> {
                val title = args.str("title")
                val content = args.str("content")
                val mood = args.str("mood").takeIf { it.isNotBlank() && it != "-" }
                if (title.isBlank() && content.isBlank()) null
                else SseTagParser.KronikChatAction.AddEntry(title = title, content = content, mood = mood)
            }
            "edit" -> {
                val target = args.str("target")
                if (target.isBlank()) return null
                val title = args.str("title")
                val content = args.str("content")
                val rawMood = args.str("mood")
                val mood = when {
                    rawMood.isBlank() -> null
                    rawMood.lowercase() in setOf("-", "none", "hapus", "clear") -> "__CLEAR__"
                    else -> rawMood
                }
                val date = SseTagParser.normalizeCuciDate(args.str("date"))
                if (title.isBlank() && content.isBlank() && mood == null && date.isBlank()) null
                else SseTagParser.KronikChatAction.EditEntry(
                    target = target,
                    title = title,
                    content = content,
                    mood = mood,
                    date = date
                )
            }
            "del", "delete" -> {
                val target = args.str("target")
                if (target.isBlank()) null else SseTagParser.KronikChatAction.DeleteEntry(target = target, archiveOnly = false)
            }
            "archive" -> {
                val target = args.str("target")
                if (target.isBlank()) null else SseTagParser.KronikChatAction.DeleteEntry(target = target, archiveOnly = true)
            }
            "merge" -> {
                val src = args.str("target")
                val dst = args.str("destination")
                if (src.isBlank() || dst.isBlank()) null
                else SseTagParser.KronikChatAction.MergeEntries(sourceTarget = src, destinationTarget = dst)
            }
            else -> null
        }
    }

    private fun mapIdeku(args: JsonObject): SseTagParser.IdekuChatAction? {
        return when (args.str("action").lowercase()) {
            "add" -> {
                val title = args.str("title")
                if (title.isBlank()) return null
                val type = if (args.str("type").equals("Wishlist", ignoreCase = true)) "Wishlist" else "Idea"
                val pri = SseTagParser.normalizeIdekuPriority(args.str("priority"))
                if (type == "Wishlist") {
                    SseTagParser.IdekuChatAction.AddItem(
                        type = "Wishlist",
                        title = title,
                        category = args.str("category").ifBlank { "Belanja" },
                        priority = pri,
                        notes = args.str("notes"),
                        price = args.longAmount("price") ?: 0L
                    )
                } else {
                    SseTagParser.IdekuChatAction.AddItem(
                        type = "Idea",
                        title = title,
                        category = args.str("category").ifBlank { "Personal" },
                        priority = pri,
                        notes = args.str("notes"),
                        jalur = args.str("jalur")
                    )
                }
            }
            "status" -> {
                val target = args.str("target")
                val status = SseTagParser.normalizeIdekuStatus(args.str("status")) ?: return null
                if (target.isBlank()) null else SseTagParser.IdekuChatAction.SetStatus(target = target, status = status)
            }
            "edit" -> {
                val target = args.str("target")
                if (target.isBlank()) return null
                val title = args.str("title")
                val cat = args.str("category")
                val priRaw = args.str("priority")
                val pri = if (priRaw.isNotBlank()) SseTagParser.normalizeIdekuPriority(priRaw) else ""
                val notes = args.str("notes")
                val jalur = args.str("jalur")
                val price = args.str("price").replace(Regex("""[^0-9]"""), "").toLongOrNull()
                if (title.isBlank() && cat.isBlank() && pri.isBlank() && notes.isBlank() && jalur.isBlank() && price == null) null
                else SseTagParser.IdekuChatAction.EditItem(
                    target = target,
                    title = title,
                    category = cat,
                    priority = pri,
                    notes = notes,
                    jalur = jalur,
                    price = price
                )
            }
            "archive" -> {
                val target = args.str("target")
                if (target.isBlank()) null else SseTagParser.IdekuChatAction.ArchiveItem(target = target)
            }
            "merge" -> {
                val src = args.str("target")
                val dst = args.str("destination")
                if (src.isBlank() || dst.isBlank()) null
                else SseTagParser.IdekuChatAction.MergeItems(sourceTarget = src, destinationTarget = dst)
            }
            "del", "delete" -> {
                val target = args.str("target")
                if (target.isBlank()) null else SseTagParser.IdekuChatAction.DeleteItem(target = target)
            }
            else -> null
        }
    }

    private fun mapLinkku(args: JsonObject): SseTagParser.LinkkuChatAction? {
        val action = args.str("action").lowercase().ifBlank {
            if (args.str("url").isNotBlank()) "add" else ""
        }
        return when (action) {
            "add" -> {
                val url = SseTagParser.normalizeHttpUrl(args.str("url")) ?: return null
                val tags = args.rawArrayOrString("tags")
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                SseTagParser.LinkkuChatAction.AddLink(
                    url = url,
                    title = args.str("title"),
                    note = args.str("note"),
                    category = args.str("category"),
                    tags = tags
                )
            }
            "edit", "update" -> {
                val target = args.str("target")
                if (target.isBlank()) return null
                val title = args.str("title")
                val note = SseTagParser.normalizeClearableText(args.str("note"))
                val category = SseTagParser.normalizeClearableText(args.str("category"))
                val tags = SseTagParser.parseClearableTags(args.rawArrayOrString("tags"))
                val rawUrl = args.str("url")
                val url = if (rawUrl.isNotBlank()) (SseTagParser.normalizeHttpUrl(rawUrl) ?: return null) else ""
                if (title.isBlank() && note.isBlank() && category.isBlank() && tags == null && url.isBlank()) {
                    null
                } else {
                    SseTagParser.LinkkuChatAction.EditLink(
                        target = target,
                        title = title,
                        note = note,
                        category = category,
                        tags = tags,
                        url = url
                    )
                }
            }
            "del", "delete", "remove" -> {
                val target = args.str("target").ifBlank { args.str("url") }
                if (target.isBlank()) null else SseTagParser.LinkkuChatAction.DeleteLink(target = target)
            }
            else -> null
        }
    }

    private fun mapMemory(args: JsonObject): SseTagParser.MemoryChatAction? {
        return when (args.str("action").lowercase()) {
            "memory_set" -> {
                val catRaw = args.str("category").lowercase()
                val cat = if (catRaw in setOf("identitas", "preferensi", "kebiasaan", "tujuan", "catatan")) catRaw else "catatan"
                val key = args.str("fact_key")
                    .lowercase()
                    .replace(Regex("[^a-z0-9_]+"), "_")
                    .trim('_')
                    .take(48)
                val valTxt = args.str("fact_value").take(180)
                if (key.length < 2 || valTxt.isBlank()) null
                else SseTagParser.MemoryChatAction.SetMemory(category = cat, factKey = key, factValue = valTxt)
            }
            "memory_del" -> {
                val q = args.str("target").ifBlank { args.str("fact_key") }
                if (q.isBlank()) null else SseTagParser.MemoryChatAction.DeleteMemory(query = q)
            }
            "memory_summarize", "summarize", "memory_refresh" -> {
                SseTagParser.MemoryChatAction.SummarizeProfile
            }
            else -> null
        }
    }

    private fun mapKg(args: JsonObject): SseTagParser.KgChatAction? {
        return when (args.str("action").lowercase()) {
            "kg_update" -> {
                val target = args.str("target")
                val label = args.str("label")
                val summary = args.str("summary")
                val nodeType = args.str("node_type").uppercase()
                if (target.isBlank() || (label.isBlank() && summary.isBlank() && nodeType.isBlank())) null
                else SseTagParser.KgChatAction.UpdateNode(
                    target = target,
                    newLabel = label,
                    newSummary = summary,
                    newType = nodeType,
                    reason = args.str("reason")
                )
            }
            "kg_archive" -> {
                val target = args.str("target")
                if (target.isBlank()) null else SseTagParser.KgChatAction.ArchiveNode(target = target, reason = args.str("reason"))
            }
            "kg_merge" -> {
                val src = args.str("target")
                val dst = args.str("destination")
                if (src.isBlank() || dst.isBlank()) null
                else SseTagParser.KgChatAction.MergeNodes(sourceTarget = src, destinationTarget = dst, reason = args.str("reason"))
            }
            else -> null
        }
    }

    private fun mapDevice(args: JsonObject): SseTagParser.DeviceChatAction? {
        return when (args.str("action").lowercase()) {
            "open_url" -> {
                val raw = args.str("url")
                if (raw.isBlank()) return null
                val hasScheme = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:""").containsMatchIn(raw)
                val url = when {
                    raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) -> raw
                    hasScheme -> return null
                    else -> "https://$raw"
                }
                SseTagParser.DeviceChatAction.OpenUrl(url)
            }
            "share" -> {
                val txt = args.str("text").ifBlank { args.str("title") }
                if (txt.isBlank()) null else SseTagParser.DeviceChatAction.ShareText(txt)
            }
            "alarm" -> {
                val hm = SseTagParser.parseHourMinute(args.str("time")) ?: return null
                SseTagParser.DeviceChatAction.SetAlarm(hm.first, hm.second, args.str("title"))
            }
            "timer" -> {
                val secs = SseTagParser.parseTimerSeconds(args.str("duration")) ?: return null
                SseTagParser.DeviceChatAction.SetTimer(secs, args.str("title"))
            }
            "reminder" -> {
                val hm = SseTagParser.parseHourMinute(args.str("time")) ?: return null
                val dateStr = SseTagParser.normalizeDeviceDate(args.str("date"))
                    .ifBlank { java.time.LocalDate.now().toString() }
                val msg = args.str("title").ifBlank { args.str("text") }.ifBlank { "Pengingat dari Rem" }
                SseTagParser.DeviceChatAction.SetReminder(dateStr, hm.first, hm.second, msg)
            }
            "del_reminder" -> {
                val target = args.str("target").ifBlank { args.str("title") }
                if (target.isBlank()) null else SseTagParser.DeviceChatAction.CancelReminder(target)
            }
            "cal_add" -> {
                val title = args.str("title")
                if (title.isBlank()) return null
                val dateStr = SseTagParser.normalizeDeviceDate(args.str("date"))
                    .ifBlank { java.time.LocalDate.now().toString() }
                val startHm = SseTagParser.parseHourMinute(args.str("time")) ?: (9 to 0)
                val endHm = SseTagParser.parseHourMinute(args.str("end_time"))
                SseTagParser.DeviceChatAction.AddCalendarEvent(
                    title = title,
                    dateStr = dateStr,
                    startHour = startHm.first,
                    startMinute = startHm.second,
                    endHour = endHm?.first,
                    endMinute = endHm?.second,
                    location = args.str("location"),
                    description = args.str("description")
                )
            }
            "open_app", "launch_app", "buka_app" -> {
                val appName = args.str("app_name")
                    .ifBlank { args.str("target") }
                    .ifBlank { args.str("title") }
                if (appName.isBlank()) null else SseTagParser.DeviceChatAction.OpenApp(appName)
            }
            "open_settings", "settings", "buka_setelan" -> {
                val target = args.str("target")
                    .ifBlank { args.str("title") }
                    .ifBlank { args.str("app_name") }
                    .ifBlank { "umum" }
                SseTagParser.DeviceChatAction.OpenSettings(target)
            }
            "play_ambient", "ambient", "suara_alam", "putar_suara_alam", "set_ambient" -> {
                val rawTarget = args.str("target")
                    .ifBlank { args.str("title") }
                    .ifBlank { args.str("text") }
                val rawDuration = args.str("duration").takeIf { it.isNotBlank() }
                val (query, mins) = com.ecosystemku.assistant.data.audio.AmbientPlaybackHelper
                    .splitQueryAndDuration(rawTarget, rawDuration)
                SseTagParser.DeviceChatAction.PlayAmbient(
                    query = query.take(120),
                    durationMinutes = mins
                )
            }
            "stop_ambient", "matikan_suara_alam", "hentikan_suara_alam", "pause_ambient" -> {
                SseTagParser.DeviceChatAction.StopAmbient
            }
            "set_costume", "costume", "ganti_kostum", "kostum" -> {
                val query = args.str("target")
                    .ifBlank { args.str("title") }
                    .ifBlank { args.str("text") }
                    .trim()
                if (query.isEmpty()) null else SseTagParser.DeviceChatAction.SetStageCostume(query.take(80))
            }
            "set_particle", "particle", "partikel", "efek_partikel" -> {
                val effectQuery = args.str("target")
                    .ifBlank { args.str("title") }
                    .ifBlank { args.str("text") }
                    .trim()
                val densityQuery = args.str("density").trim().takeIf { it.isNotEmpty() }
                if (effectQuery.isEmpty() && densityQuery == null) null
                else SseTagParser.DeviceChatAction.SetStageParticle(
                    effectQuery = effectQuery.take(80),
                    densityQuery = densityQuery?.take(40)
                )
            }
            "stop_particle", "matikan_partikel" -> {
                SseTagParser.DeviceChatAction.SetStageParticle(effectQuery = "none", densityQuery = null)
            }
            "set_stage", "stage", "panggung" -> {
                val query = args.str("target")
                    .ifBlank { args.str("title") }
                    .ifBlank { args.str("text") }
                    .trim()
                com.ecosystemku.assistant.live2d.StageCommandResolver.resolveStageHidden(query)?.let { hidden ->
                    SseTagParser.DeviceChatAction.SetStageHidden(hidden)
                }
            }
            "hide_stage", "sembunyikan_panggung" -> {
                SseTagParser.DeviceChatAction.SetStageHidden(true)
            }
            "show_stage", "tampilkan_panggung" -> {
                SseTagParser.DeviceChatAction.SetStageHidden(false)
            }
            "play_music", "putar_musik", "play_song", "music" -> {
                val query = args.str("target")
                    .ifBlank { args.str("title") }
                    .ifBlank { args.str("text") }
                    .ifBlank { "acak" }
                SseTagParser.DeviceChatAction.PlayMusic(query.take(120))
            }
            "stop_media", "stop_music", "matikan_musik", "hentikan_musik", "stop_audiobook", "stop_book" -> {
                SseTagParser.DeviceChatAction.ControlMedia("stop")
            }
            "pause_media", "pause_music", "jeda_musik", "pause_book" -> {
                SseTagParser.DeviceChatAction.ControlMedia("pause")
            }
            "resume_media", "resume_music", "lanjut_musik", "lanjutkan_musik" -> {
                SseTagParser.DeviceChatAction.ControlMedia("resume")
            }
            "next_media", "next_song", "lagu_berikutnya", "next_section" -> {
                SseTagParser.DeviceChatAction.ControlMedia("next")
            }
            "prev_media", "prev_song", "previous_media", "lagu_sebelumnya" -> {
                SseTagParser.DeviceChatAction.ControlMedia("previous")
            }
            "end_call", "hang_up", "tutup_telepon", "tutup_call", "akhiri_panggilan" -> {
                SseTagParser.DeviceChatAction.EndCall
            }
            else -> null
        }
    }

    private fun mapSkill(args: JsonObject): SseTagParser.SkillChatAction? {
        return SseTagParser.parseSkillActionJson(args)
    }

    private fun mapKonten(args: JsonObject): SseTagParser.KontenChatAction? {
        return when (args.str("action").lowercase()) {
            "add_draft", "add", "new_draft" -> {
                val title = args.str("title")
                if (title.isBlank()) return null
                val rawDate = args.str("scheduled_date")
                    .ifBlank { args.str("scheduledDate") }
                    .ifBlank { args.str("date") }
                SseTagParser.KontenChatAction.AddDraft(
                    title = title,
                    platform = args.str("platform").ifBlank { "TikTok" },
                    format = args.str("format").ifBlank { "Video" },
                    pillar = args.str("pillar"),
                    funnel = SseTagParser.normalizeKontenFunnel(args.str("funnel")),
                    hook = args.str("hook"),
                    body = args.str("body"),
                    cta = args.str("cta"),
                    scheduledDate = SseTagParser.normalizeDeviceDate(rawDate)
                )
            }
            "edit_draft", "edit", "update_draft", "update" -> {
                val target = args.str("target")
                if (target.isBlank()) return null
                val title = args.str("title")
                val hook = args.str("hook")
                val body = args.str("body")
                val cta = args.str("cta")
                val pillar = args.str("pillar")
                val funnelRaw = args.str("funnel")
                val funnel = if (funnelRaw.isNotBlank()) SseTagParser.normalizeKontenFunnel(funnelRaw) else ""
                if (title.isBlank() && hook.isBlank() && body.isBlank() && cta.isBlank() && pillar.isBlank() && funnel.isBlank()) {
                    null
                } else {
                    SseTagParser.KontenChatAction.EditDraft(
                        target = target,
                        title = title,
                        hook = hook,
                        body = body,
                        cta = cta,
                        pillar = pillar,
                        funnel = funnel
                    )
                }
            }
            "set_status", "status" -> {
                val target = args.str("target")
                val status = SseTagParser.normalizeKontenStage(args.str("status")) ?: return null
                if (target.isBlank()) null else SseTagParser.KontenChatAction.SetStatus(target = target, status = status)
            }
            "schedule", "jadwal" -> {
                val target = args.str("target")
                if (target.isBlank()) return null
                val rawDate = args.str("scheduled_date")
                    .ifBlank { args.str("scheduledDate") }
                    .ifBlank { args.str("date") }
                val date = SseTagParser.normalizeKontenScheduleDate(rawDate) ?: return null
                SseTagParser.KontenChatAction.Schedule(target = target, scheduledDate = date)
            }
            "add_hook", "hook" -> {
                val hookText = args.str("hook_text")
                    .ifBlank { args.str("hookText") }
                    .ifBlank { args.str("hook") }
                if (hookText.isBlank()) return null
                val rawUrl = args.str("source_url").ifBlank { args.str("sourceUrl") }
                val safeUrl = if (rawUrl.isNotBlank()) SseTagParser.normalizeHttpUrl(rawUrl).orEmpty() else ""
                val patternRaw = args.str("pattern")
                    .ifBlank { args.str("pattern_type") }
                    .ifBlank { args.str("patternType") }
                SseTagParser.KontenChatAction.AddHook(
                    patternType = SseTagParser.normalizeHookPattern(patternRaw),
                    hookText = hookText,
                    sourceUrl = safeUrl,
                    notes = args.str("notes")
                )
            }
            "log_learning", "learning" -> {
                val target = args.str("target")
                if (target.isBlank()) return null
                val learning = args.str("learning_note").ifBlank { args.str("learningNote") }
                val actual = args.str("actual_note").ifBlank { args.str("actualNote") }
                if (learning.isBlank() && actual.isBlank()) null
                else SseTagParser.KontenChatAction.LogLearning(
                    target = target,
                    learningNote = learning,
                    actualNote = actual
                )
            }
            "log_review", "review" -> {
                val kept = args.strList("kept")
                val stopped = args.strList("stopped")
                val iterate = args.strList("iterate")
                val summary = args.str("summary")
                if (kept.isEmpty() && stopped.isEmpty() && iterate.isEmpty() && summary.isBlank()) null
                else SseTagParser.KontenChatAction.LogReview(
                    kept = kept,
                    stopped = stopped,
                    iterate = iterate,
                    summary = summary
                )
            }
            else -> null
        }
    }
}
