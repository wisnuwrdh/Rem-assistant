package com.ecosystemku.assistant.domain.asisten

import android.content.SharedPreferences
import com.ecosystemku.assistant.data.local.AssistantDatabase
import com.ecosystemku.assistant.data.local.ChatDao
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.local.ChatSessionEntity
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciSavingsHistoryDto
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.CuciWishlistEntity
import com.ecosystemku.assistant.data.local.IdekuIdeaEntity
import com.ecosystemku.assistant.data.local.SkillJsonListCodec
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import java.time.Instant
import java.time.ZoneId

/**
 * Helper bersama untuk resolusi sesi aktif, aturan rollover (jeda >= 5 jam / ganti hari),
 * serta sinkronisasi dan mutasi Wishlist antara IdeKu dan CuciMoney+ agar [AsistenViewModel]
 * dan [com.ecosystemku.assistant.ui.assist.AssistOverlayViewModel] memakai perilaku yang konsisten.
 */
object RemSessionStore {

    const val PREF_ACTIVE_SESSION_ID = "asisten_current_session_id"
    private const val SESSION_ROLLOVER_GAP_HOURS = 5L
    private val sessionMutex = Mutex()

    fun buildGreetingMessage(
        profileName: String,
        hour: Int = java.time.LocalDateTime.now().hour
    ): String {
        val name = profileName.trim()
        val salutation = if (name.isNotBlank()) "Tuan $name" else "Tuan"
        return when (hour) {
            in 4..10 -> "Selamat pagi, $salutation. Ada yang ingin kita kerjakan atau catat pagi ini?"
            in 11..14 -> "Selamat siang, $salutation. Ada yang bisa Rem bantu bereskan hari ini?"
            in 15..17 -> "Selamat sore, $salutation. Bagaimana harinya? Rem siap mendengarkan atau membantu."
            else -> "Selamat malam, $salutation. Ada yang ingin dicatat atau dibahas sebelum istirahat?"
        }
    }

    fun shouldRolloverSession(
        hasUserTurn: Boolean,
        lastMsgAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (!hasUserTurn || lastMsgAtMs <= 0L) return false
        val lastDate = Instant.ofEpochMilli(lastMsgAtMs).atZone(zoneId).toLocalDate()
        val todayDate = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val gapHours = (nowMs - lastMsgAtMs) / (1000L * 60L * 60L)
        return lastDate != todayDate || gapHours >= SESSION_ROLLOVER_GAP_HOURS
    }

    suspend fun createSessionWithGreeting(
        chatDao: ChatDao,
        profileName: String,
        title: String = "Obrolan Baru",
        initialActiveSkills: List<String> = emptyList()
    ): Long = sessionMutex.withLock {
        createSessionWithGreetingLocked(
            chatDao = chatDao,
            profileName = profileName,
            title = title,
            initialActiveSkills = initialActiveSkills
        )
    }

    private suspend fun createSessionWithGreetingLocked(
        chatDao: ChatDao,
        profileName: String,
        title: String = "Obrolan Baru",
        initialActiveSkills: List<String> = emptyList()
    ): Long {
        val now = System.currentTimeMillis()
        val sessionId = chatDao.insertSession(
            ChatSessionEntity(
                title = title,
                createdAt = now,
                updatedAt = now,
                activeSkillIdsJson = SkillJsonListCodec.encode(initialActiveSkills)
            )
        )
        if (chatDao.countBySession(sessionId) == 0) {
            chatDao.insert(
                ChatMessageEntity(
                    role = "assistant",
                    content = buildGreetingMessage(profileName),
                    createdAt = now,
                    sessionId = sessionId
                )
            )
        }
        return sessionId
    }

