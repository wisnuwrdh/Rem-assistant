package com.ecosystemku.assistant.domain.asisten

import android.Manifest
import android.content.Context
import com.ecosystemku.assistant.data.kg.KnowledgeGraphRepository
import com.ecosystemku.assistant.data.local.ChatContextTraceCodec
import com.ecosystemku.assistant.data.local.ChatContextTraceItem
import com.ecosystemku.assistant.data.local.ChatDao
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.IdekuDao
import com.ecosystemku.assistant.data.local.KontenKuDao
import com.ecosystemku.assistant.data.local.KronikDao
import com.ecosystemku.assistant.data.local.RemReminderDao
import com.ecosystemku.assistant.data.local.UserMemoryDao
import com.ecosystemku.assistant.data.network.LinkkuMetaClient
import com.ecosystemku.assistant.data.network.SseTagParser
import com.ecosystemku.assistant.data.search.HybridSearchScorer
import com.ecosystemku.assistant.data.search.IndonesianQueryExpander
import com.ecosystemku.assistant.data.skills.SkillReferenceRetriever
import com.ecosystemku.assistant.device.AndroidDeviceBridge
import com.ecosystemku.assistant.device.DeviceActionEvent
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuUiState
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuHelpers
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuUiState
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

data class ArchiveSearchResult(
    val output: String,
    val activatedSkillIds: List<String> = emptyList(),
    val traceItems: List<ChatContextTraceItem> = emptyList()
)

