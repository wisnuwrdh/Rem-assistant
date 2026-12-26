package com.ecosystemku.assistant.domain.asisten

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickMentionCommandParserTest {

    @Test
    fun parsesAmbientPlayAndStopCommands() {
        assertEquals(
            QuickMentionParsedCommand.AmbientStop,
            QuickMentionParser.parse("@ambient stop")
        )
        assertEquals(
            QuickMentionParsedCommand.AmbientStop,
            QuickMentionParser.parse("@AMBIENT matikan")
        )
        val play = QuickMentionParser.parse("@ambient hujan 30m")
        assertEquals(
            QuickMentionParsedCommand.AmbientPlay(query = "hujan", durationMinutes = 30),
            play
        )
        val hours = QuickMentionParser.parse("@ambient fokus kafe 1 jam")
        assertEquals(
            QuickMentionParsedCommand.AmbientPlay(query = "fokus kafe", durationMinutes = 60),
            hours
        )
        assertNull(QuickMentionParser.parse("halo rem"))
    }

    @Test
    fun parsesTodoAddPriorityDeadlineAndDoneCommands() {
        assertEquals(
            QuickMentionParsedCommand.TodoAdd(title = "Beli galon", priority = "normal", deadline = ""),
            QuickMentionParser.parse("@todo Beli galon")
        )
        assertEquals(
            QuickMentionParsedCommand.TodoAdd(title = "Kirim laporan", priority = "urgent", deadline = "2026-12-27"),
            QuickMentionParser.parse("@todo Kirim laporan !urgent 2026-12-27")
        )
        assertEquals(
            QuickMentionParsedCommand.TodoAdd(title = "Review kode 2026-13-99", priority = "soon", deadline = ""),
            QuickMentionParser.parse("@todo Review kode !segera 2026-13-99")
        )
        assertEquals(
            QuickMentionParsedCommand.TodoDone(query = "laporan"),
            QuickMentionParser.parse("@todo done laporan")
        )
        assertTrue(QuickMentionParser.parse("@todo   ") is QuickMentionParsedCommand.TodoInvalid)
        assertTrue(QuickMentionParser.parse("@todo done  ") is QuickMentionParsedCommand.TodoInvalid)
    }

    @Test
    fun parsesHabitCheckCommand() {
        assertEquals(
            QuickMentionParsedCommand.HabitCheck(query = "Olahraga pagi"),
            QuickMentionParser.parse("@habit Olahraga pagi")
        )
        assertTrue(QuickMentionParser.parse("@habit") is QuickMentionParsedCommand.HabitInvalid)
    }

    @Test
    fun parsesCuciTransactionsWithDirectionAccountCategoryAndAmountFormats() {
        assertEquals(
            QuickMentionParsedCommand.CuciAdd(
                direction = "out",
                amount = 25_000L,
                title = "kopi",
                accountHint = "",
                categoryHint = ""
            ),
            QuickMentionParser.parse("@cuci 25k kopi")
        )
        assertEquals(
            QuickMentionParsedCommand.CuciAdd(
                direction = "in",
                amount = 500_000L,
                title = "freelance",
                accountHint = "seabank",
                categoryHint = "gaji"
            ),
            QuickMentionParser.parse("@cuci in 500k freelance @seabank #gaji")
        )
        assertEquals(
            QuickMentionParsedCommand.CuciAdd(
                direction = "out",
                amount = 25_000L,
                title = "makan siang",
                accountHint = "dana",
                categoryHint = ""
            ),
            QuickMentionParser.parse("@cuci out Rp 25.000 makan siang @dana")
        )
        assertEquals(
            QuickMentionParsedCommand.CuciAdd(
                direction = "out",
                amount = 1_500_000L,
                title = "servis motor",
                accountHint = "",
                categoryHint = "transportasi"
            ),
            QuickMentionParser.parse("@cuci servis motor 1.5jt #transportasi")
        )
        assertEquals(
            QuickMentionParsedCommand.CuciAdd(
                direction = "out",
                amount = 15_000L,
                title = "Pengeluaran cepat",
                accountHint = "",
                categoryHint = ""
            ),
            QuickMentionParser.parse("@cuci 15k")
        )
        assertTrue(QuickMentionParser.parse("@cuci kopi tanpa angka") is QuickMentionParsedCommand.CuciInvalid)
    }
}
