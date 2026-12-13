package com.ecosystemku.assistant.domain.stresstest

import com.ecosystemku.assistant.data.kg.KgTripleSummary
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciBookEntity
import com.ecosystemku.assistant.data.local.CuciMasterBudgetEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.CuciWishlistEntity
import com.ecosystemku.assistant.data.local.DailyOsHabitEntity
import com.ecosystemku.assistant.data.local.DailyOsTodoEntity
import com.ecosystemku.assistant.data.local.IdekuIdeaEntity
import com.ecosystemku.assistant.data.local.KgEdgeEntity
import com.ecosystemku.assistant.data.local.KgNodeEntity
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FutureStressTestEngineTest {

    private val today = LocalDate.of(2026, 12, 13)

    private fun baseFinancialSnapshot(
        liquidCash: Long = 10_000_000L,
        debtBalance: Long = 2_000_000L,
        savingsBalance: Long = 5_000_000L,
        excludedAssetBalance: Long = 20_000_000L,
        monthlyIn: Long = 8_000_000L,
        monthlyOut: Long = 5_000_000L,
        books: List<CuciBookEntity> = listOf(
            CuciBookEntity(id = 1L, name = "Personal", accountIdsJson = "[1,2,3,4]")
        )
    ): StressTestSnapshot {
        val accounts = listOf(
            CuciAccountEntity(id = 1L, name = "Bank BCA", type = "bank", balance = liquidCash),
            CuciAccountEntity(id = 2L, name = "Kartu Kredit", type = "credit", balance = debtBalance),
            CuciAccountEntity(id = 3L, name = "Tabungan", type = "cash", balance = savingsBalance, isSavings = true),
            CuciAccountEntity(id = 4L, name = "Tanah", type = "investment", balance = excludedAssetBalance, includeAsset = false)
        )
        val trx = listOf(
            CuciTransactionEntity(1L, 1L, "Gaji Bulan Lalu", monthlyIn, "in", 1L, 1L, today.minusDays(40).toString()),
            CuciTransactionEntity(2L, 1L, "Gaji Bulan Ini", monthlyIn, "in", 1L, 1L, today.minusDays(10).toString()),
            CuciTransactionEntity(3L, 1L, "Biaya Hidup 1", monthlyOut, "out", 2L, 1L, today.minusDays(38).toString()),
            CuciTransactionEntity(4L, 1L, "Biaya Hidup 2", monthlyOut, "out", 2L, 1L, today.minusDays(8).toString())
        )
        return StressTestSnapshot(
            today = today,
            currentBookId = 1L,
            books = books,
            accounts = accounts,
            transactions = trx,
            masterBudgets = listOf(
                CuciMasterBudgetEntity(
                    id = 1L,
                    bookId = 1L,
                    month = today.monthValue - 1,
                    year = today.year,
                    limitAmount = 6_000_000L
                )
            ),
            wishlists = listOf(
                CuciWishlistEntity(id = "w1", title = "Laptop Kerja", price = 9_000_000L, saved = 1_000_000L, priority = "Penting"),
                CuciWishlistEntity(id = "w2", title = "Kamera", price = 4_000_000L, saved = 500_000L, priority = "Nanti")
            ),
            habits = emptyList(),
            todos = emptyList(),
            ideas = emptyList(),
            kontenItems = emptyList(),
            kronikEntries = emptyList()
        )
    }

    @Test
    fun evaluate_oneTimePurchase_computesNetBufferWithDebtAndExcludesSavingsAndIncludeAssetFalse() {
        // netLiquidBuffer = 10jt - 2jt = 8jt (excludes 5jt savings and 20jt includeAsset=false)
        // Spending 7.5jt (> 85% of 8jt net / leaves 500rb < 5jt avgMonthlyOut) -> MERAH/KUNING
        val snap = baseFinancialSnapshot()
        val report = FutureStressTestEngine.evaluate(
            snapshot = snap,
            scenario = StressTestScenario(
                title = "Beli Tunai Gadget",
                bookNameOrId = "Personal",
                oneTimeSpendRupiah = 8_600_000L
            )
        )

        val finance = report.domainImpacts.first { it.domain == "Keuangan" }
        assertTrue(finance.isImpactedByScenario)
        assertEquals(StressVerdict.MERAH, finance.verdict)
        assertEquals(StressVerdict.MERAH, report.overallVerdict)
        assertTrue(report.baselineSummary.any { it.contains("8.000.000") })
        assertTrue(report.alternativesSuggested.isNotEmpty())
    }

    @Test
    fun evaluate_delayStartMonths_shiftsWindowAndImprovesAffordability() {
        // Net buffer = 3jt, monthlyNet = +3jt. Buying 4.5jt now leaves -1.5jt at start -> MERAH.
        // Delaying 2 months shifts start buffer to 3jt + 6jt = 9jt; spending 4.5jt leaves 4.5jt
        // and over next 60d (+6jt) ends at 10.5jt -> AMAN.
        val snap = baseFinancialSnapshot(
            liquidCash = 3_000_000L,
            debtBalance = 0L,
            monthlyIn = 6_000_000L,
            monthlyOut = 3_000_000L
        )

        val nowReport = FutureStressTestEngine.evaluate(
            snapshot = snap,
            scenario = StressTestScenario(
                title = "Beli Sekarang",
                horizon = StressHorizon.DAYS_60,
                bookNameOrId = "Personal",
                oneTimeSpendRupiah = 4_500_000L,
                delayStartMonths = 0
            )
        )
        val delayedReport = FutureStressTestEngine.evaluate(
            snapshot = snap,
            scenario = StressTestScenario(
                title = "Tunda 2 Bulan",
                horizon = StressHorizon.DAYS_60,
                bookNameOrId = "Personal",
                oneTimeSpendRupiah = 4_500_000L,
                delayStartMonths = 2
            )
        )

        assertEquals(StressVerdict.MERAH, nowReport.overallVerdict)
        assertEquals(StressVerdict.AMAN, delayedReport.overallVerdict)
        assertEquals(2, delayedReport.delayStartMonths)
    }

    @Test
    fun evaluate_uninvolvedDomain_doesNotPolluteOverallVerdict() {
        // Pre-existing 3 active IdeKu projects + heavy Kronik mood should NOT turn a tiny affordable purchase RED/YELLOW
        val snap = baseFinancialSnapshot(liquidCash = 15_000_000L, debtBalance = 0L).copy(
            ideas = listOf(
                IdekuIdeaEntity(1L, "P1", status = "Proses", type = "Idea"),
                IdekuIdeaEntity(2L, "P2", status = "Proses", type = "Idea"),
                IdekuIdeaEntity(3L, "P3", status = "Proses", type = "Idea")
            ),
            kronikEntries = listOf(
                KronikEntryEntity("k1", today.minusDays(1).toString(), moodStatus = "Lelah"),
                KronikEntryEntity("k2", today.minusDays(2).toString(), moodStatus = "Berat")
            )
        )

        val report = FutureStressTestEngine.evaluate(
            snapshot = snap,
            scenario = StressTestScenario(
                title = "Beli Buku",
                bookNameOrId = "Personal",
                oneTimeSpendRupiah = 200_000L
            )
        )

        val capacity = report.domainImpacts.first { it.domain == "Kapasitas & Habit" }
        val energy = report.domainImpacts.first { it.domain == "Energi & Kronik" }
        assertFalse(capacity.isImpactedByScenario)
        assertFalse(energy.isImpactedByScenario)
        assertEquals(StressVerdict.AMAN, report.overallVerdict)
    }

    @Test
    fun evaluate_kontenZeroHistory_returnsKuningForLowTargetAndCouplesNetNewTodos() {
        val snap = baseFinancialSnapshot().copy(
            habits = listOf(
                DailyOsHabitEntity(
                    id = "h1",
                    name = "Olahraga",
                    historyJson = """{"${today.minusDays(1)}":[{"id":"1"}]}"""
                )
            ),
            todos = listOf(
                DailyOsTodoEntity("t1", "Tugas 1", priority = "urgent", deadline = today.minusDays(1).toString()),
                DailyOsTodoEntity("t2", "Tugas 2", priority = "urgent", deadline = today.minusDays(2).toString()),
                DailyOsTodoEntity("t3", "Tugas 3", priority = "urgent", deadline = today.toString())
            ),
            kontenItems = listOf(
                ContentItemEntity(
                    id = 1L,
                    title = "Konten Sudah Sync",
                    status = "READY",
                    scheduledDate = today.toString(),
                    dailyOsTodoId = "t1"
                ),
                ContentItemEntity(
                    id = 2L,
                    title = "Konten Siap 2",
                    status = "READY"
                )
            )
        )

        val reportLow = FutureStressTestEngine.evaluate(
            snapshot = snap,
            scenario = StressTestScenario(
                title = "Target 2 Konten/Minggu",
                targetWeeklyContent = 2
            )
        )
        val kontenLow = reportLow.domainImpacts.first { it.domain == "KontenKu" }
        val capLow = reportLow.domainImpacts.first { it.domain == "Kapasitas & Habit" }
        val energyLow = reportLow.domainImpacts.first { it.domain == "Energi & Kronik" }

        assertEquals(StressVerdict.KUNING, kontenLow.verdict)
        assertTrue(capLow.isImpactedByScenario)
        assertTrue(energyLow.isImpactedByScenario)
        // 2 target - 1 synced = 1 net new slot -> 1 todo / 1.5h, not 2
        assertTrue(capLow.metrics.any { it.contains("+1 to-do") })
    }

    @Test
    fun requiresBookClarification_returnsBookNames_whenFinancialScenarioOmitsBookAcrossMultipleBooks() {
        val snap = baseFinancialSnapshot(
            books = listOf(
                CuciBookEntity(id = 1L, name = "Personal", accountIdsJson = "[1]"),
                CuciBookEntity(id = 2L, name = "Bisnis", accountIdsJson = "[2]")
            )
        )

        val needBook = FutureStressTestEngine.requiresBookClarification(
            snapshot = snap,
            scenario = StressTestScenario(title = "Beli Monitor", oneTimeSpendRupiah = 3_000_000L)
        )
        assertEquals(listOf("Personal", "Bisnis"), needBook)

        val bookGiven = FutureStressTestEngine.requiresBookClarification(
            snapshot = snap,
            scenario = StressTestScenario(title = "Beli Monitor", bookNameOrId = "Bisnis", oneTimeSpendRupiah = 3_000_000L)
        )
        assertTrue(bookGiven.isEmpty())

        val capacityOnly = FutureStressTestEngine.requiresBookClarification(
            snapshot = snap,
            scenario = StressTestScenario(title = "Tambah Proyek", addedActiveProjects = 1)
        )
        assertTrue(capacityOnly.isEmpty())
    }

    @Test
    fun evaluate_sparseDataUnder14Days_setsConfidenceNote_andIncludesKgRiskSignals() {
        val sparseSnap = StressTestSnapshot(
            today = today,
            currentBookId = 1L,
            books = listOf(CuciBookEntity(1L, "Personal", "[1]")),
            accounts = listOf(CuciAccountEntity(1L, "Dompet", balance = 1_000_000L)),
            transactions = listOf(
                CuciTransactionEntity(1L, 1L, "Makan", 50_000L, "out", 1L, 1L, today.minusDays(3).toString())
            ),
            masterBudgets = emptyList(),
            wishlists = emptyList(),
            habits = emptyList(),
            todos = emptyList(),
            ideas = emptyList(),
            kontenItems = emptyList(),
            kronikEntries = emptyList(),
            kgTriples = listOf(
                KgTripleSummary(
                    fromNode = KgNodeEntity(id = 1L, nodeKey = "emo_lelah", nodeType = "EMOSI_PEMICU", label = "Mood Lelah"),
                    edge = KgEdgeEntity(id = 1L, fromNodeId = 1L, toNodeId = 2L, relation = "MENURUNKAN", evidence = "Sering skip habit"),
                    toNode = KgNodeEntity(id = 2L, nodeKey = "hab_olahraga", nodeType = "KEBIASAAN", label = "Olahraga")
                )
            )
        )

        val finReport = FutureStressTestEngine.evaluate(
            snapshot = sparseSnap,
            scenario = StressTestScenario(
                title = "Beli Keyboard",
                oneTimeSpendRupiah = 500_000L
            )
        )
        assertTrue(finReport.confidenceNote.contains("<14 hari"))

        val workReport = FutureStressTestEngine.evaluate(
            snapshot = sparseSnap,
            scenario = StressTestScenario(
                title = "Ambil Proyek Baru",
                addedActiveProjects = 1,
                addedWeeklyHours = 8f
            )
        )
        assertTrue(workReport.confidenceNote.contains("Belum ada data mood Kronik"))
        assertTrue(workReport.kgSignals.any { it.contains("Mood Lelah") && it.contains("MENURUNKAN") })
    }
}