    /**
     * Memastikan sapaan awal hanya disisipkan satu kali ketika sesi benar-benar masih kosong di DB
     * (menghindari duplikasi sapaan akibat race `Flow.combine` atau pemanggilan serentak).
     */
    suspend fun ensureSessionGreetingIfEmpty(
        chatDao: ChatDao,
        sessionId: Long,
        profileName: String
    ): Boolean = sessionMutex.withLock {
        if (sessionId <= 0L) return@withLock false
        if (chatDao.getSessionById(sessionId) == null) return@withLock false
        if (chatDao.countBySession(sessionId) > 0) return@withLock false
        chatDao.insert(
            ChatMessageEntity(
                role = "assistant",
                content = buildGreetingMessage(profileName),
                sessionId = sessionId
            )
        )
        true
    }

    suspend fun resolveOrCreateActiveSessionId(
        asistenPrefs: SharedPreferences,
        chatDao: ChatDao,
        profileName: String
    ): Long = sessionMutex.withLock {
        val existingSessions = chatDao.getAllSessions()
        val savedId = asistenPrefs.getLong(PREF_ACTIVE_SESSION_ID, 0L)
        var activeId = existingSessions.firstOrNull { it.id == savedId }?.id
            ?: existingSessions.firstOrNull()?.id
            ?: 0L

        if (activeId == 0L) {
            activeId = createSessionWithGreetingLocked(chatDao, profileName)
        } else {
            val hasUserTurn = chatDao.countBySessionAndRole(activeId, "user") > 0
            val lastMsgAt = chatDao.getLatestCreatedAtBySession(activeId) ?: 0L
            if (shouldRolloverSession(hasUserTurn, lastMsgAt)) {
                activeId = createSessionWithGreetingLocked(chatDao, profileName)
            }
        }

        asistenPrefs.edit().putLong(PREF_ACTIVE_SESSION_ID, activeId).apply()
        activeId
    }

    suspend fun syncIdekuWishlistToCuciMoney(
        db: AssistantDatabase,
        item: IdekuIdeaEntity
    ) {
        if (item.type != "Wishlist") return
        val cuciMoneyDao = db.cuciMoneyDao()
        val idStr = item.id.toString()
        val existing = cuciMoneyDao.getWishlistById(idStr)
            ?: cuciMoneyDao.getWishlistById("wish_${item.id}")
            ?: cuciMoneyDao.getAllWishlists().firstOrNull { it.title.equals(item.title, ignoreCase = true) }
        val wishId = existing?.id ?: idStr
        cuciMoneyDao.upsertWishlist(
            CuciWishlistEntity(
                id = wishId,
                title = item.title,
                price = item.price,
                priority = item.priority,
                image = item.image.ifBlank { "bag" },
                status = item.status,
                saved = existing?.saved ?: 0L,
                realizedAt = existing?.realizedAt,
                realizedAmount = existing?.realizedAmount ?: 0L,
                historyJson = existing?.historyJson ?: "[]",
                createdAt = existing?.createdAt ?: item.createdAt
            )
        )
    }

    suspend fun markMatchingIdekuWishlistDone(
        db: AssistantDatabase,
        title: String,
        wishId: String
    ) {
        val idekuDao = db.idekuDao()
        val idNum = wishId.removePrefix("wish_").toLongOrNull()
        val ideas = idekuDao.getAll()
        val target = (if (idNum != null) ideas.firstOrNull { it.id == idNum && it.type == "Wishlist" } else null)
            ?: ideas.firstOrNull { it.type == "Wishlist" && it.title.equals(title, ignoreCase = true) && it.status != "Selesai" }
            ?: ideas.firstOrNull { it.type == "Wishlist" && it.title.contains(title, ignoreCase = true) && it.status != "Selesai" }
        if (target != null && target.status != "Selesai") {
            idekuDao.upsert(target.copy(status = "Selesai"))
        }
    }