class LocalArchiveSearchEngine(
    private val appContext: Context,
    private val kronikDao: KronikDao,
    private val idekuDao: IdekuDao,
    private val chatDao: ChatDao,
    private val userMemoryDao: UserMemoryDao,
    private val remReminderDao: RemReminderDao,
    private val kgRepository: KnowledgeGraphRepository,
    private val linkkuMetaClient: LinkkuMetaClient,
    private val skillReferenceRetriever: SkillReferenceRetriever? = null,
    private val kontenKuDao: KontenKuDao? = null
) {
    suspend fun search(
        scope: String,
        rawQuery: String,
        cuciMoneyState: CuciMoneyUiState,
        linkkuState: LinkkuUiState,
        idekuState: IdekuUiState,
        dailyOsState: DailyOsUiState,
        deviceLocationOptIn: Boolean,
        onDevicePermissionNeeded: (DeviceActionEvent.RequestPermission) -> Unit,
        kontenKuState: KontenKuUiState = KontenKuUiState()
    ): String {
        return searchWithMeta(
            scope = scope,
            rawQuery = rawQuery,
            cuciMoneyState = cuciMoneyState,
            linkkuState = linkkuState,
            idekuState = idekuState,
            dailyOsState = dailyOsState,
            deviceLocationOptIn = deviceLocationOptIn,
            onDevicePermissionNeeded = onDevicePermissionNeeded,
            kontenKuState = kontenKuState
        ).output
    }

    suspend fun searchWithMeta(
        scope: String,
        rawQuery: String,
        cuciMoneyState: CuciMoneyUiState,
        linkkuState: LinkkuUiState,
        idekuState: IdekuUiState,
        dailyOsState: DailyOsUiState,
        deviceLocationOptIn: Boolean,
        onDevicePermissionNeeded: (DeviceActionEvent.RequestPermission) -> Unit,
        kontenKuState: KontenKuUiState = KontenKuUiState(),
        userMessageContext: String = ""
    ): ArchiveSearchResult {
        if (scope == "stress_test") {
            val scenario = com.ecosystemku.assistant.domain.stresstest.FutureStressTestEngine.parseScenarioQuery(rawQuery)
            val kronikEntries = kronikDao.getVisibleEntries(200)
            val kgTriples = kgRepository.getActiveTriples(40)
            val snapshot = com.ecosystemku.assistant.domain.stresstest.StressTestSnapshot(
                today = LocalDate.now(),
                currentBookId = cuciMoneyState.currentBookId,
                books = cuciMoneyState.books,
                accounts = cuciMoneyState.accounts,
                transactions = cuciMoneyState.transactions,
                masterBudgets = cuciMoneyState.masterBudgets,
                wishlists = cuciMoneyState.wishlists,
                habits = dailyOsState.habits,
                todos = dailyOsState.todos,
                ideas = idekuState.ideas,
                kontenItems = kontenKuState.items,
                kronikEntries = kronikEntries,
                kgTriples = kgTriples
            )
            val bookNames = com.ecosystemku.assistant.domain.stresstest.FutureStressTestEngine
                .requiresBookClarification(snapshot, scenario)
            if (bookNames.isNotEmpty()) {
                return ArchiveSearchResult(
                    output = "KLARIFIKASI BUKU DIPERLUKAN: Terdapat ${bookNames.size} buku CuciMoney+ (${bookNames.joinToString(", ")}). " +
                        "Sesuai ATURAN PENTING KEUANGAN, jangan menggabungkan angka antar-buku; tanyakan dulu ke Tuan buku mana yang dipakai untuk simulasi ini dengan menyertakan [CHOICES:single|${bookNames.joinToString("|")}].",
                    traceItems = listOf(
                        ChatContextTraceItem(
                            kind = "stress_test",
                            label = "Stress Test (Pilih Buku)",
                            detail = bookNames.joinToString(", ")
                        )
                    )
                )
            }
            val report = com.ecosystemku.assistant.domain.stresstest.FutureStressTestEngine.evaluate(snapshot, scenario)
            return ArchiveSearchResult(
                output = com.ecosystemku.assistant.domain.stresstest.FutureStressTestEngine.formatForLlm(report),
                traceItems = listOf(
                    ChatContextTraceItem(
                        kind = "stress_test",
                        label = "Stress Test: ${report.scenarioTitle.take(40)}",
                        detail = "${report.overallVerdict.label} · ${report.horizonDays}h"
                    )
                )
            )
        }

        if (scope == "url") {
            val summary = linkkuMetaClient.fetchReadableSummary(rawQuery)
            if (summary.error != null) {
                return ArchiveSearchResult("Gagal membaca URL (${summary.url}): ${summary.error}")
            }
            val urlText = buildString {
                append("Ringkasan Halaman Web (${summary.url}):\n")
                if (summary.title.isNotBlank()) {
                    append("Judul: ").append(summary.title).append("\n")
                }
                if (summary.description.isNotBlank()) {
                    append("Deskripsi: ").append(summary.description).append("\n")
                }
                if (summary.excerpt.isNotBlank()) {
                    append("Cuplikan Isi:\n").append(summary.excerpt)
                } else {
                    append("(Tidak ada teks artikel utama yang berhasil diekstrak dari halaman ini.)")
                }
            }.trim()
            return ArchiveSearchResult(
                output = urlText,
                traceItems = listOf(
                    ChatContextTraceItem(
                        kind = "url",
                        label = summary.title.ifBlank { LinkkuHelpers.extractDomain(summary.url) }.take(60),
                        detail = summary.url.take(100)
                    )
                )
            )
        }

        val activatedSkillIds = linkedSetOf<String>()
        val traceItems = mutableListOf<ChatContextTraceItem>()
        val q = rawQuery.trim().lowercase()
        val expandedTokens = IndonesianQueryExpander.expandTokens(rawQuery)
        val ftsMatch = IndonesianQueryExpander.buildFts4MatchQuery(rawQuery)
        val nowMs = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()

        fun matchesExpanded(haystack: String): Boolean {
            if (expandedTokens.isEmpty()) return true
            val h = haystack.lowercase()
            val hits = expandedTokens.count { h.contains(it) }
            return hits >= 1 && (expandedTokens.size <= 2 || hits >= 2 || h.contains(q))
        }

        val limitPerMod = if (scope == "all") 4 else 10
        val out = StringBuilder()

        if (scope == "kronik" || scope == "all") {
            val ftsCandidates = if (ftsMatch.isNotBlank()) {
                runCatching { kronikDao.searchFtsVisible(ftsMatch, limit = 50) }.getOrDefault(emptyList())
            } else emptyList()
            val fallbackRecent = if (ftsCandidates.isEmpty()) kronikDao.getVisibleEntries(150) else emptyList()
            val pool = (ftsCandidates + fallbackRecent).distinctBy { it.id }

            val kronikLimit = if (scope == "kronik") 15 else limitPerMod
            val scoredHits = pool.mapNotNull { entry ->
                val hay = "${entry.id} ${entry.date} ${entry.moodStatus.orEmpty()} ${entry.title} ${entry.content}"
                val entryTs = runCatching {
                    LocalDate.parse(entry.date).atStartOfDay(zone).toInstant().toEpochMilli()
                }.getOrDefault(0L)
                val score = if (ftsMatch.isBlank()) {
                    HybridSearchScorer.recencyBoost(entryTs, nowMs) + 0.1f
                } else {
                    val s = HybridSearchScorer.scoreDocument(
                        rawQuery = rawQuery,
                        title = "${entry.date} ${entry.moodStatus.orEmpty()} ${entry.title}",
                        body = entry.content,
                        timestampMs = entryTs,
                        nowMs = nowMs
                    )
                    if (entry in ftsCandidates || matchesExpanded(hay)) s else 0f
                }
                if (score > 0.05f || ftsMatch.isBlank()) entry to score else null
            }.sortedByDescending { it.second }

            if (scoredHits.isNotEmpty()) {
                val shown = scoredHits.take(kronikLimit).map { it.first }
                shown.take(3).forEach { j ->
                    traceItems.add(
                        ChatContextTraceItem(
                            kind = "kronik",
                            label = j.title.ifBlank { "Jurnal ${j.date}" }.take(60),
                            detail = listOfNotNull(
                                j.date.takeIf { it.isNotBlank() },
                                j.moodStatus?.takeIf { it.isNotBlank() }
                            ).joinToString(" · ")
                        )
                    )
                }
                out.append("Kronik (${scoredHits.size} ditemukan, menampilkan ${shown.size}):\n")
                shown.forEach { j ->
                    val mood = j.moodStatus?.let { " [$it]" }.orEmpty()
                    val snippet = j.content.replace('\n', ' ').trim().take(200)
                    out.append("- [id=${j.id}] ${j.date}$mood ${j.title.ifBlank { "(tanpa judul)" }}: $snippet\n")
                }
            }
        }

        if (scope == "linkku" || scope == "all") {
            val catMap = linkkuState.categories.associate { it.id to it.name }
            val pubLinks = linkkuState.links.filter { !it.isPrivate }
            val hits = pubLinks.mapNotNull { l ->
                val catName = catMap[l.cat].orEmpty()
                val hay = "${l.title} ${l.url} ${l.note} $catName ${l.tagsJson}"
                if (expandedTokens.isEmpty() || matchesExpanded(hay)) {
                    val sc = HybridSearchScorer.scoreDocument(
                        rawQuery = rawQuery,
                        title = "${l.title} $catName",
                        body = "${l.url} ${l.note} ${l.tagsJson}",
                        timestampMs = l.ts,
                        nowMs = nowMs
                    )
                    l to sc
                } else null
            }.sortedByDescending { it.second }.take(limitPerMod).map { it.first }

            if (hits.isNotEmpty()) {
                hits.take(2).forEach { l ->
                    val domain = LinkkuHelpers.extractDomain(l.url)
                    traceItems.add(
                        ChatContextTraceItem(
                            kind = "linkku",
                            label = l.title.ifBlank { domain }.take(60),
                            detail = domain
                        )
                    )
                }
                out.append("LinkKu Publik (${hits.size} ditemukan):\n")
                hits.forEach { l ->
                    val catName = catMap[l.cat].orEmpty().ifBlank { "-" }
                    val notePart = if (l.note.isNotBlank()) " — ${l.note.take(80)}" else ""
                    out.append("- [id=${l.id}] ${l.title.ifBlank { LinkkuHelpers.extractDomain(l.url) }} [$catName] (${l.url})$notePart\n")
                }
            }
        }

        if (scope == "cuci" || scope == "all") {
            val bookMap = cuciMoneyState.books.associate { it.id to it.name }
            val catMap = cuciMoneyState.categories.associate { it.id to it.name }
            val accMap = cuciMoneyState.accounts.associate { it.id to it.name }
            val allTrx = cuciMoneyState.transactions.sortedWith(
                compareByDescending<CuciTransactionEntity> { it.date }.thenByDescending { it.id }
            )
            val filter = SseTagParser.parseCuciSearchQuery(rawQuery)
            val hits = if (filter.isStructured) {
                val qTokens = filter.query.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }
                allTrx.filter { t ->
                    val bName = bookMap[t.bookId].orEmpty()
                    val cName = catMap[t.categoryId].orEmpty()
                    val aName = accMap[t.accountId].orEmpty()
                    val bookOk = filter.book.isBlank() || bName.contains(filter.book, ignoreCase = true)
                    val monthOk = filter.month.isBlank() || t.date.startsWith(filter.month)
                    val fromOk = filter.fromDate.isBlank() || t.date >= filter.fromDate
                    val toOk = filter.toDate.isBlank() || t.date <= filter.toDate
                    val catOk = filter.category.isBlank() || cName.contains(filter.category, ignoreCase = true)
                    val accOk = filter.account.isBlank() || aName.contains(filter.account, ignoreCase = true)
                    val dirOk = filter.direction.isBlank() || t.direction == filter.direction
                    val hay = "${t.title} $bName $cName $aName ${t.date} ${t.amount}".lowercase()
                    val qOk = qTokens.isEmpty() || qTokens.all { hay.contains(it) }
                    bookOk && monthOk && fromOk && toOk && catOk && accOk && dirOk && qOk
                }
            } else {
                val tokens = q.split(Regex("\\s+")).filter { it.length >= 2 }
                val dateRegex = Regex("""^\d{4}-\d{2}(-\d{2})?$""")
                val dateTokens = tokens.filter { dateRegex.matches(it) }
                val textTokens = tokens.filterNot { dateRegex.matches(it) }
                allTrx.filter { t ->
                    val bName = bookMap[t.bookId].orEmpty()
                    val cName = catMap[t.categoryId].orEmpty()
                    val aName = accMap[t.accountId].orEmpty()
                    val dirLabel = if (t.direction == "in") "masuk pemasukan" else "keluar pengeluaran"
                    val hay = "${t.date} ${t.title} $bName $cName $aName $dirLabel ${t.amount}".lowercase()
                    val datesOk = dateTokens.all { t.date.startsWith(it) }
                    val textsOk = if (dateTokens.isNotEmpty()) {
                        textTokens.all { hay.contains(it) }
                    } else {
                        matchesExpanded(hay)
                    }
                    datesOk && textsOk
                }
            }
            if (hits.isNotEmpty()) {
                val nonTrfHits = hits.filter { it.transferPair == null }
                val sumIn = nonTrfHits.filter { it.direction == "in" }.sumOf { it.amount }
                val sumOut = nonTrfHits.filter { it.direction == "out" }.sumOf { it.amount }
                val traceDetail = listOfNotNull(
                    filter.book.takeIf { it.isNotBlank() },
                    filter.month.takeIf { it.isNotBlank() }
                        ?: if (filter.fromDate.isNotBlank() || filter.toDate.isNotBlank()) {
                            "${filter.fromDate.ifBlank { "..." }}..${filter.toDate.ifBlank { "..." }}"
                        } else null
                ).joinToString(" · ")
                traceItems.add(
                    ChatContextTraceItem(
                        kind = "cuci",
                        label = "${hits.size} transaksi CuciMoney+",
                        detail = traceDetail
                    )
                )
                out.append("CuciMoney+ (${hits.size} transaksi cocok; total non-transfer masuk ${CuciMoneyHelpers.formatRp(sumIn)}, keluar ${CuciMoneyHelpers.formatRp(sumOut)}):\n")

                val byMonth = nonTrfHits
                    .filter { it.date.length >= 7 }
                    .groupBy { it.date.take(7) }
                    .toSortedMap()
                if (byMonth.size > 1 || filter.fromDate.isNotBlank() || filter.toDate.isNotBlank()) {
                    val monthSummary = byMonth.entries.joinToString("; ") { (ym, list) ->
                        val mIn = list.filter { it.direction == "in" }.sumOf { it.amount }
                        val mOut = list.filter { it.direction == "out" }.sumOf { it.amount }
                        "$ym: masuk ${CuciMoneyHelpers.formatRp(mIn)}, keluar ${CuciMoneyHelpers.formatRp(mOut)} (${list.size} trx)"
                    }
                    out.append("  Ringkasan per bulan: $monthSummary\n")
                }

                fun formatDirBreakdown(dir: String): String = nonTrfHits
                    .filter { it.direction == dir }
                    .groupBy { catMap[it.categoryId] ?: "Lainnya" }
                    .mapValues { (_, list) -> list.sumOf { it.amount } }
                    .entries
                    .sortedByDescending { it.value }
                    .joinToString(", ") { "${it.key} ${CuciMoneyHelpers.formatRp(it.value)}" }

                val inBreakdown = formatDirBreakdown("in")
                if (inBreakdown.isNotEmpty()) out.append("  Breakdown masuk: $inBreakdown\n")
                val outBreakdown = formatDirBreakdown("out")
                if (outBreakdown.isNotEmpty()) out.append("  Breakdown keluar: $outBreakdown\n")

                hits.take(if (scope == "cuci") 15 else limitPerMod).forEach { t ->
                    val sign = if (t.direction == "in") "+" else "-"
                    val bName = bookMap[t.bookId].orEmpty()
                    val cName = catMap[t.categoryId].orEmpty()
                    val aName = accMap[t.accountId].orEmpty()
                    out.append("- [id=${t.id}] ${t.date} [$bName] ${t.title} ($sign${CuciMoneyHelpers.formatRp(t.amount)}, $cName, $aName)\n")
                }
            }
        }

        if (scope == "ideku" || scope == "all") {
            val idekuFilter = SseTagParser.parseIdekuSearchQuery(rawQuery)
            val idekuLimit = if (scope == "ideku") 30 else limitPerMod
            val freeFts = IndonesianQueryExpander.buildFts4MatchQuery(idekuFilter.query)
            val ftsIdeku = if (freeFts.isNotBlank()) {
                runCatching { idekuDao.searchFts(freeFts, limit = 60) }.getOrDefault(emptyList())
            } else emptyList()
            val candidatePool = (ftsIdeku + idekuState.ideas).distinctBy { it.id }

            val qExpanded = IndonesianQueryExpander.expandTokens(idekuFilter.query)
            val hits = candidatePool.mapNotNull { item ->
                val typeOk = idekuFilter.type.isBlank() || item.type.equals(idekuFilter.type, ignoreCase = true)
                val statusOk = idekuFilter.status.isBlank() || item.status.equals(idekuFilter.status, ignoreCase = true)
                val priOk = idekuFilter.priority.isBlank() || item.priority.equals(idekuFilter.priority, ignoreCase = true)
                val catOk = idekuFilter.category.isBlank() || item.category.contains(idekuFilter.category, ignoreCase = true)
                if (!(typeOk && statusOk && priOk && catOk)) return@mapNotNull null

                val hay = "${item.id} ${item.type} ${item.title} ${item.notes} ${item.category} ${item.status} ${item.priority} ${item.jalur}".lowercase()
                val qOk = qExpanded.isEmpty() || item in ftsIdeku || qExpanded.any { hay.contains(it) }
                if (!qOk) return@mapNotNull null

                val score = if (idekuFilter.query.isBlank()) {
                    HybridSearchScorer.recencyBoost(item.createdAt, nowMs) + 0.1f
                } else {
                    HybridSearchScorer.scoreDocument(
                        rawQuery = idekuFilter.query,
                        title = "${item.title} ${item.category}",
                        body = "${item.notes} ${item.jalur}",
                        timestampMs = item.createdAt,
                        nowMs = nowMs
                    )
                }
                item to score
            }.sortedByDescending { it.second }

            if (hits.isNotEmpty()) {
                val shown = hits.take(idekuLimit).map { it.first }
                shown.take(2).forEach { item ->
                    traceItems.add(
                        ChatContextTraceItem(
                            kind = "ideku",
                            label = item.title.take(60),
                            detail = "${item.type} · ${item.status}"
                        )
                    )
                }
                out.append("IdeKu & Wishlist (${hits.size} ditemukan, menampilkan ${shown.size}):\n")
                shown.forEach { item ->
                    val price = if (item.type == "Wishlist" && item.price > 0L) ", ${CuciMoneyHelpers.formatRp(item.price)}" else ""
                    val note = if (item.notes.isNotBlank()) " — ${item.notes.replace('\n', ' ').trim().take(80)}" else ""
                    out.append("- [id=${item.id}] [${item.type}] ${item.title} (${item.category}, ${item.status}, ${item.priority}$price)$note\n")
                }
            }
        }

        if (scope == "dailyos" || scope == "all") {
            val today = DailyOsHelpers.todayStr()
            val habitHits = dailyOsState.habits.filter {
                matchesExpanded("${it.id} ${it.name} ${it.category} ${if (it.archived) "arsip" else "aktif"}")
            }.take(limitPerMod)
            val todoHits = dailyOsState.todos.filter {
                matchesExpanded("${it.id} ${it.title} ${it.priority} ${it.deadline.orEmpty()} ${if (it.done) "selesai done" else "pending"}")
            }.take(limitPerMod)
            if (habitHits.isNotEmpty() || todoHits.isNotEmpty()) {
                habitHits.take(2).forEach { h ->
                    traceItems.add(
                        ChatContextTraceItem(
                            kind = "dailyos",
                            label = h.name.take(60),
                            detail = "Habit · ${h.category}"
                        )
                    )
                }
                todoHits.take(2).forEach { t ->
                    traceItems.add(
                        ChatContextTraceItem(
                            kind = "dailyos",
                            label = t.title.take(60),
                            detail = "To-Do · ${t.priority}"
                        )
                    )
                }
                out.append("Daily OS:\n")
                habitHits.forEach { h ->
                    val hist = DailyOsHelpers.parseHistory(h.historyJson)
                    val nonEmptyDates = hist.filterValues { it.isNotEmpty() }.keys.sortedDescending()
                    val totalDays = nonEmptyDates.size
                    val hStreak = DailyOsHelpers.calculateHabitStreak(h, today)
                    val scheduledToday = DailyOsHelpers.isHabitScheduled(h, today)
                    val habitSubs = DailyOsHelpers.parseSubTasks(h.subTasksJson)
                    val todayInfo = DailyOsHelpers.habitTodayStatus(habitSubs, hist[today].orEmpty(), scheduledToday)
                    val recentInfo = if (nonEmptyDates.isNotEmpty()) {
                        ", terakhir: ${nonEmptyDates.take(5).joinToString(", ")}"
                    } else ""
                    val habitChecklist = DailyOsHelpers.formatHabitChecklist(habitSubs, hist[today].orEmpty())
                    val checklistInfo = if (habitChecklist.isNotEmpty()) "; checklist hari ini: $habitChecklist" else ""
                    out.append("- [id=${h.id}] Habit \"${h.name}\" (${h.category}, streak $hStreak hari berturut-turut, $todayInfo, total $totalDays hari$recentInfo${if (h.archived) ", diarsipkan" else ""}$checklistInfo)\n")
                }
                todoHits.forEach { t ->
                    val st = if (t.done) "Selesai" else "Belum"
                    val dl = t.deadline?.takeIf { it.isNotBlank() }?.let { ", deadline $it" }.orEmpty()
                    val todoChecklist = DailyOsHelpers.formatTodoChecklist(DailyOsHelpers.parseTodoSubtasks(t.subtasksJson))
                    val checklistInfo = if (todoChecklist.isNotEmpty()) " checklist: $todoChecklist" else ""
                    out.append("- [id=${t.id}] To-Do \"${t.title}\" [$st, ${t.priority}$dl]$checklistInfo\n")
                }
            }
        }

        if (scope == "konten" || scope == "all") {
            val (kontenOutput, kontenTraces) = searchKontenScopeWithTraces(
                rawQuery = rawQuery,
                kontenKuDao = kontenKuDao,
                kontenKuState = kontenKuState,
                itemLimit = if (scope == "konten") 15 else limitPerMod,
                hookLimit = if (scope == "konten") 8 else limitPerMod,
                nowMs = nowMs
            )
            if (kontenOutput.isNotBlank()) {
                traceItems.addAll(kontenTraces)
                out.append(kontenOutput)
            }
        }

        if (scope == "chat" || scope == "all") {
            val sessMap = chatDao.getAllSessions().associateBy { it.id }
            val sdf = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
            val ftsMsgs = if (ftsMatch.isNotBlank()) {
                runCatching { chatDao.searchFts(ftsMatch, limit = 50) }.getOrDefault(emptyList())
            } else emptyList()
            val candidateMsgs = if (ftsMsgs.isNotEmpty()) ftsMsgs else chatDao.getRecentDesc(120)

            val hits = candidateMsgs.mapNotNull { m ->
                val sTitle = sessMap[m.sessionId]?.title.orEmpty()
                if (ftsMatch.isBlank() || m in ftsMsgs || matchesExpanded("$sTitle ${m.content}")) {
                    val score = HybridSearchScorer.scoreDocument(
                        rawQuery = rawQuery,
                        title = sTitle,
                        body = m.content,
                        timestampMs = m.createdAt,
                        nowMs = nowMs
                    )
                    m to score
                } else null
            }.sortedByDescending { it.second }.take(limitPerMod).map { it.first }

            if (hits.isNotEmpty()) {
                traceItems.add(
                    ChatContextTraceItem(
                        kind = "chat",
                        label = "Arsip Obrolan",
                        detail = "${hits.size} pesan cocok"
                    )
                )
                out.append("Arsip Obrolan (${hits.size} pesan cocok):\n")
                hits.forEach { m ->
                    val sTitle = sessMap[m.sessionId]?.title ?: "Sesi"
                    val who = if (m.role == "user") "Tuan" else "Rem"
                    val dt = sdf.format(Date(m.createdAt))
                    out.append("- [$sTitle · $dt] $who: ${m.content.replace('\n', ' ').take(150)}\n")
                }
            }
        }

        if (scope == "all" && ftsMatch.isNotBlank()) {
            val memHits = runCatching { userMemoryDao.searchFtsActive(ftsMatch, limit = 10) }
                .getOrDefault(emptyList())
                .take(limitPerMod)
            if (memHits.isNotEmpty()) {
                out.append("Memori Personal (${memHits.size} cocok):\n")
                memHits.forEach { m ->
                    out.append("- [${m.category}] ${m.factKey}: ${m.factValue}\n")
                }
            }
        }

        if (scope == "device") {
            val wantBattery = q.contains("baterai") || q.contains("battery")
            val wantCalendar = q.contains("kalender") || q.contains("calendar") || q.contains("jadwal") || q.contains("agenda")
            val wantLocation = q.contains("lokasi") || q.contains("location") || q.contains("dimana") || q.contains("di mana")
            val wantReminders = q.contains("reminder") || q.contains("pengingat")
            val wantApps = q.contains("app") || q.contains("aplikasi")
            val wantMusic = q.contains("music") || q.contains("musik") || q.contains("lagu") || q.contains("song") || q.contains("audio")
            val generic = !wantBattery && !wantCalendar && !wantLocation && !wantReminders && !wantApps && !wantMusic

            traceItems.add(
                ChatContextTraceItem(
                    kind = "device",
                    label = "Info Perangkat",
                    detail = rawQuery.trim().take(50)
                )
            )
            if (wantBattery || generic) {
                out.append(AndroidDeviceBridge.readBatteryStatus(appContext)).append("\n")
            }
            if (wantApps) {
                out.append(AndroidDeviceBridge.listLaunchableApps(appContext, rawQuery)).append("\n")
            }
            if (wantMusic) {
                if (!com.ecosystemku.assistant.data.audio.LocalMusicRepository.hasLinkedMusicFolder(appContext)) {
                    out.append("Folder musik lokal belum dipilih oleh pengguna. Sarankan pengguna mengetik @playmusic atau membuka Musik Lokal untuk memilih folder musik (mis. folder Music).\n")
                } else {
                    val snapshot = com.ecosystemku.assistant.data.audio.LocalMusicRepository.queryLibrary(appContext, limit = 250)
                    val allTracks = snapshot.tracks
                    val cleanFilter = rawQuery.trim()
                        .replace(Regex("""(?i)\b(music|musik|lagu|song|audio)\b"""), " ")
                        .replace(Regex("""\s{2,}"""), " ")
                        .trim()
                    val matched = com.ecosystemku.assistant.data.audio.LocalMusicSearchHelpers.filterTracks(allTracks, cleanFilter)
                    val folderLabel = com.ecosystemku.assistant.data.audio.LocalMusicRepository.getLinkedMusicFolderLabel(appContext) ?: "Folder Musik"
                    if (snapshot.folders.isNotEmpty()) {
                        val folderSummary = snapshot.folders.joinToString(", ") { folder ->
                            val count = allTracks.count { it.folderName.equals(folder, ignoreCase = true) }
                            "$folder ($count lagu)"
                        }
                        out.append("Subfolder Musik di \"$folderLabel\": $folderSummary\n")
                    }
                    if (matched.isEmpty()) {
                        out.append("Tidak ditemukan lagu lokal yang cocok di folder \"$folderLabel\" (total musik terindeks: ${allTracks.size}).\n")
                    } else {
                        out.append("Daftar Lagu Lokal di \"$folderLabel\" (${matched.size} lagu, tampilkan maks 25):\n")
                        matched.take(25).forEach { tr ->
                            val dur = com.ecosystemku.assistant.data.audio.DocumentSpeechPlanner.formatDurationLabel(tr.durationMs)
                            val sub = if (tr.folderName.isNotBlank()) " [Folder: ${tr.folderName}]" else ""
                            out.append("- \"${tr.title}\" — ${tr.artist}$sub [$dur]\n")
                        }
                    }
                }
            }
            if (wantReminders || generic) {
                val active = remReminderDao.getActive(nowMs)
                if (active.isNotEmpty()) {
                    val rFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())
                    out.append("Pengingat Terjadwal Rem (${active.size}):\n")
                    active.take(10).forEach { rem ->
                        val whenStr = Instant.ofEpochMilli(rem.triggerAtMs).atZone(zone).format(rFmt)
                        out.append("- [id=${rem.id}] $whenStr: ${rem.title}\n")
                    }
                } else if (wantReminders) {
                    out.append("Tidak ada pengingat terjadwal aktif saat ini.\n")
                }
            }
            if (wantCalendar || (generic && AndroidDeviceBridge.hasCalendarPermission(appContext))) {
                val dateArg = Regex("""\d{4}-\d{2}-\d{2}""").find(rawQuery)?.value
                if (!AndroidDeviceBridge.hasCalendarPermission(appContext)) {
                    onDevicePermissionNeeded(
                        DeviceActionEvent.RequestPermission(Manifest.permission.READ_CALENDAR, "Kalender")
                    )
                }
                out.append(AndroidDeviceBridge.readCalendarEvents(appContext, dateArg)).append("\n")
            }
            if (wantLocation) {
                if (deviceLocationOptIn && !AndroidDeviceBridge.hasLocationPermission(appContext)) {
                    onDevicePermissionNeeded(
                        DeviceActionEvent.RequestPermission(Manifest.permission.ACCESS_COARSE_LOCATION, "Lokasi")
                    )
                }
                out.append(AndroidDeviceBridge.readCoarseLocation(appContext, deviceLocationOptIn)).append("\n")
            }
        }

        if (scope == "kg" || scope == "all") {
            val kgResult = kgRepository.searchGraph(rawQuery)
            if (scope == "kg" || !kgResult.startsWith("Tidak ditemukan")) {
                if (!kgResult.startsWith("Tidak ditemukan")) {
                    traceItems.add(
                        ChatContextTraceItem(
                            kind = "kg",
                            label = "Otak Digital",
                            detail = rawQuery.trim().take(50)
                        )
                    )
                }
                out.append(kgResult).append("\n")
            }
        }

        if (scope == "skills" || scope == "all") {
            val retriever = skillReferenceRetriever
            if (retriever != null) {
                val (targetSkill, queryText, isStructured) = parseSkillSearchFilter(rawQuery)
                val effectiveQuery = if (isStructured) queryText else rawQuery.trim()
                val bundle = retriever.searchSkillsAndReferences(
                    query = effectiveQuery,
                    targetSkillId = targetSkill,
                    maxSkills = if (scope == "skills") 8 else 3,
                    maxChunks = if (scope == "skills") 6 else 3,
                    maxTotalChars = if (scope == "skills") 3600 else 1200,
                    userContextText = userMessageContext
                )
                val isSpecificLookup = !targetSkill.isNullOrBlank() || !SkillReferenceRetriever.isListAllQuery(effectiveQuery)
                if (isSpecificLookup && scope == "skills") {
                    val targetedIds = (bundle.skills.map { it.id } + bundle.chunks.map { it.skillId }).distinct()
                    activatedSkillIds.addAll(targetedIds.take(2))
                } else if (isSpecificLookup && scope == "all" && bundle.skills.size == 1) {
                    activatedSkillIds.add(bundle.skills.first().id)
                }
                if (bundle.skills.isEmpty() && bundle.blockedByNegativeTrigger.isNotEmpty()) {
                    out.append(
                        "Catatan: Skill ${bundle.blockedByNegativeTrigger.joinToString(", ")} tidak dimuat karena cocok dengan negative_triggers konteks pesan pengguna.\n"
                    )
                }
                if (bundle.skills.isNotEmpty()) {
                    bundle.skills.take(2).forEach { sk ->
                        traceItems.add(
                            ChatContextTraceItem(
                                kind = "skill",
                                label = sk.title.take(60),
                                detail = sk.id
                            )
                        )
                    }
                    out.append("Keahlian Terpasang (${bundle.skills.size} cocok):\n")
                    bundle.skills.forEach { sk ->
                        val trigPart = if (sk.triggers.isNotEmpty()) " | Pemicu: ${sk.triggers.joinToString(", ")}" else ""
                        val refPart = if (sk.referenceFiles.isNotEmpty()) " | Ref: ${sk.referenceFiles.joinToString(", ")}" else ""
                        val descPart = if (sk.description.isNotBlank()) " — ${sk.description}" else ""
                        out.append("- [id=${sk.id}] ${sk.title}$trigPart$refPart$descPart\n")
                        if (sk.bodySnippet.isNotBlank()) {
                            out.append("  Instruksi: ${sk.bodySnippet.replace("\n", "\n  ")}\n")
                        }
                    }
                }
                if (bundle.chunks.isNotEmpty()) {
                    bundle.chunks.take(3).forEach { hit ->
                        traceItems.add(
                            ChatContextTraceItem(
                                kind = "ref",
                                label = hit.fileName.take(60),
                                detail = "${hit.skillTitle} · ${hit.sectionTitle}".take(100)
                            )
                        )
                    }
                    out.append("Referensi Keahlian (${bundle.chunks.size} potongan cocok):\n")
                    bundle.chunks.forEach { hit ->
                        out.append("- [${hit.skillTitle} | ${hit.fileName} | ${hit.sectionTitle}] ${hit.content}\n")
                    }
                }
            }
        }

        val resultStr = out.toString().trim().ifBlank {
            "Tidak ditemukan data yang cocok di arsip $scope untuk kata kunci \"$rawQuery\"."
        }
        return ArchiveSearchResult(
            output = resultStr,
            activatedSkillIds = activatedSkillIds.toList(),
            traceItems = ChatContextTraceCodec.normalizeItems(traceItems)
        )
    }

    private fun parseSkillSearchFilter(rawQuery: String): Triple<String?, String, Boolean> {
        val parts = rawQuery.split(';').map { it.trim() }.filter { it.isNotEmpty() }
        var skill: String? = null
        var q = ""
        var structured = false
        parts.forEach { part ->
            val eq = part.indexOf('=')
            if (eq > 0) {
                val k = part.substring(0, eq).trim().lowercase(Locale.ROOT)
                val v = part.substring(eq + 1).trim()
                when (k) {
                    "skill", "id" -> {
                        skill = v
                        structured = true
                    }
                    "q", "query" -> {
                        q = v
                        structured = true
                    }
                }
            }
        }
        return if (structured) Triple(skill, q, true) else Triple(null, rawQuery.trim(), false)
    }

    companion object {
        suspend fun rankKontenItems(
            rawQuery: String,
            kontenKuDao: KontenKuDao?,
            kontenKuState: KontenKuUiState = KontenKuUiState(),
            limit: Int = 15,
            nowMs: Long = System.currentTimeMillis()
        ): List<ContentItemEntity> {
            val ftsMatch = IndonesianQueryExpander.buildFts4MatchQuery(rawQuery)
            val baseTokens = IndonesianQueryExpander.extractQueryTokens(rawQuery)
            val expandedTokens = IndonesianQueryExpander.expandTokens(rawQuery)

            val ftsHits = if (ftsMatch.isNotBlank() && kontenKuDao != null) {
                runCatching { kontenKuDao.searchItemsFts(ftsMatch, limit = 50) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val daoFallback = if (ftsHits.isEmpty() && kontenKuDao != null) {
                runCatching { kontenKuDao.getAllItemsOnce() }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val pool = (ftsHits + daoFallback + kontenKuState.items).distinctBy { item ->
                if (item.id > 0L) "id:${item.id}" else "obj:${System.identityHashCode(item)}:${item.title}:${item.hook}"
            }
            if (pool.isEmpty()) return emptyList()

            val ftsIds = ftsHits.mapNotNull { it.id.takeIf { id -> id > 0L } }.toSet()
            return pool.mapNotNull { item ->
                val titleField = "${item.title} ${item.pillar} ${item.hook}"
                val bodyField = "${item.platform} ${item.format} ${item.status} ${item.funnel} ${item.body} ${item.cta} ${item.learningNote} ${item.actualNote} ${item.targetNote}"
                val hayLower = "$titleField $bodyField".lowercase(Locale.ROOT)
                val ts = maxOf(item.updatedAt, item.createdAt)

                if (baseTokens.isEmpty() && expandedTokens.isEmpty()) {
                    val recencyScore = HybridSearchScorer.recencyBoost(ts, nowMs) + 0.1f
                    item to recencyScore
                } else {
                    val inFts = item.id > 0L && item.id in ftsIds
                    val matched = inFts || expandedTokens.any { hayLower.contains(it) }
                    if (!matched) return@mapNotNull null

                    val score = HybridSearchScorer.scoreDocument(
                        rawQuery = rawQuery,
                        title = titleField,
                        body = bodyField,
                        timestampMs = ts,
                        nowMs = nowMs
                    )
                    if (score > 0.05f || inFts) item to score else null
                }
            }
                .sortedByDescending { it.second }
                .take(limit)
                .map { it.first }
        }

        suspend fun searchKontenScope(
            rawQuery: String,
            kontenKuDao: KontenKuDao?,
            kontenKuState: KontenKuUiState = KontenKuUiState(),
            itemLimit: Int = 15,
            hookLimit: Int = 8,
            nowMs: Long = System.currentTimeMillis()
        ): String = searchKontenScopeWithTraces(
            rawQuery = rawQuery,
            kontenKuDao = kontenKuDao,
            kontenKuState = kontenKuState,
            itemLimit = itemLimit,
            hookLimit = hookLimit,
            nowMs = nowMs
        ).first

        suspend fun searchKontenScopeWithTraces(
            rawQuery: String,
            kontenKuDao: KontenKuDao?,
            kontenKuState: KontenKuUiState = KontenKuUiState(),
            itemLimit: Int = 15,
            hookLimit: Int = 8,
            nowMs: Long = System.currentTimeMillis()
        ): Pair<String, List<ChatContextTraceItem>> {
            val rankedItems = rankKontenItems(
                rawQuery = rawQuery,
                kontenKuDao = kontenKuDao,
                kontenKuState = kontenKuState,
                limit = itemLimit,
                nowMs = nowMs
            )

            val expandedTokens = IndonesianQueryExpander.expandTokens(rawQuery)
            val daoHooks = if (kontenKuDao != null) {
                runCatching { kontenKuDao.getAllHooksOnce() }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val hookPool = (daoHooks + kontenKuState.hooks).distinctBy { hook ->
                if (hook.id > 0L) "id:${hook.id}" else "obj:${System.identityHashCode(hook)}:${hook.hookText}"
            }
            val rankedHooks = hookPool.mapNotNull { hook ->
                val hayLower = "${hook.patternType} ${hook.hookText} ${hook.notes} ${hook.sourceUrl}".lowercase(Locale.ROOT)
                if (expandedTokens.isEmpty() || expandedTokens.any { hayLower.contains(it) }) {
                    val score = if (expandedTokens.isEmpty()) {
                        HybridSearchScorer.recencyBoost(hook.createdAt, nowMs) + 0.1f
                    } else {
                        HybridSearchScorer.scoreDocument(
                            rawQuery = rawQuery,
                            title = "${hook.patternType} ${hook.hookText}",
                            body = hook.notes,
                            timestampMs = hook.createdAt,
                            nowMs = nowMs
                        )
                    }
                    hook to score
                } else {
                    null
                }
            }
                .sortedByDescending { it.second }
                .take(hookLimit)
                .map { it.first }

            if (rankedItems.isEmpty() && rankedHooks.isEmpty()) return "" to emptyList()

            val traces = mutableListOf<ChatContextTraceItem>()
            rankedItems.take(2).forEach { item ->
                traces.add(
                    ChatContextTraceItem(
                        kind = "konten",
                        label = item.title.ifBlank { "Draf KontenKu" }.take(60),
                        detail = "${item.platform} · ${item.status}"
                    )
                )
            }
            if (rankedItems.isEmpty() && rankedHooks.isNotEmpty()) {
                traces.add(
                    ChatContextTraceItem(
                        kind = "konten",
                        label = "Bank Hook (${rankedHooks.size})",
                        detail = rankedHooks.first().hookText.replace('\n', ' ').trim().take(60)
                    )
                )
            }

            val text = buildString {
                if (rankedItems.isNotEmpty()) {
                    append("KontenKu (${rankedItems.size} draf cocok):\n")
                    rankedItems.forEach { item ->
                        val pillarPart = if (item.pillar.isNotBlank()) ", ${item.pillar}" else ""
                        val datePart = if (item.scheduledDate.isNotBlank()) ", tgl ${item.scheduledDate}" else ""
                        val hookPart = if (item.hook.isNotBlank()) " — Hook: ${item.hook.replace('\n', ' ').trim().take(80)}" else ""
                        val learningPart = if (item.learningNote.isNotBlank()) " (Learning: ${item.learningNote.replace('\n', ' ').trim().take(70)})" else ""
                        append("- [id=${item.id}] [${item.status} | ${item.platform} ${item.format} | ${item.funnel}$pillarPart$datePart] ${item.title}$hookPart$learningPart\n")
                    }
                }
                if (rankedHooks.isNotEmpty()) {
                    append("Bank Hook KontenKu (${rankedHooks.size} cocok):\n")
                    rankedHooks.forEach { h ->
                        val notePart = if (h.notes.isNotBlank()) " — ${h.notes.replace('\n', ' ').trim().take(60)}" else ""
                        append("- [id=${h.id}] [${h.patternType}] ${h.hookText.replace('\n', ' ').trim().take(120)}$notePart\n")
                    }
                }
            }
            return text to traces
        }
    }
}
