package com.ecosystemku.assistant.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SseTagParserTest {

    @Test
    fun discussionAboutJournalDoesNotTriggerOpenKronik() {
        assertFalse(SseTagParser.shouldAllowOpenApp("Ayo bahas jurnal aku kemarin", "kronik"))
        assertFalse(SseTagParser.shouldAllowOpenApp("Tolong bacakan jurnal terbaruku", "kronik"))
        assertFalse(SseTagParser.shouldAllowOpenApp("Catat di jurnal kalau hari ini capek banget", "kronik"))
        assertFalse(SseTagParser.shouldAllowOpenApp("Jangan buka kronik, bahas di sini aja", "kronik"))
        assertFalse(SseTagParser.shouldAllowOpenApp("Lihat jurnal aku minggu lalu dong", "kronik"))
    }

    @Test
    fun discussionAboutOtherModulesDoesNotTriggerOpenApp() {
        assertFalse(SseTagParser.shouldAllowOpenApp("Analisis pengeluaran keuanganku bulan ini", "cucimoney"))
        assertFalse(SseTagParser.shouldAllowOpenApp("Apa saja daftar wishlist atau ideku?", "ideku"))
        assertFalse(SseTagParser.shouldAllowOpenApp("Cek streak habit dan to-do hari ini", "dailyos"))
        assertFalse(SseTagParser.shouldAllowOpenApp("Simpan link ini https://example.com ke bookmark", "linkku"))
        assertFalse(SseTagParser.shouldAllowOpenApp("Gk usah buka dompet cucimoney", "cucimoney"))
    }

    @Test
    fun explicitOpenCommandsAreAllowedForAllFiveModules() {
        assertTrue(SseTagParser.shouldAllowOpenApp("Buka Kronik sekarang", "kronik"))
        assertTrue(SseTagParser.shouldAllowOpenApp("Bukain halaman jurnal dong", "kronik"))
        assertTrue(SseTagParser.shouldAllowOpenApp("Open CuciMoney+", "cucimoney"))
        assertTrue(SseTagParser.shouldAllowOpenApp("Masuk ke menu keuangan", "cucimoney"))
        assertTrue(SseTagParser.shouldAllowOpenApp("Tampilkan halaman IdeKu", "ideku"))
        assertTrue(SseTagParser.shouldAllowOpenApp("Pindah ke Daily OS", "dailyos"))
        assertTrue(SseTagParser.shouldAllowOpenApp("Buka LinkKu", "linkku"))
    }

    @Test
    fun kronikEditDeleteAndArchiveTagsAreParsedCorrectly() {
        val editParsed = SseTagParser.parseFinal(
            "Siap, jurnal diperbarui. [KRONIK:EDIT|abc123|Judul Baru|Isi baru nih|Fokus|2026-11-20] [EXPR:smile]"
        )
        assertEquals("Siap, jurnal diperbarui.", editParsed.cleanText)
        assertEquals(1, editParsed.kronikActions.size)
        val edit = editParsed.kronikActions.first() as SseTagParser.KronikChatAction.EditEntry
        assertEquals("abc123", edit.target)
        assertEquals("Judul Baru", edit.title)
        assertEquals("Isi baru nih", edit.content)
        assertEquals("Fokus", edit.mood)
        assertEquals("2026-11-20", edit.date)

        val clearMoodParsed = SseTagParser.parseFinal(
            "Mood dihapus. [KRONIK:EDIT|abc123|||-|] [EXPR:none]"
        )
        val clearMood = clearMoodParsed.kronikActions.first() as SseTagParser.KronikChatAction.EditEntry
        assertEquals("__CLEAR__", clearMood.mood)

        val delParsed = SseTagParser.parseFinal(
            "Oke dihapus. [KRONIK:DEL|abc123] [EXPR:none]"
        )
        val del = delParsed.kronikActions.first() as SseTagParser.KronikChatAction.DeleteEntry
        assertEquals("abc123", del.target)
        assertFalse(del.archiveOnly)

        val archParsed = SseTagParser.parseFinal(
            "Diarsipkan ya. [KRONIK:ARCHIVE|abc123] [EXPR:none]"
        )
        val arch = archParsed.kronikActions.first() as SseTagParser.KronikChatAction.DeleteEntry
        assertEquals("abc123", arch.target)
        assertTrue(arch.archiveOnly)

        val invalidEdit = SseTagParser.parseFinal("[KRONIK:EDIT|abc123||||]")
        assertNull(invalidEdit.kronikActions.firstOrNull())
    }

    @Test
    fun idekuSearchQueryParsesNaturalAndStructuredFilters() {
        val natural = SseTagParser.parseIdekuSearchQuery("Idea Belum")
        assertEquals("Idea", natural.type)
        assertEquals("Belum", natural.status)
        assertEquals("", natural.query)

        val naturalWish = SseTagParser.parseIdekuSearchQuery("daftar wishlist")
        assertEquals("Wishlist", naturalWish.type)
        assertEquals("", naturalWish.query)

        val structured = SseTagParser.parseIdekuSearchQuery("type=Idea;status=Belum;pri=Penting;cat=Bisnis;q=saas")
        assertEquals("Idea", structured.type)
        assertEquals("Belum", structured.status)
        assertEquals("Penting", structured.priority)
        assertEquals("Bisnis", structured.category)
        assertEquals("saas", structured.query)
    }

    @Test
    fun kgUpdateArchiveAndMergeTagsAreParsedAndStripped() {
        val raw = "Oke dicatat. [KG:UPDATE|Begadang|Tidur teratur|Tidur jam 10|KEBIASAAN|konsisten] " +
            "[KG:ARCHIVE|Panik deadline|sudah diatasi] " +
            "[KG:MERGE|Stres uang|Tekanan finansial|sama arti] [EXPR:smile]"
        assertEquals("Oke dicatat.", SseTagParser.visibleTextDuringStream(raw))
        val parsed = SseTagParser.parseFinal(raw)
        assertEquals("Oke dicatat.", parsed.cleanText)
        assertEquals(3, parsed.kgActions.size)

        val upd = parsed.kgActions[0] as SseTagParser.KgChatAction.UpdateNode
        assertEquals("Begadang", upd.target)
        assertEquals("Tidur teratur", upd.newLabel)
        assertEquals("Tidur jam 10", upd.newSummary)
        assertEquals("KEBIASAAN", upd.newType)
        assertEquals("konsisten", upd.reason)

        val arch = parsed.kgActions[1] as SseTagParser.KgChatAction.ArchiveNode
        assertEquals("Panik deadline", arch.target)
        assertEquals("sudah diatasi", arch.reason)

        val merge = parsed.kgActions[2] as SseTagParser.KgChatAction.MergeNodes
        assertEquals("Stres uang", merge.sourceTarget)
        assertEquals("Tekanan finansial", merge.destinationTarget)
        assertEquals("sama arti", merge.reason)
    }

    @Test
    fun kronikMergeAndIdekuArchiveMergeTagsAreParsedCorrectly() {
        val parsed = SseTagParser.parseFinal(
            "Siap digabung. [KRONIK:MERGE|Catatan Lama|Catatan Utama] " +
                "[IDEKU:ARCHIVE|Drone Mini] [IDEKU:MERGE|App Catatan v1|App Catatan] [EXPR:happy]"
        )
        assertEquals("Siap digabung.", parsed.cleanText)

        val kronikMerge = parsed.kronikActions.first() as SseTagParser.KronikChatAction.MergeEntries
        assertEquals("Catatan Lama", kronikMerge.sourceTarget)
        assertEquals("Catatan Utama", kronikMerge.destinationTarget)

        assertEquals(2, parsed.idekuActions.size)
        val idekuArchive = parsed.idekuActions[0] as SseTagParser.IdekuChatAction.ArchiveItem
        assertEquals("Drone Mini", idekuArchive.target)
        val idekuMerge = parsed.idekuActions[1] as SseTagParser.IdekuChatAction.MergeItems
        assertEquals("App Catatan v1", idekuMerge.sourceTarget)
        assertEquals("App Catatan", idekuMerge.destinationTarget)
    }

    @Test
    fun cuciAddSupportsPemasukanAliasAndShorthandAmounts() {
        val parsed = SseTagParser.parseFinal(
            "Sudah Rem catat pemasukan. [CUCI:ADD|pemasukan|50rb|Bonus Proyek|Bonus|Dana Cash|Personal] [EXPR:smile]"
        )
        assertTrue(parsed.hasAnyWriteAction())
        assertEquals(1, parsed.cuciActions.size)
        val add = parsed.cuciActions.first() as SseTagParser.CuciChatAction.AddTransaction
        assertEquals("in", add.direction)
        assertEquals(50_000L, add.amount)
        assertEquals("Bonus Proyek", add.title)
        assertEquals("Personal", add.bookName)

        assertEquals(1_500_000L, SseTagParser.parseAmountRupiah("1.5jt"))
        assertEquals(50_000L, SseTagParser.parseAmountRupiah("Rp 50.000,00"))
        assertNull(SseTagParser.parseAmountRupiah("Bank 1"))
    }

    @Test
    fun claimsActionPerformedDetectsUnbackedPersistenceClaimsWithoutFalsePositives() {
        assertTrue(SseTagParser.claimsActionPerformed("Sudah Rem catat pemasukan Rp50.000 ke buku Personal."))
        assertTrue(SseTagParser.claimsActionPerformed("Catatan sudah tersimpan di Kronik ya."))
        assertTrue(SseTagParser.claimsActionPerformed("Oke, sudah masuk ke buku Personal."))
        assertTrue(SseTagParser.claimsActionPerformed("Sudah Rem catat. Mau Rem catat yang lain?"))

        assertFalse(SseTagParser.claimsActionPerformed("Transaksi itu belum dicatat di buku Personal."))
        assertFalse(SseTagParser.claimsActionPerformed("Mau Rem catat ke buku Personal sekarang?"))
        assertFalse(SseTagParser.claimsActionPerformed("Rem ikut lega dengar itu, Tuan."))

        val noWrite = SseTagParser.parseFinal("Sudah Rem catat pemasukan. [EXPR:smile]")
        assertFalse(noWrite.hasAnyWriteAction())
        assertTrue(SseTagParser.claimsActionPerformed(noWrite.cleanText))
    }

    @Test
    fun cuciSearchSupportsYearMonthRangesAndNaturalIndonesianMonths() {
        val structured = SseTagParser.parseCuciSearchQuery("book=Personal;from=2026-07;to=2026-11;dir=in", defaultYear = 2026)
        assertTrue(structured.isStructured)
        assertEquals("Personal", structured.book)
        assertEquals("2026-07-01", structured.fromDate)
        assertEquals("2026-11-30", structured.toDate)
        assertEquals("in", structured.direction)

        val rangeMonth = SseTagParser.parseCuciSearchQuery("month=2026-07..2026-11;dir=in", defaultYear = 2026)
        assertTrue(rangeMonth.isStructured)
        assertEquals("2026-07-01", rangeMonth.fromDate)
        assertEquals("2026-11-30", rangeMonth.toDate)

        val natural = SseTagParser.parseCuciSearchQuery("pemasukan juli sampai november", defaultYear = 2026)
        assertTrue(natural.isStructured)
        assertEquals("in", natural.direction)
        assertEquals("2026-07-01", natural.fromDate)
        assertEquals("2026-11-30", natural.toDate)
        assertEquals("", natural.query)

        val plain = SseTagParser.parseCuciSearchQuery("kopi starbucks", defaultYear = 2026)
        assertFalse(plain.isStructured)
        assertEquals("kopi starbucks", plain.query)
    }

    @Test
    fun multipleSearchTagsAndStalledSearchAreDetected() {
        val multi = SseTagParser.parseFinal(
            "[SEARCH:cuci|month=2026-07;dir=in] [SEARCH:cuci|month=2026-08;dir=in]"
        )
        assertEquals(2, multi.searchActions.size)
        assertEquals("cuci", multi.searchActions[0].scope)
        assertEquals("month=2026-07;dir=in", multi.searchActions[0].query)
        assertEquals("month=2026-08;dir=in", multi.searchActions[1].query)

        assertTrue(SseTagParser.claimsPendingSearch("Bentar Tuan, Rem cari dulu ya."))
        assertTrue(SseTagParser.claimsPendingSearch("Sebentar Tuan, Rem cek dulu datanya."))
        assertFalse(SseTagParser.claimsPendingSearch("Sebentar, Rem cek totalnya Rp500.000."))
    }

    @Test
    fun dailyOsCheckTagParsesOptionalChecklistItem() {
        val plain = SseTagParser.parseFinal("Sip. [DAILYOS:CHECK|olahraga]")
        val plainAction = plain.dailyOsActions.single() as SseTagParser.DailyOsChatAction.CheckItem
        assertEquals("olahraga", plainAction.query)
        assertEquals("", plainAction.item)

        val withItem = SseTagParser.parseFinal("[DAILYOS:CHECK|hab_1|Minum air]")
        val itemAction = withItem.dailyOsActions.single() as SseTagParser.DailyOsChatAction.CheckItem
        assertEquals("hab_1", itemAction.query)
        assertEquals("Minum air", itemAction.item)
    }

    @Test
    fun dailyOsUncheckTagParsesOptionalChecklistItem() {
        val plain = SseTagParser.parseFinal("[DAILYOS:UNCHECK|todo_1]")
        val plainAction = plain.dailyOsActions.single() as SseTagParser.DailyOsChatAction.UncheckItem
        assertEquals("", plainAction.item)

        val withItem = SseTagParser.parseFinal("[DAILYOS:UNCHECK|todo_1|ts_2]")
        val itemAction = withItem.dailyOsActions.single() as SseTagParser.DailyOsChatAction.UncheckItem
        assertEquals("todo_1", itemAction.query)
        assertEquals("ts_2", itemAction.item)
    }

    @Test
    fun cuciTransferTagParsesValidTransferAndRejectsSameAccountOrInvalidAmount() {
        val parsed = SseTagParser.parseFinal(
            "Siap, sudah Rem pindah saldo. [CUCI:TRANSFER|250rb|Dompet|BCA|Personal|Tarik tunai] [EXPR:smile]"
        )
        assertEquals("Siap, sudah Rem pindah saldo.", parsed.cleanText)
        assertTrue(parsed.hasAnyWriteAction())
        val trf = parsed.cuciActions.single() as SseTagParser.CuciChatAction.Transfer
        assertEquals(250_000L, trf.amount)
        assertEquals("Dompet", trf.fromAccountName)
        assertEquals("BCA", trf.toAccountName)
        assertEquals("Personal", trf.bookName)
        assertEquals("Tarik tunai", trf.title)

        val withDate = SseTagParser.parseFinal("[CUCI:TRF|100k|BCA|OVO|2026-11-22]")
        val trfDate = withDate.cuciActions.single() as SseTagParser.CuciChatAction.Transfer
        assertEquals(100_000L, trfDate.amount)
        assertEquals("", trfDate.bookName)
        assertEquals("2026-11-22", trfDate.date)

        assertTrue(SseTagParser.parseFinal("[CUCI:TRANSFER|50000|BCA|bca]").cuciActions.isEmpty())
        assertTrue(SseTagParser.parseFinal("[CUCI:TRANSFER|0|BCA|OVO]").cuciActions.isEmpty())
        assertTrue(SseTagParser.parseFinal("[CUCI:TRANSFER|50000|BCA|]").cuciActions.isEmpty())

        assertTrue(SseTagParser.claimsActionPerformed("Sudah Rem transfer Rp50.000 ke BCA."))
        assertFalse(SseTagParser.claimsActionPerformed("Belum Rem transfer karena akun sama."))
    }

    @Test
    fun linkkuEditAndDeleteTagsParseClearTokensAndRejectUnsafeSchemes() {
        val editParsed = SseTagParser.parseFinal(
            "Bookmark diperbarui. [LINKKU:EDIT|lnk_1|Kotlin Coroutines|Panduan resmi|Reading|kotlin,async] [EXPR:smile]"
        )
        assertEquals("Bookmark diperbarui.", editParsed.cleanText)
        val edit = editParsed.linkkuActions.single() as SseTagParser.LinkkuChatAction.EditLink
        assertEquals("lnk_1", edit.target)
        assertEquals("Kotlin Coroutines", edit.title)
        assertEquals("Panduan resmi", edit.note)
        assertEquals("Reading", edit.category)
        assertEquals(listOf("kotlin", "async"), edit.tags)

        val clearParsed = SseTagParser.parseFinal("[LINKKU:EDIT|lnk_1||-|-|-]")
        val cleared = clearParsed.linkkuActions.single() as SseTagParser.LinkkuChatAction.EditLink
        assertEquals("__CLEAR__", cleared.note)
        assertEquals("__CLEAR__", cleared.category)
        assertEquals(emptyList<String>(), cleared.tags)

        assertTrue(SseTagParser.parseFinal("[LINKKU:EDIT|lnk_1||||]").linkkuActions.isEmpty())
        assertTrue(SseTagParser.parseFinal("[LINKKU:EDIT|lnk_1|Judul||||javascript:alert(1)]").linkkuActions.isEmpty())

        val delParsed = SseTagParser.parseFinal("Dihapus ya. [LINKKU:DEL|lnk_1]")
        val del = delParsed.linkkuActions.single() as SseTagParser.LinkkuChatAction.DeleteLink
        assertEquals("lnk_1", del.target)
    }

    @Test
    fun dailyOsEditHabitTagValidatesActiveDays1To7AndMapsSundayToZero() {
        val parsed = SseTagParser.parseFinal(
            "Jadwal habit diperbarui. [DAILYOS:EDIT_HABIT|hab_1|Lari Pagi|Olahraga|dumbbell|1,3,5,7] [EXPR:happy]"
        )
        assertEquals("Jadwal habit diperbarui.", parsed.cleanText)
        val edit = parsed.dailyOsActions.single() as SseTagParser.DailyOsChatAction.EditHabit
        assertEquals("hab_1", edit.target)
        assertEquals("Lari Pagi", edit.name)
        assertEquals("Olahraga", edit.category)
        assertEquals("dumbbell", edit.icon)
        assertEquals(listOf(1, 3, 5, 0), edit.activeDays)

        val namedDays = SseTagParser.parseFinal("[DAILYOS:EDIT_HABIT|Baca Buku||||senin, rabu, minggu]")
        val namedEdit = namedDays.dailyOsActions.single() as SseTagParser.DailyOsChatAction.EditHabit
        assertEquals(listOf(1, 3, 0), namedEdit.activeDays)

        val resetDays = SseTagParser.parseFinal("[DAILYOS:EDIT_HABIT|Baca Buku||||-]")
        val resetEdit = resetDays.dailyOsActions.single() as SseTagParser.DailyOsChatAction.EditHabit
        assertEquals(emptyList<Int>(), resetEdit.activeDays)

        assertTrue(SseTagParser.parseFinal("[DAILYOS:EDIT_HABIT|hab_1|Lari|||0]").dailyOsActions.isEmpty())
        assertTrue(SseTagParser.parseFinal("[DAILYOS:EDIT_HABIT|hab_1|Lari|||1,8]").dailyOsActions.isEmpty())
        assertTrue(SseTagParser.parseFinal("[DAILYOS:EDIT_HABIT|hab_1||||]").dailyOsActions.isEmpty())
    }

    @Test
    fun searchUrlScopePreservesLongUrlsAndSupportsAliases() {
        val longPath = "a".repeat(200)
        val rawUrl = "https://example.com/artikel/$longPath?utm_source=rem"
        val parsed = SseTagParser.parseFinal("[SEARCH:url|$rawUrl]")
        assertEquals(1, parsed.searchActions.size)
        assertEquals("url", parsed.searchActions.single().scope)
        assertEquals(rawUrl, parsed.searchActions.single().query)

        val aliasParsed = SseTagParser.parseFinal("[SEARCH:read_url|https://kotlinlang.org/docs/home.html]")
        assertEquals("url", aliasParsed.searchActions.single().scope)
        assertEquals("https://kotlinlang.org/docs/home.html", aliasParsed.searchActions.single().query)
    }

    @Test
    fun splitForTtsPreservesLongTextDecimalsAndCapsChunkLength() {
        val text = "Versi 1.3.0 rilis hari ini, dr. Budi cek saldo Rp. 25.000 di Jl. Sudirman. " +
            "Kalimat kedua sangat panjang ".repeat(12) + "Selesai."
        val chunks = SseTagParser.splitForTts(
            text = text,
            minLen = 40,
            maxChunks = 16,
            maxTotalChars = 4000,
            maxChunkChars = 220
        )
        assertTrue(chunks.size >= 2)
        assertFalse(chunks.first().endsWith("1."))
        assertFalse(chunks.first().endsWith("dr."))
        assertTrue(chunks.all { it.length <= 240 })
        assertTrue(chunks.last().endsWith("Selesai."))
    }

    @Test
    fun ttsSegTagsKeepInnerTextVisibleAndHideIncompleteBracketsDuringStream() {
        assertEquals(
            "Bilang Could you pass the salt? ya.",
            SseTagParser.visibleTextDuringStream("Bilang [TTS_SEG:en]Could you pass the salt?[/TTS_SEG] ya.")
        )
        assertEquals(
            "Bilang",
            SseTagParser.visibleTextDuringStream("Bilang [TTS_SEG:en")
        )
        assertEquals(
            "Bilang Could you",
            SseTagParser.visibleTextDuringStream("Bilang [TTS_SEG:en]Could you[/TTS_")
        )
        val parsed = SseTagParser.parseFinal(
            "Artinya sopan: [TTS_SEG:en]Could you pass the salt?[/TTS_SEG] [EXPR:smile]"
        )
        assertEquals("Artinya sopan: Could you pass the salt?", parsed.cleanText)
        assertEquals("smile", parsed.expression)
    }

    @Test
    fun extractSpeechSegmentsSplitsMixedIndonesianAndTargetLanguageSpans() {
        val segments = SseTagParser.extractSpeechSegments(
            raw = "Artinya sopan: [TTS_SEG:en]Could you pass the salt?[/TTS_SEG] Coba ulangi. [TTS_SEG:ja]おはようございます[/TTS_SEG]",
            defaultLanguage = "id"
        )
        assertEquals(4, segments.size)
        assertEquals("Artinya sopan:", segments[0].text)
        assertEquals("id", segments[0].languageCode)
        assertEquals("Could you pass the salt?", segments[1].text)
        assertEquals("en", segments[1].languageCode)
        assertEquals("Coba ulangi.", segments[2].text)
        assertEquals("id", segments[2].languageCode)
        assertEquals("おはようございます", segments[3].text)
        assertEquals("ja", segments[3].languageCode)
    }

    @Test
    fun callSentenceSplitterDoesNotSplitInsideOpenTtsSegSpan() {
        val splitter = com.ecosystemku.assistant.domain.asisten.CallSentenceSplitter(
            minFirstChunkChars = 15,
            minFollowupChunkChars = 20
        )
        val firstPass = splitter.appendVisible(
            "Coba bilang [TTS_SEG:en]Hello! How are you?[/TTS_SEG] artinya halo apa kabar? "
        )
        assertEquals(1, firstPass.size)
        assertTrue(firstPass.first().contains("[TTS_SEG:en]Hello! How are you?[/TTS_SEG]"))

        val partialSplitter = com.ecosystemku.assistant.domain.asisten.CallSentenceSplitter(
            minFirstChunkChars = 10,
            minFollowupChunkChars = 20
        )
        val midOpen = partialSplitter.appendVisible("Bilang saja [TTS_SEG:en]Hello! ")
        assertTrue(midOpen.isEmpty())
    }

    @Test
    fun splitTextAndTtsTagHandlesGeneralizedTtsAndLegacyJaTags() {
        val en = ChatSseClient.splitTextAndTtsTag("Halo Tuan. [TTS:en]Hello Master.[/TTS]")
        assertEquals("Halo Tuan.", en.first)
        assertEquals("Hello Master.", en.second)
        assertEquals("en", en.third)

        val ja = ChatSseClient.splitTextAndTtsTag("Halo Tuan. [JA]こんにちは[/JA]")
        assertEquals("Halo Tuan.", ja.first)
        assertEquals("こんにちは", ja.second)
        assertEquals("ja", ja.third)

        val idRule = ChatSseClient.buildTtsLanguageRule("id")
        assertTrue(idRule.contains("TTS_SEG"))
        assertFalse(idRule.contains("[JA]"))

        val enRule = ChatSseClient.buildTtsLanguageRule("en")
        assertTrue(enRule.contains("[TTS:en]"))
        assertTrue(enRule.contains("bahasa Indonesia"))

        val jaRule = ChatSseClient.buildTtsLanguageRule("ja")
        assertTrue(jaRule.contains("[TTS:ja]"))
    }

    @Test
    fun extractSpeechSegmentsSkipsPunctuationOnlySegmentsAroundQuotedTtsSeg() {
        val segments = SseTagParser.extractSpeechSegments(
            raw = """Untuk meminta garam dengan sopan, Tuan bisa bilang "[TTS_SEG:en]Could you pass the salt, please?[/TTS_SEG]".""",
            defaultLanguage = "id"
        )
        assertEquals(2, segments.size)
        assertTrue(segments.all { seg -> seg.text.any { it.isLetterOrDigit() } })
        assertEquals("Could you pass the salt, please?", segments[1].text)
        assertEquals("en", segments[1].languageCode)
    }

    @Test
    fun memorySummarizeTagsAreParsedAndStripped() {
        val sum = SseTagParser.parseFinal("Baik Tuan, Rem perbarui ringkasan memori. [MEMORY:SUMMARIZE] [EXPR:smile]")
        assertEquals("Baik Tuan, Rem perbarui ringkasan memori.", sum.cleanText)
        assertEquals(listOf(SseTagParser.MemoryChatAction.SummarizeProfile), sum.memoryActions)

        val ringkas = SseTagParser.parseFinal("Siap Tuan. [MEMORY:RINGKAS] [EXPR:happy]")
        assertEquals(listOf(SseTagParser.MemoryChatAction.SummarizeProfile), ringkas.memoryActions)
    }

    @Test
    fun directLlmClientStripJsonIgnoresThinkAndProseBrackets() {
        val raw = """
            <think>Mengecek data [identitas] dan [tujuan] dulu...</think>
            Catatan [1]:
            ```json
            {"sections":[{"title":"Gambaran Umum","body":"Kamu fokus pada pengembangan Android."}]}
            ```
        """.trimIndent()

        val objJson = DirectLlmClient.stripJsonObjectFences(raw)
        assertTrue(objJson.startsWith("{") && objJson.endsWith("}"))
        assertTrue(objJson.contains("Gambaran Umum"))

        val genJson = DirectLlmClient.stripJsonFences(
            """Berikut [identitas] ringkasannya: {"sections":[{"title":"A","body":"B"}]}"""
        )
        assertTrue(genJson.startsWith("{") && genJson.endsWith("}"))

        val arrJson = DirectLlmClient.stripJsonFences(
            """Berikut [saran]: ["Pilar A", "Pilar B"]"""
        )
        assertEquals("""["Pilar A", "Pilar B"]""", arrJson)
    }

    @Test
    fun deviceOpenAppAndSettingsTagsAreParsed() {
        val openAppParsed = SseTagParser.parseFinal("Siap Tuan. [DEVICE:OPEN_APP|WA Business] [EXPR:happy]")
        assertEquals("Siap Tuan.", openAppParsed.cleanText)
        assertEquals(listOf(SseTagParser.DeviceChatAction.OpenApp("WA Business")), openAppParsed.deviceActions)

        val bukaAppParsed = SseTagParser.parseFinal("Oke. [DEVICE:BUKA_APP|YouTube] [EXPR:smile]")
        assertEquals(listOf(SseTagParser.DeviceChatAction.OpenApp("YouTube")), bukaAppParsed.deviceActions)

        val settingsParsed = SseTagParser.parseFinal("Membuka Wi-Fi. [DEVICE:OPEN_SETTINGS|wifi] [EXPR:none]")
        assertEquals(listOf(SseTagParser.DeviceChatAction.OpenSettings("wifi")), settingsParsed.deviceActions)

        val internalOpenParsed = SseTagParser.parseFinal("Buka Kronik ya. [OPEN:kronik] [EXPR:smile]")
        assertEquals("kronik", internalOpenParsed.openApp)
        assertTrue(internalOpenParsed.deviceActions.isEmpty())
    }

    @Test
    fun extractPlainSpeechTextStripsTtsSegAndHiddenTagsForLocalPiper() {
        val raw = "Contohnya: [TTS_SEG:en]Good morning[/TTS_SEG], artinya selamat pagi. [EXPR:smile]"
        assertEquals(
            "Contohnya: Good morning, artinya selamat pagi.",
            SseTagParser.extractPlainSpeechText(raw)
        )
    }

    @Test
    fun multilineKronikAndIdekuTagsAreParsedAndStrippedCleanly() {
        val raw = """
            Betul, Tuan, Rem tulis ulang jadi bernomor.

            [KRONIK:EDIT|mxkkmivn43e||1. Loss aversion
            Rasa rugi terasa lebih kuat.

            2. Framing
            Fokus pada satu langkah jelas.|||]

            Kalau nanti ide baru muncul, bilang saja. [EXPR:smile]
        """.trimIndent()

        val streamed = SseTagParser.visibleTextDuringStream(raw)
        assertFalse(streamed.contains("[KRONIK:"))
        assertTrue(streamed.contains("Betul, Tuan, Rem tulis ulang jadi bernomor."))
        assertTrue(streamed.contains("Kalau nanti ide baru muncul, bilang saja."))

        val parsed = SseTagParser.parseFinal(raw)
        assertEquals(
            "Betul, Tuan, Rem tulis ulang jadi bernomor.\n\n\n\nKalau nanti ide baru muncul, bilang saja.",
            parsed.cleanText
        )
        assertEquals("smile", parsed.expression)
        val edit = parsed.kronikActions.single() as SseTagParser.KronikChatAction.EditEntry
        assertEquals("mxkkmivn43e", edit.target)
        assertTrue(edit.content.contains("1. Loss aversion\nRasa rugi terasa lebih kuat."))
        assertTrue(edit.content.contains("2. Framing"))
    }

    @Test
    fun truncatedTrailingActionTagDoesNotLeakIntoFinalCleanText() {
        val raw = "Baik, Tuan. Rem catat sekarang.\n\n[KRONIK:EDIT|mxkkmivn43e||1. Loss aversion\nRasa rugi terasa"
        val parsed = SseTagParser.parseFinal(raw)
        assertEquals("Baik, Tuan. Rem catat sekarang.", parsed.cleanText)
        assertTrue(parsed.kronikActions.isEmpty())

        val proseBracket = SseTagParser.parseFinal("Catatan [sementara")
        assertEquals("Catatan [sementara", proseBracket.cleanText)
    }

    @Test
    fun deviceEndCallAndMediaControlTagsAreParsedAndStripped() {
        val endCall = SseTagParser.parseFinal("Baik Tuan, Rem tutup teleponnya ya. [DEVICE:END_CALL] [EXPR:smile]")
        assertEquals("Baik Tuan, Rem tutup teleponnya ya.", endCall.cleanText)
        assertEquals(listOf(SseTagParser.DeviceChatAction.EndCall), endCall.deviceActions)

        val stopMedia = SseTagParser.parseFinal("Oke, musiknya Rem matikan. [DEVICE:STOP_MEDIA]")
        assertEquals("Oke, musiknya Rem matikan.", stopMedia.cleanText)
        assertEquals(listOf(SseTagParser.DeviceChatAction.ControlMedia("stop")), stopMedia.deviceActions)

        val pauseMedia = SseTagParser.parseFinal("Dijeda dulu. [DEVICE:PAUSE_MEDIA]")
        assertEquals(listOf(SseTagParser.DeviceChatAction.ControlMedia("pause")), pauseMedia.deviceActions)

        val nextMedia = SseTagParser.parseFinal("Lanjut lagu berikutnya. [DEVICE:NEXT_MEDIA]")
        assertEquals(listOf(SseTagParser.DeviceChatAction.ControlMedia("next")), nextMedia.deviceActions)
    }

    @Test
    fun directXmlToolCallTagsAreStrippedAndRecoveredWithoutTouchingNormalProse() {
        val raw = """<load_skill>{"id":"ideku-execution-strategist"}</load_skill>"""
        assertEquals("", SseTagParser.visibleTextDuringStream("<load_skill"))
        assertEquals("", SseTagParser.visibleTextDuringStream("""<load_skill>{"id":"ideku-"""))
        assertEquals("", SseTagParser.visibleTextDuringStream(raw))

        val parsed = SseTagParser.parseFinal(raw)
        assertEquals("", parsed.cleanText)

        val leaked = SseTagParser.extractLeakedToolCalls(raw)
        assertEquals(1, leaked.size)
        assertEquals("load_skill", leaked.single().function.name)

        val mapped = ToolCallMapper.mapToolCalls(leaked)
        assertEquals(1, mapped.searchActions.size)
        assertEquals("skills", mapped.searchActions.single().scope)
        assertEquals("skill=ideku-execution-strategist", mapped.searchActions.single().query)

        val withProse = """Sebentar Tuan. <search_archive>{"scope":"ideku","query":"Belum"}</search_archive>"""
        assertEquals("Sebentar Tuan.", SseTagParser.visibleTextDuringStream(withProse))
        val leakedSearch = SseTagParser.extractLeakedToolCalls(withProse)
        assertEquals("search_archive", leakedSearch.single().function.name)
        assertEquals("ideku", ToolCallMapper.mapToolCalls(leakedSearch).searchActions.single().scope)

        val bareSkill = SseTagParser.extractLeakedToolCalls("<load_skill>ideku-execution-strategist</load_skill>")
        assertEquals("skill=ideku-execution-strategist", ToolCallMapper.mapToolCalls(bareSkill).searchActions.single().query)

        val normalProse = "Nilai x < 10 dan catatan <penting> tetap utuh."
        assertEquals(normalProse, SseTagParser.parseFinal(normalProse).cleanText)
    }

    @Test
    fun displayTextKeepsLightweightMarkdownWhileSpeechTextStripsItCleanly() {
        val raw = """
            ### Ringkasan Keuangan
            - **Pemasukan:** Rp 500.000 — stabil
            - Catatan *penting* di `Personal` [EXPR:explain]
        """.trimIndent()

        val parsed = SseTagParser.parseFinal(raw)
        assertTrue(parsed.cleanText.contains("### Ringkasan Keuangan"))
        assertTrue(parsed.cleanText.contains("**Pemasukan:**"))
        assertTrue(parsed.cleanText.contains("*penting*"))
        assertTrue(parsed.cleanText.contains("`Personal`"))
        assertFalse(parsed.cleanText.contains("—"))
        assertEquals("explain", parsed.expression)

        val speechStream = SseTagParser.extractSpeechStreamText(raw)
        assertFalse(speechStream.contains("###"))
        assertFalse(speechStream.contains("**"))
        assertFalse(speechStream.contains("*"))
        assertFalse(speechStream.contains("`"))
        assertTrue(speechStream.contains("Pemasukan: Rp 500.000"))

        val plainPiper = SseTagParser.extractPlainSpeechText(raw)
        assertEquals(speechStream, plainPiper)
    }

    @Test
    fun stageControlDeviceTagsAreParsedAndStripped() {
        val raw = "Baik, Rem ganti sekarang. " +
            "[DEVICE:COSTUME|Swimsuit] " +
            "[DEVICE:PARTICLE|sakura|lebat] " +
            "[DEVICE:STAGE|sembunyi] [EXPR:smile]"
        val parsed = SseTagParser.parseFinal(raw)
        assertEquals("Baik, Rem ganti sekarang.", parsed.cleanText)
        assertEquals(3, parsed.deviceActions.size)
        assertEquals(SseTagParser.DeviceChatAction.SetStageCostume("Swimsuit"), parsed.deviceActions[0])
        assertEquals(SseTagParser.DeviceChatAction.SetStageParticle("sakura", "lebat"), parsed.deviceActions[1])
        assertEquals(SseTagParser.DeviceChatAction.SetStageHidden(true), parsed.deviceActions[2])

        val stopAndShow = SseTagParser.parseFinal("[DEVICE:STOP_PARTICLE] [DEVICE:SHOW_STAGE]")
        assertEquals(2, stopAndShow.deviceActions.size)
        assertEquals(SseTagParser.DeviceChatAction.SetStageParticle("none", null), stopAndShow.deviceActions[0])
        assertEquals(SseTagParser.DeviceChatAction.SetStageHidden(false), stopAndShow.deviceActions[1])
    }
}
