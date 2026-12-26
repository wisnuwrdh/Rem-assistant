package com.ecosystemku.assistant.domain.asisten

import android.content.SharedPreferences
import com.ecosystemku.assistant.data.audio.AmbientPlaybackController
import com.ecosystemku.assistant.data.audio.AmbientPlaybackHelper
import com.ecosystemku.assistant.data.local.AssistantDatabase
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import com.ecosystemku.assistant.data.network.SseTagParser
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHistoryLog
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString

sealed class QuickMentionParsedCommand {
    data object AmbientStop : QuickMentionParsedCommand()
    data class AmbientPlay(val query: String, val durationMinutes: Int?) : QuickMentionParsedCommand()

    data class TodoAdd(val title: String, val priority: String, val deadline: String) : QuickMentionParsedCommand()
    data class TodoDone(val query: String) : QuickMentionParsedCommand()
    data class TodoInvalid(val message: String) : QuickMentionParsedCommand()

    data class HabitCheck(val query: String) : QuickMentionParsedCommand()
    data class HabitInvalid(val message: String) : QuickMentionParsedCommand()

    data class CuciAdd(
        val direction: String,
        val amount: Long,
        val title: String,
        val accountHint: String,
        val categoryHint: String
    ) : QuickMentionParsedCommand()
    data class CuciInvalid(val message: String) : QuickMentionParsedCommand()
}

data class QuickMentionResult(
    val ok: Boolean,
    val bannerMessage: String
)

object QuickMentionParser {
    private val AMBIENT_CMD_REGEX = Regex("""(?i)@ambient\b""")
    private val TODO_CMD_REGEX = Regex("""(?i)@todo\b""")
    private val HABIT_CMD_REGEX = Regex("""(?i)@habit\b""")
    private val CUCI_CMD_REGEX = Regex("""(?i)@cuci\b""")
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")
    private val DATE_TOKEN_REGEX = Regex("""\b\d{4}-\d{2}-\d{2}\b""")
    private val TODO_DONE_PREFIX_REGEX = Regex("""^(?i)(?:done|selesai|cek|check)(?:\s+(.+))?$""")
    private val AMBIENT_STOP_WORDS = setOf("stop", "mati", "matikan", "off", "berhenti", "tutup")

    fun parse(text: String): QuickMentionParsedCommand? = when {
        ListeningCommandHelper.isAmbientCommand(text) -> parseAmbient(text)
        ListeningCommandHelper.isTodoCommand(text) -> parseTodo(text)
        ListeningCommandHelper.isHabitCommand(text) -> parseHabit(text)
        ListeningCommandHelper.isCuciCommand(text) -> parseCuci(text)
        else -> null
    }

    fun parseAmbient(text: String): QuickMentionParsedCommand {
        val body = stripCommand(text, AMBIENT_CMD_REGEX)
        if (body.lowercase(Locale.ROOT) in AMBIENT_STOP_WORDS) {
            return QuickMentionParsedCommand.AmbientStop
        }
        val (query, durationMinutes) = AmbientPlaybackHelper.splitQueryAndDuration(body)
        return QuickMentionParsedCommand.AmbientPlay(query = query, durationMinutes = durationMinutes)
    }

