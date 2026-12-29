package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.local.ChatDao
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.local.ChatSessionEntity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.CopyOnWriteArrayList

class RemSessionStoreTest {

    private val jakarta = ZoneId.of("Asia/Jakarta")

    @Test
    fun shouldRolloverSessionReturnsFalseWithoutUserTurn() {
        val last = ZonedDateTime.of(2026, 12, 5, 10, 0, 0, 0, jakarta).toInstant().toEpochMilli()
        val now = ZonedDateTime.of(2026, 12, 6, 18, 0, 0, 0, jakarta).toInstant().toEpochMilli()
        assertFalse(
            RemSessionStore.shouldRolloverSession(
                hasUserTurn = false,
                lastMsgAtMs = last,
                nowMs = now,
                zoneId = jakarta
            )
        )
    }

    @Test
    fun shouldRolloverSessionReturnsFalseUnderTwelveHours() {
        val last = ZonedDateTime.of(2026, 12, 6, 10, 0, 0, 0, jakarta).toInstant().toEpochMilli()
        val now = ZonedDateTime.of(2026, 12, 6, 21, 59, 0, 0, jakarta).toInstant().toEpochMilli()
        assertFalse(
            RemSessionStore.shouldRolloverSession(
                hasUserTurn = true,
                lastMsgAtMs = last,
                nowMs = now,
                zoneId = jakarta
            )
        )
    }

    @Test
    fun shouldRolloverSessionReturnsTrueAtTwelveHoursOrMore() {
        val last = ZonedDateTime.of(2026, 12, 6, 9, 0, 0, 0, jakarta).toInstant().toEpochMilli()
        val now = ZonedDateTime.of(2026, 12, 6, 21, 0, 0, 0, jakarta).toInstant().toEpochMilli()
        assertTrue(
            RemSessionStore.shouldRolloverSession(
                hasUserTurn = true,
                lastMsgAtMs = last,
                nowMs = now,
                zoneId = jakarta
            )
        )
    }

    @Test
    fun shouldRolloverSessionKeepsSameSessionAcrossMidnightWhenUnderTwelveHours() {
        val last = ZonedDateTime.of(2026, 12, 6, 23, 30, 0, 0, jakarta).toInstant().toEpochMilli()
        val now = ZonedDateTime.of(2026, 12, 7, 0, 15, 0, 0, jakarta).toInstant().toEpochMilli()
        assertFalse(
            RemSessionStore.shouldRolloverSession(
                hasUserTurn = true,
                lastMsgAtMs = last,
                nowMs = now,
                zoneId = jakarta
            )
        )
    }

    @Test
    fun buildGreetingMessageAdaptsToTimeOfDayAndProfileName() {
        val morning = RemSessionStore.buildGreetingMessage("Wisnu", hour = 8)
        assertTrue(morning.contains("Selamat pagi, Tuan Wisnu"))

        val afternoon = RemSessionStore.buildGreetingMessage("Wisnu", hour = 13)
        assertTrue(afternoon.contains("Selamat siang, Tuan Wisnu"))

        val evening = RemSessionStore.buildGreetingMessage("", hour = 16)
        assertTrue(evening.contains("Selamat sore, Tuan."))

        val night = RemSessionStore.buildGreetingMessage("Wisnu", hour = 22)
        assertTrue(night.contains("Selamat malam, Tuan Wisnu"))
    }

    @Test
    fun ensureSessionGreetingIfEmptySeedsOnceEvenUnderConcurrentCalls() = runBlocking {
        val storedMessages = CopyOnWriteArrayList<ChatMessageEntity>()
        val session = ChatSessionEntity(id = 5L, title = "Obrolan Baru")
        val chatDao = Proxy.newProxyInstance(
            ChatDao::class.java.classLoader,
            arrayOf(ChatDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getSessionById" -> if ((args?.firstOrNull() as? Long) == 5L) session else null
                "countBySession" -> storedMessages.count { it.sessionId == (args?.firstOrNull() as? Long) }
                "insert" -> {
                    val msg = args?.firstOrNull() as ChatMessageEntity
                    storedMessages.add(msg.copy(id = storedMessages.size + 1L))
                    storedMessages.size.toLong()
                }
                else -> null
            }
        } as ChatDao

        val results = (1..8).map {
            async {
                RemSessionStore.ensureSessionGreetingIfEmpty(
                    chatDao = chatDao,
                    sessionId = 5L,
                    profileName = "Wisnu"
                )
            }
        }.awaitAll()

        assertEquals(1, results.count { it })
        assertEquals(1, storedMessages.size)
        assertEquals("assistant", storedMessages.first().role)
    }

    @Test
    fun createSessionWithGreetingSkipsSecondGreetingIfSessionAlreadyPopulated() = runBlocking {
        val storedMessages = CopyOnWriteArrayList<ChatMessageEntity>()
        val chatDao = Proxy.newProxyInstance(
            ChatDao::class.java.classLoader,
            arrayOf(ChatDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "insertSession" -> 9L
                "countBySession" -> storedMessages.count { it.sessionId == (args?.firstOrNull() as? Long) }
                "insert" -> {
                    val msg = args?.firstOrNull() as ChatMessageEntity
                    storedMessages.add(msg.copy(id = storedMessages.size + 1L))
                    storedMessages.size.toLong()
                }
                else -> null
            }
        } as ChatDao

        val firstId = RemSessionStore.createSessionWithGreeting(chatDao, "Wisnu")
        assertEquals(9L, firstId)
        assertEquals(1, storedMessages.size)

        // Calling again when DAO reuses/returns an existing populated session ID must not duplicate greeting
        val secondId = RemSessionStore.createSessionWithGreeting(chatDao, "Wisnu")
        assertEquals(9L, secondId)
        assertEquals(1, storedMessages.size)
    }
}
