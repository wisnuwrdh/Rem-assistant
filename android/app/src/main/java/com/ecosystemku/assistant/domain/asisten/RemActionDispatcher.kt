package com.ecosystemku.assistant.domain.asisten

import android.content.Context
import com.ecosystemku.assistant.data.kg.KnowledgeGraphRepository
import com.ecosystemku.assistant.data.local.ChatActionReceiptItem
import com.ecosystemku.assistant.data.local.ChatDao
import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciMoneyDao
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.CuciWishlistEntity
import com.ecosystemku.assistant.data.local.DailyOsDao
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import com.ecosystemku.assistant.data.local.IdekuDao
import com.ecosystemku.assistant.data.local.IdekuIdeaEntity
import com.ecosystemku.assistant.data.local.KontenKuDao
import com.ecosystemku.assistant.data.local.KronikDao
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import com.ecosystemku.assistant.data.local.LinkkuDao
import com.ecosystemku.assistant.data.local.LinkkuLinkEntity
import com.ecosystemku.assistant.data.local.RemReminderDao
import com.ecosystemku.assistant.data.local.RemReminderEntity
import com.ecosystemku.assistant.data.local.SkillJsonListCodec
import com.ecosystemku.assistant.data.local.UserMemoryDao
import com.ecosystemku.assistant.data.local.UserMemoryEntity
import com.ecosystemku.assistant.data.network.LinkkuMetaClient
import com.ecosystemku.assistant.data.network.SseTagParser
import com.ecosystemku.assistant.data.skills.RemSkillRegistry
import com.ecosystemku.assistant.data.skills.RemSkillSelector
import com.ecosystemku.assistant.device.AndroidDeviceBridge
import com.ecosystemku.assistant.device.DeviceActionEvent
import com.ecosystemku.assistant.notifications.DailyOsNotificationHelper
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHistoryLog
import com.ecosystemku.assistant.ui.apps.kontenku.ContentFunnel
import com.ecosystemku.assistant.ui.apps.kontenku.ContentReviewEntryDto
import com.ecosystemku.assistant.ui.apps.kontenku.ContentStage
import com.ecosystemku.assistant.ui.apps.kontenku.HookPattern
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuHelpers
import com.ecosystemku.assistant.ui.apps.kronik.KronikHelpers
import com.ecosystemku.assistant.ui.apps.kronik.KronikMood
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuHelpers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

sealed interface TargetResolution<out T> {
    data class Found<T>(val item: T) : TargetResolution<T>
    data class Ambiguous<T>(val candidates: List<T>) : TargetResolution<T>
    data object NotFound : TargetResolution<Nothing>
}

data class ActionDispatchResult(
    val didMutateModuleAction: Boolean = false,
    val didRealizeWishlist: Boolean = false,
    val didMutateMemory: Boolean = false,
    val didLaunchExternalIntent: Boolean = false,
    val bannerMessage: String? = null,
    val executedSummaries: List<String> = emptyList(),
    val ambiguousHints: List<String> = emptyList(),
    val externalLaunchEvents: List<DeviceActionEvent> = emptyList(),
    val receipts: List<ChatActionReceiptItem> = emptyList()
)

interface ActionWishlistCallbacks {
    suspend fun syncIdekuWishlistToCuciMoney(item: IdekuIdeaEntity)
    suspend fun markMatchingIdekuWishlistDone(title: String, wishId: String)
    suspend fun depositToWishlist(wishId: String, accountId: Long, amount: Long, bookIdOverride: Long?): String?
    suspend fun withdrawWishlist(wishId: String, accountId: Long, realize: Boolean, markDone: Boolean, bookIdOverride: Long?): String?
    fun saveLastAccForBook(bookId: Long, accId: Long)
}