    suspend fun depositToWishlist(
        cuciPrefs: SharedPreferences,
        db: AssistantDatabase,
        wishId: String,
        accountId: Long,
        amount: Long,
        bookIdOverride: Long? = null
    ): String? {
        if (amount <= 0L) return "Nominal setoran harus lebih dari 0"
        val cuciMoneyDao = db.cuciMoneyDao()
        val wish = cuciMoneyDao.getWishlistById(wishId) ?: return "Wishlist tidak ditemukan"
        val srcAcc = cuciMoneyDao.getAccountById(accountId) ?: return "Akun sumber tidak ditemukan"
        var savingsAcc = cuciMoneyDao.getAllAccounts().firstOrNull { it.isSavings }
        if (savingsAcc == null) {
            savingsAcc = CuciAccountEntity(
                id = CuciMoneyHelpers.generateId(),
                name = "Tabungan",
                type = "saving",
                icon = "🐷",
                balance = 0L,
                notes = "Tabungan Wishlist",
                useInBook = false,
                includeAsset = true,
                isSavings = true
            )
            cuciMoneyDao.upsertAccount(savingsAcc)
        }
        val bookId = bookIdOverride ?: cuciPrefs.getLong("cm_book_id", 1L)
        val pairId = CuciMoneyHelpers.generateId()
        val today = CuciMoneyHelpers.todayDateStr()
        val now = System.currentTimeMillis()
        val outTrx = CuciTransactionEntity(
            id = pairId,
            bookId = bookId,
            title = "Tabungan: ${wish.title}",
            amount = amount,
            direction = "out",
            categoryId = 12L,
            accountId = srcAcc.id,
            date = today,
            memberId = "m1",
            transferPair = pairId,
            savingsPot = wish.id,
            createdAt = now
        )
        val inTrx = CuciTransactionEntity(
            id = pairId + 1L,
            bookId = bookId,
            title = "Tabungan: ${wish.title}",
            amount = amount,
            direction = "in",
            categoryId = 12L,
            accountId = savingsAcc.id,
            date = today,
            memberId = "m1",
            transferPair = pairId,
            savingsPot = wish.id,
            createdAt = now + 1L
        )
        cuciMoneyDao.upsertTransactions(listOf(outTrx, inTrx))
        cuciMoneyDao.adjustAccountBalance(srcAcc.id, -amount)
        cuciMoneyDao.adjustAccountBalance(savingsAcc.id, amount)

        val hist = CuciMoneyHelpers.parseWishlistHistory(wish.historyJson) + CuciSavingsHistoryDto(
            id = pairId,
            type = "in",
            amount = amount,
            date = today,
            accountId = srcAcc.id,
            accountName = srcAcc.name,
            ts = now,
            trxIds = listOf(outTrx.id, inTrx.id)
        )
        cuciMoneyDao.upsertWishlist(
            wish.copy(
                saved = wish.saved + amount,
                historyJson = CuciMoneyHelpers.encodeWishlistHistory(hist)
            )
        )
        return null
    }

