package com.ecosystemku.assistant.domain.asisten

import android.content.SharedPreferences
import com.ecosystemku.assistant.data.local.AssistantDatabase
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.data.local.CuciBookEntity
import com.ecosystemku.assistant.data.network.DailyOsCoachMemoryDto
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuHelpers
import com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuViewMode
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuUiState
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuHelpers
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

data class SubAppContextSnapshot(
    val totalKronikCount: Int,
    val cuciMoneyState: CuciMoneyUiState,
    val linkkuState: LinkkuUiState,
    val idekuState: IdekuUiState,
    val dailyOsState: DailyOsUiState,
    val kontenKuState: KontenKuUiState
)

interface SubAppContextProvider {
    suspend fun loadContext(): SubAppContextSnapshot
}

internal suspend fun resolveTurnSubAppContext(
    turnCache: PromptTurnCache,
    provider: SubAppContextProvider
): SubAppContextSnapshot {
    turnCache.subAppContext?.let { return it }
    return provider.loadContext().also { turnCache.subAppContext = it }
}

/**
 * On-demand loader untuk snapshot konteks seluruh sub-aplikasi pada satu giliran Rem.
 * Menghindari observer Room eager di overlay maupun di orchestrator ketika tidak sedang chat.
 */
class SubAppSnapshotLoader(
    private val db: AssistantDatabase,
    private val cuciPrefs: SharedPreferences,
    private val dailyOsPrefs: SharedPreferences,
    private val idekuPrefs: SharedPreferences,
    private val linkkuPrefs: SharedPreferences
) : SubAppContextProvider {
    private val seedMutex = Mutex()
    private val seeded = AtomicBoolean(false)

    suspend fun ensureDefaultSeeded() {
        if (seeded.get()) return
        seedMutex.withLock {
            if (seeded.get()) return
            withContext(Dispatchers.IO) {
                val cuciMoneyDao = db.cuciMoneyDao()
                if (cuciMoneyDao.getAllBooks().isEmpty()) {
                    cuciMoneyDao.replaceAllData(
                        books = CuciMoneyHelpers.DEFAULT_BOOKS,
                        accounts = CuciMoneyHelpers.DEFAULT_ACCOUNTS,
                        categories = CuciMoneyHelpers.DEFAULT_CATEGORIES,
                        members = CuciMoneyHelpers.DEFAULT_MEMBERS,
                        transactions = emptyList(),
                        budgets = emptyList(),
                        wishlists = emptyList()
                    )
                }
                val linkkuDao = db.linkkuDao()
                if (!linkkuPrefs.getBoolean("lk_seeded_cats", false) && linkkuDao.getAllCategories().isEmpty()) {
                    linkkuDao.upsertCategories(LinkkuHelpers.DEFAULT_CATEGORIES)
                    linkkuPrefs.edit().putBoolean("lk_seeded_cats", true).apply()
                }
            }
            seeded.set(true)
        }
    }

    override suspend fun loadContext(): SubAppContextSnapshot = withContext(Dispatchers.IO) {
        ensureDefaultSeeded()

        val kronikCount = db.kronikDao().countVisible()

        val cuciMoneyDao = db.cuciMoneyDao()
        val books = cuciMoneyDao.getAllBooks()
        val accounts = cuciMoneyDao.getAllAccounts()
        val categories = cuciMoneyDao.getAllCategories()
        val members = cuciMoneyDao.getAllMembers()
        val transactions = cuciMoneyDao.getAllTransactions()
        val masterBudgets = cuciMoneyDao.getAllMasterBudgets()
        val wishlists = cuciMoneyDao.getAllWishlists()

        val savedBookId = cuciPrefs.getLong("cm_book_id", 1L)
        val vis = cuciPrefs.getBoolean("cm_vis", true)
        val collapsed = cuciPrefs.getBoolean("cm_budget_collapsed", false)
        val lastAccRaw = cuciPrefs.getString("cm_last_acc", "{}").orEmpty()
        val lastAccMap = decodeOrDefault(lastAccRaw, emptyMap<Long, Long>()) {
            CuciMoneyHelpers.json.decodeFromString<Map<Long, Long>>(it)
        }
        val cardStylesRaw = cuciPrefs.getString("cm_card_styles", "{}").orEmpty()
        val cardStylesMap = decodeOrDefault(cardStylesRaw, emptyMap<Long, String>()) {
            CuciMoneyHelpers.json.decodeFromString<Map<Long, String>>(it)
        }
        val activeBookId = resolveActiveBookId(books, savedBookId)

        val cuciMoneyState = CuciMoneyUiState(
            books = books,
            accounts = accounts,
            categories = categories,
            members = members,
            transactions = transactions,
            masterBudgets = masterBudgets,
            wishlists = wishlists,
            currentBookId = activeBookId,
            visibility = vis,
            budgetCollapsed = collapsed,
            lastAccByBook = lastAccMap,
            cardStyles = cardStylesMap
        )

        val linkkuDao = db.linkkuDao()
        val links = linkkuDao.getAllLinks()
        val linkkuCats = linkkuDao.getAllCategories()
        val hasPin = !linkkuPrefs.getString("lk_pin", null).isNullOrBlank()
        val extraNormal = LinkkuHelpers.parseTags(linkkuPrefs.getString("lk_tags_normal", "[]").orEmpty())
        val extraPriv = LinkkuHelpers.parseTags(linkkuPrefs.getString("lk_tags_priv", "[]").orEmpty())
        val linkkuState = LinkkuUiState(
            links = links,
            categories = linkkuCats,
            extraTagsNormal = extraNormal,
            extraTagsPriv = extraPriv,
            hasPin = hasPin
        )

        val ideas = db.idekuDao().getAll()
        val idekuCatsRaw = idekuPrefs.getString("ik_categories", null)
        val idekuCats = if (!idekuCatsRaw.isNullOrBlank()) {
            decodeOrDefault<List<String>?>(idekuCatsRaw, null) {
                IdekuHelpers.json.decodeFromString<List<String>>(it)
            }
                ?.filter { it.isNotBlank() }
                ?.ifEmpty { IdekuHelpers.DEFAULT_CATEGORIES }
                ?: IdekuHelpers.DEFAULT_CATEGORIES
        } else {
            IdekuHelpers.DEFAULT_CATEGORIES
        }
        val modeName = idekuPrefs.getString("ik_view_mode", IdekuViewMode.GROUP.name)
        val viewMode = try {
            IdekuViewMode.valueOf(modeName ?: IdekuViewMode.GROUP.name)
        } catch (_: IllegalArgumentException) {
            IdekuViewMode.GROUP
        }
        val idekuState = IdekuUiState(
            ideas = ideas,
            categories = idekuCats,
            wishlists = wishlists,
            viewMode = viewMode
        )

        val dailyOsDao = db.dailyOsDao()
        val habits = dailyOsDao.getAllHabits()
        val todos = dailyOsDao.getAllTodos()
        val dark = dailyOsPrefs.getBoolean("do_dark_theme", false)
        val doneOpen = dailyOsPrefs.getBoolean("do_done_open", true)
        val notifHabit = dailyOsPrefs.getString("do_notif_habit", "07:00") ?: "07:00"
        val notifTodo = dailyOsPrefs.getString("do_notif_todo", "15:00") ?: "15:00"
        val memDate = dailyOsPrefs.getString("do_memory_date", "") ?: ""
        val memRaw = dailyOsPrefs.getString("do_coach_memory", null)
        val coachMemory = if (!memRaw.isNullOrBlank()) {
            decodeOrDefault<DailyOsCoachMemoryDto?>(memRaw, null) {
                DailyOsHelpers.json.decodeFromString<DailyOsCoachMemoryDto>(it)
            }
        } else null
        val dailyOsState = DailyOsUiState(
            habits = habits,
            todos = todos,
            coachMemory = coachMemory,
            memoryDate = memDate,
            notifHabitTime = notifHabit,
            notifTodoTime = notifTodo,
            isDarkTheme = dark,
            doneSectionOpen = doneOpen
        )

        val kontenKuDao = db.kontenKuDao()
        val kontenProfile = kontenKuDao.getProfileOnce() ?: ContentProfileEntity()
        val kontenItems = kontenKuDao.getAllItemsOnce()
        val kontenHooks = kontenKuDao.getAllHooksOnce()
        val kontenKuState = KontenKuUiState(
            profile = kontenProfile,
            items = kontenItems,
            hooks = kontenHooks
        )

        SubAppContextSnapshot(
            totalKronikCount = kronikCount,
            cuciMoneyState = cuciMoneyState,
            linkkuState = linkkuState,
            idekuState = idekuState,
            dailyOsState = dailyOsState,
            kontenKuState = kontenKuState
        )
    }

    private inline fun <T> decodeOrDefault(
        raw: String,
        default: T,
        decode: (String) -> T
    ): T {
        return try {
            decode(raw)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            default
        }
    }

    companion object {
        fun resolveActiveBookId(books: List<CuciBookEntity>, savedBookId: Long): Long =
            if (books.any { it.id == savedBookId }) savedBookId else books.firstOrNull()?.id ?: 1L
    }
}