class RemActionDispatcher(
    private val appContext: Context,
    private val backgroundScope: CoroutineScope,
    private val userMemoryDao: UserMemoryDao,
    private val kgRepository: KnowledgeGraphRepository,
    private val kronikDao: KronikDao,
    private val linkkuDao: LinkkuDao,
    private val linkkuMetaClient: LinkkuMetaClient,
    private val cuciMoneyDao: CuciMoneyDao,
    private val idekuDao: IdekuDao,
    private val dailyOsDao: DailyOsDao,
    private val remReminderDao: RemReminderDao,
    private val wishlistCallbacks: ActionWishlistCallbacks,
    private val onDeviceEvent: (DeviceActionEvent) -> Unit,
    private val skillRegistry: RemSkillRegistry? = null,
    private val chatDao: ChatDao? = null,
    private val kontenKuDao: KontenKuDao? = null
) {
    fun emitDeviceEvents(events: List<DeviceActionEvent>) {
        events.forEach(onDeviceEvent)
    }

    suspend fun deprecateMemoryByKeyOrQuery(query: String, exactKeyOnly: Boolean = false): Int {
        return when (val res = resolveMemoryTargetForDeprecation(query, userMemoryDao.getActiveMemories(), exactKeyOnly)) {
            is TargetResolution.Found -> {
                userMemoryDao.deprecateById(
                    res.item.id,
                    deprecatedAt = System.currentTimeMillis(),
                    supersededBy = null
                )
                1
            }
            is TargetResolution.Ambiguous, TargetResolution.NotFound -> 0
        }
    }

    suspend fun dispatch(
        parsed: SseTagParser.ParsedFinal,
        sourceUserMsgId: Long,
        cuciState: CuciMoneyUiState,
        sessionId: Long = 0L,
        deferExternalLaunches: Boolean = false
    ): ActionDispatchResult {
        var didMutateModuleAction = false
        var didRealizeWishlist = false
        var didMutateMemory = false
        var lastBanner: String? = null
        val executedSummaries = mutableListOf<String>()
        val ambiguousHints = mutableListOf<String>()
        val deferredExternalEvents = mutableListOf<DeviceActionEvent>()
        val receipts = mutableListOf<ChatActionReceiptItem>()

        if (parsed.memoryActions.isNotEmpty()) {
            var memChanged = false
            var lastLabel = ""
            parsed.memoryActions.forEach { act ->
                when (act) {
                    is SseTagParser.MemoryChatAction.SetMemory -> {
                        userMemoryDao.upsertByFactKey(
                            category = act.category,
                            factKey = act.factKey,
                            factValue = act.factValue,
                            confidence = 0.95f,
                            sourceMessageId = sourceUserMsgId
                        )
                        memChanged = true
                        lastLabel = "Memori diperbarui"
                        executedSummaries.add("Memori diset: ${act.factKey}")
                    }
                    is SseTagParser.MemoryChatAction.DeleteMemory -> {
                        when (val res = resolveMemoryTargetForDeprecation(act.query, userMemoryDao.getActiveMemories())) {
                            is TargetResolution.Found -> {
                                userMemoryDao.deprecateById(
                                    res.item.id,
                                    deprecatedAt = System.currentTimeMillis(),
                                    supersededBy = null
                                )
                                memChanged = true
                                lastLabel = "Memori ditandai usang"
                                executedSummaries.add("Memori dinonaktifkan: ${res.item.factKey}")
                            }
                            is TargetResolution.Ambiguous -> {
                                val labels = res.candidates.take(4).joinToString(", ") { it.factKey }
                                ambiguousHints.add("Memori \"${act.query}\" ambigu ($labels)")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.MemoryChatAction.SummarizeProfile -> {
                        memChanged = true
                        lastLabel = "Menyusun Ringkasan Memori..."
                        executedSummaries.add("Menyusun ulang Ringkasan Memori")
                    }
                }
            }
            if (memChanged) {
                didMutateModuleAction = true
                didMutateMemory = true
                lastBanner = lastLabel.ifBlank { "Memori diperbarui" }
            }
        }

        if (parsed.kgActions.isNotEmpty()) {
            var kgChanged = false
            var lastKgLabel = ""
            parsed.kgActions.forEach { act ->
                when (act) {
                    is SseTagParser.KgChatAction.UpdateNode -> {
                        if (kgRepository.updateNodeByTag(
                                target = act.target,
                                newLabel = act.newLabel,
                                newSummary = act.newSummary,
                                newType = act.newType,
                                reason = act.reason
                            )
                        ) {
                            kgChanged = true
                            lastKgLabel = "Simpul Otak Digital diperbarui"
                            executedSummaries.add("Simpul KG diperbarui: ${act.target}")
                        }
                    }
                    is SseTagParser.KgChatAction.ArchiveNode -> {
                        val resolved = kgRepository.resolveNodeByTarget(act.target, includeDeprecated = false)
                        if (resolved != null && resolved.nodeType != "SELF") {
                            kgRepository.deprecateNode(resolved.id, act.reason)
                            kgChanged = true
                            lastKgLabel = "Simpul \"${resolved.label}\" diarsipkan"
                            executedSummaries.add("Simpul KG diarsipkan: ${resolved.label}")
                        }
                    }
                    is SseTagParser.KgChatAction.MergeNodes -> {
                        if (kgRepository.mergeNodes(
                                sourceTarget = act.sourceTarget,
                                destinationTarget = act.destinationTarget,
                                reason = act.reason
                            )
                        ) {
                            kgChanged = true
                            lastKgLabel = "Simpul duplikat digabungkan"
                            executedSummaries.add("Simpul KG digabung: ${act.sourceTarget} -> ${act.destinationTarget}")
                        }
                    }
                }
            }
            if (kgChanged) {
                didMutateModuleAction = true
                lastBanner = lastKgLabel.ifBlank { "Otak Digital diperbarui" }
            }
        }

        if (parsed.kronikActions.isNotEmpty()) {
            val savedLabels = mutableListOf<String>()
            parsed.kronikActions.forEach { act ->
                when (act) {
                    is SseTagParser.KronikChatAction.AddEntry -> {
                        val now = KronikHelpers.nowIsoStr()
                        val mood = KronikMood.fromStatus(act.mood)
                        val entry = KronikEntryEntity(
                            id = KronikHelpers.generateId(),
                            date = KronikHelpers.todayDateStr(),
                            title = act.title.ifBlank { "Catatan Rem" },
                            content = act.content,
                            moodStatus = mood?.status,
                            moodSvgKey = mood?.svgKey,
                            source = "rem_chat",
                            createdAt = now,
                            updatedAt = now
                        )
                        kronikDao.upsert(entry)
                        savedLabels.add("Tersimpan \"${entry.title}\"")
                        receipts.add(
                            ChatActionReceiptItem(
                                kind = "kronik",
                                action = "add",
                                label = entry.title,
                                detail = listOfNotNull(entry.date.takeIf { it.isNotBlank() }, entry.moodStatus).joinToString(" · "),
                                targetId = entry.id
                            )
                        )
                    }
                    is SseTagParser.KronikChatAction.EditEntry -> {
                        when (val res = resolveKronikTarget(act.target, kronikDao.getAllEntries())) {
                            is TargetResolution.Found -> {
                                val existing = res.item
                                val now = KronikHelpers.nowIsoStr()
                                val (nextMoodStatus, nextMoodSvg) = when (act.mood) {
                                    null -> existing.moodStatus to existing.moodSvgKey
                                    "__CLEAR__" -> null to null
                                    else -> {
                                        val parsedMood = KronikMood.fromStatus(act.mood)
                                        if (parsedMood != null) parsedMood.status to parsedMood.svgKey
                                        else existing.moodStatus to existing.moodSvgKey
                                    }
                                }
                                val updated = existing.copy(
                                    title = act.title.ifBlank { existing.title },
                                    content = act.content.ifBlank { existing.content },
                                    date = act.date.ifBlank { existing.date },
                                    moodStatus = nextMoodStatus,
                                    moodSvgKey = nextMoodSvg,
                                    updatedAt = now
                                )
                                kronikDao.upsert(updated)
                                val labelTitle = updated.title.ifBlank { updated.date }
                                savedLabels.add("Diperbarui \"$labelTitle\"")
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.date} ${it.title.ifBlank { "(tanpa judul)" }}" }
                                ambiguousHints.add("Target Kronik \"${act.target}\" cocok ke beberapa entri: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.KronikChatAction.DeleteEntry -> {
                        when (val res = resolveKronikTarget(act.target, kronikDao.getAllEntries())) {
                            is TargetResolution.Found -> {
                                val existing = res.item
                                val now = KronikHelpers.nowIsoStr()
                                val labelTitle = existing.title.ifBlank { existing.date }
                                if (act.archiveOnly) {
                                    kronikDao.archiveById(id = existing.id, archivedAt = now, updatedAt = now)
                                    savedLabels.add("Diarsipkan \"$labelTitle\"")
                                } else {
                                    kronikDao.deleteByIds(listOf(existing.id))
                                    savedLabels.add("Dihapus \"$labelTitle\"")
                                }
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.date} ${it.title.ifBlank { "(tanpa judul)" }}" }
                                ambiguousHints.add("Target Kronik \"${act.target}\" cocok ke beberapa entri: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.KronikChatAction.MergeEntries -> {
                        val allEntries = kronikDao.getAllEntries()
                        val srcRes = resolveKronikTarget(act.sourceTarget, allEntries)
                        val dstRes = resolveKronikTarget(act.destinationTarget, allEntries)
                        if (srcRes is TargetResolution.Found && dstRes is TargetResolution.Found && srcRes.item.id != dstRes.item.id) {
                            val src = srcRes.item
                            val dst = dstRes.item
                            val now = KronikHelpers.nowIsoStr()
                            val mergedContent = buildString {
                                append(dst.content.trim())
                                if (src.content.isNotBlank()) {
                                    if (isNotEmpty()) append("\n\n---\n[Digabung dari \"${src.title.ifBlank { src.date }}\"]\n")
                                    append(src.content.trim())
                                }
                            }
                            val dstTitle = dst.title.ifBlank { src.title }
                            kronikDao.upsert(
                                dst.copy(
                                    title = dstTitle,
                                    content = mergedContent,
                                    updatedAt = now
                                )
                            )
                            kronikDao.archiveById(id = src.id, archivedAt = now, updatedAt = now)
                            savedLabels.add("Digabungkan ke \"${dstTitle.ifBlank { dst.date }}\"")
                        }
                    }
                }
            }
            if (savedLabels.isNotEmpty()) {
                didMutateModuleAction = true
                lastBanner = "Kronik: ${savedLabels.first()}"
                executedSummaries.addAll(savedLabels.map { "Kronik: $it" })
            }
        }

        if (parsed.linkkuActions.isNotEmpty()) {
            val savedLabels = mutableListOf<String>()
            val allCats = linkkuDao.getAllCategories().filter { !it.isPrivate }
            parsed.linkkuActions.forEach { act ->
                when (act) {
                    is SseTagParser.LinkkuChatAction.AddLink -> {
                        val id = LinkkuHelpers.generateId()
                        val domain = LinkkuHelpers.extractDomain(act.url)
                        val matchedCat = allCats.firstOrNull {
                            it.name.equals(act.category, ignoreCase = true) || it.id.equals(act.category, ignoreCase = true)
                        }?.id.orEmpty()
                        val entity = LinkkuLinkEntity(
                            id = id,
                            url = act.url,
                            title = act.title.ifBlank { domain },
                            note = act.note,
                            cat = matchedCat,
                            tagsJson = LinkkuHelpers.encodeTags(act.tags),
                            isPrivate = false,
                            thumb = LinkkuHelpers.youtubeThumb(act.url),
                            ts = System.currentTimeMillis()
                        )
                        linkkuDao.upsertLink(entity)
                        savedLabels.add("Tersimpan \"${entity.title}\"")
                        receipts.add(
                            ChatActionReceiptItem(
                                kind = "linkku",
                                action = "add",
                                label = entity.title,
                                detail = domain,
                                targetId = entity.id
                            )
                        )
                        backgroundScope.launch {
                            val meta = linkkuMetaClient.fetchMetadata(act.url)
                            val cur = linkkuDao.getById(id) ?: return@launch
                            val nextTitle = if (act.title.isBlank() && meta.title.isNotBlank()) meta.title else cur.title
                            val nextThumb = meta.thumb.ifBlank { cur.thumb }
                            if (nextTitle != cur.title || nextThumb != cur.thumb) {
                                linkkuDao.upsertLink(cur.copy(title = nextTitle, thumb = nextThumb))
                            }
                        }
                    }
                    is SseTagParser.LinkkuChatAction.EditLink -> {
                        when (val res = resolveLinkkuPublicTarget(act.target, linkkuDao.getAllLinks())) {
                            is TargetResolution.Found -> {
                                val existing = res.item
                                val nextUrl = act.url.ifBlank { existing.url }
                                val nextTitle = act.title.ifBlank { existing.title }
                                val nextNote = when (act.note) {
                                    "__CLEAR__" -> ""
                                    "" -> existing.note
                                    else -> act.note
                                }
                                val nextCat = when (act.category) {
                                    "__CLEAR__" -> ""
                                    "" -> existing.cat
                                    else -> {
                                        allCats.firstOrNull {
                                            it.name.equals(act.category, ignoreCase = true) ||
                                                it.id.equals(act.category, ignoreCase = true)
                                        }?.id ?: allCats.firstOrNull {
                                            it.name.contains(act.category, ignoreCase = true)
                                        }?.id ?: existing.cat
                                    }
                                }
                                val nextTagsJson = act.tags?.let { LinkkuHelpers.encodeTags(it) } ?: existing.tagsJson
                                val nextThumb = if (act.url.isNotBlank() && !act.url.equals(existing.url, ignoreCase = true)) {
                                    LinkkuHelpers.youtubeThumb(nextUrl)
                                } else existing.thumb
                                val updated = existing.copy(
                                    url = nextUrl,
                                    title = nextTitle,
                                    note = nextNote,
                                    cat = nextCat,
                                    tagsJson = nextTagsJson,
                                    thumb = nextThumb
                                )
                                linkkuDao.upsertLink(updated)
                                val display = updated.title.ifBlank { LinkkuHelpers.extractDomain(updated.url) }
                                savedLabels.add("Diperbarui \"$display\"")
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") {
                                    "[id=${it.id}] ${it.title.ifBlank { LinkkuHelpers.extractDomain(it.url) }} (${it.url})"
                                }
                                ambiguousHints.add("Bookmark LinkKu \"${act.target}\" ambigu: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.LinkkuChatAction.DeleteLink -> {
                        when (val res = resolveLinkkuPublicTarget(act.target, linkkuDao.getAllLinks())) {
                            is TargetResolution.Found -> {
                                val existing = res.item
                                linkkuDao.deleteLinkById(existing.id)
                                val display = existing.title.ifBlank { LinkkuHelpers.extractDomain(existing.url) }
                                savedLabels.add("Dihapus \"$display\"")
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") {
                                    "[id=${it.id}] ${it.title.ifBlank { LinkkuHelpers.extractDomain(it.url) }} (${it.url})"
                                }
                                ambiguousHints.add("Bookmark LinkKu \"${act.target}\" ambigu: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                }
            }
            if (savedLabels.isNotEmpty()) {
                didMutateModuleAction = true
                lastBanner = "LinkKu: ${savedLabels.first()}"
                executedSummaries.addAll(savedLabels.map { "LinkKu: $it" })
            }
        }

        if (parsed.cuciActions.isNotEmpty()) {
            val activeBook = CuciMoneyHelpers.activeBook(cuciState)
            val today = CuciMoneyHelpers.todayDateStr()
            val savedLabels = mutableListOf<String>()

            fun resolveBook(bookName: String): Pair<Long, List<CuciAccountEntity>> {
                val targetBook = if (bookName.isNotBlank()) {
                    cuciState.books.firstOrNull { it.name.equals(bookName, ignoreCase = true) }
                        ?: cuciState.books.firstOrNull { it.name.contains(bookName, ignoreCase = true) }
                        ?: activeBook
                } else {
                    activeBook
                }
                val targetBookId = targetBook?.id ?: cuciState.currentBookId
                return targetBookId to CuciMoneyHelpers.bookAccounts(cuciState, targetBookId)
            }

            fun resolveAccount(targetBookId: Long, targetBookAccs: List<CuciAccountEntity>, accountName: String): Long {
                val fallbackAccId = cuciState.lastAccByBook[targetBookId]
                    ?.takeIf { id -> targetBookAccs.any { it.id == id } }
                    ?: targetBookAccs.firstOrNull { !it.isSavings }?.id
                    ?: cuciState.accounts.firstOrNull { !it.isSavings }?.id
                    ?: 1L
                return if (accountName.isNotBlank()) {
                    targetBookAccs.firstOrNull { !it.isSavings && it.name.contains(accountName, ignoreCase = true) }?.id
                        ?: cuciState.accounts.firstOrNull { !it.isSavings && it.name.contains(accountName, ignoreCase = true) }?.id
                        ?: fallbackAccId
                } else {
                    fallbackAccId
                }
            }

            parsed.cuciActions.forEach { act ->
                when (act) {
                    is SseTagParser.CuciChatAction.AddTransaction -> {
                        val dir = if (act.direction == "in") "in" else "out"
                        val (targetBookId, targetBookAccs) = resolveBook(act.bookName)
                        val matchedAccId = resolveAccount(targetBookId, targetBookAccs, act.accountName)

                        val matchedCat = cuciState.categories.firstOrNull { c ->
                            act.categoryName.isNotBlank() &&
                                c.name.equals(act.categoryName, ignoreCase = true) &&
                                (c.type == "both" || (dir == "in" && c.type == "income") || (dir == "out" && c.type == "expense"))
                        } ?: cuciState.categories.firstOrNull { c ->
                            (dir == "in" && c.type == "income") || (dir == "out" && c.type == "expense")
                        } ?: cuciState.categories.firstOrNull()

                        val trxDate = act.date.ifBlank { today }
                        val trx = CuciTransactionEntity(
                            id = CuciMoneyHelpers.generateId(),
                            bookId = targetBookId,
                            title = act.title,
                            amount = act.amount,
                            direction = dir,
                            categoryId = matchedCat?.id ?: 1L,
                            accountId = matchedAccId,
                            date = trxDate,
                            memberId = cuciState.members.firstOrNull()?.id ?: "m1",
                            transferPair = null,
                            createdAt = System.currentTimeMillis()
                        )
                        cuciMoneyDao.upsertTransaction(trx)
                        cuciMoneyDao.adjustAccountBalance(matchedAccId, if (dir == "in") act.amount else -act.amount)
                        wishlistCallbacks.saveLastAccForBook(targetBookId, matchedAccId)
                        savedLabels.add("${act.title} (${CuciMoneyHelpers.formatRp(act.amount)})")
                        val accName = (targetBookAccs + cuciState.accounts).firstOrNull { it.id == matchedAccId }?.name.orEmpty()
                        val sign = if (dir == "in") "+" else "-"
                        receipts.add(
                            ChatActionReceiptItem(
                                kind = "cuci",
                                action = "add",
                                label = "${act.title} ($sign${CuciMoneyHelpers.formatRp(act.amount)})",
                                detail = listOfNotNull(accName.takeIf { it.isNotBlank() }, matchedCat?.name).joinToString(" · "),
                                targetId = trx.id.toString()
                            )
                        )
                    }
                    is SseTagParser.CuciChatAction.Transfer -> {
                        val (targetBookId, targetBookAccs) = resolveBook(act.bookName)
                        val nonSavingsAll = cuciState.accounts.filter { !it.isSavings }
                        val fromRes = resolveCuciTransferAccount(act.fromAccountName, targetBookAccs, nonSavingsAll)
                        val toRes = resolveCuciTransferAccount(act.toAccountName, targetBookAccs, nonSavingsAll)
                        when {
                            fromRes is TargetResolution.Ambiguous -> {
                                val opts = fromRes.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.name}" }
                                ambiguousHints.add("Akun asal \"${act.fromAccountName}\" ambigu: $opts")
                            }
                            toRes is TargetResolution.Ambiguous -> {
                                val opts = toRes.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.name}" }
                                ambiguousHints.add("Akun tujuan \"${act.toAccountName}\" ambigu: $opts")
                            }
                            fromRes is TargetResolution.Found && toRes is TargetResolution.Found -> {
                                val fromAcc = fromRes.item
                                val toAcc = toRes.item
                                if (fromAcc.id == toAcc.id) {
                                    ambiguousHints.add("Transfer ditolak: akun asal dan tujuan tidak boleh sama (${fromAcc.name}).")
                                } else if (act.amount > 0L) {
                                    val trxDate = act.date.ifBlank { today }
                                    val trfTitle = act.title.ifBlank { "Transfer ${fromAcc.name} → ${toAcc.name}" }
                                    val pair = CuciMoneyHelpers.buildTransferPair(
                                        bookId = targetBookId,
                                        amount = act.amount,
                                        title = trfTitle,
                                        fromAccountId = fromAcc.id,
                                        toAccountId = toAcc.id,
                                        date = trxDate,
                                        memberId = cuciState.members.firstOrNull()?.id ?: "m1"
                                    )
                                    cuciMoneyDao.executeTransferPair(pair.outTrx, pair.inTrx)
                                    wishlistCallbacks.saveLastAccForBook(targetBookId, fromAcc.id)
                                    savedLabels.add("Transfer ${fromAcc.name} → ${toAcc.name} (${CuciMoneyHelpers.formatRp(act.amount)})")
                                    receipts.add(
                                        ChatActionReceiptItem(
                                            kind = "cuci",
                                            action = "transfer",
                                            label = "Transfer ${fromAcc.name} → ${toAcc.name}",
                                            detail = CuciMoneyHelpers.formatRp(act.amount),
                                            targetId = pair.outTrx.transferPair?.toString().orEmpty()
                                        )
                                    )
                                }
                            }
                            else -> Unit
                        }
                    }
                    is SseTagParser.CuciChatAction.SaveWishlist -> {
                        val (targetBookId, targetBookAccs) = resolveBook(act.bookName)
                        val srcAccId = resolveAccount(targetBookId, targetBookAccs, act.accountName)
                        val allWishes = cuciMoneyDao.getAllWishlists()
                        var targetWish = allWishes.firstOrNull {
                            it.status != "Selesai" && it.title.equals(act.wishlistQuery, ignoreCase = true)
                        } ?: allWishes.firstOrNull {
                            it.status != "Selesai" && it.title.contains(act.wishlistQuery, ignoreCase = true)
                        }
                        if (targetWish == null) {
                            val newId = "wish_${CuciMoneyHelpers.generateId()}"
                            targetWish = CuciWishlistEntity(
                                id = newId,
                                title = act.wishlistQuery,
                                price = act.amount,
                                priority = "Nanti",
                                image = "bag",
                                status = "Belum"
                            )
                            cuciMoneyDao.upsertWishlist(targetWish)
                        }
                        val err = wishlistCallbacks.depositToWishlist(targetWish.id, srcAccId, act.amount, targetBookId)
                        if (err == null) {
                            wishlistCallbacks.saveLastAccForBook(targetBookId, srcAccId)
                            savedLabels.add("Tabungan ${targetWish.title} (+${CuciMoneyHelpers.formatRp(act.amount)})")
                        }
                    }
                    is SseTagParser.CuciChatAction.RealizeWishlist -> {
                        val (targetBookId, targetBookAccs) = resolveBook(act.bookName)
                        val dstAccId = resolveAccount(targetBookId, targetBookAccs, act.accountName)
                        val allWishes = cuciMoneyDao.getAllWishlists()
                        val wish = allWishes.firstOrNull {
                            it.status != "Selesai" && it.title.equals(act.wishlistQuery, ignoreCase = true)
                        } ?: allWishes.firstOrNull {
                            it.status != "Selesai" && it.title.contains(act.wishlistQuery, ignoreCase = true)
                        } ?: allWishes.firstOrNull {
                            it.title.contains(act.wishlistQuery, ignoreCase = true)
                        }
                        val nowTs = System.currentTimeMillis()
                        val wishTitle = wish?.title ?: act.wishlistQuery
                        val hadSaved = (wish?.saved ?: 0L) > 0L
                        if (wish != null) {
                            if (hadSaved) {
                                wishlistCallbacks.withdrawWishlist(wish.id, dstAccId, true, true, targetBookId)
                            } else {
                                val rAmt = if (act.paidAmount > 0L) act.paidAmount else wish.price
                                cuciMoneyDao.upsertWishlist(
                                    wish.copy(
                                        status = "Selesai",
                                        realizedAt = nowTs,
                                        realizedAmount = rAmt
                                    )
                                )
                                wishlistCallbacks.markMatchingIdekuWishlistDone(wish.title, wish.id)
                            }
                        } else {
                            wishlistCallbacks.markMatchingIdekuWishlistDone(act.wishlistQuery, "")
                        }
                        if (!hadSaved && act.paidAmount > 0L) {
                            val buyCat = cuciState.categories.firstOrNull {
                                it.name.equals("Belanja", ignoreCase = true)
                            } ?: cuciState.categories.firstOrNull { it.type == "expense" }
                            val trx = CuciTransactionEntity(
                                id = CuciMoneyHelpers.generateId(),
                                bookId = targetBookId,
                                title = "Beli Wishlist: $wishTitle",
                                amount = act.paidAmount,
                                direction = "out",
                                categoryId = buyCat?.id ?: 4L,
                                accountId = dstAccId,
                                date = today,
                                memberId = cuciState.members.firstOrNull()?.id ?: "m1",
                                transferPair = null,
                                createdAt = nowTs
                            )
                            cuciMoneyDao.upsertTransaction(trx)
                            cuciMoneyDao.adjustAccountBalance(dstAccId, -act.paidAmount)
                            wishlistCallbacks.saveLastAccForBook(targetBookId, dstAccId)
                        }
                        didRealizeWishlist = true
                        savedLabels.add("Wishlist Selesai: $wishTitle")
                    }
                    is SseTagParser.CuciChatAction.EditTransaction -> {
                        val allTrx = cuciMoneyDao.getAllTransactions()
                        when (
                            val res = resolveCuciTransactionTarget(
                                target = act.target,
                                allTrx = allTrx,
                                activeBookId = activeBook?.id ?: cuciState.currentBookId,
                                today = today
                            )
                        ) {
                            is TargetResolution.Found -> {
                                val targetTrx = res.item
                                if (targetTrx.savingsPot == null && targetTrx.transferPair == null) {
                                    val nextAmount = act.amount ?: targetTrx.amount
                                    val nextTitle = act.title.ifBlank { targetTrx.title }
                                    val nextDate = act.date.ifBlank { targetTrx.date }
                                    val dir = targetTrx.direction
                                    val nextCatId = if (act.categoryName.isNotBlank()) {
                                        cuciState.categories.firstOrNull { c ->
                                            c.name.equals(act.categoryName, ignoreCase = true) &&
                                                (c.type == "both" || (dir == "in" && c.type == "income") || (dir == "out" && c.type == "expense"))
                                        }?.id ?: targetTrx.categoryId
                                    } else targetTrx.categoryId
                                    val nextAccId = if (act.accountName.isNotBlank()) {
                                        val bookAccs = CuciMoneyHelpers.bookAccounts(cuciState, targetTrx.bookId)
                                        bookAccs.firstOrNull { !it.isSavings && it.name.contains(act.accountName, ignoreCase = true) }?.id
                                            ?: cuciState.accounts.firstOrNull { !it.isSavings && it.name.contains(act.accountName, ignoreCase = true) }?.id
                                            ?: targetTrx.accountId
                                    } else targetTrx.accountId

                                    val rev = if (targetTrx.direction == "in") -targetTrx.amount else targetTrx.amount
                                    cuciMoneyDao.adjustAccountBalance(targetTrx.accountId, rev)
                                    val updatedTrx = targetTrx.copy(
                                        title = nextTitle,
                                        amount = nextAmount,
                                        categoryId = nextCatId,
                                        accountId = nextAccId,
                                        date = nextDate
                                    )
                                    cuciMoneyDao.upsertTransaction(updatedTrx)
                                    cuciMoneyDao.adjustAccountBalance(nextAccId, if (dir == "in") nextAmount else -nextAmount)
                                    savedLabels.add("Diubah: $nextTitle (${CuciMoneyHelpers.formatRp(nextAmount)})")
                                }
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") {
                                    "[id=${it.id}] ${it.title} (${CuciMoneyHelpers.formatRp(it.amount)}, ${it.date})"
                                }
                                ambiguousHints.add("Transaksi \"${act.target}\" cocok ke beberapa entri: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.CuciChatAction.DeleteTransaction -> {
                        val allTrx = cuciMoneyDao.getAllTransactions()
                        when (
                            val res = resolveCuciTransactionTarget(
                                target = act.target,
                                allTrx = allTrx,
                                activeBookId = activeBook?.id ?: cuciState.currentBookId,
                                today = today
                            )
                        ) {
                            is TargetResolution.Found -> {
                                val targetTrx = res.item
                                if (targetTrx.savingsPot == null) {
                                    if (targetTrx.transferPair != null) {
                                        val pairs = cuciMoneyDao.getTransactionsByPair(targetTrx.transferPair)
                                        pairs.forEach { p ->
                                            val rev = if (p.direction == "in") -p.amount else p.amount
                                            cuciMoneyDao.adjustAccountBalance(p.accountId, rev)
                                        }
                                        cuciMoneyDao.deleteTransactionsByPair(targetTrx.transferPair)
                                    } else {
                                        val rev = if (targetTrx.direction == "in") -targetTrx.amount else targetTrx.amount
                                        cuciMoneyDao.adjustAccountBalance(targetTrx.accountId, rev)
                                        cuciMoneyDao.deleteTransactionById(targetTrx.id)
                                    }
                                    savedLabels.add("Dihapus: ${targetTrx.title}")
                                }
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") {
                                    "[id=${it.id}] ${it.title} (${CuciMoneyHelpers.formatRp(it.amount)}, ${it.date})"
                                }
                                ambiguousHints.add("Transaksi \"${act.target}\" cocok ke beberapa entri: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                }
            }
            if (savedLabels.isNotEmpty()) {
                didMutateModuleAction = true
                lastBanner = "CuciMoney+: ${savedLabels.first()}"
                executedSummaries.addAll(savedLabels.map { "CuciMoney+: $it" })
            }
        }

        if (parsed.idekuActions.isNotEmpty()) {
            val savedTitles = mutableListOf<String>()
            var nextId = System.currentTimeMillis()
            parsed.idekuActions.forEach { act ->
                when (act) {
                    is SseTagParser.IdekuChatAction.AddItem -> {
                        val id = nextId++
                        val entity = IdekuIdeaEntity(
                            id = id,
                            title = act.title,
                            notes = act.notes,
                            category = act.category.ifBlank { if (act.type == "Wishlist") "Belanja" else "Personal" },
                            jalur = if (act.type == "Wishlist") "" else act.jalur,
                            nextStep = "",
                            priority = act.priority,
                            status = "Belum",
                            type = act.type,
                            price = if (act.type == "Wishlist") act.price.coerceAtLeast(0L) else 0L,
                            image = "bag",
                            createdAt = id
                        )
                        idekuDao.upsert(entity)
                        if (entity.type == "Wishlist") {
                            wishlistCallbacks.syncIdekuWishlistToCuciMoney(entity)
                        }
                        savedTitles.add("Tersimpan \"${entity.title}\"")
                        receipts.add(
                            ChatActionReceiptItem(
                                kind = "ideku",
                                action = "add",
                                label = entity.title,
                                detail = "${entity.type} · ${entity.category}",
                                targetId = entity.id.toString(),
                                secondaryId = entity.type
                            )
                        )
                    }
                    is SseTagParser.IdekuChatAction.SetStatus -> {
                        when (val res = resolveIdekuTarget(act.target, idekuDao.getAll())) {
                            is TargetResolution.Found -> {
                                val updated = res.item.copy(status = act.status)
                                idekuDao.upsert(updated)
                                if (updated.type == "Wishlist") {
                                    wishlistCallbacks.syncIdekuWishlistToCuciMoney(updated)
                                }
                                savedTitles.add("${updated.title} -> ${updated.status}")
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.title} (${it.type})" }
                                ambiguousHints.add("Item IdeKu \"${act.target}\" ambigu: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.IdekuChatAction.EditItem -> {
                        when (val res = resolveIdekuTarget(act.target, idekuDao.getAll())) {
                            is TargetResolution.Found -> {
                                val existing = res.item
                                val updated = existing.copy(
                                    title = act.title.ifBlank { existing.title },
                                    category = act.category.ifBlank { existing.category },
                                    priority = act.priority.ifBlank { existing.priority },
                                    notes = act.notes.ifBlank { existing.notes },
                                    jalur = if (existing.type == "Wishlist") "" else act.jalur.ifBlank { existing.jalur },
                                    price = if (existing.type == "Wishlist") (act.price ?: existing.price).coerceAtLeast(0L) else 0L
                                )
                                idekuDao.upsert(updated)
                                if (updated.type == "Wishlist") {
                                    wishlistCallbacks.syncIdekuWishlistToCuciMoney(updated)
                                }
                                savedTitles.add("Diubah \"${updated.title}\"")
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.title} (${it.type})" }
                                ambiguousHints.add("Item IdeKu \"${act.target}\" ambigu: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.IdekuChatAction.ArchiveItem -> {
                        when (val res = resolveIdekuTarget(act.target, idekuDao.getAll())) {
                            is TargetResolution.Found -> {
                                val updated = res.item.copy(status = "Parkir")
                                idekuDao.upsert(updated)
                                if (updated.type == "Wishlist") {
                                    wishlistCallbacks.syncIdekuWishlistToCuciMoney(updated)
                                }
                                savedTitles.add("Diparkir \"${updated.title}\"")
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.title} (${it.type})" }
                                ambiguousHints.add("Item IdeKu \"${act.target}\" ambigu: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.IdekuChatAction.MergeItems -> {
                        val allItems = idekuDao.getAll()
                        val srcRes = resolveIdekuTarget(act.sourceTarget, allItems)
                        val dstRes = resolveIdekuTarget(act.destinationTarget, allItems)
                        if (srcRes is TargetResolution.Found && dstRes is TargetResolution.Found && srcRes.item.id != dstRes.item.id) {
                            val src = srcRes.item
                            val dst = dstRes.item
                            val mergedNotes = buildString {
                                append(dst.notes.trim())
                                if (src.notes.isNotBlank()) {
                                    if (isNotEmpty()) append("\n")
                                    append("[Digabung dari \"${src.title}\"]: ${src.notes.trim()}")
                                }
                            }
                            val mergedDst = dst.copy(
                                notes = mergedNotes,
                                jalur = dst.jalur.ifBlank { src.jalur },
                                nextStep = dst.nextStep.ifBlank { src.nextStep },
                                price = if (dst.type == "Wishlist" && dst.price == 0L) src.price else dst.price
                            )
                            idekuDao.upsert(mergedDst)
                            val archivedSrc = src.copy(
                                status = "Parkir",
                                notes = buildString {
                                    if (src.notes.isNotBlank()) {
                                        append(src.notes.trim())
                                        append("\n")
                                    }
                                    append("[Digabung ke \"${dst.title}\"]")
                                }
                            )
                            idekuDao.upsert(archivedSrc)
                            if (mergedDst.type == "Wishlist") wishlistCallbacks.syncIdekuWishlistToCuciMoney(mergedDst)
                            if (archivedSrc.type == "Wishlist") wishlistCallbacks.syncIdekuWishlistToCuciMoney(archivedSrc)
                            savedTitles.add("Digabung ke \"${mergedDst.title}\"")
                        }
                    }
                    is SseTagParser.IdekuChatAction.DeleteItem -> {
                        when (val res = resolveIdekuTarget(act.target, idekuDao.getAll())) {
                            is TargetResolution.Found -> {
                                idekuDao.deleteById(res.item.id)
                                savedTitles.add("Dihapus \"${res.item.title}\"")
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.title} (${it.type})" }
                                ambiguousHints.add("Item IdeKu \"${act.target}\" ambigu: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                }
            }
            if (savedTitles.isNotEmpty()) {
                didMutateModuleAction = true
                lastBanner = "IdeKu: ${savedTitles.first()}"
                executedSummaries.addAll(savedTitles.map { "IdeKu: $it" })
            }
        }

        if (parsed.dailyOsActions.isNotEmpty()) {
            val savedMsgs = mutableListOf<String>()
            var nextHabitSort = (dailyOsDao.getAllHabits().maxOfOrNull { it.sortOrder } ?: -1) + 1
            var nextTodoSort = (dailyOsDao.getAllTodos().maxOfOrNull { it.sortOrder } ?: -1) + 1
            val today = DailyOsHelpers.todayStr()
            var baseTs = System.currentTimeMillis()
            parsed.dailyOsActions.forEach { act ->
                when (act) {
                    is SseTagParser.DailyOsChatAction.AddHabit -> {
                        val entity = DailyOsHabitEntity(
                            id = "hab_${baseTs++}",
                            name = act.name,
                            category = act.category,
                            color = "#1A1917",
                            icon = act.icon,
                            activeDaysJson = "[]",
                            subTasksJson = "[]",
                            historyJson = "{}",
                            collapsed = false,
                            archived = false,
                            createdAt = today,
                            sortOrder = nextHabitSort++
                        )
                        dailyOsDao.upsertHabit(entity)
                        savedMsgs.add("Habit \"${act.name}\"")
                        receipts.add(
                            ChatActionReceiptItem(
                                kind = "dailyos",
                                action = "add_habit",
                                label = "Habit: ${act.name}",
                                detail = entity.category,
                                targetId = entity.id
                            )
                        )
                    }
                    is SseTagParser.DailyOsChatAction.AddTodo -> {
                        val entity = DailyOsTodoEntity(
                            id = "todo_${baseTs++}",
                            title = act.title,
                            priority = act.priority,
                            deadline = act.deadline,
                            done = false,
                            completedAt = null,
                            subtasksJson = "[]",
                            sortOrder = nextTodoSort++
                        )
                        dailyOsDao.upsertTodo(entity)
                        savedMsgs.add("To-Do \"${act.title}\"")
                        receipts.add(
                            ChatActionReceiptItem(
                                kind = "dailyos",
                                action = "add_todo",
                                label = act.title,
                                detail = listOf(act.priority, act.deadline).filter { it.isNotBlank() }.joinToString(" · "),
                                targetId = entity.id
                            )
                        )
                    }
                    is SseTagParser.DailyOsChatAction.CheckItem -> {
                        val q = act.query.trim()
                        val allHabits = dailyOsDao.getAllHabits()
                        val matchedHabit = allHabits.firstOrNull { !it.archived && it.id.equals(q, ignoreCase = true) }
                            ?: allHabits.firstOrNull { !it.archived && it.name.equals(q, ignoreCase = true) }
                            ?: allHabits.firstOrNull { !it.archived && it.name.contains(q, ignoreCase = true) }
                        if (matchedHabit != null) {
                            val subs = DailyOsHelpers.parseSubTasks(matchedHabit.subTasksJson)
                            val targetSub = if (act.item.isNotBlank()) DailyOsHelpers.findHabitSubTask(subs, act.item) else null
                            if (act.item.isBlank() || targetSub != null) {
                                val subId = targetSub?.id ?: subs.firstOrNull()?.id ?: "main"
                                val labelTxt = targetSub?.text ?: subs.firstOrNull()?.text ?: matchedHabit.name
                                val hist = DailyOsHelpers.parseHistory(matchedHabit.historyJson).toMutableMap()
                                val list = hist[today].orEmpty().toMutableList()
                                if (list.none { it.id == subId }) {
                                    list.add(DailyOsHistoryLog(id = subId, text = labelTxt, completedAt = Instant.now().toString()))
                                    hist[today] = list
                                    dailyOsDao.upsertHabit(matchedHabit.copy(historyJson = DailyOsHelpers.encodeHistory(hist)))
                                    val receiptLabel = if (targetSub != null) "${matchedHabit.name} › ${targetSub.text}" else matchedHabit.name
                                    savedMsgs.add(
                                        if (targetSub != null) "Checklist \"${matchedHabit.name}\" › \"${targetSub.text}\""
                                        else "Checklist \"${matchedHabit.name}\""
                                    )
                                    receipts.add(
                                        ChatActionReceiptItem(
                                            kind = "dailyos",
                                            action = "check",
                                            label = "Selesai: $receiptLabel",
                                            detail = "Habit · $today",
                                            targetId = matchedHabit.id,
                                            secondaryId = "$today|$subId"
                                        )
                                    )
                                }
                            }
                        } else {
                            val allTodos = dailyOsDao.getAllTodos()
                            if (act.item.isNotBlank()) {
                                val matchedTodo = allTodos.firstOrNull { it.id.equals(q, ignoreCase = true) }
                                    ?: allTodos.firstOrNull { it.title.equals(q, ignoreCase = true) }
                                    ?: allTodos.firstOrNull { it.title.contains(q, ignoreCase = true) }
                                if (matchedTodo != null) {
                                    val subs = DailyOsHelpers.parseTodoSubtasks(matchedTodo.subtasksJson)
                                    val targetSub = DailyOsHelpers.findTodoSubtask(subs, act.item)
                                    if (targetSub != null && !targetSub.done) {
                                        val updatedSubs = subs.map { if (it.id == targetSub.id) it.copy(done = true) else it }
                                        dailyOsDao.upsertTodo(matchedTodo.copy(subtasksJson = DailyOsHelpers.encodeTodoSubtasks(updatedSubs)))
                                        savedMsgs.add("Checklist \"${matchedTodo.title}\" › \"${targetSub.text}\"")
                                        receipts.add(
                                            ChatActionReceiptItem(
                                                kind = "dailyos",
                                                action = "check",
                                                label = "Selesai: ${matchedTodo.title} › ${targetSub.text}",
                                                detail = "Sub-task To-Do",
                                                targetId = matchedTodo.id,
                                                secondaryId = "todo_sub|${targetSub.id}"
                                            )
                                        )
                                    }
                                }
                            } else {
                                val matchedTodo = allTodos.firstOrNull { !it.done && it.id.equals(q, ignoreCase = true) }
                                    ?: allTodos.firstOrNull { !it.done && it.title.equals(q, ignoreCase = true) }
                                    ?: allTodos.firstOrNull { !it.done && it.title.contains(q, ignoreCase = true) }
                                if (matchedTodo != null) {
                                    dailyOsDao.upsertTodo(matchedTodo.copy(done = true, completedAt = Instant.now().toString()))
                                    savedMsgs.add("Selesai \"${matchedTodo.title}\"")
                                    receipts.add(
                                        ChatActionReceiptItem(
                                            kind = "dailyos",
                                            action = "check",
                                            label = "Selesai: ${matchedTodo.title}",
                                            detail = "To-Do",
                                            targetId = matchedTodo.id,
                                            secondaryId = "todo"
                                        )
                                    )
                                }
                            }
                        }
                    }
                    is SseTagParser.DailyOsChatAction.UncheckItem -> {
                        val q = act.query.trim()
                        val allHabits = dailyOsDao.getAllHabits()
                        val matchedHabit = allHabits.firstOrNull { !it.archived && it.id.equals(q, ignoreCase = true) }
                            ?: allHabits.firstOrNull { !it.archived && it.name.equals(q, ignoreCase = true) }
                            ?: allHabits.firstOrNull { !it.archived && it.name.contains(q, ignoreCase = true) }
                        if (matchedHabit != null) {
                            val hist = DailyOsHelpers.parseHistory(matchedHabit.historyJson).toMutableMap()
                            if (act.item.isNotBlank()) {
                                val subs = DailyOsHelpers.parseSubTasks(matchedHabit.subTasksJson)
                                val targetSub = DailyOsHelpers.findHabitSubTask(subs, act.item)
                                val todayLogs = hist[today].orEmpty()
                                if (targetSub != null && todayLogs.any { it.id == targetSub.id }) {
                                    val remaining = todayLogs.filter { it.id != targetSub.id }
                                    if (remaining.isEmpty()) hist.remove(today) else hist[today] = remaining
                                    dailyOsDao.upsertHabit(matchedHabit.copy(historyJson = DailyOsHelpers.encodeHistory(hist)))
                                    savedMsgs.add("Batal centang \"${matchedHabit.name}\" › \"${targetSub.text}\"")
                                }
                            } else if (!hist[today].isNullOrEmpty()) {
                                hist.remove(today)
                                dailyOsDao.upsertHabit(matchedHabit.copy(historyJson = DailyOsHelpers.encodeHistory(hist)))
                                savedMsgs.add("Batal centang \"${matchedHabit.name}\"")
                            }
                        } else {
                            val allTodos = dailyOsDao.getAllTodos()
                            if (act.item.isNotBlank()) {
                                val matchedTodo = allTodos.firstOrNull { it.id.equals(q, ignoreCase = true) }
                                    ?: allTodos.firstOrNull { it.title.equals(q, ignoreCase = true) }
                                    ?: allTodos.firstOrNull { it.title.contains(q, ignoreCase = true) }
                                if (matchedTodo != null) {
                                    val subs = DailyOsHelpers.parseTodoSubtasks(matchedTodo.subtasksJson)
                                    val targetSub = DailyOsHelpers.findTodoSubtask(subs, act.item)
                                    if (targetSub != null && targetSub.done) {
                                        val updatedSubs = subs.map { if (it.id == targetSub.id) it.copy(done = false) else it }
                                        dailyOsDao.upsertTodo(matchedTodo.copy(subtasksJson = DailyOsHelpers.encodeTodoSubtasks(updatedSubs)))
                                        savedMsgs.add("Batal centang \"${matchedTodo.title}\" › \"${targetSub.text}\"")
                                    }
                                }
                            } else {
                                val matchedTodo = allTodos.firstOrNull { it.done && it.id.equals(q, ignoreCase = true) }
                                    ?: allTodos.firstOrNull { it.done && it.title.equals(q, ignoreCase = true) }
                                    ?: allTodos.firstOrNull { it.done && it.title.contains(q, ignoreCase = true) }
                                if (matchedTodo != null) {
                                    dailyOsDao.upsertTodo(matchedTodo.copy(done = false, completedAt = null))
                                    savedMsgs.add("Dibuka lagi \"${matchedTodo.title}\"")
                                }
                            }
                        }
                    }
                    is SseTagParser.DailyOsChatAction.EditTodo -> {
                        when (val res = resolveDailyOsTodoTarget(act.target, dailyOsDao.getAllTodos())) {
                            is TargetResolution.Found -> {
                                val matchedTodo = res.item
                                val nextDl = when (act.deadline) {
                                    "__CLEAR__" -> ""
                                    "" -> matchedTodo.deadline
                                    else -> act.deadline
                                }
                                val updated = matchedTodo.copy(
                                    title = act.title.ifBlank { matchedTodo.title },
                                    priority = act.priority.ifBlank { matchedTodo.priority },
                                    deadline = nextDl
                                )
                                dailyOsDao.upsertTodo(updated)
                                savedMsgs.add("Diubah \"${updated.title}\"")
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.title}" }
                                ambiguousHints.add("To-Do \"${act.target}\" ambigu: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.DailyOsChatAction.DeleteTodo -> {
                        when (val res = resolveDailyOsTodoTarget(act.target, dailyOsDao.getAllTodos())) {
                            is TargetResolution.Found -> {
                                dailyOsDao.deleteTodoById(res.item.id)
                                savedMsgs.add("Dihapus \"${res.item.title}\"")
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.title}" }
                                ambiguousHints.add("To-Do \"${act.target}\" ambigu: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.DailyOsChatAction.EditHabit -> {
                        when (val res = resolveDailyOsHabitTarget(act.target, dailyOsDao.getAllHabits())) {
                            is TargetResolution.Found -> {
                                val existing = res.item
                                val nextName = act.name.ifBlank { existing.name }
                                val nextCategory = act.category.ifBlank { existing.category }
                                val nextIcon = if (act.icon.isNotBlank()) {
                                    DailyOsHelpers.HABIT_ICONS.firstOrNull {
                                        it.key.equals(act.icon, ignoreCase = true) ||
                                            it.label.equals(act.icon, ignoreCase = true)
                                    }?.key ?: existing.icon
                                } else existing.icon
                                val nextActiveDaysJson = act.activeDays?.let {
                                    DailyOsHelpers.encodeActiveDays(it)
                                } ?: existing.activeDaysJson
                                val updated = existing.copy(
                                    name = nextName,
                                    category = nextCategory,
                                    icon = nextIcon,
                                    activeDaysJson = nextActiveDaysJson
                                )
                                dailyOsDao.upsertHabit(updated)
                                savedMsgs.add("Habit diperbarui \"${updated.name}\"")
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.name}" }
                                ambiguousHints.add("Habit \"${act.target}\" ambigu: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.DailyOsChatAction.ArchiveHabit -> {
                        val q = act.target.trim()
                        val allHabits = dailyOsDao.getAllHabits()
                        val matchedHabit = allHabits.firstOrNull { it.id.equals(q, ignoreCase = true) }
                            ?: allHabits.firstOrNull { !it.archived && it.name.equals(q, ignoreCase = true) }
                            ?: allHabits.firstOrNull { !it.archived && it.name.contains(q, ignoreCase = true) }
                            ?: allHabits.firstOrNull { it.name.contains(q, ignoreCase = true) }
                        if (matchedHabit != null) {
                            if (act.deletePermanently) {
                                dailyOsDao.deleteHabitById(matchedHabit.id)
                                savedMsgs.add("Habit dihapus \"${matchedHabit.name}\"")
                            } else {
                                dailyOsDao.upsertHabit(matchedHabit.copy(archived = true))
                                savedMsgs.add("Habit diarsipkan \"${matchedHabit.name}\"")
                            }
                        }
                    }
                }
            }
            if (savedMsgs.isNotEmpty()) {
                didMutateModuleAction = true
                lastBanner = "Daily OS: ${savedMsgs.first()}"
                executedSummaries.addAll(savedMsgs.map { "Daily OS: $it" })
            }
        }

        if (parsed.kontenActions.isNotEmpty() && kontenKuDao != null) {
            val kontenBanner = dispatchKontenActions(
                actions = parsed.kontenActions,
                kontenKuDao = kontenKuDao,
                executedSummaries = executedSummaries,
                ambiguousHints = ambiguousHints,
                receipts = receipts
            )
            if (kontenBanner != null) {
                didMutateModuleAction = true
                lastBanner = kontenBanner
            }
        }

        var didLaunchExternalIntent = false
        if (parsed.deviceActions.isNotEmpty()) {
            val zone = ZoneId.systemDefault()
            val deviceLabels = mutableListOf<String>()
            val stageMusicLabels = mutableListOf<String>()
            var stageCostumeBanner: String? = null
            fun emitExternal(ev: DeviceActionEvent) {
                didLaunchExternalIntent = true
                if (deferExternalLaunches) {
                    deferredExternalEvents.add(ev)
                } else {
                    onDeviceEvent(ev)
                }
            }
            fun emitInlineDevice(ev: DeviceActionEvent) {
                if (deferExternalLaunches) {
                    deferredExternalEvents.add(ev)
                } else {
                    onDeviceEvent(ev)
                }
            }
            parsed.deviceActions.forEach { act ->
                when (act) {
                    is SseTagParser.DeviceChatAction.OpenUrl -> {
                        emitExternal(DeviceActionEvent.OpenUrl(act.url))
                        deviceLabels.add("Buka URL")
                    }
                    is SseTagParser.DeviceChatAction.ShareText -> {
                        emitExternal(DeviceActionEvent.ShareText(act.text))
                        deviceLabels.add("Bagikan teks")
                    }
                    is SseTagParser.DeviceChatAction.SetAlarm -> {
                        emitExternal(DeviceActionEvent.SetAlarm(act.hour, act.minute, act.label))
                        deviceLabels.add(String.format(Locale.US, "Alarm %02d:%02d", act.hour, act.minute))
                    }
                    is SseTagParser.DeviceChatAction.SetTimer -> {
                        emitExternal(DeviceActionEvent.SetTimer(act.seconds, act.label))
                        val mins = act.seconds / 60
                        val lbl = if (mins > 0 && act.seconds % 60 == 0) "${mins}m" else "${act.seconds}d"
                        deviceLabels.add("Timer $lbl")
                    }
                    is SseTagParser.DeviceChatAction.SetReminder -> {
                        val parsedDate = runCatching { LocalDate.parse(act.dateStr) }
                            .getOrDefault(LocalDate.now(zone))
                        var targetLdt = LocalDateTime.of(parsedDate, LocalTime.of(act.hour, act.minute))
                        val nowLdt = LocalDateTime.now(zone)
                        if (!targetLdt.isAfter(nowLdt)) {
                            targetLdt = targetLdt.plusDays(1)
                        }
                        val triggerMs = targetLdt.atZone(zone).toInstant().toEpochMilli()
                        val insertedId = remReminderDao.insert(
                            RemReminderEntity(
                                title = act.message,
                                triggerAtMs = triggerMs
                            )
                        )
                        DailyOsNotificationHelper.scheduleOneTimeReminder(
                            context = appContext,
                            reminderId = insertedId,
                            triggerAtMs = triggerMs,
                            title = "Rem • Pengingat",
                            body = act.message
                        )
                        val timeFmt = String.format(Locale.US, "%02d:%02d", targetLdt.hour, targetLdt.minute)
                        deviceLabels.add("Pengingat $timeFmt")
                    }
                    is SseTagParser.DeviceChatAction.CancelReminder -> {
                        val nowMs = System.currentTimeMillis()
                        val active = remReminderDao.getActive(nowMs)
                        val q = act.target.trim()
                        val hit = q.toLongOrNull()?.let { id -> active.firstOrNull { it.id == id } }
                            ?: active.firstOrNull { it.title.equals(q, ignoreCase = true) }
                            ?: active.firstOrNull { it.title.contains(q, ignoreCase = true) }
                        if (hit != null) {
                            DailyOsNotificationHelper.cancelOneTimeReminder(appContext, hit.id)
                            remReminderDao.deleteById(hit.id)
                            deviceLabels.add("Pengingat dibatalkan")
                        }
                    }
                    is SseTagParser.DeviceChatAction.AddCalendarEvent -> {
                        val parsedDate = runCatching { LocalDate.parse(act.dateStr) }
                            .getOrDefault(LocalDate.now(zone))
                        val startLdt = LocalDateTime.of(parsedDate, LocalTime.of(act.startHour, act.startMinute))
                        val endLdt = if (act.endHour != null && act.endMinute != null) {
                            LocalDateTime.of(parsedDate, LocalTime.of(act.endHour, act.endMinute))
                        } else {
                            startLdt.plusHours(1)
                        }
                        val startMs = startLdt.atZone(zone).toInstant().toEpochMilli()
                        val endMs = endLdt.atZone(zone).toInstant().toEpochMilli().coerceAtLeast(startMs + 1_800_000L)
                        emitExternal(
                            DeviceActionEvent.AddCalendarEvent(
                                title = act.title,
                                startMs = startMs,
                                endMs = endMs,
                                location = act.location,
                                description = act.description
                            )
                        )
                        deviceLabels.add("Kalender: ${act.title}")
                    }
                    is SseTagParser.DeviceChatAction.OpenApp -> {
                        when (val res = AndroidDeviceBridge.resolveInstalledApp(appContext, act.appQuery)) {
                            is TargetResolution.Found -> {
                                emitExternal(DeviceActionEvent.OpenAppPackage(res.item.packageName, res.item.label))
                                deviceLabels.add("Buka ${res.item.label}")
                            }
                            is TargetResolution.Ambiguous -> {
                                val opts = res.candidates.take(5).joinToString("; ") { it.label }
                                ambiguousHints.add("Aplikasi \"${act.appQuery}\" cocok ke beberapa aplikasi: $opts")
                            }
                            TargetResolution.NotFound -> Unit
                        }
                    }
                    is SseTagParser.DeviceChatAction.OpenSettings -> {
                        emitExternal(DeviceActionEvent.OpenSystemSettings(act.target))
                        deviceLabels.add("Buka Setelan (${act.target})")
                    }
                    is SseTagParser.DeviceChatAction.PlayAmbient -> {
                        emitInlineDevice(DeviceActionEvent.PlayAmbient(act.query, act.durationMinutes))
                        val durLabel = act.durationMinutes?.let {
                            if (it > 0) " • ${com.ecosystemku.assistant.data.audio.AmbientPlaybackHelper.formatDurationId(it)}" else " • tanpa batas"
                        }.orEmpty()
                        val targetLabel = act.query.ifBlank { "aktif" }
                        deviceLabels.add("Suara alam ($targetLabel$durLabel)")
                    }
                    SseTagParser.DeviceChatAction.StopAmbient -> {
                        emitInlineDevice(DeviceActionEvent.StopAmbient)
                        deviceLabels.add("Matikan suara alam")
                    }
                    is SseTagParser.DeviceChatAction.SetStageCostume -> {
                        emitInlineDevice(DeviceActionEvent.SetStageCostume(act.query))
                        val pretty = act.query.trim().replaceFirstChar { it.uppercase() }
                        stageCostumeBanner = "Kostum · $pretty"
                        stageMusicLabels.add("Kostum · $pretty")
                    }
                    is SseTagParser.DeviceChatAction.SetStageParticle -> {
                        emitInlineDevice(DeviceActionEvent.SetStageParticle(act.effectQuery, act.densityQuery))
                        val desc = listOfNotNull(
                            act.effectQuery.takeIf { it.isNotBlank() },
                            act.densityQuery?.takeIf { it.isNotBlank() }
                        ).joinToString(" • ").ifBlank { "aktif" }
                        stageMusicLabels.add("Partikel panggung: $desc")
                    }
                    is SseTagParser.DeviceChatAction.SetStageHidden -> {
                        emitInlineDevice(DeviceActionEvent.SetStageHidden(act.hidden))
                        stageMusicLabels.add(if (act.hidden) "Sembunyikan panggung" else "Tampilkan panggung")
                    }
                    is SseTagParser.DeviceChatAction.PlayMusic -> {
                        emitExternal(DeviceActionEvent.PlayLocalMusic(act.query))
                        stageMusicLabels.add("Putar musik: ${act.query.ifBlank { "acak" }}")
                    }
                    is SseTagParser.DeviceChatAction.ControlMedia -> {
                        emitInlineDevice(DeviceActionEvent.ControlMedia(act.command))
                        val label = when (act.command) {
                            "stop" -> "Hentikan pemutaran"
                            "pause" -> "Jeda pemutaran"
                            "resume" -> "Lanjutkan pemutaran"
                            "next" -> "Berikutnya"
                            "previous" -> "Sebelumnya"
                            else -> "Kontrol pemutaran"
                        }
                        stageMusicLabels.add(label)
                    }
                    SseTagParser.DeviceChatAction.EndCall -> {
                        emitInlineDevice(DeviceActionEvent.EndCall)
                        deviceLabels.add("Tutup telepon")
                    }
                }
            }
            if (deviceLabels.isNotEmpty() || stageMusicLabels.isNotEmpty()) {
                didMutateModuleAction = true
                lastBanner = stageCostumeBanner
                    ?: stageMusicLabels.firstOrNull()
                    ?: "Perangkat: ${deviceLabels.first()}"
                executedSummaries.addAll(stageMusicLabels)
                executedSummaries.addAll(deviceLabels.map { "Perangkat: $it" })
            }
        }

        if (parsed.skillActions.isNotEmpty() && skillRegistry != null) {
            val savedLabels = mutableListOf<String>()
            var lastSavedSkillId: String? = null
            parsed.skillActions.forEach { act ->
                when (act) {
                    is SseTagParser.SkillChatAction.SaveSkill -> {
                        val saved = skillRegistry.saveInternalSkill(
                            requestedSlug = act.slug.ifBlank { null },
                            title = act.title,
                            description = act.description,
                            triggers = act.triggers,
                            modules = act.modules,
                            body = act.instructions,
                            negativeTriggers = act.negativeTriggers
                        )
                        lastSavedSkillId = saved.id
                        if (act.refContent.isNotBlank()) {
                            val fname = act.refFilename.ifBlank { "referensi.md" }
                            val (_, chunksCount) = skillRegistry.appendOrReplaceReference(
                                skillId = saved.id,
                                fileName = fname,
                                sectionTitle = act.refTitle.ifBlank { null },
                                content = act.refContent,
                                append = false
                            )
                            savedLabels.add("Skill '${saved.title}' + $fname ($chunksCount bagian)")
                        } else {
                            savedLabels.add("Skill '${saved.title}' disimpan")
                        }
                    }
                    is SseTagParser.SkillChatAction.SaveReference -> {
                        val (targetSkill, chunksCount) = skillRegistry.appendOrReplaceReference(
                            skillId = act.slug,
                            fileName = act.refFilename.ifBlank { "referensi.md" },
                            sectionTitle = act.refTitle.ifBlank { null },
                            content = act.refContent,
                            append = act.append
                        )
                        lastSavedSkillId = targetSkill.id
                        savedLabels.add("Referensi '${targetSkill.title}' diperbarui ($chunksCount bagian)")
                    }
                }
            }
            if (savedLabels.isNotEmpty()) {
                didMutateModuleAction = true
                lastBanner = savedLabels.first()
                executedSummaries.addAll(savedLabels)
                if (sessionId > 0L && chatDao != null) {
                    val sess = chatDao.getSessionById(sessionId)
                    if (sess != null) {
                        val curSkills = SkillJsonListCodec.decode(sess.activeSkillIdsJson)
                        if (RemSkillSelector.SKILL_ARCHITECT in curSkills) {
                            val nextSkills = listOfNotNull(lastSavedSkillId)
                            chatDao.updateActiveSkills(sessionId, SkillJsonListCodec.encode(nextSkills))
                        }
                    }
                }
            }
        }

        return ActionDispatchResult(
            didMutateModuleAction = didMutateModuleAction,
            didRealizeWishlist = didRealizeWishlist,
            didMutateMemory = didMutateMemory,
            didLaunchExternalIntent = didLaunchExternalIntent,
            bannerMessage = lastBanner,
            executedSummaries = executedSummaries,
            ambiguousHints = ambiguousHints,
            externalLaunchEvents = deferredExternalEvents,
            receipts = receipts
        )
    }

    suspend fun undoActionReceipt(receipt: ChatActionReceiptItem): Result<String> {
        if (receipt.undone) {
            return Result.failure(IllegalStateException("Aksi ini sudah dibatalkan"))
        }
        val targetId = receipt.targetId.trim()
        if (targetId.isEmpty()) {
            return Result.failure(IllegalStateException("Aksi ini tidak dapat dibatalkan otomatis"))
        }
        return when (receipt.kind.lowercase() to receipt.action.lowercase()) {
            "cuci" to "add" -> {
                val id = targetId.toLongOrNull() ?: return Result.failure(IllegalStateException("ID transaksi tidak valid"))
                val trx = cuciMoneyDao.getTransactionById(id)
                    ?: return Result.failure(IllegalStateException("Transaksi sudah tidak ditemukan"))
                if (trx.savingsPot != null || trx.transferPair != null) {
                    return Result.failure(IllegalStateException("Transaksi khusus ini tidak dapat dibatalkan dari chat"))
                }
                cuciMoneyDao.deleteTransactionById(id)
                cuciMoneyDao.adjustAccountBalance(
                    trx.accountId,
                    if (trx.direction == "in") -trx.amount else trx.amount
                )
                Result.success(receipt.label)
            }
            "cuci" to "transfer" -> {
                val pairId = targetId.toLongOrNull() ?: return Result.failure(IllegalStateException("ID transfer tidak valid"))
                val pairTrxs = cuciMoneyDao.getTransactionsByPair(pairId)
                if (pairTrxs.isEmpty()) {
                    return Result.failure(IllegalStateException("Data transfer sudah tidak ditemukan"))
                }
                pairTrxs.forEach { trx ->
                    cuciMoneyDao.adjustAccountBalance(
                        trx.accountId,
                        if (trx.direction == "in") -trx.amount else trx.amount
                    )
                }
                cuciMoneyDao.deleteTransactionsByPair(pairId)
                Result.success(receipt.label)
            }
            "dailyos" to "add_todo" -> {
                dailyOsDao.deleteTodoById(targetId)
                Result.success(receipt.label)
            }
            "dailyos" to "add_habit" -> {
                dailyOsDao.deleteHabitById(targetId)
                Result.success(receipt.label)
            }
            "dailyos" to "check" -> {
                val sec = receipt.secondaryId
                when {
                    sec.startsWith("todo_sub|") -> {
                        val subId = sec.removePrefix("todo_sub|")
                        val todo = dailyOsDao.getTodoById(targetId)
                            ?: return Result.failure(IllegalStateException("To-do sudah tidak ditemukan"))
                        val updatedSubs = DailyOsHelpers.parseTodoSubtasks(todo.subtasksJson)
                            .map { if (it.id == subId) it.copy(done = false) else it }
                        dailyOsDao.upsertTodo(todo.copy(subtasksJson = DailyOsHelpers.encodeTodoSubtasks(updatedSubs)))
                        Result.success(receipt.label)
                    }
                    sec == "todo" -> {
                        val todo = dailyOsDao.getTodoById(targetId)
                            ?: return Result.failure(IllegalStateException("To-do sudah tidak ditemukan"))
                        dailyOsDao.upsertTodo(todo.copy(done = false, completedAt = null))
                        Result.success(receipt.label)
                    }
                    sec.contains("|") -> {
                        val dateKey = sec.substringBefore("|")
                        val subId = sec.substringAfter("|")
                        val habit = dailyOsDao.getHabitById(targetId)
                            ?: return Result.failure(IllegalStateException("Habit sudah tidak ditemukan"))
                        val hist = DailyOsHelpers.parseHistory(habit.historyJson).toMutableMap()
                        val updatedLogs = hist[dateKey].orEmpty().filterNot { it.id == subId }
                        hist[dateKey] = updatedLogs
                        dailyOsDao.upsertHabit(habit.copy(historyJson = DailyOsHelpers.encodeHistory(hist)))
                        Result.success(receipt.label)
                    }
                    else -> Result.failure(IllegalStateException("Metadata centang tidak lengkap"))
                }
            }
            "kronik" to "add" -> {
                kronikDao.deleteByIds(listOf(targetId))
                Result.success(receipt.label)
            }
            "ideku" to "add" -> {
                val id = targetId.toLongOrNull() ?: return Result.failure(IllegalStateException("ID item IdeKu tidak valid"))
                idekuDao.deleteById(id)
                val suffix = if (receipt.secondaryId == "Wishlist") " (salinan wishlist di CuciMoney+ tidak dihapus otomatis)" else ""
                Result.success("${receipt.label}$suffix")
            }
            "linkku" to "add" -> {
                linkkuDao.deleteLinkById(targetId)
                Result.success(receipt.label)
            }
            "konten" to "add_draft" -> {
                val dao = kontenKuDao ?: return Result.failure(IllegalStateException("Modul KontenKu tidak tersedia"))
                val id = targetId.toLongOrNull() ?: return Result.failure(IllegalStateException("ID draf KontenKu tidak valid"))
                dao.deleteItemById(id)
                Result.success(receipt.label)
            }
            else -> Result.failure(IllegalStateException("Aksi ini belum mendukung pembatalan otomatis"))
        }
    }

    fun resolveCuciTransactionTarget(
        target: String,
        allTrx: List<CuciTransactionEntity>,
        activeBookId: Long,
        today: String
    ): TargetResolution<CuciTransactionEntity> {
        val clean = target.trim()
        if (clean.isEmpty()) return TargetResolution.NotFound
        clean.toLongOrNull()?.let { exactId ->
            val hit = allTrx.firstOrNull { it.id == exactId }
            return if (hit != null) TargetResolution.Found(hit) else TargetResolution.NotFound
        }
        val editable = allTrx.filter { it.savingsPot == null }
        val q = clean.lowercase()
        val tiers = listOf(
            editable.filter { it.bookId == activeBookId && it.date == today && it.title.equals(q, ignoreCase = true) },
            editable.filter { it.bookId == activeBookId && it.date == today && it.title.lowercase().contains(q) },
            editable.filter { it.bookId == activeBookId && it.title.equals(q, ignoreCase = true) },
            editable.filter { it.bookId == activeBookId && it.title.lowercase().contains(q) },
            editable.filter { it.title.equals(q, ignoreCase = true) },
            editable.filter { it.title.lowercase().contains(q) }
        )
        for (tier in tiers) {
            if (tier.size == 1) return TargetResolution.Found(tier.first())
            if (tier.size > 1) return TargetResolution.Ambiguous(tier)
        }
        return TargetResolution.NotFound
    }

    fun resolveKronikTarget(target: String, entries: List<KronikEntryEntity>): TargetResolution<KronikEntryEntity> {
        val clean = target.trim()
        if (clean.isEmpty()) return TargetResolution.NotFound
        entries.firstOrNull { it.id.equals(clean, ignoreCase = true) }?.let { return TargetResolution.Found(it) }
        val q = clean.lowercase()
        val pools = listOf(entries.filter { !it.isArchived }, entries)
        for (pool in pools) {
            if (pool.isEmpty()) continue
            val tiers = listOf(
                pool.filter { it.title.equals(clean, ignoreCase = true) },
                pool.filter { it.date == clean },
                pool.filter { it.title.lowercase().contains(q) },
                pool.filter { it.content.lowercase().contains(q) }
            )
            for (tier in tiers) {
                if (tier.size == 1) return TargetResolution.Found(tier.first())
                if (tier.size > 1) return TargetResolution.Ambiguous(tier)
            }
        }
        return TargetResolution.NotFound
    }

    fun resolveIdekuTarget(target: String, items: List<IdekuIdeaEntity>): TargetResolution<IdekuIdeaEntity> {
        val clean = target.trim()
        if (clean.isEmpty()) return TargetResolution.NotFound
        clean.toLongOrNull()?.let { exactId ->
            val hit = items.firstOrNull { it.id == exactId }
            return if (hit != null) TargetResolution.Found(hit) else TargetResolution.NotFound
        }
        val q = clean.lowercase()
        val exact = items.filter { it.title.equals(q, ignoreCase = true) }
        if (exact.size == 1) return TargetResolution.Found(exact.first())
        if (exact.size > 1) return TargetResolution.Ambiguous(exact)
        val partial = items.filter { it.title.lowercase().contains(q) }
        return when {
            partial.size == 1 -> TargetResolution.Found(partial.first())
            partial.size > 1 -> TargetResolution.Ambiguous(partial)
            else -> TargetResolution.NotFound
        }
    }

    fun resolveDailyOsTodoTarget(target: String, todos: List<DailyOsTodoEntity>): TargetResolution<DailyOsTodoEntity> {
        val clean = target.trim()
        if (clean.isEmpty()) return TargetResolution.NotFound
        todos.firstOrNull { it.id.equals(clean, ignoreCase = true) }?.let { return TargetResolution.Found(it) }
        val q = clean.lowercase()
        val exact = todos.filter { it.title.equals(q, ignoreCase = true) }
        if (exact.size == 1) return TargetResolution.Found(exact.first())
        if (exact.size > 1) return TargetResolution.Ambiguous(exact)
        val partial = todos.filter { it.title.lowercase().contains(q) }
        return when {
            partial.size == 1 -> TargetResolution.Found(partial.first())
            partial.size > 1 -> TargetResolution.Ambiguous(partial)
            else -> TargetResolution.NotFound
        }
    }

    companion object {
        private fun <T> resolveByTiers(tiers: List<List<T>>): TargetResolution<T> {
            for (tier in tiers) {
                if (tier.size == 1) return TargetResolution.Found(tier.first())
                if (tier.size > 1) return TargetResolution.Ambiguous(tier)
            }
            return TargetResolution.NotFound
        }

        fun resolveMemoryTargetForDeprecation(
            query: String,
            activeMemories: List<UserMemoryEntity>,
            exactKeyOnly: Boolean = false
        ): TargetResolution<UserMemoryEntity> {
            val raw = query.trim().lowercase()
            if (raw.isEmpty()) return TargetResolution.NotFound
            val normKey = raw.replace(Regex("[^a-z0-9_]+"), "_").trim('_')
            val exactMatches = if (normKey.isNotEmpty()) {
                activeMemories.filter { it.factKey.equals(normKey, ignoreCase = true) }
            } else {
                emptyList()
            }
            if (exactMatches.isNotEmpty() || exactKeyOnly) {
                return resolveByTiers(listOf(exactMatches))
            }
            if (raw.length < 3) return TargetResolution.NotFound
            val valuePattern = raw.split(Regex("""\s+"""))
                .filter { it.isNotEmpty() }
                .joinToString("""\s+""") { Regex.escape(it) }
            val keyPattern = normKey.split('_')
                .filter { it.isNotEmpty() }
                .joinToString("""\s+""") { Regex.escape(it) }
            val valueRegex = if (valuePattern.isNotEmpty()) {
                Regex("""(?:^|[^a-z0-9])$valuePattern(?:$|[^a-z0-9])""")
            } else {
                null
            }
            val keyRegex = if (normKey.length >= 3 && keyPattern.isNotEmpty()) {
                Regex("""(?:^|[^a-z0-9])$keyPattern(?:$|[^a-z0-9])""")
            } else {
                null
            }
            return resolveByTiers(
                listOf(
                    activeMemories.filter { m ->
                        val spacedKey = m.factKey.lowercase().replace('_', ' ')
                        keyRegex != null && keyRegex.containsMatchIn(spacedKey)
                    },
                    activeMemories.filter { m ->
                        valueRegex != null && valueRegex.containsMatchIn(m.factValue.lowercase())
                    }
                )
            )
        }

        fun resolveCuciTransferAccount(
            accountName: String,
            bookAccounts: List<CuciAccountEntity>,
            allAccounts: List<CuciAccountEntity>
        ): TargetResolution<CuciAccountEntity> {
            val clean = accountName.trim()
            if (clean.isEmpty()) return TargetResolution.NotFound
            val bookNonSav = bookAccounts.filter { !it.isSavings }
            val allNonSav = allAccounts.filter { !it.isSavings }
            return resolveByTiers(
                listOf(
                    bookNonSav.filter { it.name.equals(clean, ignoreCase = true) },
                    allNonSav.filter { it.name.equals(clean, ignoreCase = true) },
                    bookNonSav.filter { it.name.contains(clean, ignoreCase = true) },
                    allNonSav.filter { it.name.contains(clean, ignoreCase = true) }
                )
            )
        }

        fun resolveLinkkuPublicTarget(
            target: String,
            links: List<LinkkuLinkEntity>
        ): TargetResolution<LinkkuLinkEntity> {
            val clean = target.trim()
            if (clean.isEmpty()) return TargetResolution.NotFound
            val publicLinks = links.filter { !it.isPrivate }
            publicLinks.firstOrNull { it.id.equals(clean, ignoreCase = true) }?.let {
                return TargetResolution.Found(it)
            }
            val q = clean.lowercase()
            val qUrl = q.trimEnd('/')
            return resolveByTiers(
                listOf(
                    publicLinks.filter { it.url.lowercase().trimEnd('/') == qUrl },
                    publicLinks.filter { it.title.equals(clean, ignoreCase = true) },
                    publicLinks.filter { it.title.lowercase().contains(q) || it.url.lowercase().contains(q) }
                )
            )
        }

        fun resolveDailyOsHabitTarget(
            target: String,
            habits: List<DailyOsHabitEntity>
        ): TargetResolution<DailyOsHabitEntity> {
            val clean = target.trim()
            if (clean.isEmpty()) return TargetResolution.NotFound
            habits.firstOrNull { it.id.equals(clean, ignoreCase = true) }?.let {
                return TargetResolution.Found(it)
            }
            val q = clean.lowercase()
            val pools = listOf(habits.filter { !it.archived }, habits)
            for (pool in pools) {
                if (pool.isEmpty()) continue
                val res = resolveByTiers(
                    listOf(
                        pool.filter { it.name.equals(clean, ignoreCase = true) },
                        pool.filter { it.name.lowercase().contains(q) }
                    )
                )
                if (res !is TargetResolution.NotFound) return res
            }
            return TargetResolution.NotFound
        }

        fun resolveKontenTarget(
            target: String,
            items: List<ContentItemEntity>
        ): TargetResolution<ContentItemEntity> {
            val clean = target.trim()
            if (clean.isEmpty()) return TargetResolution.NotFound
            clean.toLongOrNull()?.let { exactId ->
                val hit = items.firstOrNull { it.id == exactId }
                return if (hit != null) TargetResolution.Found(hit) else TargetResolution.NotFound
            }
            val q = clean.lowercase()
            return resolveByTiers(
                listOf(
                    items.filter { it.title.equals(clean, ignoreCase = true) },
                    items.filter { it.title.lowercase().contains(q) },
                    items.filter { it.hook.lowercase().contains(q) }
                )
            )
        }

        suspend fun dispatchKontenActions(
            actions: List<SseTagParser.KontenChatAction>,
            kontenKuDao: KontenKuDao,
            executedSummaries: MutableList<String>,
            ambiguousHints: MutableList<String>,
            receipts: MutableList<ChatActionReceiptItem> = mutableListOf()
        ): String? {
            if (actions.isEmpty()) return null
            val savedLabels = mutableListOf<String>()

            suspend fun updateResolvedItem(
                target: String,
                mutate: (ContentItemEntity) -> Pair<ContentItemEntity, String>
            ) {
                when (val res = resolveKontenTarget(target, kontenKuDao.getAllItemsOnce())) {
                    is TargetResolution.Found -> {
                        val (updated, label) = mutate(res.item)
                        kontenKuDao.updateItem(updated)
                        savedLabels.add(label)
                    }
                    is TargetResolution.Ambiguous -> {
                        val opts = res.candidates.take(4).joinToString("; ") { "[id=${it.id}] ${it.title} (${it.platform})" }
                        ambiguousHints.add("Draf KontenKu \"$target\" ambigu: $opts")
                    }
                    TargetResolution.NotFound -> Unit
                }
            }

            actions.forEach { act ->
                when (act) {
                    is SseTagParser.KontenChatAction.AddDraft -> {
                        val now = System.currentTimeMillis()
                        val entity = ContentItemEntity(
                            title = act.title,
                            platform = act.platform.ifBlank { "TikTok" },
                            format = act.format.ifBlank { "Video" },
                            status = ContentStage.IDEA.key,
                            pillar = act.pillar,
                            funnel = ContentFunnel.fromKey(act.funnel).key,
                            hook = act.hook,
                            body = act.body,
                            cta = act.cta,
                            scheduledDate = act.scheduledDate,
                            origin = "rem_chat",
                            createdAt = now,
                            updatedAt = now
                        )
                        val insertedId = kontenKuDao.insertItem(entity)
                        savedLabels.add("Draf \"${entity.title}\"")
                        receipts.add(
                            ChatActionReceiptItem(
                                kind = "konten",
                                action = "add_draft",
                                label = "Draf: ${entity.title}",
                                detail = "${entity.platform} · ${entity.format}",
                                targetId = insertedId.toString()
                            )
                        )
                    }
                    is SseTagParser.KontenChatAction.EditDraft -> {
                        updateResolvedItem(act.target) { existing ->
                            val updated = existing.copy(
                                title = act.title.ifBlank { existing.title },
                                hook = act.hook.ifBlank { existing.hook },
                                body = act.body.ifBlank { existing.body },
                                cta = act.cta.ifBlank { existing.cta },
                                pillar = act.pillar.ifBlank { existing.pillar },
                                funnel = if (act.funnel.isNotBlank()) ContentFunnel.fromKey(act.funnel).key else existing.funnel,
                                updatedAt = System.currentTimeMillis()
                            )
                            updated to "Diperbarui \"${updated.title}\""
                        }
                    }
                    is SseTagParser.KontenChatAction.SetStatus -> {
                        updateResolvedItem(act.target) { existing ->
                            val stage = ContentStage.fromKey(act.status)
                            val updated = existing.copy(
                                status = stage.key,
                                updatedAt = System.currentTimeMillis()
                            )
                            updated to "\"${updated.title}\" -> ${stage.label}"
                        }
                    }
                    is SseTagParser.KontenChatAction.Schedule -> {
                        updateResolvedItem(act.target) { existing ->
                            val nextDate = if (act.scheduledDate == "__CLEAR__") "" else act.scheduledDate
                            val updated = existing.copy(
                                scheduledDate = nextDate,
                                updatedAt = System.currentTimeMillis()
                            )
                            val label = if (nextDate.isBlank()) {
                                "Jadwal \"${updated.title}\" dihapus"
                            } else {
                                "Dijadwalkan \"${updated.title}\" ($nextDate)"
                            }
                            updated to label
                        }
                    }
                    is SseTagParser.KontenChatAction.AddHook -> {
                        val pattern = HookPattern.fromKey(act.patternType)
                        val hook = ContentHookEntity(
                            patternType = pattern.key,
                            hookText = act.hookText,
                            sourceUrl = act.sourceUrl,
                            notes = act.notes,
                            createdAt = System.currentTimeMillis()
                        )
                        kontenKuDao.insertHook(hook)
                        savedLabels.add("Hook disimpan (${pattern.key})")
                    }
                    is SseTagParser.KontenChatAction.LogLearning -> {
                        updateResolvedItem(act.target) { existing ->
                            val updated = existing.copy(
                                learningNote = act.learningNote.ifBlank { existing.learningNote },
                                actualNote = act.actualNote.ifBlank { existing.actualNote },
                                updatedAt = System.currentTimeMillis()
                            )
                            updated to "Learning \"${updated.title}\" dicatat"
                        }
                    }
                    is SseTagParser.KontenChatAction.LogReview -> {
                        val profile = kontenKuDao.getProfileOnce() ?: ContentProfileEntity()
                        val existingReviews = KontenKuHelpers.decodeReviews(profile.reviewsJson)
                        val entry = ContentReviewEntryDto(
                            date = LocalDate.now().toString(),
                            kept = act.kept,
                            stopped = act.stopped,
                            iterate = act.iterate,
                            summary = act.summary
                        )
                        val updatedProfile = profile.copy(
                            reviewsJson = KontenKuHelpers.encodeReviews(existingReviews + entry),
                            updatedAt = System.currentTimeMillis()
                        )
                        kontenKuDao.upsertProfile(updatedProfile)
                        savedLabels.add("Review mingguan disimpan")
                    }
                }
            }
            if (savedLabels.isEmpty()) return null
            executedSummaries.addAll(savedLabels.map { "KontenKu: $it" })
            return "KontenKu: ${savedLabels.first()}"
        }
    }
}
