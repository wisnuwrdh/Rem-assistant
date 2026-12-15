package com.ecosystemku.assistant.domain.asisten

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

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
    fun shouldRolloverSessionReturnsFalseOnSameDayUnderFiveHours() {
        val last = ZonedDateTime.of(2026, 12, 6, 10, 0, 0, 0, jakarta).toInstant().toEpochMilli()
        val now = ZonedDateTime.of(2026, 12, 6, 14, 59, 0, 0, jakarta).toInstant().toEpochMilli()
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
    fun shouldRolloverSessionReturnsTrueAtFiveHoursOrMore() {
        val last = ZonedDateTime.of(2026, 12, 6, 9, 0, 0, 0, jakarta).toInstant().toEpochMilli()
        val now = ZonedDateTime.of(2026, 12, 6, 14, 0, 0, 0, jakarta).toInstant().toEpochMilli()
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
    fun shouldRolloverSessionReturnsTrueWhenCalendarDateChanged() {
        val last = ZonedDateTime.of(2026, 12, 6, 23, 30, 0, 0, jakarta).toInstant().toEpochMilli()
        val now = ZonedDateTime.of(2026, 12, 7, 0, 15, 0, 0, jakarta).toInstant().toEpochMilli()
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
}
