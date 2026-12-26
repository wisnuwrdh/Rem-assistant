package com.ecosystemku.assistant.data.network

import com.ecosystemku.assistant.data.audio.SpeechSegment
import com.ecosystemku.assistant.data.audio.TtsLanguagePreset
import com.ecosystemku.assistant.data.local.ChatChoicesData
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

object SseTagParser {
    private val skillJson = Json { ignoreUnknownKeys = true }
    private val JA_REGEX = Regex("""\[JA][\s\S]*?(\[/JA]|$)""", RegexOption.IGNORE_CASE)
    private val TTS_OVERRIDE_STREAM_REGEX = Regex("""\[TTS:[a-z0-9_-]+][\s\S]*?(\[/TTS]|$)""", RegexOption.IGNORE_CASE)
    private val TTS_SEG_OPEN_REGEX = Regex("""\[TTS_SEG:([a-z0-9_-]+)]""", RegexOption.IGNORE_CASE)
    private val TTS_SEG_CLOSE_REGEX = Regex("""\[/TTS_SEG]""", RegexOption.IGNORE_CASE)
    private val TTS_SEG_BLOCK_REGEX = Regex("""\[TTS_SEG:([a-z0-9_-]+)]([\s\S]*?)\[/TTS_SEG]""", RegexOption.IGNORE_CASE)
    private val SKILL_SAVE_STREAM_REGEX = Regex("""\[SKILL_SAVE][\s\S]*?(\[/SKILL_SAVE]|$)""", RegexOption.IGNORE_CASE)
    private val SKILL_SAVE_COMPLETE_REGEX = Regex("""\[SKILL_SAVE]([\s\S]*?)\[/SKILL_SAVE]""", RegexOption.IGNORE_CASE)
    private val EXPR_REGEX = Regex("""\[EXPR:([a-z]+)]""", RegexOption.IGNORE_CASE)
    private val OPEN_REGEX = Regex("""\[OPEN:([a-z0-9-]+)]""", RegexOption.IGNORE_CASE)
    private const val ACTION_TAG_BODY = """((?:(?!\[(?:EXPR|OPEN|CHOICES|OPTIONS|SEARCH|STRESS|MEMORY|KG|KRONIK|LINKKU|CUCI|IDEKU|DAILYOS|KONTEN|DEVICE|TTS|TTS_SEG|JA|SKILL_SAVE|/?TTS_SEG|/?SKILL_SAVE|/?TTS|/?JA)(?::|]))[^\]])+)"""
    private val CHOICES_REGEX = Regex("""\[(?:CHOICES|OPTIONS):$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val SEARCH_REGEX = Regex("""\[SEARCH:$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val STRESS_REGEX = Regex("""\[STRESS:$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val MEMORY_REGEX = Regex("""\[MEMORY:$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val KRONIK_REGEX = Regex("""\[KRONIK:$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val LINKKU_REGEX = Regex("""\[LINKKU:$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val CUCI_REGEX = Regex("""\[CUCI:$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val IDEKU_REGEX = Regex("""\[IDEKU:$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val DAILYOS_REGEX = Regex("""\[DAILYOS:$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val DEVICE_REGEX = Regex("""\[DEVICE:$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val KG_REGEX = Regex("""\[KG:$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val KONTEN_REGEX = Regex("""\[KONTEN:$ACTION_TAG_BODY]""", RegexOption.IGNORE_CASE)
    private val TRAILING_UNCLOSED_SYSTEM_TAG_REGEX = Regex(
        """\[(?:EXPR|OPEN|CHOICES|OPTIONS|SEARCH|STRESS|MEMORY|KG|KRONIK|LINKKU|CUCI|IDEKU|DAILYOS|KONTEN|DEVICE|TTS_SEG|SKILL_SAVE)(?::[^\]]*)?$""",
        RegexOption.IGNORE_CASE
    )
    private val DSML_BLOCK_REGEX = Regex("""<\s*[|｜]\s*DSML\s*[|｜]\s*calls>[\s\S]*?(?:</\s*[|｜]\s*DSML\s*[|｜]\s*calls>|$)""", RegexOption.IGNORE_CASE)
    private val DSML_TAG_REGEX = Regex("""</?\s*[|｜]\s*DSML\s*[|｜][^>\r\n]*>""", RegexOption.IGNORE_CASE)
    private val DSML_INVOKE_REGEX = Regex("""<\s*[|｜]\s*DSML\s*[|｜]\s*invoke\s+name\s*=\s*"([^"]+)"[^>]*>([\s\S]*?)</\s*[|｜]\s*DSML\s*[|｜]\s*invoke>""", RegexOption.IGNORE_CASE)
    private val DSML_PARAM_REGEX = Regex("""<\s*[|｜]\s*DSML\s*[|｜]\s*parameter\s+name\s*=\s*"([^"]+)"[^>]*>([\s\S]*?)</\s*[|｜]\s*DSML\s*[|｜]\s*parameter>""", RegexOption.IGNORE_CASE)
    private val HARMONY_PRE_FINAL_REGEX = Regex("""<\|channel\|>\s*(?:analysis|commentary)[\s\S]*?(?=<\|channel\|>\s*final)""", RegexOption.IGNORE_CASE)
    private val HARMONY_TAIL_CHANNEL_REGEX = Regex("""<\|channel\|>\s*(?:analysis|commentary)[\s\S]*?(?:<\|call\|>|<\|return\|>|<\|end\|>|$)""", RegexOption.IGNORE_CASE)
    private val HARMONY_CONTROL_TOKEN_REGEX = Regex("""<\|(?:start\|>[^<\n]*|end\|>|channel\|>[^<\s]*|constrain\|>[^<\s]*|message\|>|call\|>|return\|>)""", RegexOption.IGNORE_CASE)
    private val HARMONY_COMMENTARY_FN_REGEX = Regex("""<\|channel\|>\s*commentary[\s\S]*?to\s*=\s*(?:functions\.)?([A-Za-z0-9_.-]+)""", RegexOption.IGNORE_CASE)
    private const val KNOWN_DIRECT_XML_TOOLS =
        "search_archive|read_url|load_skill|read_document|stress_test|manage_cucimoney|manage_dailyos|manage_kronik|manage_ideku|manage_linkku|manage_konten|manage_memory_kg|manage_skill|device_action"
    private val XML_TOOL_CALL_STREAM_REGEX = Regex("""<(?:tool_call|function_calls)>[\s\S]*?(?:</(?:tool_call|function_calls)>|$)""", RegexOption.IGNORE_CASE)
    private val DIRECT_XML_TOOL_STREAM_REGEX = Regex("""<($KNOWN_DIRECT_XML_TOOLS)(?:\s[^>]*)?(?:/>|>[\s\S]*?(?:</\1\s*>|$))""", RegexOption.IGNORE_CASE)
    private val XML_TOOL_CALL_COMPLETE_REGEX = Regex("""<tool_call>([\s\S]*?)</tool_call>""", RegexOption.IGNORE_CASE)
    private val DIRECT_XML_TOOL_COMPLETE_REGEX = Regex("""<($KNOWN_DIRECT_XML_TOOLS)(?:\s[^>]*)?>([\s\S]*?)</\1\s*>""", RegexOption.IGNORE_CASE)
    private val TRAILING_PARTIAL_MODEL_TAG_REGEX = Regex("""<(?:$|\s*[|｜][^>\r\n]*$|/?(?:tool_call|function_calls|$KNOWN_DIRECT_XML_TOOLS)[^>\r\n]*$)""", RegexOption.IGNORE_CASE)

    private val VALID_EXPRS = setOf(
        "happy", "smile", "shame", "sad", "cry", "angry",
        "surprise", "serious", "proud", "doubt", "puzzle",
        "upset", "appeal", "navi",
        "wave", "nod", "nervous", "sleepy", "bow",
        "thinking", "explain",
        "none"
    )

    data class SearchQueryAction(
        val scope: String,
        val query: String
    )

    sealed class MemoryChatAction {
        data class SetMemory(
            val category: String,
            val factKey: String,
            val factValue: String
        ) : MemoryChatAction()

        data class DeleteMemory(
            val query: String
        ) : MemoryChatAction()

        data object SummarizeProfile : MemoryChatAction()
    }

    sealed class KgChatAction {
        data class UpdateNode(
            val target: String,
            val newLabel: String = "",
            val newSummary: String = "",
            val newType: String = "",
            val reason: String = ""
        ) : KgChatAction()

        data class ArchiveNode(
            val target: String,
            val reason: String = ""
        ) : KgChatAction()

        data class MergeNodes(
            val sourceTarget: String,
            val destinationTarget: String,
            val reason: String = ""
        ) : KgChatAction()
    }

    sealed class KronikChatAction {
        data class AddEntry(
            val title: String,
            val content: String,
            val mood: String? = null
        ) : KronikChatAction()

        data class EditEntry(
            val target: String,
            val title: String = "",
            val content: String = "",
            val mood: String? = null,
            val date: String = ""
        ) : KronikChatAction()

        data class DeleteEntry(
            val target: String,
            val archiveOnly: Boolean = false
        ) : KronikChatAction()

        data class MergeEntries(
            val sourceTarget: String,
            val destinationTarget: String
        ) : KronikChatAction()
    }

    sealed class LinkkuChatAction {
        data class AddLink(
            val url: String,
            val title: String = "",
            val note: String = "",
            val category: String = "",
            val tags: List<String> = emptyList()
        ) : LinkkuChatAction()

        data class EditLink(
            val target: String,
            val title: String = "",
            val note: String = "", // "" = keep, "__CLEAR__" = clear
            val category: String = "", // "" = keep, "__CLEAR__" = clear
            val tags: List<String>? = null, // null = keep, emptyList() = clear
            val url: String = ""
        ) : LinkkuChatAction()

        data class DeleteLink(
            val target: String
        ) : LinkkuChatAction()
    }

    sealed class CuciChatAction {
        data class AddTransaction(
            val direction: String, // "out" | "in"
            val amount: Long,
            val title: String,
            val categoryName: String = "",
            val accountName: String = "",
            val bookName: String = "",
            val date: String = ""
        ) : CuciChatAction()

        data class Transfer(
            val amount: Long,
            val fromAccountName: String,
            val toAccountName: String,
            val bookName: String = "",
            val title: String = "",
            val date: String = ""
        ) : CuciChatAction()

        data class SaveWishlist(
            val wishlistQuery: String,
            val amount: Long,
            val accountName: String = "",
            val bookName: String = ""
        ) : CuciChatAction()

        data class RealizeWishlist(
            val wishlistQuery: String,
            val accountName: String = "",
            val paidAmount: Long = 0L,
            val bookName: String = ""
        ) : CuciChatAction()

        data class EditTransaction(
            val target: String,
            val amount: Long? = null,
            val title: String = "",
            val categoryName: String = "",
            val accountName: String = "",
            val date: String = ""
        ) : CuciChatAction()

        data class DeleteTransaction(
            val target: String
        ) : CuciChatAction()
    }

    sealed class IdekuChatAction {
        data class AddItem(
            val type: String, // "Idea" | "Wishlist"
            val title: String,
            val category: String = "Dev",
            val priority: String = "Nanti",
            val notes: String = "",
            val jalur: String = "",
            val price: Long = 0L
        ) : IdekuChatAction()

        data class SetStatus(
            val target: String,
            val status: String
        ) : IdekuChatAction()

        data class EditItem(
            val target: String,
            val title: String = "",
            val category: String = "",
            val priority: String = "",
            val notes: String = "",
            val jalur: String = "",
            val price: Long? = null
        ) : IdekuChatAction()

        data class DeleteItem(
            val target: String
        ) : IdekuChatAction()

        data class ArchiveItem(
            val target: String
        ) : IdekuChatAction()

        data class MergeItems(
            val sourceTarget: String,
            val destinationTarget: String
        ) : IdekuChatAction()
    }

    sealed class DailyOsChatAction {
        data class AddHabit(
            val name: String,
            val category: String = "General",
            val icon: String = "star"
        ) : DailyOsChatAction()

        data class AddTodo(
            val title: String,
            val priority: String = "urgent", // "urgent" | "soon" | "normal"
            val deadline: String = ""
        ) : DailyOsChatAction()

        data class CheckItem(
            val query: String,
            val item: String = "" // id atau teks sub-task checklist; kosong = seluruh habit/to-do
        ) : DailyOsChatAction()

        data class UncheckItem(
            val query: String,
            val item: String = "" // id atau teks sub-task checklist; kosong = seluruh habit/to-do
        ) : DailyOsChatAction()

        data class EditTodo(
            val target: String,
            val title: String = "",
            val priority: String = "",
            val deadline: String = "" // "" = keep, "__CLEAR__" = clear, "YYYY-MM-DD" = set
        ) : DailyOsChatAction()

        data class DeleteTodo(
            val target: String
        ) : DailyOsChatAction()

        data class EditHabit(
            val target: String,
            val name: String = "",
            val category: String = "",
            val icon: String = "",
            val activeDays: List<Int>? = null // null = keep, emptyList() = every day, non-empty = 0..6
        ) : DailyOsChatAction()

        data class ArchiveHabit(
            val target: String,
            val deletePermanently: Boolean = false
        ) : DailyOsChatAction()
    }

    sealed class KontenChatAction {
        data class AddDraft(
            val title: String,
            val platform: String = "TikTok",
            val format: String = "Video",
            val pillar: String = "",
            val funnel: String = "TOFU",
            val hook: String = "",
            val body: String = "",
            val cta: String = "",
            val scheduledDate: String = ""
        ) : KontenChatAction()

        data class EditDraft(
            val target: String,
            val title: String = "",
            val hook: String = "",
            val body: String = "",
            val cta: String = "",
            val pillar: String = "",
            val funnel: String = ""
        ) : KontenChatAction()

        data class SetStatus(
            val target: String,
            val status: String
        ) : KontenChatAction()

        data class Schedule(
            val target: String,
            val scheduledDate: String
        ) : KontenChatAction()

        data class AddHook(
            val patternType: String = "OTHER",
            val hookText: String,
            val sourceUrl: String = "",
            val notes: String = ""
        ) : KontenChatAction()

        data class LogLearning(
            val target: String,
            val learningNote: String = "",
            val actualNote: String = ""
        ) : KontenChatAction()

        data class LogReview(
            val kept: List<String> = emptyList(),
            val stopped: List<String> = emptyList(),
            val iterate: List<String> = emptyList(),
            val summary: String = ""
        ) : KontenChatAction()
    }

    sealed class DeviceChatAction {
        data class OpenUrl(val url: String) : DeviceChatAction()
        data class ShareText(val text: String) : DeviceChatAction()
        data class SetAlarm(val hour: Int, val minute: Int, val label: String = "") : DeviceChatAction()
        data class SetTimer(val seconds: Int, val label: String = "") : DeviceChatAction()
        data class SetReminder(
            val dateStr: String,
            val hour: Int,
            val minute: Int,
            val message: String
        ) : DeviceChatAction()
        data class CancelReminder(val target: String) : DeviceChatAction()
        data class AddCalendarEvent(
            val title: String,
            val dateStr: String,
            val startHour: Int,
            val startMinute: Int,
            val endHour: Int? = null,
            val endMinute: Int? = null,
            val location: String = "",
            val description: String = ""
        ) : DeviceChatAction()
        data class OpenApp(val appQuery: String) : DeviceChatAction()
        data class OpenSettings(val target: String) : DeviceChatAction()
        data class PlayMusic(val query: String) : DeviceChatAction()
        data class PlayAmbient(val query: String, val durationMinutes: Int? = null) : DeviceChatAction()
        data object StopAmbient : DeviceChatAction()
        data class SetStageCostume(val query: String) : DeviceChatAction()
        data class SetStageParticle(val effectQuery: String, val densityQuery: String? = null) : DeviceChatAction()
        data class SetStageHidden(val hidden: Boolean) : DeviceChatAction()
        data class ControlMedia(val command: String) : DeviceChatAction()
        data object EndCall : DeviceChatAction()
    }

    sealed class SkillChatAction {
        data class SaveSkill(
            val slug: String = "",
            val title: String,
            val description: String = "",
            val triggers: List<String> = emptyList(),
            val negativeTriggers: List<String> = emptyList(),
            val modules: List<String> = emptyList(),
            val instructions: String,
            val isUpdate: Boolean = false,
            val refFilename: String = "",
            val refTitle: String = "",
            val refContent: String = ""
        ) : SkillChatAction()

        data class SaveReference(
            val slug: String,
            val refFilename: String,
            val refTitle: String = "",
            val refContent: String,
            val append: Boolean = true
        ) : SkillChatAction()
    }

    private val ITALIC_STAR_REGEX = Regex("""\*([^*\r\n]+)\*""")
    private val BACKTICK_REGEX = Regex("""`([^`\r\n]+)`""")
    private val HEADING_REGEX = Regex("""(?m)^\s{0,3}#{1,6}\s+""")
    private val SPEECH_BULLET_REGEX = Regex("""(?m)^(\s*)[-*•]\s+""")
    private val EM_DASH_START_REGEX = Regex("""(^|\n)\s*\u2014\s*""")
    private val EM_DASH_AFTER_PUNCT_REGEX = Regex("""([.!?,:;(\[])\s*\u2014\s*""")
    private val EM_DASH_MID_REGEX = Regex("""\s*\u2014\s*""")

    private fun normalizeEmDashes(text: String): String {
        return text
            .replace(EM_DASH_START_REGEX, "$1")
            .replace(EM_DASH_AFTER_PUNCT_REGEX, "$1 ")
            .replace(EM_DASH_MID_REGEX, ", ")
    }

    private fun cleanDisplayFormatting(text: String): String =
        normalizeEmDashes(text)

    private fun cleanSpeechFormatting(text: String): String {
        return normalizeEmDashes(
            text
                .replace("**", "")
                .replace("__", "")
                .replace(ITALIC_STAR_REGEX, "$1")
                .replace(BACKTICK_REGEX, "$1")
                .replace(HEADING_REGEX, "")
                .replace(SPEECH_BULLET_REGEX, "$1")
        )
    }

    fun stripLeakedModelMarkup(raw: String): String {
        return raw
            .replace(DSML_BLOCK_REGEX, "")
            .replace(DSML_TAG_REGEX, "")
            .replace(XML_TOOL_CALL_STREAM_REGEX, "")
            .replace(DIRECT_XML_TOOL_STREAM_REGEX, "")
            .replace(HARMONY_PRE_FINAL_REGEX, "")
            .replace(HARMONY_TAIL_CHANNEL_REGEX, "")
            .replace(HARMONY_CONTROL_TOKEN_REGEX, "")
    }

    private fun stripHiddenNonSpeechTags(raw: String): String = stripLeakedModelMarkup(raw)
        .replace(JA_REGEX, "")
        .replace(TTS_OVERRIDE_STREAM_REGEX, "")
        .replace(SKILL_SAVE_STREAM_REGEX, "")
        .replace(EXPR_REGEX, "")
        .replace(OPEN_REGEX, "")
        .replace(CHOICES_REGEX, "")
        .replace(SEARCH_REGEX, "")
        .replace(STRESS_REGEX, "")
        .replace(MEMORY_REGEX, "")
        .replace(KG_REGEX, "")
        .replace(KRONIK_REGEX, "")
        .replace(LINKKU_REGEX, "")
        .replace(CUCI_REGEX, "")
        .replace(IDEKU_REGEX, "")
        .replace(DAILYOS_REGEX, "")
        .replace(KONTEN_REGEX, "")
        .replace(DEVICE_REGEX, "")
        .replace(TRAILING_UNCLOSED_SYSTEM_TAG_REGEX, "")

    private fun stripTrailingUnclosedBracket(text: String): String {
        val withoutPartialTag = text.replace(TRAILING_PARTIAL_MODEL_TAG_REGEX, "")
        val openBracket = withoutPartialTag.lastIndexOf('[')
        return if (openBracket != -1 && !withoutPartialTag.substring(openBracket).contains(']')) {
            withoutPartialTag.substring(0, openBracket)
        } else {
            withoutPartialTag
        }
    }

    fun visibleTextDuringStream(raw: String): String {
        val withoutTags = stripHiddenNonSpeechTags(raw)
            .replace(TTS_SEG_OPEN_REGEX, "")
            .replace(TTS_SEG_CLOSE_REGEX, "")
        val v = stripTrailingUnclosedBracket(withoutTags)
        val cleaned = cleanDisplayFormatting(v)
        return if (v.length != raw.length) cleaned.trimEnd() else cleaned
    }

    fun extractSpeechStreamText(raw: String): String {
        val v = stripTrailingUnclosedBracket(stripHiddenNonSpeechTags(raw))
        return cleanSpeechFormatting(v).trim()
    }

    fun extractPlainSpeechText(raw: String): String {
        val withoutTags = stripHiddenNonSpeechTags(raw)
            .replace(TTS_SEG_OPEN_REGEX, "")
            .replace(TTS_SEG_CLOSE_REGEX, "")
        val v = stripTrailingUnclosedBracket(withoutTags)
        return cleanSpeechFormatting(v).trim()
    }

    fun extractSpeechSegments(raw: String, defaultLanguage: String): List<SpeechSegment> {
        val baseLang = TtsLanguagePreset.normalizeCode(defaultLanguage)
        val cleaned = extractSpeechStreamText(raw)
        if (cleaned.isEmpty()) return emptyList()

        val out = mutableListOf<SpeechSegment>()
        var cursor = 0
        for (match in TTS_SEG_BLOCK_REGEX.findAll(cleaned)) {
            if (match.range.first > cursor) {
                val plain = cleaned.substring(cursor, match.range.first)
                    .replace(TTS_SEG_OPEN_REGEX, "")
                    .replace(TTS_SEG_CLOSE_REGEX, "")
                    .trim()
                if (plain.any { it.isLetterOrDigit() }) {
                    out.add(SpeechSegment(text = plain, languageCode = baseLang))
                }
            }
            val segLang = TtsLanguagePreset.normalizeCode(match.groupValues[1], fallback = baseLang)
            val segText = match.groupValues[2].trim()
            if (segText.any { it.isLetterOrDigit() }) {
                out.add(SpeechSegment(text = segText, languageCode = segLang))
            }
            cursor = match.range.last + 1
        }
        if (cursor < cleaned.length) {
            val tail = cleaned.substring(cursor)
                .replace(TTS_SEG_OPEN_REGEX, "")
                .replace(TTS_SEG_CLOSE_REGEX, "")
                .trim()
            if (tail.any { it.isLetterOrDigit() }) {
                out.add(SpeechSegment(text = tail, languageCode = baseLang))
            }
        }
        return out
    }

    data class ParsedFinal(
        val cleanText: String,
        val expression: String?,
        val openApp: String? = null,
        val choices: ChatChoicesData? = null,
        val searchAction: SearchQueryAction? = null,
        val searchActions: List<SearchQueryAction> = emptyList(),
        val memoryActions: List<MemoryChatAction> = emptyList(),
        val kgActions: List<KgChatAction> = emptyList(),
        val kronikActions: List<KronikChatAction> = emptyList(),
        val linkkuActions: List<LinkkuChatAction> = emptyList(),
        val cuciActions: List<CuciChatAction> = emptyList(),
        val idekuActions: List<IdekuChatAction> = emptyList(),
        val dailyOsActions: List<DailyOsChatAction> = emptyList(),
        val kontenActions: List<KontenChatAction> = emptyList(),
        val deviceActions: List<DeviceChatAction> = emptyList(),
        val skillActions: List<SkillChatAction> = emptyList()
    ) {
        fun hasAnyWriteAction(): Boolean =
            memoryActions.isNotEmpty() ||
                kgActions.isNotEmpty() ||
                kronikActions.isNotEmpty() ||
                linkkuActions.isNotEmpty() ||
                cuciActions.isNotEmpty() ||
                idekuActions.isNotEmpty() ||
                dailyOsActions.isNotEmpty() ||
                kontenActions.isNotEmpty() ||
                deviceActions.isNotEmpty() ||
                skillActions.isNotEmpty()
    }

    fun parseFinal(rawText: String): ParsedFinal {
        val exprMatch = EXPR_REGEX.find(rawText)
        val rawExpr = exprMatch?.groupValues?.getOrNull(1)?.lowercase()
        val expression = if (rawExpr != null && rawExpr in VALID_EXPRS) rawExpr else null

        val openApp = OPEN_REGEX.find(rawText)?.groupValues?.getOrNull(1)?.lowercase()
        val choices = CHOICES_REGEX.find(rawText)?.groupValues?.getOrNull(1)?.let { parseChoicesPayload(it) }
        val searchActs = SEARCH_REGEX.findAll(rawText).mapNotNull { match ->
            parseSearchPayload(match.groupValues.getOrNull(1).orEmpty())
        }.toList()
        val stressActs = STRESS_REGEX.findAll(rawText).mapNotNull { match ->
            parseStressPayload(match.groupValues.getOrNull(1).orEmpty())
        }.toList()
        val searchActions = (searchActs + stressActs).take(5)
        val searchAction = searchActions.firstOrNull()
        val memoryActions = MEMORY_REGEX.findAll(rawText).mapNotNull { match ->
            parseMemoryPayload(match.groupValues.getOrNull(1).orEmpty())
        }.toList()
        val kgActions = KG_REGEX.findAll(rawText).mapNotNull { match ->
            parseKgPayload(match.groupValues.getOrNull(1).orEmpty())
        }.toList()
        val kronikActions = KRONIK_REGEX.findAll(rawText).mapNotNull { match ->
            parseKronikPayload(match.groupValues.getOrNull(1).orEmpty())
        }.toList()
        val linkkuActions = LINKKU_REGEX.findAll(rawText).mapNotNull { match ->
            parseLinkkuPayload(match.groupValues.getOrNull(1).orEmpty())
        }.toList()
        val cuciActions = CUCI_REGEX.findAll(rawText).mapNotNull { match ->
            parseCuciPayload(match.groupValues.getOrNull(1).orEmpty())
        }.toList()
        val idekuActions = IDEKU_REGEX.findAll(rawText).mapNotNull { match ->
            parseIdekuPayload(match.groupValues.getOrNull(1).orEmpty())
        }.toList()
        val dailyOsActions = DAILYOS_REGEX.findAll(rawText).mapNotNull { match ->
            parseDailyOsPayload(match.groupValues.getOrNull(1).orEmpty())
        }.toList()
        val kontenActions = KONTEN_REGEX.findAll(rawText).mapNotNull { match ->
            parseKontenPayload(match.groupValues.getOrNull(1).orEmpty())
        }.toList()
        val deviceActions = DEVICE_REGEX.findAll(rawText).mapNotNull { match ->
            parseDevicePayload(match.groupValues.getOrNull(1).orEmpty())
        }.toList()
        val skillActions = SKILL_SAVE_COMPLETE_REGEX.findAll(rawText).mapNotNull { match ->
            val jsonPayload = match.groupValues.getOrNull(1)?.trim().orEmpty()
            runCatching { skillJson.parseToJsonElement(jsonPayload).jsonObject }
                .getOrNull()
                ?.let(::parseSkillActionJson)
        }.toList()

        val clean = cleanDisplayFormatting(
            stripHiddenNonSpeechTags(rawText)
                .replace(TTS_SEG_OPEN_REGEX, "")
                .replace(TTS_SEG_CLOSE_REGEX, "")
        ).trim()

        return ParsedFinal(
            cleanText = clean,
            expression = expression,
            openApp = openApp,
            choices = choices,
            searchAction = searchAction,
            searchActions = searchActions,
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

    fun extractLeakedToolCalls(raw: String): List<LlmToolCallDto> {
        if (raw.isBlank()) return emptyList()
        val out = mutableListOf<LlmToolCallDto>()

        fun addCall(name: String, argsJson: String) {
            val cleanName = name.trim()
            if (cleanName.isEmpty()) return
            out.add(
                LlmToolCallDto(
                    id = "leaked_${cleanName}_${out.size}",
                    type = "function",
                    function = LlmToolCallFunctionDto(
                        name = cleanName,
                        arguments = argsJson.ifBlank { "{}" }
                    )
                )
            )
        }

        DSML_INVOKE_REGEX.findAll(raw).forEach { invMatch ->
            val invName = invMatch.groupValues[1].trim()
            val body = invMatch.groupValues[2]
            val params = linkedMapOf<String, String>()
            DSML_PARAM_REGEX.findAll(body).forEach { pm ->
                val k = pm.groupValues[1].trim()
                val v = pm.groupValues[2].trim()
                if (k.isNotEmpty()) params[k] = v
            }
            if (invName.equals("tool_call", ignoreCase = true)) {
                val fnName = params["name"]?.trim().orEmpty()
                val args = params["arguments"]?.trim()?.ifBlank { "{}" } ?: "{}"
                if (fnName.isNotEmpty()) addCall(fnName, args)
            } else if (invName.isNotEmpty()) {
                val obj = buildJsonObject {
                    params.forEach { (k, v) -> put(k, v) }
                }
                addCall(invName, obj.toString())
            }
        }

        HARMONY_COMMENTARY_FN_REGEX.findAll(raw).forEach { match ->
            val targetFn = match.groupValues[1].trim()
            val braceStart = raw.indexOf('{', match.range.last + 1)
            if (braceStart >= 0) {
                val jsonText = extractFirstBalancedJsonObject(raw, braceStart)
                if (jsonText != null) {
                    if (targetFn.equals("tool_call", ignoreCase = true)) {
                        parseWrappedToolCallJson(jsonText)?.let { (n, a) -> addCall(n, a) }
                    } else {
                        addCall(targetFn, jsonText)
                    }
                }
            }
        }

        XML_TOOL_CALL_COMPLETE_REGEX.findAll(raw).forEach { match ->
            val inner = match.groupValues[1].trim()
            val braceStart = inner.indexOf('{')
            if (braceStart >= 0) {
                val jsonText = extractFirstBalancedJsonObject(inner, braceStart)
                if (jsonText != null) {
                    parseWrappedToolCallJson(jsonText)?.let { (n, a) -> addCall(n, a) }
                }
            }
        }

        DIRECT_XML_TOOL_COMPLETE_REGEX.findAll(raw).forEach { match ->
            val toolName = match.groupValues[1].trim().lowercase()
            val inner = match.groupValues[2].trim()
            val braceStart = inner.indexOf('{')
            if (braceStart >= 0) {
                val jsonText = extractFirstBalancedJsonObject(inner, braceStart)
                if (jsonText != null) {
                    addCall(toolName, jsonText)
                }
            } else if (toolName == "load_skill" && inner.isNotBlank() && !inner.contains('<')) {
                val obj = buildJsonObject {
                    put("skill_id", inner)
                }
                addCall(toolName, obj.toString())
            }
        }

        return out
    }

    private fun parseWrappedToolCallJson(jsonText: String): Pair<String, String>? {
        val obj = runCatching { skillJson.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null
        val name = (obj["name"] as? JsonPrimitive)?.content?.trim().orEmpty()
        if (name.isEmpty()) return null
        val args = when (val argsEl = obj["arguments"]) {
            is JsonPrimitive -> argsEl.content.trim().ifBlank { "{}" }
            is JsonObject -> argsEl.toString()
            else -> "{}"
        }
        return name to args
    }

    private fun extractFirstBalancedJsonObject(text: String, startIndex: Int): String? {
        if (startIndex < 0 || startIndex >= text.length || text[startIndex] != '{') return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in startIndex until text.length) {
            val ch = text[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            return text.substring(startIndex, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    internal fun parseSkillActionJson(obj: JsonObject): SkillChatAction? {
        fun str(key: String): String = (obj[key] as? JsonPrimitive)?.content?.trim().orEmpty()
        fun strList(key: String): List<String> = when (val el = obj[key]) {
            is JsonArray -> el.mapNotNull { (it as? JsonPrimitive)?.content?.trim() }.filter { it.isNotEmpty() }
            is JsonPrimitive -> el.content.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            else -> emptyList()
        }

        val action = str("action").lowercase()
        val slug = str("slug")
        val title = str("title")
        val refFilename = str("ref_filename").ifBlank { "referensi.md" }
        val refTitle = str("ref_title")
        val refContent = str("ref_content")

        return when (action) {
            "create_skill", "update_skill" -> {
                val instructions = str("instructions")
                val resolvedTitle = title.ifBlank { slug }
                if (resolvedTitle.isBlank() || instructions.isBlank()) return null
                SkillChatAction.SaveSkill(
                    slug = slug,
                    title = resolvedTitle,
                    description = str("description"),
                    triggers = strList("triggers"),
                    negativeTriggers = strList("negative_triggers")
                        .ifEmpty { strList("exclude_triggers") }
                        .ifEmpty { strList("anti_triggers") },
                    modules = strList("modules"),
                    instructions = instructions,
                    isUpdate = action == "update_skill",
                    refFilename = if (refContent.isNotBlank()) refFilename else "",
                    refTitle = refTitle,
                    refContent = refContent
                )
            }
            "append_reference", "replace_reference" -> {
                val targetSlug = slug.ifBlank { title }
                if (targetSlug.isBlank() || refContent.isBlank()) return null
                SkillChatAction.SaveReference(
                    slug = targetSlug,
                    refFilename = refFilename,
                    refTitle = refTitle,
                    refContent = refContent,
                    append = action == "append_reference"
                )
            }
            else -> null
        }
    }

    internal fun parseSearchPayload(payload: String): SearchQueryAction? {
        val parts = payload.split("|").map { it.trim() }
        if (parts.isEmpty()) return null
        val rawScope = parts[0].lowercase()
        val normalizedScope = when (rawScope) {
            "kronik", "jurnal" -> "kronik"
            "linkku", "bookmark", "link" -> "linkku"
            "cuci", "cucimoney", "cucimoney+", "keuangan", "transaksi" -> "cuci"
            "ideku", "ide", "wishlist" -> "ideku"
            "dailyos", "daily", "habit", "todo" -> "dailyos"
            "konten", "kontenku", "draf", "hook", "skrip" -> "konten"
            "kg", "graph", "knowledge_graph", "otak", "kepribadian", "pola_pikir" -> "kg"
            "skills", "skill", "keahlian", "referensi" -> "skills"
            "device", "perangkat", "hp", "android", "calendar", "kalender", "battery", "baterai", "location", "lokasi", "reminder", "reminders", "pengingat" -> "device"
            "url", "web", "page", "baca_url", "read_url" -> "url"
            "doc", "docs", "dokumen", "file", "lampiran" -> "doc"
            "chat", "obrolan", "sessions", "sesi", "log" -> "chat"
            "all", "semua" -> "all"
            else -> null
        }
        return if (normalizedScope != null) {
            val maxLen = when (normalizedScope) {
                "url" -> 500
                "doc" -> 240
                else -> 160
            }
            val tail = parts.drop(1).joinToString("|").trim().take(maxLen)
            val q = if (normalizedScope == "device" && rawScope in setOf("calendar", "kalender", "battery", "baterai", "location", "lokasi", "reminder", "reminders", "pengingat")) {
                listOf(rawScope, tail).filter { it.isNotBlank() }.joinToString(" ").take(160)
            } else {
                tail
            }
            SearchQueryAction(scope = normalizedScope, query = q)
        } else {
            SearchQueryAction(scope = "all", query = parts.joinToString(" ").trim().take(160))
        }
    }

    internal fun parseStressPayload(payload: String): SearchQueryAction? {
        val clean = payload.trim().take(500)
        if (clean.isEmpty()) return null
        return SearchQueryAction(scope = "stress_test", query = clean)
    }

    private fun parseKgPayload(payload: String): KgChatAction? {
        val parts = payload.split("|").map { it.trim() }
        if (parts.isEmpty()) return null
        val cmd = parts[0].uppercase()
        return when (cmd) {
            "UPDATE", "EDIT", "UBAH" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val newLabel = parts.getOrNull(2).orEmpty().trim()
                val newSummary = parts.getOrNull(3).orEmpty().trim()
                val newType = parts.getOrNull(4).orEmpty().trim().uppercase()
                val reason = parts.getOrNull(5).orEmpty().trim()
                if (newLabel.isBlank() && newSummary.isBlank() && newType.isBlank()) {
                    null
                } else {
                    KgChatAction.UpdateNode(
                        target = target,
                        newLabel = newLabel,
                        newSummary = newSummary,
                        newType = newType,
                        reason = reason
                    )
                }
            }
            "ARCHIVE", "ARSIP", "USANG", "DEPRECATE" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) null
                else KgChatAction.ArchiveNode(
                    target = target,
                    reason = parts.getOrNull(2).orEmpty().trim()
                )
            }
            "MERGE", "GABUNG" -> {
                val source = parts.getOrNull(1).orEmpty().trim()
                val dest = parts.getOrNull(2).orEmpty().trim()
                if (source.isBlank() || dest.isBlank()) null
                else KgChatAction.MergeNodes(
                    sourceTarget = source,
                    destinationTarget = dest,
                    reason = parts.getOrNull(3).orEmpty().trim()
                )
            }
            else -> null
        }
    }

    private fun parseMemoryPayload(payload: String): MemoryChatAction? {
        val parts = payload.split("|").map { it.trim() }
        if (parts.isEmpty()) return null
        return when (parts[0].uppercase()) {
            "SET", "ADD", "UPDATE" -> {
                val catRaw = parts.getOrNull(1).orEmpty().lowercase()
                val cat = if (catRaw in setOf("identitas", "preferensi", "kebiasaan", "tujuan", "catatan")) catRaw else "catatan"
                val key = parts.getOrNull(2).orEmpty()
                    .lowercase()
                    .replace(Regex("[^a-z0-9_]+"), "_")
                    .trim('_')
                    .take(48)
                val valTxt = parts.getOrNull(3).orEmpty().take(180)
                if (key.length < 2 || valTxt.isBlank()) null
                else MemoryChatAction.SetMemory(category = cat, factKey = key, factValue = valTxt)
            }
            "DEL", "DELETE", "FORGET", "REMOVE" -> {
                val q = parts.getOrNull(1).orEmpty().trim()
                if (q.isBlank()) null else MemoryChatAction.DeleteMemory(query = q)
            }
            "SUMMARIZE", "RINGKAS", "PROFILE", "REFRESH", "REFRESH_PROFILE", "SYNTHESIZE" -> {
                MemoryChatAction.SummarizeProfile
            }
            else -> null
        }
    }

    private fun parseChoicesPayload(payload: String): ChatChoicesData? {
        val parts = payload.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val head = parts[0].lowercase()
        val (mode, rawItems) = when (head) {
            "multi", "multiple" -> "multi" to parts.drop(1)
            "single" -> "single" to parts.drop(1)
            else -> "single" to parts
        }
        val items = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (item in rawItems) {
            val k = item.lowercase()
            if (seen.add(k)) {
                items.add(item.take(60))
            }
            if (items.size >= 8) break
        }
        if (items.isEmpty()) return null
        return ChatChoicesData(mode = mode, items = items, selected = emptyList())
    }

    private fun parseKronikPayload(payload: String): KronikChatAction? {
        val parts = payload.split("|").map { it.trim() }
        if (parts.isEmpty()) return null
        val cmd = parts[0].uppercase()
        return when (cmd) {
            "ADD", "WRITE", "NEW" -> {
                val title = parts.getOrNull(1).orEmpty()
                val content = parts.getOrNull(2).orEmpty()
                val mood = parts.getOrNull(3)?.takeIf { it.isNotBlank() }
                if (title.isBlank() && content.isBlank()) null
                else KronikChatAction.AddEntry(title = title, content = content, mood = mood)
            }
            "EDIT", "UPDATE", "FIX" -> {
                // [KRONIK:EDIT|id_atau_query|judul_baru|isi_baru|mood_baru|tanggal_yyyy-mm-dd]
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val title = parts.getOrNull(2).orEmpty().trim()
                val content = parts.getOrNull(3).orEmpty().trim()
                val rawMood = parts.getOrNull(4).orEmpty().trim()
                val mood = when {
                    rawMood.isBlank() -> null
                    rawMood.lowercase() in setOf("-", "none", "hapus", "clear") -> "__CLEAR__"
                    else -> rawMood
                }
                val date = normalizeCuciDate(parts.getOrNull(5).orEmpty())
                if (title.isBlank() && content.isBlank() && mood == null && date.isBlank()) {
                    return null
                }
                KronikChatAction.EditEntry(
                    target = target,
                    title = title,
                    content = content,
                    mood = mood,
                    date = date
                )
            }
            "DEL", "DELETE", "REMOVE", "HAPUS", "ARCHIVE", "ARSIP" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) null
                else KronikChatAction.DeleteEntry(
                    target = target,
                    archiveOnly = cmd == "ARCHIVE" || cmd == "ARSIP"
                )
            }
            "MERGE", "GABUNG" -> {
                val source = parts.getOrNull(1).orEmpty().trim()
                val dest = parts.getOrNull(2).orEmpty().trim()
                if (source.isBlank() || dest.isBlank()) null
                else KronikChatAction.MergeEntries(
                    sourceTarget = source,
                    destinationTarget = dest
                )
            }
            else -> null
        }
    }

    private val CLEAR_TOKENS = setOf("-", "none", "hapus", "clear")

    internal fun normalizeHttpUrl(raw: String): String? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        val hasScheme = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:""").containsMatchIn(clean)
        return when {
            clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true) -> clean
            hasScheme -> null
            else -> "https://$clean"
        }
    }

    internal fun normalizeClearableText(raw: String): String {
        val clean = raw.trim()
        return when {
            clean.isBlank() -> ""
            clean.lowercase() in CLEAR_TOKENS -> "__CLEAR__"
            else -> clean
        }
    }

    internal fun parseClearableTags(raw: String): List<String>? {
        val clean = raw.trim()
        return when {
            clean.isBlank() -> null
            clean.lowercase() in CLEAR_TOKENS -> emptyList()
            else -> clean.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        }
    }

    internal fun parseDailyOsActiveDays(raw: String): List<Int>? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        val lower = clean.lowercase()
        if (lower in CLEAR_TOKENS || lower in setOf("all", "semua", "setiap hari", "tiap hari", "everyday", "daily", "reset")) {
            return emptyList()
        }
        val tokens = clean
            .removePrefix("[")
            .removeSuffix("]")
            .split(Regex("""[,;\s]+"""))
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        val mapped = mutableListOf<Int>()
        for (tok in tokens) {
            val day = when (tok) {
                "1", "sen", "senin", "mon", "monday" -> 1
                "2", "sel", "selasa", "tue", "tuesday" -> 2
                "3", "rab", "rabu", "wed", "wednesday" -> 3
                "4", "kam", "kamis", "thu", "thursday" -> 4
                "5", "jum", "jumat", "jum'at", "fri", "friday" -> 5
                "6", "sab", "sabtu", "sat", "saturday" -> 6
                "7", "min", "minggu", "ahad", "sun", "sunday" -> 0
                else -> return null
            }
            if (day !in mapped) mapped.add(day)
        }
        return mapped
    }

    private fun parseLinkkuPayload(payload: String): LinkkuChatAction? {
        val parts = payload.split("|").map { it.trim() }
        if (parts.isEmpty()) return null
        val cmd = parts[0].uppercase()
        return when (cmd) {
            "ADD", "SAVE", "NEW" -> {
                val url = normalizeHttpUrl(parts.getOrNull(1).orEmpty()) ?: return null
                val title = parts.getOrNull(2).orEmpty()
                val note = parts.getOrNull(3).orEmpty()
                val category = parts.getOrNull(4).orEmpty()
                val tags = parts.getOrNull(5)
                    ?.split(",")
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.distinct()
                    ?: emptyList()
                LinkkuChatAction.AddLink(
                    url = url,
                    title = title,
                    note = note,
                    category = category,
                    tags = tags
                )
            }
            "EDIT", "UPDATE", "FIX" -> {
                // [LINKKU:EDIT|id_atau_query|judul|catatan|kategori|tag|url_opsional]
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val title = parts.getOrNull(2).orEmpty().trim()
                val note = normalizeClearableText(parts.getOrNull(3).orEmpty())
                val category = normalizeClearableText(parts.getOrNull(4).orEmpty())
                val tags = parseClearableTags(parts.getOrNull(5).orEmpty())
                val rawUrl = parts.getOrNull(6).orEmpty().trim()
                val url = if (rawUrl.isNotBlank()) (normalizeHttpUrl(rawUrl) ?: return null) else ""
                if (title.isBlank() && note.isBlank() && category.isBlank() && tags == null && url.isBlank()) {
                    return null
                }
                LinkkuChatAction.EditLink(
                    target = target,
                    title = title,
                    note = note,
                    category = category,
                    tags = tags,
                    url = url
                )
            }
            "DEL", "DELETE", "REMOVE", "HAPUS" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) null else LinkkuChatAction.DeleteLink(target = target)
            }
            else -> null
        }
    }

    private fun parseCuciPayload(payload: String): CuciChatAction? {
        val parts = payload.split("|").map { it.trim() }
        if (parts.isEmpty()) return null
        val cmd = parts[0].uppercase()
        return when (cmd) {
            "ADD", "NEW", "LOG" -> {
                // Format lengkap: [CUCI:ADD|out|25000|Kopi|Makan|Tunai|Personal|2026-11-22]
                // Mendukung juga tanpa direction eksplisit: [CUCI:ADD|25000|Kopi|...]
                val p1 = parts.getOrNull(1).orEmpty()
                val p1Lower = p1.lowercase()
                val inDirections = setOf("in", "income", "masuk", "pemasukan", "duit masuk")
                val outDirections = setOf("out", "expense", "keluar", "pengeluaran", "duit keluar")
                val explicitDir = p1Lower in inDirections || p1Lower in outDirections
                val direction = if (explicitDir) {
                    if (p1Lower in inDirections) "in" else "out"
                } else "out"
                val offset = if (explicitDir) 1 else 0
                val rawAmt = parts.getOrNull(1 + offset).orEmpty()
                val amount = parseAmountRupiah(rawAmt) ?: return null
                if (amount <= 0L) return null
                val title = parts.getOrNull(2 + offset).orEmpty()
                val categoryName = parts.getOrNull(3 + offset).orEmpty()
                val accountName = parts.getOrNull(4 + offset).orEmpty()
                val rawSlot5 = parts.getOrNull(5 + offset).orEmpty()
                val rawSlot6 = parts.getOrNull(6 + offset).orEmpty()
                val slot5Date = normalizeCuciDate(rawSlot5)
                val (bookName, date) = if (rawSlot6.isBlank() && slot5Date.isNotEmpty()) {
                    "" to slot5Date
                } else {
                    rawSlot5 to normalizeCuciDate(rawSlot6)
                }
                CuciChatAction.AddTransaction(
                    direction = direction,
                    amount = amount,
                    title = title.ifBlank { if (direction == "in") "Pemasukan" else "Pengeluaran" },
                    categoryName = categoryName,
                    accountName = accountName,
                    bookName = bookName,
                    date = date
                )
            }
            "TRANSFER", "TRF", "PINDAH", "PINDAH_SALDO" -> {
                // [CUCI:TRANSFER|nominal|akun_asal|akun_tujuan|buku_ops|catatan_ops|tanggal_ops]
                val amount = parseAmountRupiah(parts.getOrNull(1).orEmpty()) ?: return null
                if (amount <= 0L) return null
                val fromAccount = parts.getOrNull(2).orEmpty().trim()
                val toAccount = parts.getOrNull(3).orEmpty().trim()
                if (fromAccount.isBlank() || toAccount.isBlank()) return null
                if (fromAccount.equals(toAccount, ignoreCase = true)) return null
                val rawSlot4 = parts.getOrNull(4).orEmpty().trim()
                val rawSlot5 = parts.getOrNull(5).orEmpty().trim()
                val rawSlot6 = parts.getOrNull(6).orEmpty().trim()
                val slot4Date = normalizeCuciDate(rawSlot4)
                val (bookName, title, date) = if (rawSlot5.isBlank() && rawSlot6.isBlank() && slot4Date.isNotEmpty()) {
                    Triple("", "", slot4Date)
                } else {
                    Triple(rawSlot4, rawSlot5, normalizeCuciDate(rawSlot6))
                }
                CuciChatAction.Transfer(
                    amount = amount,
                    fromAccountName = fromAccount,
                    toAccountName = toAccount,
                    bookName = bookName,
                    title = title,
                    date = date
                )
            }
            "SAVE", "NABUNG", "DEPOSIT", "TABUNG" -> {
                // [CUCI:SAVE|nama_wishlist|nominal|akun_sumber_opsional|buku_opsional]
                val p1 = parts.getOrNull(1).orEmpty()
                val p2 = parts.getOrNull(2).orEmpty()
                val p1Amt = parseAmountRupiah(p1)
                val p2Amt = parseAmountRupiah(p2)
                val flipped = p1Amt != null && p2Amt == null && p2.any { it.isLetter() }
                val wishName = (if (flipped) p2 else p1).trim()
                val amount = (if (flipped) p1Amt else p2Amt) ?: return null
                if (wishName.isBlank() || amount <= 0L) return null
                val accName = parts.getOrNull(3).orEmpty().trim()
                val bookName = parts.getOrNull(4).orEmpty().trim()
                CuciChatAction.SaveWishlist(
                    wishlistQuery = wishName,
                    amount = amount,
                    accountName = accName,
                    bookName = bookName
                )
            }
            "REALIZE", "BELI", "DONE", "SELESAI", "CAIRKAN" -> {
                // [CUCI:REALIZE|nama_wishlist|akun_opsional|nominal_beli_opsional|buku_opsional]
                val wishName = parts.getOrNull(1).orEmpty().trim()
                if (wishName.isBlank()) return null
                val p2 = parts.getOrNull(2).orEmpty().trim()
                val p3 = parts.getOrNull(3).orEmpty().trim()
                val p2Amt = parseAmountRupiah(p2)
                val p2IsNum = p2Amt != null
                val accountName = if (p2IsNum) p3 else p2
                val paidAmount = (if (p2IsNum) p2Amt else parseAmountRupiah(p3))?.coerceAtLeast(0L) ?: 0L
                val bookName = parts.getOrNull(4).orEmpty().trim()
                CuciChatAction.RealizeWishlist(
                    wishlistQuery = wishName,
                    accountName = accountName,
                    paidAmount = paidAmount,
                    bookName = bookName
                )
            }
            "EDIT", "UPDATE", "FIX" -> {
                // [CUCI:EDIT|id_atau_query|nominal_baru_atau_kosong|judul_baru_atau_kosong|kategori_baru_atau_kosong|akun_baru_atau_kosong|tanggal_yyyy-mm-dd_atau_kosong]
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val rawAmt = parts.getOrNull(2).orEmpty().trim()
                val parsedAmt = if (rawAmt.isNotBlank()) {
                    parseAmountRupiah(rawAmt)?.takeIf { it > 0L }
                } else null
                val newTitle = parts.getOrNull(3).orEmpty().trim()
                val newCategory = parts.getOrNull(4).orEmpty().trim()
                val newAccount = parts.getOrNull(5).orEmpty().trim()
                val newDate = normalizeCuciDate(parts.getOrNull(6).orEmpty())
                if (parsedAmt == null && newTitle.isBlank() && newCategory.isBlank() && newAccount.isBlank() && newDate.isBlank()) {
                    return null
                }
                CuciChatAction.EditTransaction(
                    target = target,
                    amount = parsedAmt,
                    title = newTitle,
                    categoryName = newCategory,
                    accountName = newAccount,
                    date = newDate
                )
            }
            "DEL", "DELETE", "REMOVE", "HAPUS" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) null else CuciChatAction.DeleteTransaction(target = target)
            }
            else -> null
        }
    }

    internal fun parseAmountRupiah(raw: String): Long? {
        val cleaned = raw.trim().lowercase()
            .replace(Regex("""^rp\.?\s*"""), "")
            .replace("idr", "")
            .trim()
        if (cleaned.isEmpty()) return null

        val suffixMatch = Regex("""^([0-9][0-9.,]*)\s*(jt|juta|rb|ribu|k)$""").matchEntire(cleaned)
        if (suffixMatch != null) {
            val numToken = suffixMatch.groupValues[1]
            val suffix = suffixMatch.groupValues[2]
            val multiplier = if (suffix == "jt" || suffix == "juta") 1_000_000.0 else 1_000.0
            val normalizedNum = when {
                numToken.contains(',') && numToken.contains('.') ->
                    numToken.replace(".", "").replace(',', '.')
                numToken.contains(',') -> {
                    val afterComma = numToken.substringAfterLast(',')
                    if (afterComma.length == 3 && numToken.count { it == ',' } >= 1) {
                        numToken.replace(",", "")
                    } else {
                        numToken.replace(',', '.')
                    }
                }
                numToken.contains('.') -> {
                    val afterDot = numToken.substringAfterLast('.')
                    if (afterDot.length == 3 && numToken.count { it == '.' } >= 1) {
                        numToken.replace(".", "")
                    } else {
                        numToken
                    }
                }
                else -> numToken
            }
            val d = normalizedNum.toDoubleOrNull() ?: return null
            val result = kotlin.math.round(d * multiplier).toLong()
            return result.takeIf { it > 0L }
        }

        if (cleaned.any { it.isLetter() }) return null
        val withoutCents = cleaned.replace(Regex("""[.,]00$"""), "")
        val digits = withoutCents.replace(Regex("""[^0-9]"""), "")
        return digits.toLongOrNull()?.takeIf { it > 0L }
    }

    internal fun normalizeCuciDate(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        return when (clean.lowercase()) {
            "hari ini", "today" -> java.time.LocalDate.now().toString()
            "kemarin", "yesterday" -> java.time.LocalDate.now().minusDays(1).toString()
            "kemarin lusa" -> java.time.LocalDate.now().minusDays(2).toString()
            else -> {
                if (Regex("""^\d{4}-\d{2}-\d{2}$""").matches(clean)) {
                    runCatching { java.time.LocalDate.parse(clean).toString() }.getOrDefault("")
                } else {
                    val dmy = Regex("""^(\d{1,2})[/-](\d{1,2})[/-](\d{4})$""").matchEntire(clean)
                    if (dmy != null) {
                        val day = dmy.groupValues[1].toIntOrNull() ?: return ""
                        val month = dmy.groupValues[2].toIntOrNull() ?: return ""
                        val year = dmy.groupValues[3].toIntOrNull() ?: return ""
                        runCatching { java.time.LocalDate.of(year, month, day).toString() }.getOrDefault("")
                    } else ""
                }
            }
        }
    }

    private fun parseIdekuPayload(payload: String): IdekuChatAction? {
        val parts = payload.split("|").map { it.trim() }
        if (parts.isEmpty()) return null
        val cmd = parts[0].uppercase()
        return when (cmd) {
            "ADD", "NEW", "SAVE" -> {
                // Formats:
                // [IDEKU:ADD|Idea|judul|kategori|prioritas|catatan|jalur]
                // [IDEKU:ADD|Wishlist|judul|harga|kategori|prioritas|catatan]
                // [IDEKU:ADD|judul|kategori|catatan]
                val p1 = parts.getOrNull(1).orEmpty()
                val p1Lower = p1.lowercase()
                val explicitType = p1Lower == "idea" || p1Lower == "ide" || p1Lower == "wishlist"
                val type = if (p1Lower == "wishlist") "Wishlist" else "Idea"
                if (explicitType) {
                    val title = parts.getOrNull(2).orEmpty()
                    if (title.isBlank()) return null
                    if (type == "Wishlist") {
                        val price = parts.getOrNull(3).orEmpty().replace(Regex("""[^0-9]"""), "").toLongOrNull() ?: 0L
                        val cat = parts.getOrNull(4).orEmpty().ifBlank { "Belanja" }
                        val pri = normalizeIdekuPriority(parts.getOrNull(5).orEmpty())
                        val notes = parts.getOrNull(6).orEmpty()
                        IdekuChatAction.AddItem(type = "Wishlist", title = title, category = cat, priority = pri, notes = notes, price = price)
                    } else {
                        val cat = parts.getOrNull(3).orEmpty().ifBlank { "Personal" }
                        val pri = normalizeIdekuPriority(parts.getOrNull(4).orEmpty())
                        val notes = parts.getOrNull(5).orEmpty()
                        val jalur = parts.getOrNull(6).orEmpty()
                        IdekuChatAction.AddItem(type = "Idea", title = title, category = cat, priority = pri, notes = notes, jalur = jalur)
                    }
                } else {
                    if (p1.isBlank()) return null
                    val cat = parts.getOrNull(2).orEmpty().ifBlank { "Personal" }
                    val notes = parts.getOrNull(3).orEmpty()
                    val pri = normalizeIdekuPriority(parts.getOrNull(4).orEmpty())
                    IdekuChatAction.AddItem(type = "Idea", title = p1, category = cat, priority = pri, notes = notes)
                }
            }
            "STATUS", "SET_STATUS", "DONE", "SELESAI" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val rawStatus = parts.getOrNull(2).orEmpty().trim()
                val status = if (rawStatus.isBlank() && (cmd == "DONE" || cmd == "SELESAI")) {
                    "Selesai"
                } else {
                    normalizeIdekuStatus(rawStatus) ?: return null
                }
                IdekuChatAction.SetStatus(target = target, status = status)
            }
            "EDIT", "UPDATE" -> {
                // [IDEKU:EDIT|id_atau_query|judul_baru|kategori_baru|prioritas_baru|catatan_baru|jalur_baru|harga_baru_wishlist]
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val title = parts.getOrNull(2).orEmpty().trim()
                val cat = parts.getOrNull(3).orEmpty().trim()
                val priRaw = parts.getOrNull(4).orEmpty().trim()
                val pri = if (priRaw.isNotBlank()) normalizeIdekuPriority(priRaw) else ""
                val notes = parts.getOrNull(5).orEmpty().trim()
                val jalur = parts.getOrNull(6).orEmpty().trim()
                val priceRaw = parts.getOrNull(7).orEmpty().trim()
                val price = if (priceRaw.isNotBlank()) {
                    priceRaw.replace(Regex("""[^0-9]"""), "").toLongOrNull()
                } else null
                if (title.isBlank() && cat.isBlank() && pri.isBlank() && notes.isBlank() && jalur.isBlank() && price == null) {
                    return null
                }
                IdekuChatAction.EditItem(
                    target = target,
                    title = title,
                    category = cat,
                    priority = pri,
                    notes = notes,
                    jalur = jalur,
                    price = price
                )
            }
            "ARCHIVE", "ARSIP" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) null else IdekuChatAction.ArchiveItem(target = target)
            }
            "MERGE", "GABUNG" -> {
                val source = parts.getOrNull(1).orEmpty().trim()
                val dest = parts.getOrNull(2).orEmpty().trim()
                if (source.isBlank() || dest.isBlank()) null
                else IdekuChatAction.MergeItems(
                    sourceTarget = source,
                    destinationTarget = dest
                )
            }
            "DEL", "DELETE", "REMOVE", "HAPUS" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) null else IdekuChatAction.DeleteItem(target = target)
            }
            else -> null
        }
    }

    internal fun normalizeIdekuStatus(raw: String): String? {
        return when (raw.trim().lowercase()) {
            "selesai", "done", "finish", "finished", "complete", "completed" -> "Selesai"
            "proses", "process", "aktif", "fokus", "in progress" -> "Proses"
            "parkir", "park", "hold", "tunda" -> "Parkir"
            "belum", "todo", "pending", "open" -> "Belum"
            else -> null
        }
    }

    internal fun normalizeIdekuPriority(raw: String): String {
        return when (raw.trim().lowercase()) {
            "penting", "tinggi", "urgent", "high" -> "Penting"
            "kapan-kapan", "kapan2", "rendah", "low" -> "Kapan-kapan"
            else -> "Nanti"
        }
    }

    private fun parseDailyOsPayload(payload: String): DailyOsChatAction? {
        val parts = payload.split("|").map { it.trim() }
        if (parts.isEmpty()) return null
        return when (val cmd = parts[0].uppercase()) {
            "HABIT" -> {
                val name = parts.getOrNull(1).orEmpty()
                if (name.isBlank()) null
                else DailyOsChatAction.AddHabit(
                    name = name,
                    category = parts.getOrNull(2).orEmpty().ifBlank { "General" },
                    icon = parts.getOrNull(3).orEmpty().ifBlank { "star" }
                )
            }
            "TODO", "TASK" -> {
                val title = parts.getOrNull(1).orEmpty()
                if (title.isBlank()) null
                else {
                    val priRaw = parts.getOrNull(2).orEmpty().trim().lowercase()
                    val pri = when (priRaw) {
                        "urgent", "hari ini", "today", "high" -> "urgent"
                        "soon", "minggu ini", "week", "medium" -> "soon"
                        "normal", "nanti", "later", "low" -> "normal"
                        else -> "urgent"
                    }
                    val dlRaw = parts.getOrNull(3).orEmpty().trim()
                    val dl = if (Regex("""^\d{4}-\d{2}-\d{2}$""").matches(dlRaw)) dlRaw else ""
                    DailyOsChatAction.AddTodo(title = title, priority = pri, deadline = dl)
                }
            }
            "CHECK", "DONE", "COMPLETE" -> {
                // [DAILYOS:CHECK|id_atau_query|item_checklist_opsional]
                val q = parts.getOrNull(1).orEmpty()
                val item = parts.getOrNull(2).orEmpty()
                if (q.isBlank()) null else DailyOsChatAction.CheckItem(query = q, item = item)
            }
            "UNCHECK", "REOPEN", "BATAL" -> {
                // [DAILYOS:UNCHECK|id_atau_query|item_checklist_opsional]
                val q = parts.getOrNull(1).orEmpty()
                val item = parts.getOrNull(2).orEmpty()
                if (q.isBlank()) null else DailyOsChatAction.UncheckItem(query = q, item = item)
            }
            "EDIT_TODO", "UPDATE_TODO", "EDIT", "UPDATE" -> {
                // [DAILYOS:EDIT_TODO|id_atau_query|judul_baru|priority_baru|deadline_baru]
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val title = parts.getOrNull(2).orEmpty().trim()
                val priRaw = parts.getOrNull(3).orEmpty().trim().lowercase()
                val pri = when (priRaw) {
                    "urgent", "hari ini", "today", "high" -> "urgent"
                    "soon", "minggu ini", "week", "medium" -> "soon"
                    "normal", "nanti", "later", "low" -> "normal"
                    else -> ""
                }
                val dlRaw = parts.getOrNull(4).orEmpty().trim()
                val dl = when {
                    dlRaw.lowercase() in setOf("-", "none", "hapus", "clear") -> "__CLEAR__"
                    Regex("""^\d{4}-\d{2}-\d{2}$""").matches(dlRaw) -> dlRaw
                    else -> ""
                }
                if (title.isBlank() && pri.isBlank() && dl.isBlank()) return null
                DailyOsChatAction.EditTodo(target = target, title = title, priority = pri, deadline = dl)
            }
            "DEL_TODO", "DELETE_TODO", "REMOVE_TODO", "DEL", "DELETE", "HAPUS" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) null else DailyOsChatAction.DeleteTodo(target = target)
            }
            "EDIT_HABIT", "UPDATE_HABIT" -> {
                // [DAILYOS:EDIT_HABIT|id_atau_query|nama_baru|kategori|ikon|hari_aktif_1_7]
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val name = parts.getOrNull(2).orEmpty().trim()
                val category = parts.getOrNull(3).orEmpty().trim()
                val icon = parts.getOrNull(4).orEmpty().trim()
                val rawDays = parts.getOrNull(5).orEmpty().trim()
                val activeDays = if (rawDays.isNotBlank()) {
                    parseDailyOsActiveDays(rawDays) ?: return null
                } else null
                if (name.isBlank() && category.isBlank() && icon.isBlank() && activeDays == null) {
                    return null
                }
                DailyOsChatAction.EditHabit(
                    target = target,
                    name = name,
                    category = category,
                    icon = icon,
                    activeDays = activeDays
                )
            }
            "ARCHIVE_HABIT", "DEL_HABIT", "DELETE_HABIT" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) null
                else DailyOsChatAction.ArchiveHabit(
                    target = target,
                    deletePermanently = cmd == "DEL_HABIT" || cmd == "DELETE_HABIT"
                )
            }
            else -> null
        }
    }

    private fun parseKontenPayload(payload: String): KontenChatAction? {
        val parts = payload.split("|").map { it.trim() }
        if (parts.isEmpty()) return null
        return when (parts[0].uppercase()) {
            "ADD_DRAFT", "ADD", "NEW" -> {
                val title = parts.getOrNull(1).orEmpty().trim()
                if (title.isBlank()) return null
                val platform = parts.getOrNull(2).orEmpty().trim().ifBlank { "TikTok" }
                val format = parts.getOrNull(3).orEmpty().trim().ifBlank { "Video" }
                val pillar = parts.getOrNull(4).orEmpty().trim()
                val funnel = normalizeKontenFunnel(parts.getOrNull(5).orEmpty())
                val hook = parts.getOrNull(6).orEmpty().trim()
                val body = parts.getOrNull(7).orEmpty().trim()
                val cta = parts.getOrNull(8).orEmpty().trim()
                val scheduledDate = normalizeDeviceDate(parts.getOrNull(9).orEmpty())
                KontenChatAction.AddDraft(
                    title = title,
                    platform = platform,
                    format = format,
                    pillar = pillar,
                    funnel = funnel,
                    hook = hook,
                    body = body,
                    cta = cta,
                    scheduledDate = scheduledDate
                )
            }
            "EDIT_DRAFT", "EDIT", "UPDATE" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val title = parts.getOrNull(2).orEmpty().trim()
                val hook = parts.getOrNull(3).orEmpty().trim()
                val body = parts.getOrNull(4).orEmpty().trim()
                val cta = parts.getOrNull(5).orEmpty().trim()
                val pillar = parts.getOrNull(6).orEmpty().trim()
                val funnelRaw = parts.getOrNull(7).orEmpty().trim()
                val funnel = if (funnelRaw.isNotBlank()) normalizeKontenFunnel(funnelRaw) else ""
                if (title.isBlank() && hook.isBlank() && body.isBlank() && cta.isBlank() && pillar.isBlank() && funnel.isBlank()) {
                    return null
                }
                KontenChatAction.EditDraft(
                    target = target,
                    title = title,
                    hook = hook,
                    body = body,
                    cta = cta,
                    pillar = pillar,
                    funnel = funnel
                )
            }
            "SET_STATUS", "STATUS" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val status = normalizeKontenStage(parts.getOrNull(2).orEmpty()) ?: return null
                KontenChatAction.SetStatus(target = target, status = status)
            }
            "SCHEDULE", "JADWAL", "JADWALKAN" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val scheduledDate = normalizeKontenScheduleDate(parts.getOrNull(2).orEmpty()) ?: return null
                KontenChatAction.Schedule(target = target, scheduledDate = scheduledDate)
            }
            "ADD_HOOK", "HOOK" -> {
                val patternType = normalizeHookPattern(parts.getOrNull(1).orEmpty())
                val hookText = parts.getOrNull(2).orEmpty().trim()
                if (hookText.isBlank()) return null
                val rawUrl = parts.getOrNull(3).orEmpty().trim()
                val safeUrl = if (rawUrl.isNotBlank()) normalizeHttpUrl(rawUrl).orEmpty() else ""
                val notes = parts.getOrNull(4).orEmpty().trim()
                KontenChatAction.AddHook(
                    patternType = patternType,
                    hookText = hookText,
                    sourceUrl = safeUrl,
                    notes = notes
                )
            }
            "LOG_LEARNING", "LEARNING" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) return null
                val learningNote = parts.getOrNull(2).orEmpty().trim()
                val actualNote = parts.getOrNull(3).orEmpty().trim()
                if (learningNote.isBlank() && actualNote.isBlank()) return null
                KontenChatAction.LogLearning(
                    target = target,
                    learningNote = learningNote,
                    actualNote = actualNote
                )
            }
            "LOG_REVIEW", "REVIEW" -> {
                val kept = parseKontenReviewList(parts.getOrNull(1).orEmpty())
                val stopped = parseKontenReviewList(parts.getOrNull(2).orEmpty())
                val iterate = parseKontenReviewList(parts.getOrNull(3).orEmpty())
                val summary = parts.getOrNull(4).orEmpty().trim()
                if (kept.isEmpty() && stopped.isEmpty() && iterate.isEmpty() && summary.isBlank()) return null
                KontenChatAction.LogReview(
                    kept = kept,
                    stopped = stopped,
                    iterate = iterate,
                    summary = summary
                )
            }
            else -> null
        }
    }

    internal fun normalizeKontenStage(raw: String): String? {
        return when (raw.trim().uppercase().replace(' ', '_')) {
            "IDEA", "IDE", "MASIH_IDE", "DRAFT" -> "IDEA"
            "SCRIPTING", "LAGI_DITULIS", "DITULIS", "NULIS", "SCRIPT", "PROSES" -> "SCRIPTING"
            "READY", "SIAP_POSTING", "SIAP", "FINAL" -> "READY"
            "PUBLISHED", "SUDAH_TAYANG", "TAYANG", "POSTED", "PUBLISH", "SELESAI" -> "PUBLISHED"
            else -> null
        }
    }

    internal fun normalizeKontenFunnel(raw: String): String {
        return when (raw.trim().uppercase()) {
            "MOFU", "EDUKASI", "BERI EDUKASI" -> "MOFU"
            "BOFU", "JUALAN", "CLOSING", "JUALAN / AJAK BELI" -> "BOFU"
            else -> "TOFU"
        }
    }

    internal fun normalizeHookPattern(raw: String): String {
        return when (raw.trim().uppercase().replace('-', '_').replace(' ', '_')) {
            "CURIOSITY" -> "CURIOSITY"
            "CONTRARIAN" -> "CONTRARIAN"
            "PAIN_POINT", "PAINPOINT" -> "PAIN_POINT"
            "STORY", "STORY/RESULT", "STORY_RESULT", "RESULT" -> "STORY"
            else -> "OTHER"
        }
    }

    internal fun normalizeKontenScheduleDate(raw: String): String? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        if (clean.lowercase() in CLEAR_TOKENS) return "__CLEAR__"
        return normalizeDeviceDate(clean).takeIf { it.isNotBlank() }
    }

    internal fun parseKontenReviewList(raw: String): List<String> {
        val clean = raw.trim()
        if (clean.isEmpty()) return emptyList()
        val delimiter = if (clean.contains(';')) ";" else ","
        return clean.split(delimiter)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    data class CuciSearchFilter(
        val book: String = "",
        val month: String = "",
        val fromDate: String = "",
        val toDate: String = "",
        val category: String = "",
        val account: String = "",
        val direction: String = "", // "in" | "out" | ""
        val query: String = "",
        val isStructured: Boolean = false
    )

    fun parseCuciSearchQuery(rawQuery: String, defaultYear: Int = java.time.LocalDate.now().year): CuciSearchFilter {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return CuciSearchFilter()
        val keyRegex = Regex("""(?:^|[;|\s])(book|buku|month|bulan|from|dari|to|sampai|cat|kategori|acc|akun|dir|arah|q|query)=""", RegexOption.IGNORE_CASE)
        if (!keyRegex.containsMatchIn(trimmed)) {
            return parseNaturalCuciSearch(trimmed, defaultYear)
        }
        var book = ""
        var month = ""
        var fromDate = ""
        var toDate = ""
        var category = ""
        var account = ""
        var direction = ""
        val freeQueries = mutableListOf<String>()

        val segments = trimmed.split(Regex("""[;|]""")).map { it.trim() }.filter { it.isNotEmpty() }
        for (seg in segments) {
            val eqIdx = seg.indexOf('=')
            if (eqIdx <= 0) {
                freeQueries.add(seg)
                continue
            }
            val k = seg.substring(0, eqIdx).trim().lowercase()
            val v = seg.substring(eqIdx + 1).trim()
            if (v.isEmpty()) continue
            when (k) {
                "book", "buku" -> book = v
                "month", "bulan" -> {
                    val rangeParts = splitCuciRangeValue(v)
                    if (rangeParts != null) {
                        fromDate = normalizeCuciRangeBound(rangeParts.first, isEnd = false, defaultYear)
                        toDate = normalizeCuciRangeBound(rangeParts.second, isEnd = true, defaultYear)
                    } else {
                        val ym = resolveYearMonthToken(v, defaultYear)
                        if (ym != null) month = ym.toString()
                    }
                }
                "from", "dari" -> fromDate = normalizeCuciRangeBound(v, isEnd = false, defaultYear)
                "to", "sampai" -> toDate = normalizeCuciRangeBound(v, isEnd = true, defaultYear)
                "cat", "kategori" -> category = v
                "acc", "akun" -> account = v
                "dir", "arah" -> {
                    val vl = v.lowercase()
                    direction = when {
                        vl in setOf("in", "income", "masuk", "pemasukan") -> "in"
                        vl in setOf("out", "expense", "keluar", "pengeluaran") -> "out"
                        else -> ""
                    }
                }
                "q", "query" -> freeQueries.add(v)
                else -> freeQueries.add(seg)
            }
        }
        return CuciSearchFilter(
            book = book,
            month = month,
            fromDate = fromDate,
            toDate = toDate,
            category = category,
            account = account,
            direction = direction,
            query = freeQueries.joinToString(" ").trim(),
            isStructured = true
        )
    }

    private fun parseNaturalCuciSearch(trimmed: String, defaultYear: Int): CuciSearchFilter {
        val lower = trimmed.lowercase()
        val yearInText = Regex("""\b(20\d{2})\b""").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val activeYear = yearInText ?: defaultYear

        val monthMatches = mutableListOf<Pair<IntRange, java.time.YearMonth>>()
        Regex("""\b(20\d{2})-(\d{2})\b""").findAll(lower).forEach { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return@forEach
            val mo = m.groupValues[2].toIntOrNull() ?: return@forEach
            if (mo in 1..12) {
                monthMatches.add(m.range to java.time.YearMonth.of(y, mo))
            }
        }
        MONTH_NAME_REGEX.findAll(lower).forEach { m ->
            val mo = monthNumberFromName(m.value) ?: return@forEach
            val hasYearAttached = monthMatches.any { it.first.contains(m.range.first) }
            if (!hasYearAttached) {
                monthMatches.add(m.range to java.time.YearMonth.of(activeYear, mo))
            }
        }

        val hasIn = Regex("""\b(pemasukan|income|duit masuk|masuk)\b""").containsMatchIn(lower)
        val hasOut = Regex("""\b(pengeluaran|expense|duit keluar|keluar)\b""").containsMatchIn(lower)
        val direction = when {
            hasIn && !hasOut -> "in"
            hasOut && !hasIn -> "out"
            else -> ""
        }

        if (monthMatches.isEmpty() && direction.isEmpty()) {
            return CuciSearchFilter(query = trimmed, isStructured = false)
        }

        val sortedMonths = monthMatches.sortedBy { it.first.first }.map { it.second }
        val (month, fromDate, toDate) = when {
            sortedMonths.size >= 2 -> {
                val minYm = sortedMonths.minOrNull()!!
                val maxYm = sortedMonths.maxOrNull()!!
                Triple("", minYm.atDay(1).toString(), maxYm.atEndOfMonth().toString())
            }
            sortedMonths.size == 1 -> Triple(sortedMonths.first().toString(), "", "")
            else -> Triple("", "", "")
        }

        val leftover = lower
            .replace(Regex("""\b20\d{2}-\d{2}\b"""), " ")
            .replace(MONTH_NAME_REGEX, " ")
            .replace(Regex("""\b20\d{2}\b"""), " ")
            .replace(Regex("""\b(pemasukan|pengeluaran|income|expense|masuk|keluar|bulan|dari|sampai|hingga|ke|s/d|sd|transaksi|uang|data|semua|total|berapa)\b"""), " ")
            .replace(Regex("""[-–—.,;|]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        return CuciSearchFilter(
            month = month,
            fromDate = fromDate,
            toDate = toDate,
            direction = direction,
            query = leftover,
            isStructured = true
        )
    }

    private fun splitCuciRangeValue(v: String): Pair<String, String>? {
        val m = Regex("""^(.+?)\s*(?:\.\.|sampai|hingga|s/d|sd|\u2013|\u2014)\s*(.+)$""", RegexOption.IGNORE_CASE).matchEntire(v.trim())
            ?: Regex("""^(20\d{2}-\d{2}|[a-z]+(?:\s+20\d{2})?)\s*-\s*(20\d{2}-\d{2}|[a-z]+(?:\s+20\d{2})?)$""", RegexOption.IGNORE_CASE).matchEntire(v.trim())
            ?: return null
        return m.groupValues[1].trim() to m.groupValues[2].trim()
    }

    private fun normalizeCuciRangeBound(raw: String, isEnd: Boolean, defaultYear: Int): String {
        val exact = normalizeCuciDate(raw)
        if (exact.isNotEmpty()) return exact
        val ym = resolveYearMonthToken(raw, defaultYear) ?: return ""
        return if (isEnd) ym.atEndOfMonth().toString() else ym.atDay(1).toString()
    }

    private fun resolveYearMonthToken(raw: String, defaultYear: Int): java.time.YearMonth? {
        val clean = raw.trim().lowercase()
        val ymMatch = Regex("""^(20\d{2})-(\d{1,2})$""").matchEntire(clean)
        if (ymMatch != null) {
            val y = ymMatch.groupValues[1].toIntOrNull() ?: return null
            val m = ymMatch.groupValues[2].toIntOrNull() ?: return null
            return if (m in 1..12) java.time.YearMonth.of(y, m) else null
        }
        val nameMatch = MONTH_NAME_REGEX.find(clean) ?: return null
        val mo = monthNumberFromName(nameMatch.value) ?: return null
        val y = Regex("""\b(20\d{2})\b""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: defaultYear
        return java.time.YearMonth.of(y, mo)
    }

    private val MONTH_NAME_REGEX = Regex(
        """\b(januari|jan|februari|feb|maret|mar|april|apr|mei|may|juni|jun|juli|jul|agustus|agu|ags|aug|september|sept|sep|oktober|okt|oct|november|nov|desember|des|dec)\b""",
        RegexOption.IGNORE_CASE
    )

    private fun monthNumberFromName(name: String): Int? = when (name.trim().lowercase()) {
        "januari", "jan" -> 1
        "februari", "feb" -> 2
        "maret", "mar" -> 3
        "april", "apr" -> 4
        "mei", "may" -> 5
        "juni", "jun" -> 6
        "juli", "jul" -> 7
        "agustus", "agu", "ags", "aug" -> 8
        "september", "sept", "sep" -> 9
        "oktober", "okt", "oct" -> 10
        "november", "nov" -> 11
        "desember", "des", "dec" -> 12
        else -> null
    }

    data class IdekuSearchFilter(
        val type: String = "",     // "Idea" | "Wishlist" | ""
        val status: String = "",   // "Belum" | "Proses" | "Parkir" | "Selesai" | ""
        val priority: String = "", // "Penting" | "Nanti" | "Kapan-kapan" | ""
        val category: String = "",
        val query: String = ""
    )

    fun parseIdekuSearchQuery(rawQuery: String): IdekuSearchFilter {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return IdekuSearchFilter()

        var type = ""
        var status = ""
        var priority = ""
        var category = ""
        val freeQueries = mutableListOf<String>()

        val keyRegex = Regex("""(?:^|[;|\s])(type|tipe|jenis|status|pri|priority|prioritas|cat|kategori|q|query)=""", RegexOption.IGNORE_CASE)
        if (keyRegex.containsMatchIn(trimmed)) {
            val segments = trimmed.split(Regex("""[;|]""")).map { it.trim() }.filter { it.isNotEmpty() }
            for (seg in segments) {
                val eqIdx = seg.indexOf('=')
                if (eqIdx <= 0) {
                    freeQueries.add(seg)
                    continue
                }
                val k = seg.substring(0, eqIdx).trim().lowercase()
                val v = seg.substring(eqIdx + 1).trim()
                if (v.isEmpty()) continue
                when (k) {
                    "type", "tipe", "jenis" -> {
                        val vl = v.lowercase()
                        type = when {
                            vl in setOf("idea", "ide") -> "Idea"
                            vl in setOf("wishlist", "wish", "barang") -> "Wishlist"
                            else -> ""
                        }
                    }
                    "status" -> status = normalizeIdekuStatus(v).orEmpty()
                    "pri", "priority", "prioritas" -> {
                        val vl = v.lowercase()
                        priority = when {
                            vl in setOf("penting", "tinggi", "urgent", "high") -> "Penting"
                            vl in setOf("nanti", "sedang", "medium") -> "Nanti"
                            vl in setOf("kapan-kapan", "kapan2", "rendah", "low") -> "Kapan-kapan"
                            else -> ""
                        }
                    }
                    "cat", "kategori" -> category = v
                    "q", "query" -> freeQueries.add(v)
                    else -> freeQueries.add(seg)
                }
            }
            return IdekuSearchFilter(
                type = type,
                status = status,
                priority = priority,
                category = category,
                query = freeQueries.joinToString(" ").trim()
            )
        }

        val tokens = trimmed.split(Regex("""\s+""")).filter { it.isNotBlank() }
        for (tok in tokens) {
            val tl = tok.lowercase().trim(',', '.', ';', ':')
            when {
                tl in setOf("daftar", "list", "semua", "all", "yang", "masih", "status") -> Unit
                type.isEmpty() && tl in setOf("idea", "ide", "ideku") -> type = "Idea"
                type.isEmpty() && tl in setOf("wishlist", "wish") -> type = "Wishlist"
                status.isEmpty() && tl in setOf("belum", "proses", "parkir", "selesai") -> {
                    status = normalizeIdekuStatus(tl).orEmpty()
                }
                priority.isEmpty() && tl in setOf("penting", "nanti", "kapan-kapan", "kapan2") -> {
                    priority = normalizeIdekuPriority(tl)
                }
                else -> freeQueries.add(tok)
            }
        }
        return IdekuSearchFilter(
            type = type,
            status = status,
            priority = priority,
            category = category,
            query = freeQueries.joinToString(" ").trim()
        )
    }

    private fun parseDevicePayload(payload: String): DeviceChatAction? {
        val parts = payload.split("|").map { it.trim() }
        if (parts.isEmpty()) return null
        return when (val cmd = parts[0].uppercase()) {
            "OPEN_URL", "URL", "BROWSE" -> {
                val url = normalizeHttpUrl(parts.getOrNull(1).orEmpty()) ?: return null
                DeviceChatAction.OpenUrl(url = url)
            }
            "SHARE", "SHARE_TEXT", "BAGIKAN" -> {
                val txt = parts.drop(1).joinToString(" | ").trim()
                if (txt.isBlank()) null else DeviceChatAction.ShareText(text = txt)
            }
            "ALARM", "SET_ALARM" -> {
                val hm = parseHourMinute(parts.getOrNull(1).orEmpty()) ?: return null
                val label = parts.getOrNull(2).orEmpty().trim()
                DeviceChatAction.SetAlarm(hour = hm.first, minute = hm.second, label = label)
            }
            "TIMER", "SET_TIMER", "POMODORO" -> {
                val secs = parseTimerSeconds(parts.getOrNull(1).orEmpty()) ?: return null
                val defaultLbl = if (cmd == "POMODORO") "Pomodoro" else ""
                val label = parts.getOrNull(2).orEmpty().trim().ifBlank { defaultLbl }
                DeviceChatAction.SetTimer(seconds = secs, label = label)
            }
            "REMINDER", "SET_REMINDER", "INGATKAN" -> {
                // Supports:
                // [DEVICE:REMINDER|YYYY-MM-DD_or_hari_ini|HH:mm|pesan]
                // [DEVICE:REMINDER|HH:mm|pesan]
                val p1 = parts.getOrNull(1).orEmpty().trim()
                val p2 = parts.getOrNull(2).orEmpty().trim()
                val hm1 = parseHourMinute(p1)
                if (hm1 != null) {
                    val msg = parts.drop(2).joinToString(" ").trim().ifBlank { "Pengingat dari Rem" }
                    DeviceChatAction.SetReminder(
                        dateStr = java.time.LocalDate.now().toString(),
                        hour = hm1.first,
                        minute = hm1.second,
                        message = msg
                    )
                } else {
                    val hm2 = parseHourMinute(p2) ?: return null
                    val dateStr = normalizeDeviceDate(p1).ifBlank { java.time.LocalDate.now().toString() }
                    val msg = parts.drop(3).joinToString(" ").trim().ifBlank { "Pengingat dari Rem" }
                    DeviceChatAction.SetReminder(
                        dateStr = dateStr,
                        hour = hm2.first,
                        minute = hm2.second,
                        message = msg
                    )
                }
            }
            "DEL_REMINDER", "CANCEL_REMINDER", "HAPUS_REMINDER" -> {
                val target = parts.getOrNull(1).orEmpty().trim()
                if (target.isBlank()) null else DeviceChatAction.CancelReminder(target = target)
            }
            "CAL_ADD", "CALENDAR_ADD", "ADD_EVENT" -> {
                // [DEVICE:CAL_ADD|judul|YYYY-MM-DD|HH:mm_mulai|HH:mm_selesai_opsional|lokasi_opsional|catatan_opsional]
                val title = parts.getOrNull(1).orEmpty().trim()
                if (title.isBlank()) return null
                val dateStr = normalizeDeviceDate(parts.getOrNull(2).orEmpty())
                    .ifBlank { java.time.LocalDate.now().toString() }
                val startHm = parseHourMinute(parts.getOrNull(3).orEmpty()) ?: (9 to 0)
                val endHm = parseHourMinute(parts.getOrNull(4).orEmpty())
                val location = parts.getOrNull(5).orEmpty().trim()
                val description = parts.getOrNull(6).orEmpty().trim()
                DeviceChatAction.AddCalendarEvent(
                    title = title,
                    dateStr = dateStr,
                    startHour = startHm.first,
                    startMinute = startHm.second,
                    endHour = endHm?.first,
                    endMinute = endHm?.second,
                    location = location,
                    description = description
                )
            }
            "OPEN_APP", "LAUNCH_APP", "BUKA_APP", "APP" -> {
                val appQuery = parts.drop(1).joinToString(" ").trim()
                if (appQuery.isBlank()) null else DeviceChatAction.OpenApp(appQuery = appQuery.take(80))
            }
            "OPEN_SETTINGS", "SETTINGS", "SETELAN", "BUKA_SETELAN" -> {
                val target = parts.drop(1).joinToString(" ").trim().ifBlank { "umum" }
                DeviceChatAction.OpenSettings(target = target.take(80))
            }
            "AMBIENT", "PLAY_AMBIENT", "SUARA_ALAM", "SET_AMBIENT", "PUTAR_SUARA_ALAM" -> {
                val rawQuery = parts.getOrNull(1).orEmpty().trim()
                val rawDur = parts.getOrNull(2).orEmpty().trim().takeIf { it.isNotEmpty() }
                val (query, mins) = com.ecosystemku.assistant.data.audio.AmbientPlaybackHelper
                    .splitQueryAndDuration(rawQuery, rawDur)
                DeviceChatAction.PlayAmbient(
                    query = query.take(120),
                    durationMinutes = mins
                )
            }
            "STOP_AMBIENT", "MATIKAN_SUARA_ALAM", "HENTIKAN_SUARA_ALAM", "PAUSE_AMBIENT" -> {
                DeviceChatAction.StopAmbient
            }
            "COSTUME", "SET_COSTUME", "GANTI_KOSTUM", "KOSTUM" -> {
                val query = parts.drop(1).joinToString(" ").trim()
                if (query.isEmpty()) null else DeviceChatAction.SetStageCostume(query.take(80))
            }
            "PARTICLE", "SET_PARTICLE", "PARTIKEL", "EFEK", "EFEK_PARTIKEL" -> {
                val effectQuery = parts.getOrNull(1).orEmpty().trim()
                val densityQuery = parts.getOrNull(2).orEmpty().trim().takeIf { it.isNotEmpty() }
                if (effectQuery.isEmpty() && densityQuery == null) null
                else DeviceChatAction.SetStageParticle(
                    effectQuery = effectQuery.take(80),
                    densityQuery = densityQuery?.take(40)
                )
            }
            "STOP_PARTICLE", "MATIKAN_PARTIKEL" -> {
                DeviceChatAction.SetStageParticle(effectQuery = "none", densityQuery = null)
            }
            "STAGE", "SET_STAGE", "PANGGUNG" -> {
                val query = parts.drop(1).joinToString(" ").trim()
                com.ecosystemku.assistant.live2d.StageCommandResolver.resolveStageHidden(query)?.let { hidden ->
                    DeviceChatAction.SetStageHidden(hidden)
                }
            }
            "HIDE_STAGE", "SEMBUNYIKAN_PANGGUNG" -> {
                DeviceChatAction.SetStageHidden(true)
            }
            "SHOW_STAGE", "TAMPILKAN_PANGGUNG" -> {
                DeviceChatAction.SetStageHidden(false)
            }
            "PLAY_MUSIC", "MUSIC", "PUTAR_MUSIK", "PLAY_SONG" -> {
                val query = parts.drop(1).joinToString(" ").trim().ifBlank { "acak" }
                DeviceChatAction.PlayMusic(query = query.take(120))
            }
            "STOP_MEDIA", "STOP_MUSIC", "MATIKAN_MUSIK", "HENTIKAN_MUSIK", "STOP_AUDIOBOOK", "STOP_BOOK" -> {
                DeviceChatAction.ControlMedia("stop")
            }
            "PAUSE_MEDIA", "PAUSE_MUSIC", "JEDA_MUSIK", "PAUSE_BOOK" -> {
                DeviceChatAction.ControlMedia("pause")
            }
            "RESUME_MEDIA", "RESUME_MUSIC", "LANJUT_MUSIK", "LANJUTKAN_MUSIK" -> {
                DeviceChatAction.ControlMedia("resume")
            }
            "NEXT_MEDIA", "NEXT_SONG", "LAGU_BERIKUTNYA", "NEXT_SECTION" -> {
                DeviceChatAction.ControlMedia("next")
            }
            "PREV_MEDIA", "PREV_SONG", "PREVIOUS_MEDIA", "LAGU_SEBELUMNYA" -> {
                DeviceChatAction.ControlMedia("previous")
            }
            "END_CALL", "HANG_UP", "TUTUP_TELEPON", "TUTUP_CALL", "AKHIRI_PANGGILAN" -> {
                DeviceChatAction.EndCall
            }
            else -> null
        }
    }

    internal fun parseHourMinute(raw: String): Pair<Int, Int>? {
        val m = Regex("""^(\d{1,2})[:.](\d{2})$""").matchEntire(raw.trim()) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || min !in 0..59) return null
        return h to min
    }

    internal fun parseTimerSeconds(raw: String): Int? {
        val clean = raw.trim().lowercase()
        if (clean.isEmpty()) return null
        val m = Regex("""^(\d+)\s*(s|sec|detik|m|min|menit|h|jam)?$""").matchEntire(clean) ?: return null
        val num = m.groupValues[1].toIntOrNull() ?: return null
        if (num <= 0) return null
        val unit = m.groupValues[2]
        val secs = when (unit) {
            "s", "sec", "detik" -> num
            "m", "min", "menit" -> num * 60
            "h", "jam" -> num * 3600
            else -> if (num <= 180) num * 60 else num
        }
        return secs.coerceIn(1, 86_400)
    }

    internal fun normalizeDeviceDate(raw: String): String {
        val clean = raw.trim().lowercase()
        if (clean.isEmpty()) return ""
        return when (clean) {
            "hari ini", "today" -> java.time.LocalDate.now().toString()
            "besok", "tomorrow" -> java.time.LocalDate.now().plusDays(1).toString()
            "lusa" -> java.time.LocalDate.now().plusDays(2).toString()
            else -> normalizeCuciDate(raw)
        }
    }

    /**
     * Memastikan tag [OPEN:app] dari LLM hanya dieksekusi bila pesan pengguna benar-benar
     * berisi perintah eksplisit untuk membuka/berpindah ke layar sub-app terkait.
     */
    fun shouldAllowOpenApp(userMessage: String, appKey: String): Boolean {
        val cleanApp = appKey.trim().lowercase()
        val msg = userMessage.trim().lowercase()
        if (cleanApp.isEmpty() || msg.isEmpty()) return false

        val negationRegex = Regex(
            """\b(jangan|jgn|tidak|tak|nggak|gak|gk|usah|tanpa|bukan)\s+(?:perlu\s+|usah\s+)?(buka|bukakan|bukain|open|launch|masuk|pindah|pergi|tampilkan|tampilin|lihat)\b"""
        )
        if (negationRegex.containsMatchIn(msg)) return false

        val openIntentRegex = Regex(
            """\b(buka|bukakan|bukain|open|launch)\b|\b(masuk|pindah|pergi|arahkan)\s+ke\b|\b(tampilkan|tampilin|lihat|ke)\s+(halaman|layar|menu|tab|aplikasi|app|modul)\b"""
        )
        if (!openIntentRegex.containsMatchIn(msg)) return false

        val appTerms: List<String> = when (cleanApp) {
            "kronik" -> listOf("kronik", "jurnal", "diary", "catatan harian")
            "linkku" -> listOf("linkku", "link ku", "bookmark", "tautan", "daftar link")
            "cucimoney" -> listOf("cucimoney", "cuci money", "cuci", "dompet", "keuangan", "buku kas")
            "ideku" -> listOf("ideku", "ide ku", "wishlist", "daftar ide", "ide")
            "dailyos" -> listOf("dailyos", "daily os", "habit", "todo", "to-do", "daftar tugas")
            "kontenku" -> listOf("kontenku", "konten ku", "dapur konten", "jadwal konten", "bank hook")
            else -> return false
        }
        return appTerms.any { term ->
            Regex("""\b${Regex.escape(term)}\b""").containsMatchIn(msg)
        }
    }

    private val NEGATED_OR_OFFER_ACTION_REGEX = Regex(
        """\b(?:belum|gagal|tidak|tak|nggak|gak|gk|jangan|mau|ingin|perlu|boleh|akan)\s+(?:rem\s+|ku\s+)?(?:catat|mencatat|dicatat|tercatat|simpan|menyimpan|disimpan|tersimpan|masukkan|memasukkan|dimasukkan|tambahkan|menambahkan|ditambahkan|ubah|mengubah|diubah|perbarui|memperbarui|diperbarui|hapus|menghapus|dihapus|centang|mencentang|dicentang|arsipkan|mengarsipkan|diarsipkan|setor|menyetor|disetor|pasang|memasang|dipasang|transfer|mentransfer|ditransfer|pindahkan|memindahkan|dipindahkan)\b"""
    )

    private val CLAIMED_ACTION_REGEX = Regex(
        """\b(?:sudah|udah|telah|berhasil)\s+(?:rem\s+)?(?:catat|catatkan|mencatat|dicatat|tercatat|simpan|simpankan|menyimpan|disimpan|tersimpan|masukkan|memasukkan|dimasukkan|tambahkan|menambahkan|ditambahkan|perbarui|memperbarui|diperbarui|update|diupdate|ubah|mengubah|diubah|edit|diedit|hapus|menghapus|dihapus|centang|mencentang|dicentang|tandai\s+selesai|ditandai\s+selesai|arsipkan|mengarsipkan|diarsipkan|setor|menyetor|disetor|tabung|menabung|ditabung|realisasikan|merealisasikan|direalisasikan|pasang|memasang|dipasang|jadwalkan|menjadwalkan|dijadwalkan|transfer|mentransfer|ditransfer|pindahkan|memindahkan|dipindahkan)\b|\b(?:sudah|udah|telah)\s+masuk\s+ke\s+(?:buku|akun|jurnal|kronik|linkku|ideku|daily\s*os|cucimoney|kontenku|konten|bank\s*hook|wishlist|kalender)\b"""
    )

    /**
     * Mendeteksi apakah teks respons asisten mengklaim sudah mencatat/menyimpan/mengubah data.
     */
    fun claimsActionPerformed(cleanText: String): Boolean {
        val lower = cleanText.trim().lowercase()
        if (lower.isEmpty()) return false
        val stripped = lower.replace(NEGATED_OR_OFFER_ACTION_REGEX, " ")
        return CLAIMED_ACTION_REGEX.containsMatchIn(stripped)
    }

    private val PENDING_SEARCH_REGEX = Regex(
        """\b(?:bentar|sebentar|tunggu|tunggu\s+sebentar|tunggu\s+dulu)\b.*\b(?:rem\s+)?(?:cari|carikan|mencari|cek|ngecek|periksa|memeriksa|lihat|melihat)\b|\b(?:rem|aku|saya)\s+(?:cari|carikan|cek|periksa|lihat)\s+dulu\b|\bsedang\s+(?:rem\s+)?(?:cari|mencari|cek|mengecek|memeriksa)\b"""
    )

    /**
     * Mendeteksi respons menggantung seperti "Bentar Tuan, Rem cari dulu" tanpa hasil/tag [SEARCH:...].
     */
    fun claimsPendingSearch(cleanText: String): Boolean {
        val lower = cleanText.trim().lowercase()
        if (lower.isEmpty() || lower.length > 220) return false
        if (lower.contains("rp") || Regex("""\b\d{3,}\b""").containsMatchIn(lower)) return false
        return PENDING_SEARCH_REGEX.containsMatchIn(lower)
    }

    private val TTS_ABBREVIATIONS = setOf(
        "rp", "no", "dr", "jl", "mr", "mrs", "ms", "prof", "dll", "dsb", "dst", "hal", "tgl"
    )

    fun splitForTts(
        text: String,
        minLen: Int = 12,
        maxChunks: Int = 16,
        maxTotalChars: Int = 4000,
        maxChunkChars: Int = 240
    ): List<String> {
        val trimmed = text.trim().take(maxTotalChars.coerceAtLeast(50))
        if (trimmed.isEmpty()) return emptyList()

        val safeMaxChunk = maxChunkChars.coerceAtLeast(minLen.coerceAtLeast(40))
        val rawSentences = splitSafeSentences(trimmed)
        val boundedSegments = rawSentences.flatMap { splitLongSegment(it, safeMaxChunk) }
            .ifEmpty { listOf(trimmed) }

        val chunks = mutableListOf<String>()
        val buf = StringBuilder()
        for (seg in boundedSegments) {
            if (buf.isNotEmpty() && buf.length + 1 + seg.length > safeMaxChunk) {
                chunks.add(buf.toString().trim())
                buf.setLength(0)
            }
            if (buf.isNotEmpty()) buf.append(' ')
            buf.append(seg)
            if (buf.length >= minLen) {
                chunks.add(buf.toString().trim())
                buf.setLength(0)
            }
        }
        val leftover = buf.toString().trim()
        if (leftover.isNotEmpty()) {
            if (chunks.isNotEmpty() && chunks.last().length + 1 + leftover.length <= safeMaxChunk) {
                chunks[chunks.lastIndex] = "${chunks.last()} $leftover"
            } else {
                chunks.add(leftover)
            }
        }
        while (chunks.size > maxChunks && chunks.size >= 2) {
            val last = chunks.removeAt(chunks.lastIndex)
            chunks[chunks.lastIndex] = "${chunks.last()} $last"
        }
        return chunks
    }

    private fun splitSafeSentences(text: String): List<String> {
        val out = mutableListOf<String>()
        var start = 0
        var i = 0
        val n = text.length
        while (i < n) {
            val ch = text[i]
            val isFullWidthEnd = ch == '。' || ch == '！' || ch == '？'
            val isNewline = ch == '\n'
            val isAsciiEnd = ch == '.' || ch == '!' || ch == '?'

            var shouldSplit = false
            var splitEnd = i + 1

            if (isNewline) {
                shouldSplit = true
                splitEnd = i
            } else if (isFullWidthEnd) {
                shouldSplit = true
            } else if (isAsciiEnd) {
                while (splitEnd < n && text[splitEnd] in charArrayOf('.', '!', '?')) {
                    splitEnd++
                }
                val followedByBoundary = splitEnd >= n || text[splitEnd].isWhitespace()
                if (followedByBoundary) {
                    val candidate = text.substring(start, splitEnd).trim()
                    val isAbbrev = ch == '.' &&
                        candidate.trimEnd('.').substringAfterLast(' ').lowercase() in TTS_ABBREVIATIONS
                    if (!isAbbrev) {
                        shouldSplit = true
                    }
                }
                i = splitEnd - 1
            }

            if (shouldSplit) {
                val piece = text.substring(start, splitEnd).trim()
                if (piece.isNotEmpty()) out.add(piece)
                var nextStart = if (isNewline) i + 1 else splitEnd
                while (nextStart < n && text[nextStart].isWhitespace()) nextStart++
                start = nextStart
                i = nextStart
                continue
            }
            i++
        }
        if (start < n) {
            val tail = text.substring(start).trim()
            if (tail.isNotEmpty()) out.add(tail)
        }
        return out
    }

    private fun splitLongSegment(segment: String, maxChunkChars: Int): List<String> {
        if (segment.length <= maxChunkChars) return listOf(segment)
        val out = mutableListOf<String>()
        var remaining = segment.trim()
        while (remaining.length > maxChunkChars) {
            val window = remaining.substring(0, maxChunkChars)
            val minClause = maxChunkChars / 2
            val clauseIdx = maxOf(
                window.lastIndexOf(','),
                window.lastIndexOf(';'),
                window.lastIndexOf(':'),
                window.lastIndexOf('、')
            )
            val cutIdx = when {
                clauseIdx >= minClause -> clauseIdx + 1
                else -> {
                    val spaceIdx = window.lastIndexOf(' ')
                    if (spaceIdx >= maxChunkChars / 3) spaceIdx else maxChunkChars
                }
            }
            val head = remaining.substring(0, cutIdx).trim()
            if (head.isNotEmpty()) out.add(head)
            remaining = remaining.substring(cutIdx).trim()
        }
        if (remaining.isNotEmpty()) out.add(remaining)
        return out
    }
}