    fun parseTodo(text: String): QuickMentionParsedCommand {
        val body = stripCommand(text, TODO_CMD_REGEX)
        if (body.isEmpty()) {
            return QuickMentionParsedCommand.TodoInvalid(
                "Contoh: @todo Beli galon · @todo Kirim laporan !urgent 2026-12-27 · @todo done laporan"
            )
        }

        val doneMatch = TODO_DONE_PREFIX_REGEX.matchEntire(body)
        if (doneMatch != null) {
            val target = doneMatch.groupValues[1].trim()
            return if (target.isEmpty()) {
                QuickMentionParsedCommand.TodoInvalid("Tulis judul to-do yang mau dicentang, mis. @todo done laporan")
            } else {
                QuickMentionParsedCommand.TodoDone(query = target)
            }
        }

        var priority = "normal"
        var deadline = ""
        val remainingTokens = mutableListOf<String>()
        for (rawTok in body.split(Regex("""\s+"""))) {
            val lower = rawTok.lowercase(Locale.ROOT)
            when {
                lower == "!urgent" || lower == "!penting" -> priority = "urgent"
                lower == "!soon" || lower == "!segera" -> priority = "soon"
                lower == "!normal" -> priority = "normal"
                deadline.isEmpty() && DATE_TOKEN_REGEX.matches(rawTok) && isValidIsoDate(rawTok) -> {
                    deadline = rawTok
                }
                else -> remainingTokens.add(rawTok)
            }
        }
        val title = remainingTokens.joinToString(" ").trim()
        if (title.isEmpty()) {
            return QuickMentionParsedCommand.TodoInvalid(
                "Judul to-do kosong. Contoh: @todo Kirim laporan !urgent 2026-12-27"
            )
        }
        return QuickMentionParsedCommand.TodoAdd(
            title = title,
            priority = priority,
            deadline = deadline
        )
    }

    fun parseHabit(text: String): QuickMentionParsedCommand {
        val body = stripCommand(text, HABIT_CMD_REGEX)
        if (body.isEmpty()) {
            return QuickMentionParsedCommand.HabitInvalid("Contoh: @habit Olahraga pagi")
        }
        return QuickMentionParsedCommand.HabitCheck(query = body)
    }

    fun parseCuci(text: String): QuickMentionParsedCommand {
        val body = stripCommand(text, CUCI_CMD_REGEX)
        if (body.isEmpty()) {
            return QuickMentionParsedCommand.CuciInvalid(
                "Contoh: @cuci 25k kopi · @cuci in 500k freelance @seabank #gaji"
            )
        }

        val tokens = body.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        var direction = "out"
        var directionSet = false
        var amount: Long? = null
        var accountHint = ""
        var categoryHint = ""
        val titleTokens = mutableListOf<String>()

        var idx = 0
        while (idx < tokens.size) {
            val tok = tokens[idx]
            val lower = tok.lowercase(Locale.ROOT)

            when {
                !directionSet && (lower == "out" || lower == "keluar") -> {
                    direction = "out"
                    directionSet = true
                }
                !directionSet && (lower == "in" || lower == "masuk") -> {
                    direction = "in"
                    directionSet = true
                }
                tok.startsWith("@") && tok.length >= 2 && accountHint.isEmpty() -> {
                    accountHint = tok.substring(1).replace('_', ' ').trim()
                }
                tok.startsWith("#") && tok.length >= 2 && categoryHint.isEmpty() -> {
                    categoryHint = tok.substring(1).replace('_', ' ').trim()
                }
                amount == null && (lower == "rp" || lower == "rp.") && idx + 1 < tokens.size -> {
                    val combined = SseTagParser.parseAmountRupiah("$tok ${tokens[idx + 1]}")
                    if (combined != null) {
                        amount = combined
                        idx++
                    } else {
                        titleTokens.add(tok)
                    }
                }
                amount == null -> {
                    val parsed = SseTagParser.parseAmountRupiah(tok)
                    if (parsed != null) {
                        amount = parsed
                    } else {
                        titleTokens.add(tok)
                    }
                }
                else -> titleTokens.add(tok)
            }
            idx++
        }

        val resolvedAmount = amount ?: return QuickMentionParsedCommand.CuciInvalid(
            "Nominal belum ketemu. Contoh: @cuci 25k kopi atau @cuci in 500k freelance"
        )
        val rawTitle = titleTokens.joinToString(" ").trim()
        val title = rawTitle.ifBlank {
            if (direction == "in") "Pemasukan cepat" else "Pengeluaran cepat"
        }
        return QuickMentionParsedCommand.CuciAdd(
            direction = direction,
            amount = resolvedAmount,
            title = title,
            accountHint = accountHint,
            categoryHint = categoryHint
        )
    }