    suspend fun withdrawWishlist(
        cuciPrefs: SharedPreferences,
        db: AssistantDatabase,
        wishId: String,
        accountId: Long,
        realize: Boolean,
        markDone: Boolean,
        bookIdOverride: Long? = null
    ): String? {
        val cuciMoneyDao = db.cuciMoneyDao()
        val wish = cuciMoneyDao.getWishlistById(wishId) ?: return "Wishlist tidak ditemukan"
        val amt = wish.saved
        if (amt <= 0L) return "Saldo tabungan wishlist ini kosong"
        val dstAcc = cuciMoneyDao.getAccountById(accountId) ?: return "Akun tujuan tidak ditemukan"
        val savingsAcc = cuciMoneyDao.getAllAccounts().firstOrNull { it.isSavings }
            ?: return "Akun Tabungan tidak ditemukan"

        val bookId = bookIdOverride ?: cuciPrefs.getLong("cm_book_id", 1L)
        val pairId = CuciMoneyHelpers.generateId()
        val today = CuciMoneyHelpers.todayDateStr()
        val now = System.currentTimeMillis()
        val label = if (realize) "Cairkan Tabungan: ${wish.title}" else "Batal Tabungan: ${wish.title}"
        val outTrx = CuciTransactionEntity(
            id = pairId,
            bookId = bookId,
            title = label,
            amount = amt,
            direction = "out",
            categoryId = 12L,
            accountId = savingsAcc.id,
            date = today,
            memberId = "m1",
            transferPair = pairId,
            savingsPot = wish.id,
            createdAt = now
        )
        val inTrx = CuciTransactionEntity(
            id = pairId + 1L,
            bookId = bookId,
            title = label,
            amount = amt,
            direction = "in",
            categoryId = 12L,
            accountId = dstAcc.id,
            date = today,
            memberId = "m1",
            transferPair = pairId,
            savingsPot = wish.id,
            createdAt = now + 1L
        )
        cuciMoneyDao.upsertTransactions(listOf(outTrx, inTrx))
        cuciMoneyDao.adjustAccountBalance(savingsAcc.id, -amt)
        cuciMoneyDao.adjustAccountBalance(dstAcc.id, amt)

        val hist = CuciMoneyHelpers.parseWishlistHistory(wish.historyJson) + CuciSavingsHistoryDto(
            id = pairId,
            type = "out",
            kind = if (realize) "realize" else "cancel",
            amount = amt,
            date = today,
            accountId = dstAcc.id,
            accountName = dstAcc.name,
            ts = now,
            trxIds = listOf(outTrx.id, inTrx.id)
        )
        val nextStatus = if (realize && markDone) "Selesai" else wish.status
        cuciMoneyDao.upsertWishlist(
            wish.copy(
                saved = 0L,
                status = nextStatus,
                realizedAt = if (realize) now else wish.realizedAt,
                realizedAmount = if (realize) amt else wish.realizedAmount,
                historyJson = CuciMoneyHelpers.encodeWishlistHistory(hist)
            )
        )
        if (realize && markDone) {
            markMatchingIdekuWishlistDone(db, wish.title, wish.id)
        }
        return null
    }

    fun saveLastAccForBook(cuciPrefs: SharedPreferences, bookId: Long, accId: Long) {
        val raw = cuciPrefs.getString("cm_last_acc", "{}").orEmpty()
        val cur = runCatching {
            CuciMoneyHelpers.json.decodeFromString<Map<Long, Long>>(raw)
        }.getOrDefault(emptyMap()).toMutableMap()
        cur[bookId] = accId
        val encoded = runCatching { CuciMoneyHelpers.json.encodeToString(cur) }.getOrDefault("{}")
        cuciPrefs.edit().putString("cm_last_acc", encoded).apply()
    }

    fun createWishlistCallbacks(
        cuciPrefs: SharedPreferences,
        db: AssistantDatabase,
        onLastAccSaved: (() -> Unit)? = null
    ): ActionWishlistCallbacks = object : ActionWishlistCallbacks {
        override suspend fun syncIdekuWishlistToCuciMoney(item: IdekuIdeaEntity) {
            RemSessionStore.syncIdekuWishlistToCuciMoney(db, item)
        }

        override suspend fun markMatchingIdekuWishlistDone(title: String, wishId: String) {
            RemSessionStore.markMatchingIdekuWishlistDone(db, title, wishId)
        }

        override suspend fun depositToWishlist(
            wishId: String,
            accountId: Long,
            amount: Long,
            bookIdOverride: Long?
        ): String? = RemSessionStore.depositToWishlist(
            cuciPrefs = cuciPrefs,
            db = db,
            wishId = wishId,
            accountId = accountId,
            amount = amount,
            bookIdOverride = bookIdOverride
        )

        override suspend fun withdrawWishlist(
            wishId: String,
            accountId: Long,
            realize: Boolean,
            markDone: Boolean,
            bookIdOverride: Long?
        ): String? = RemSessionStore.withdrawWishlist(
            cuciPrefs = cuciPrefs,
            db = db,
            wishId = wishId,
            accountId = accountId,
            realize = realize,
            markDone = markDone,
            bookIdOverride = bookIdOverride
        )

        override fun saveLastAccForBook(bookId: Long, accId: Long) {
            RemSessionStore.saveLastAccForBook(cuciPrefs, bookId, accId)
            onLastAccSaved?.invoke()
        }
    }
}