    private fun stripCommand(raw: String, regex: Regex): String {
        return raw.trim()
            .replace(regex, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun isValidIsoDate(raw: String): Boolean {
        return runCatching { LocalDate.parse(raw) }.isSuccess
    }
}

object QuickMentionCommandExecutor {
    suspend fun execute(
        text: String,
        db: AssistantDatabase,
        ambientController: AmbientPlaybackController,
        subAppSnapshotLoader: SubAppSnapshotLoader,
        cuciPrefs: SharedPreferences,
        isTemporaryReadOnly: Boolean,
        onLastCuciAccSaved: (() -> Unit)? = null
    ): QuickMentionResult? {
        val parsed = QuickMentionParser.parse(text) ?: return null

        return when (parsed) {
            QuickMentionParsedCommand.AmbientStop -> {
                val msg = ambientController.stopPlayback(showBanner = false)
                QuickMentionResult(ok = true, bannerMessage = msg)
            }
            is QuickMentionParsedCommand.AmbientPlay -> {
                val msg = ambientController.executeCommand(parsed.query, parsed.durationMinutes)
                QuickMentionResult(ok = true, bannerMessage = msg)
            }
            is QuickMentionParsedCommand.TodoInvalid -> {
                QuickMentionResult(ok = false, bannerMessage = parsed.message)
            }
            is QuickMentionParsedCommand.HabitInvalid -> {
                QuickMentionResult(ok = false, bannerMessage = parsed.message)
            }
            is QuickMentionParsedCommand.CuciInvalid -> {
                QuickMentionResult(ok = false, bannerMessage = parsed.message)
            }
            is QuickMentionParsedCommand.TodoAdd -> {
                if (isTemporaryReadOnly) return temporaryReadOnlyResult()
                executeTodoAdd(db, parsed)
            }
            is QuickMentionParsedCommand.TodoDone -> {
                if (isTemporaryReadOnly) return temporaryReadOnlyResult()
                executeTodoDone(db, parsed)
            }
            is QuickMentionParsedCommand.HabitCheck -> {
                if (isTemporaryReadOnly) return temporaryReadOnlyResult()
                executeHabitCheck(db, parsed)
            }
            is QuickMentionParsedCommand.CuciAdd -> {
                if (isTemporaryReadOnly) return temporaryReadOnlyResult()
                executeCuciAdd(db, subAppSnapshotLoader, cuciPrefs, parsed, onLastCuciAccSaved)
            }
        }
    }

    private fun temporaryReadOnlyResult(): QuickMentionResult = QuickMentionResult(
        ok = false,
        bannerMessage = "Mode Temporary bersifat read-only — @todo, @habit, dan @cuci dinonaktifkan."
    )

    private suspend fun executeTodoAdd(
        db: AssistantDatabase,
        cmd: QuickMentionParsedCommand.TodoAdd
    ): QuickMentionResult = withContext(Dispatchers.IO) {
        val nextSort = db.dailyOsDao().getMaxTodoSortOrder() + 1
        val entity = DailyOsTodoEntity(
            id = "todo_${System.currentTimeMillis()}",
            title = cmd.title,
            priority = cmd.priority,
            deadline = cmd.deadline,
            done = false,
            completedAt = null,
            subtasksJson = "[]",
            sortOrder = nextSort
        )
        db.dailyOsDao().upsertTodo(entity)
        val deadlinePart = if (cmd.deadline.isNotBlank()) " • ${cmd.deadline}" else ""
        QuickMentionResult(
            ok = true,
            bannerMessage = "Daily OS: To-Do \"${cmd.title}\" ditambahkan$deadlinePart"
        )
    }

    private suspend fun executeTodoDone(
        db: AssistantDatabase,
        cmd: QuickMentionParsedCommand.TodoDone
    ): QuickMentionResult = withContext(Dispatchers.IO) {
        val openTodos = db.dailyOsDao().getAllTodos().filter { !it.done }
        val q = cmd.query.trim()
        val exactId = openTodos.firstOrNull { it.id.equals(q, ignoreCase = true) }
        val exactTitle = openTodos.filter { it.title.equals(q, ignoreCase = true) }
        val partial = openTodos.filter { it.title.contains(q, ignoreCase = true) }

        val target = when {
            exactId != null -> exactId
            exactTitle.size == 1 -> exactTitle.first()
            exactTitle.size > 1 -> {
                val opts = exactTitle.take(3).joinToString(", ") { it.title }
                return@withContext QuickMentionResult(false, "Ada beberapa to-do cocok: $opts")
            }
            partial.size == 1 -> partial.first()
            partial.size > 1 -> {
                val opts = partial.take(3).joinToString(", ") { it.title }
                return@withContext QuickMentionResult(false, "To-do \"$q\" ambigu: $opts")
            }
            else -> return@withContext QuickMentionResult(false, "To-do aktif tidak ditemukan untuk \"$q\"")
        }

        db.dailyOsDao().upsertTodo(target.copy(done = true, completedAt = Instant.now().toString()))
        QuickMentionResult(ok = true, bannerMessage = "Daily OS: Selesai \"${target.title}\"")
    }

    private suspend fun executeHabitCheck(
        db: AssistantDatabase,
        cmd: QuickMentionParsedCommand.HabitCheck
    ): QuickMentionResult = withContext(Dispatchers.IO) {
        val activeHabits = db.dailyOsDao().getAllHabits().filter { !it.archived }
        val q = cmd.query.trim()
        val exactId = activeHabits.firstOrNull { it.id.equals(q, ignoreCase = true) }
        val exactName = activeHabits.filter { it.name.equals(q, ignoreCase = true) }
        val partial = activeHabits.filter { it.name.contains(q, ignoreCase = true) }

        val habit = when {
            exactId != null -> exactId
            exactName.size == 1 -> exactName.first()
            exactName.size > 1 -> {
                val opts = exactName.take(3).joinToString(", ") { it.name }
                return@withContext QuickMentionResult(false, "Ada beberapa habit cocok: $opts")
            }
            partial.size == 1 -> partial.first()
            partial.size > 1 -> {
                val opts = partial.take(3).joinToString(", ") { it.name }
                return@withContext QuickMentionResult(false, "Habit \"$q\" ambigu: $opts")
            }
            else -> return@withContext QuickMentionResult(false, "Habit tidak ditemukan untuk \"$q\"")
        }

        val today = DailyOsHelpers.todayStr()
        if (!DailyOsHelpers.isHabitScheduled(habit, today)) {
            return@withContext QuickMentionResult(false, "Habit \"${habit.name}\" tidak dijadwalkan hari ini")
        }

        val subs = DailyOsHelpers.parseSubTasks(habit.subTasksJson)
        val subId = subs.firstOrNull()?.id ?: "main"
        val labelTxt = subs.firstOrNull()?.text ?: habit.name
        val hist = DailyOsHelpers.parseHistory(habit.historyJson).toMutableMap()
        val todayLogs = hist[today].orEmpty().toMutableList()
        if (todayLogs.any { it.id == subId }) {
            return@withContext QuickMentionResult(true, "Daily OS: \"${habit.name}\" sudah dicentang hari ini")
        }
        todayLogs.add(DailyOsHistoryLog(id = subId, text = labelTxt, completedAt = Instant.now().toString()))
        hist[today] = todayLogs
        db.dailyOsDao().upsertHabit(habit.copy(historyJson = DailyOsHelpers.encodeHistory(hist)))
        QuickMentionResult(ok = true, bannerMessage = "Daily OS: Habit \"${habit.name}\" dicentang hari ini")
    }

    private suspend fun executeCuciAdd(
        db: AssistantDatabase,
        subAppSnapshotLoader: SubAppSnapshotLoader,
        cuciPrefs: SharedPreferences,
        cmd: QuickMentionParsedCommand.CuciAdd,
        onLastCuciAccSaved: (() -> Unit)?
    ): QuickMentionResult = withContext(Dispatchers.IO) {
        subAppSnapshotLoader.ensureDefaultSeeded()
        val cuciMoneyDao = db.cuciMoneyDao()
        val books = cuciMoneyDao.getAllBooks()
        val accounts = cuciMoneyDao.getAllAccounts()
        val categories = cuciMoneyDao.getAllCategories()
        val members = cuciMoneyDao.getAllMembers()

        val savedBookId = cuciPrefs.getLong("cm_book_id", 1L)
        val targetBook = books.firstOrNull { it.id == savedBookId } ?: books.firstOrNull()
        val targetBookId = targetBook?.id ?: 1L
        val targetBookAccIds = targetBook?.let { CuciMoneyHelpers.parseAccountIds(it.accountIdsJson).toSet() } ?: emptySet()
        val allNonSavings = accounts.filter { !it.isSavings }
        val bookAccounts = allNonSavings.filter { it.id in targetBookAccIds }

        val lastAccMap = runCatching {
            val raw = cuciPrefs.getString("cm_last_acc", "{}").orEmpty()
            CuciMoneyHelpers.json.decodeFromString<Map<Long, Long>>(raw)
        }.getOrDefault(emptyMap())

        val matchedAcc = if (cmd.accountHint.isNotBlank()) {
            val bookMatches = bookAccounts.filter { it.name.contains(cmd.accountHint, ignoreCase = true) }
            val globalMatches = if (bookMatches.isNotEmpty()) bookMatches else allNonSavings.filter {
                it.name.contains(cmd.accountHint, ignoreCase = true)
            }
            val exact = globalMatches.filter { it.name.equals(cmd.accountHint, ignoreCase = true) }
            when {
                exact.size == 1 -> exact.first()
                globalMatches.size == 1 -> globalMatches.first()
                globalMatches.size > 1 -> {
                    val opts = globalMatches.take(3).joinToString(", ") { it.name }
                    return@withContext QuickMentionResult(false, "Akun \"${cmd.accountHint}\" ambigu: $opts")
                }
                else -> return@withContext QuickMentionResult(false, "Akun \"${cmd.accountHint}\" tidak ditemukan")
            }
        } else {
            val lastId = lastAccMap[targetBookId]
            bookAccounts.firstOrNull { it.id == lastId }
                ?: bookAccounts.firstOrNull()
                ?: allNonSavings.firstOrNull()
                ?: return@withContext QuickMentionResult(false, "Belum ada akun non-tabungan di CuciMoney+")
        }

        val dir = if (cmd.direction == "in") "in" else "out"
        val compatibleCats = categories.filter { c ->
            c.type == "both" || (dir == "in" && c.type == "income") || (dir == "out" && c.type == "expense")
        }
        val matchedCat = if (cmd.categoryHint.isNotBlank()) {
            compatibleCats.firstOrNull { it.name.equals(cmd.categoryHint, ignoreCase = true) }
                ?: compatibleCats.firstOrNull { it.name.contains(cmd.categoryHint, ignoreCase = true) }
                ?: compatibleCats.firstOrNull()
                ?: categories.firstOrNull()
        } else {
            compatibleCats.firstOrNull {
                (dir == "in" && it.type == "income") || (dir == "out" && it.type == "expense")
            } ?: compatibleCats.firstOrNull() ?: categories.firstOrNull()
        }

        val trx = CuciTransactionEntity(
            id = CuciMoneyHelpers.generateId(),
            bookId = targetBookId,
            title = cmd.title,
            amount = cmd.amount,
            direction = dir,
            categoryId = matchedCat?.id ?: 1L,
            accountId = matchedAcc.id,
            date = CuciMoneyHelpers.todayDateStr(),
            memberId = members.firstOrNull()?.id ?: "m1",
            transferPair = null,
            createdAt = System.currentTimeMillis()
        )
        cuciMoneyDao.upsertTransaction(trx)
        cuciMoneyDao.adjustAccountBalance(matchedAcc.id, if (dir == "in") cmd.amount else -cmd.amount)

        val updatedLastAcc = lastAccMap.toMutableMap().apply { put(targetBookId, matchedAcc.id) }
        cuciPrefs.edit().putString("cm_last_acc", CuciMoneyHelpers.json.encodeToString(updatedLastAcc)).apply()
        onLastCuciAccSaved?.invoke()

        val sign = if (dir == "in") "+" else "-"
        QuickMentionResult(
            ok = true,
            bannerMessage = "CuciMoney+: ${trx.title} ($sign${CuciMoneyHelpers.formatRp(trx.amount)}) • ${matchedAcc.name}"
        )
    }
}
