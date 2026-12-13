package com.ecosystemku.assistant.domain.stresstest

import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciBookEntity
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuHelpers
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pure-Kotlin deterministic decision simulator across CuciMoney+, Daily OS, IdeKu,
 * KontenKu, Kronik, and Knowledge Graph. Read-only and zero-token.
 */
object FutureStressTestEngine {

    private val DEBT_TYPES = setOf("credit", "debt", "hutang")
    private val LOW_ENERGY_MOODS = setOf("Lelah", "Berat", "Kabur")
    private val KG_RISK_RELATIONS = setOf("MENURUNKAN", "BERTENTANGAN", "MENGGANTIKAN")

    fun requiresBookClarification(
        snapshot: StressTestSnapshot,
        scenario: StressTestScenario
    ): List<String> {
        if (!scenario.hasFinancialDelta()) return emptyList()
        if (snapshot.books.size <= 1) return emptyList()
        val rawBook = scenario.bookNameOrId?.trim().orEmpty()
        if (rawBook.isEmpty()) return snapshot.books.map { it.name }
        val resolved = resolveBook(snapshot, rawBook)
        return if (resolved == null) snapshot.books.map { it.name } else emptyList()
    }

    fun evaluate(
        snapshot: StressTestSnapshot,
        scenario: StressTestScenario
    ): StressTestReport {
        return evaluateInternal(snapshot, scenario, includeAlternatives = true)
    }

    private fun evaluateInternal(
        snapshot: StressTestSnapshot,
        scenario: StressTestScenario,
        includeAlternatives: Boolean
    ): StressTestReport {
        val today = snapshot.today
        val todayStr = today.toString()
        val windowStart = today.minusDays(59)
        val windowStartStr = windowStart.toString()
        val delayMonths = scenario.delayStartMonths.coerceAtLeast(0)

        val resolvedBook = resolveBook(snapshot, scenario.bookNameOrId)
        val finBaseline = computeFinancialBaseline(snapshot, resolvedBook, today, windowStart, windowStartStr)
        val capBaseline = computeCapacityBaseline(snapshot, today, todayStr)
        val kontenBaseline = computeKontenBaseline(snapshot, today, windowStartStr, todayStr)
        val energyBaseline = computeEnergyBaseline(snapshot, windowStartStr, todayStr)

        val kgSignals = snapshot.kgTriples
            .filter { it.edge.status == "active" && it.edge.relation in KG_RISK_RELATIONS }
            .take(4)
            .map { "${it.fromNode.label} ${it.edge.relation} ${it.toNode.label}" }

        // Evaluate domains
        val excludeRaw = scenario.excludeWishlistTitleOrId?.trim().orEmpty()
        val otherWishlist = snapshot.wishlists
            .filter { w ->
                !w.status.equals("Selesai", ignoreCase = true) &&
                    w.price > w.saved &&
                    (excludeRaw.isEmpty() || (!w.id.equals(excludeRaw, ignoreCase = true) && !w.title.equals(excludeRaw, ignoreCase = true)))
            }
            .minWithOrNull(compareBy<com.ecosystemku.assistant.data.local.CuciWishlistEntity> { CuciMoneyHelpers.svPriorityRank(it.priority) }.thenBy { it.price - it.saved })

        val finBaselineWithWish = finBaseline.copy(
            topOtherWishlistTitle = otherWishlist?.title,
            topOtherWishlistRemaining = otherWishlist?.let { (it.price - it.saved).coerceAtLeast(0L) } ?: 0L
        )
        val financeImpact = evaluateFinanceDomain(finBaselineWithWish, scenario, delayMonths)
        val kontenImpact = evaluateKontenDomain(kontenBaseline, scenario)

        val effectiveWeeklyTodos = if (scenario.targetWeeklyContent != null) {
            maxOf(scenario.addedWeeklyTodos, kontenBaseline.netNewSlotsFor(scenario.targetWeeklyContent))
        } else {
            scenario.addedWeeklyTodos
        }
        val effectiveWeeklyHours = if (scenario.targetWeeklyContent != null) {
            maxOf(scenario.addedWeeklyHours, kontenBaseline.netNewSlotsFor(scenario.targetWeeklyContent) * 1.5f)
        } else {
            scenario.addedWeeklyHours
        }

        val capacityImpact = evaluateCapacityDomain(
            cap = capBaseline,
            scenario = scenario,
            effectiveWeeklyTodos = effectiveWeeklyTodos,
            effectiveWeeklyHours = effectiveWeeklyHours
        )
        val energyImpact = evaluateEnergyDomain(
            energy = energyBaseline,
            kgSignals = kgSignals,
            scenario = scenario,
            effectiveWeeklyTodos = effectiveWeeklyTodos,
            effectiveWeeklyHours = effectiveWeeklyHours
        )

        val impacts = listOf(financeImpact, capacityImpact, kontenImpact, energyImpact)
        val impactedList = impacts.filter { it.isImpactedByScenario }
        val overallVerdict = impactedList.maxByOrNull { it.verdict.severity }?.verdict ?: StressVerdict.AMAN

        val baselineSummary = buildList {
            if (resolvedBook != null) {
                add(
                    "Buku ${resolvedBook.name}: buffer likuid net ${CuciMoneyHelpers.formatRp(finBaseline.netLiquidBuffer)}, " +
                        "arus kas bersih ${CuciMoneyHelpers.formatRp(finBaseline.monthlyNet)}/bln"
                )
            }
            if (finBaseline.monthlyNet < 0L && scenario.hasFinancialDelta()) {
                add("Catatan baseline: arus kas 60 hari sudah defisit ${CuciMoneyHelpers.formatRp(finBaseline.monthlyNet)}/bln sebelum skenario.")
            }
            add(
                "Kapasitas: ${capBaseline.activeProjects} proyek Proses, ${capBaseline.pendingTodos} to-do aktif " +
                    "(${capBaseline.urgentOrOverdue} urgent/lewat), habit 30h ${capBaseline.habitRatePct}%"
            )
            if (scenario.targetWeeklyContent != null) {
                add(
                    "KontenKu: siap=${kontenBaseline.readyCount}, ditulis=${kontenBaseline.scriptingCount}, " +
                        "tayang historis=${formatRate(kontenBaseline.historicalWeeklyPub)}/mgg"
                )
            }
            if (energyBaseline.entriesCount > 0) {
                add("Kronik 60h: ${(energyBaseline.lowEnergyRatio * 100).roundToInt()}% mood berat/lelah (${energyBaseline.entriesCount} entri)")
            }
        }

        val confidenceNotes = mutableListOf<String>()
        if (scenario.hasFinancialDelta() && finBaseline.observedSpanDays < 14) {
            confidenceNotes.add("Histori transaksi CuciMoney+ masih singkat (<14 hari); proyeksi arus kas bersifat estimasi awal.")
        }
        if ((scenario.addedActiveProjects > 0 || effectiveWeeklyHours > 0f || effectiveWeeklyTodos > 0 || scenario.targetWeeklyContent != null) &&
            energyBaseline.entriesCount == 0
        ) {
            confidenceNotes.add("Belum ada data mood Kronik 60 hari terakhir untuk membaca pola kelelahan.")
        }
        if (scenario.targetWeeklyContent != null && kontenBaseline.historicalPublishedCount == 0) {
            confidenceNotes.add("Belum ada histori konten PUBLISHED 60 hari terakhir; target konten dinilai dengan baseline awal.")
        }

        val dominoEffects = buildDominoEffects(
            finBaseline = finBaseline,
            financeImpact = financeImpact,
            capBaseline = capBaseline,
            capacityImpact = capacityImpact,
            energyBaseline = energyBaseline,
            scenario = scenario,
            effectiveWeeklyHours = effectiveWeeklyHours
        )

        val alternatives = if (includeAlternatives && overallVerdict != StressVerdict.AMAN) {
            buildAlternatives(snapshot, scenario, financeImpact, capacityImpact, kontenImpact)
        } else {
            emptyList()
        }

        return StressTestReport(
            scenarioTitle = scenario.title,
            horizonDays = scenario.horizon.days,
            delayStartMonths = delayMonths,
            resolvedBookName = resolvedBook?.name,
            overallVerdict = overallVerdict,
            confidenceNote = confidenceNotes.joinToString(" "),
            baselineSummary = baselineSummary,
            domainImpacts = impacts,
            dominoEffects = dominoEffects,
            alternativesSuggested = alternatives,
            kgSignals = kgSignals
        )
    }

    fun formatForLlm(report: StressTestReport): String = buildString {
        append("=== HASIL SIMULASI STRESS TEST (0-TOKEN DETERMINISTIK) ===\n")
        append("Skenario: ${report.scenarioTitle} | Horizon: ${report.horizonDays} hari")
        if (report.delayStartMonths > 0) append(" | Tunda mulai: +${report.delayStartMonths} bulan")
        if (!report.resolvedBookName.isNullOrBlank()) append(" | Buku: ${report.resolvedBookName}")
        append("\nVerdict Utama: ${report.overallVerdict.name} (${report.overallVerdict.label})\n")
        if (report.confidenceNote.isNotBlank()) {
            append("Catatan Data: ${report.confidenceNote}\n")
        }
        append("\nBaseline Nyata:\n")
        report.baselineSummary.forEach { append("- $it\n") }

        append("\nDampak Per Domain:\n")
        report.domainImpacts.forEach { d ->
            val tag = if (d.isImpactedByScenario) d.verdict.name else "INFO"
            append("- [${d.domain} | $tag] ${d.headline}\n")
            d.metrics.forEach { m -> append("    • $m\n") }
            d.risks.forEach { r -> append("    ! $r\n") }
        }
        if (report.dominoEffects.isNotEmpty()) {
            append("\nEfek Domino:\n")
            report.dominoEffects.forEach { append("- $it\n") }
        }
        if (report.kgSignals.isNotEmpty()) {
            append("\nSinyal Otak Digital: ${report.kgSignals.joinToString("; ")}\n")
        }
        if (report.alternativesSuggested.isNotEmpty()) {
            append("\nAlternatif Pembanding:\n")
            report.alternativesSuggested.forEach { append("- $it\n") }
        }
    }.trim()

    fun parseScenarioQuery(rawQuery: String): StressTestScenario {
        val parts = rawQuery.split(';', '|')
        val kv = mutableMapOf<String, String>()
        var bareTitle = ""
        parts.forEach { part ->
            val trimmed = part.trim()
            if (trimmed.isEmpty()) return@forEach
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx > 0) {
                val k = trimmed.substring(0, eqIdx).trim().lowercase()
                val v = trimmed.substring(eqIdx + 1).trim()
                if (v.isNotEmpty()) kv[k] = v
            } else if (bareTitle.isEmpty()) {
                bareTitle = trimmed
            }
        }
        fun parseLongVal(vararg keys: String): Long {
            for (k in keys) {
                val raw = kv[k] ?: continue
                val cleaned = raw.replace(Regex("[^0-9-]"), "")
                cleaned.toLongOrNull()?.let { return it }
            }
            return 0L
        }
        fun parseIntVal(vararg keys: String): Int {
            for (k in keys) {
                val raw = kv[k] ?: continue
                raw.replace(Regex("[^0-9-]"), "").toIntOrNull()?.let { return it }
            }
            return 0
        }
        fun parseFloatVal(vararg keys: String): Float {
            for (k in keys) {
                val raw = kv[k] ?: continue
                raw.replace(',', '.').replace(Regex("[^0-9.-]"), "").toFloatOrNull()?.let { return it }
            }
            return 0f
        }
        val contentTargetRaw = kv["content_target"] ?: kv["konten_target"] ?: kv["target_konten"]
        val contentTarget = contentTargetRaw?.replace(Regex("[^0-9]"), "")?.toIntOrNull()

        return StressTestScenario(
            title = kv["title"] ?: kv["judul"] ?: bareTitle.ifBlank { "Simulasi Keputusan" },
            horizon = StressHorizon.fromAny(kv["horizon"]),
            bookNameOrId = kv["book"] ?: kv["buku"],
            excludeWishlistTitleOrId = kv["exclude_wishlist"] ?: kv["wishlist"],
            oneTimeSpendRupiah = parseLongVal("spend", "one_time_spend", "beli"),
            monthlyCostDeltaRupiah = parseLongVal("monthly_cost", "cicilan", "cost"),
            monthlyIncomeDeltaRupiah = parseLongVal("monthly_income", "income", "pemasukan"),
            delayStartMonths = parseIntVal("delay_months", "delay", "tunda").coerceAtLeast(0),
            addedActiveProjects = parseIntVal("projects", "added_projects", "proyek"),
            addedWeeklyHours = parseFloatVal("hours", "weekly_hours", "jam"),
            addedWeeklyTodos = parseIntVal("todos", "weekly_todos", "tugas"),
            targetWeeklyContent = contentTarget
        )
    }

    private fun resolveBook(snapshot: StressTestSnapshot, bookNameOrId: String?): CuciBookEntity? {
        if (snapshot.books.isEmpty()) return null
        val q = bookNameOrId?.trim().orEmpty()
        if (q.isNotEmpty()) {
            q.toLongOrNull()?.let { id ->
                snapshot.books.firstOrNull { it.id == id }?.let { return it }
            }
            snapshot.books.firstOrNull { it.name.equals(q, ignoreCase = true) }?.let { return it }
            snapshot.books.firstOrNull { it.name.contains(q, ignoreCase = true) }?.let { return it }
            return null
        }
        return snapshot.currentBookId?.let { id -> snapshot.books.firstOrNull { it.id == id } }
            ?: snapshot.books.firstOrNull()
    }

    private data class FinancialBaseline(
        val liquidAssets: Long,
        val totalDebt: Long,
        val netLiquidBuffer: Long,
        val avgMonthlyIn: Long,
        val avgMonthlyOut: Long,
        val monthlyNet: Long,
        val budgetLimit: Long?,
        val budgetSpent: Long,
        val observedSpanDays: Int,
        val baseSavingsRate: Long,
        val topOtherWishlistTitle: String?,
        val topOtherWishlistRemaining: Long
    )

    private fun computeFinancialBaseline(
        snapshot: StressTestSnapshot,
        book: CuciBookEntity?,
        today: LocalDate,
        windowStart: LocalDate,
        windowStartStr: String
    ): FinancialBaseline {
        val todayStr = today.toString()
        val bookAccs = if (book != null) {
            val accIds = CuciMoneyHelpers.parseAccountIds(book.accountIdsJson).toSet()
            val matched = snapshot.accounts.filter { !it.isSavings && it.id in accIds }
            matched.ifEmpty { snapshot.accounts.filter { !it.isSavings } }
        } else {
            snapshot.accounts.filter { !it.isSavings }
        }

        val isDebt: (CuciAccountEntity) -> Boolean = { it.type.lowercase() in DEBT_TYPES }
        val liquidAssets = bookAccs.filter { !isDebt(it) && it.includeAsset }.sumOf { it.balance }
        val totalDebt = bookAccs.filter { isDebt(it) }.sumOf { abs(it.balance) }
        val netLiquidBuffer = liquidAssets - totalDebt

        val bookTrx = snapshot.transactions.filter { t ->
            (book == null || t.bookId == book.id) && t.transferPair == null
        }
        val windowTrx = bookTrx.filter { it.date in windowStartStr..todayStr }

        val minDate = windowTrx.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.minOrNull()
        val observedSpanDays = if (minDate != null) {
            (ChronoUnit.DAYS.between(minDate, today).toInt() + 1).coerceIn(1, 60)
        } else {
            0
        }
        val divisorMonths = observedSpanDays.coerceAtLeast(30) / 30.0
        val totalIn = windowTrx.filter { it.direction == "in" }.sumOf { it.amount }
        val totalOut = windowTrx.filter { it.direction == "out" }.sumOf { it.amount }
        val avgMonthlyIn = (totalIn / divisorMonths).roundToLong()
        val avgMonthlyOut = (totalOut / divisorMonths).roundToLong()
        val monthlyNet = avgMonthlyIn - avgMonthlyOut

        val curYear = today.year
        val curMonth0 = today.monthValue - 1
        val monthPrefix = CuciMoneyHelpers.yearMonthPrefix(curYear, curMonth0)
        val mb = if (book != null) {
            snapshot.masterBudgets.firstOrNull {
                it.bookId == book.id && it.year == curYear && it.month == curMonth0 && it.limitAmount > 0L
            }
        } else null
        val budgetSpent = if (mb != null) {
            bookTrx.filter { t ->
                t.direction == "out" && if (mb.startDate.isNotBlank() && mb.endDate.isNotBlank()) {
                    t.date >= mb.startDate && t.date <= mb.endDate
                } else {
                    t.date.startsWith(monthPrefix)
                }
            }.sumOf { it.amount }
        } else 0L

        val savingsDeposits = windowTrx.filter { !it.savingsPot.isNullOrBlank() && it.direction == "out" }.sumOf { it.amount }
        val baseSavingsRate = if (savingsDeposits > 0L) {
            (savingsDeposits / divisorMonths).roundToLong()
        } else {
            (monthlyNet.coerceAtLeast(0L) * 0.3).roundToLong()
        }

        return FinancialBaseline(
            liquidAssets = liquidAssets,
            totalDebt = totalDebt,
            netLiquidBuffer = netLiquidBuffer,
            avgMonthlyIn = avgMonthlyIn,
            avgMonthlyOut = avgMonthlyOut,
            monthlyNet = monthlyNet,
            budgetLimit = mb?.limitAmount,
            budgetSpent = budgetSpent,
            observedSpanDays = observedSpanDays,
            baseSavingsRate = baseSavingsRate,
            topOtherWishlistTitle = null,
            topOtherWishlistRemaining = 0L
        )
    }

    private fun evaluateFinanceDomain(
        fin: FinancialBaseline,
        scenario: StressTestScenario,
        delayMonths: Int
    ): DomainImpact {
        val impacted = scenario.hasFinancialDelta()
        if (!impacted) {
            return DomainImpact(
                domain = "Keuangan",
                verdict = StressVerdict.AMAN,
                isImpactedByScenario = false,
                headline = "Tidak ada perubahan finansial dalam skenario ini.",
                metrics = listOf("Buffer likuid net: ${CuciMoneyHelpers.formatRp(fin.netLiquidBuffer)}")
            )
        }

        val horizonMonths = scenario.horizon.days / 30.0
        val startLiquidAssets = (fin.liquidAssets + (fin.monthlyNet * delayMonths)).coerceAtLeast(0L)
        val startBuffer = fin.netLiquidBuffer + (fin.monthlyNet * delayMonths)
        val postSpendBuffer = startBuffer - scenario.oneTimeSpendRupiah
        val adjustedMonthlyNet = fin.monthlyNet + scenario.monthlyIncomeDeltaRupiah - scenario.monthlyCostDeltaRupiah
        val projectedEndBuffer = postSpendBuffer + (adjustedMonthlyNet * horizonMonths).roundToLong()

        val budgetRatioPct = fin.budgetLimit?.let { limit ->
            val extraThisMonth = if (delayMonths == 0) scenario.oneTimeSpendRupiah + scenario.monthlyCostDeltaRupiah else 0L
            (((fin.budgetSpent + extraThisMonth) * 100.0) / limit.toDouble()).roundToInt()
        }

        val spendPctOfAssets = if (startLiquidAssets > 0L && scenario.oneTimeSpendRupiah > 0L) {
            (scenario.oneTimeSpendRupiah * 100.0) / startLiquidAssets.toDouble()
        } else 0.0

        val wishlistDelayDays = estimateWishlistDelayDays(fin, postSpendBuffer, adjustedMonthlyNet, scenario)

        val risks = mutableListOf<String>()
        val isRed = postSpendBuffer < 0L ||
            projectedEndBuffer < 0L ||
            spendPctOfAssets > 85.0 ||
            (adjustedMonthlyNet < 0L && projectedEndBuffer < fin.avgMonthlyOut)

        val isYellow = !isRed && (
            (fin.avgMonthlyOut > 0L && projectedEndBuffer < fin.avgMonthlyOut) ||
                (fin.avgMonthlyOut > 0L && postSpendBuffer < fin.avgMonthlyOut) ||
                (budgetRatioPct != null && budgetRatioPct > 100) ||
                wishlistDelayDays >= 14
            )

        val verdict = when {
            isRed -> StressVerdict.MERAH
            isYellow -> StressVerdict.KUNING
            else -> StressVerdict.AMAN
        }

        if (postSpendBuffer < 0L || projectedEndBuffer < 0L) {
            risks.add("Proyeksi saldo likuid net berisiko minus (${CuciMoneyHelpers.formatRp(minOf(postSpendBuffer, projectedEndBuffer))}).")
        }
        if (spendPctOfAssets > 85.0) {
            risks.add("Pengeluaran tunai langsung memakan ${spendPctOfAssets.roundToInt()}% dari aset likuid.")
        }
        if (budgetRatioPct != null && budgetRatioPct > 100) {
            risks.add("Master Budget bulan berjalan terdorong menjadi $budgetRatioPct%.")
        }
        if (wishlistDelayDays >= 14) {
            val wishLabel = fin.topOtherWishlistTitle?.let { "\"$it\"" } ?: "wishlist lain"
            risks.add("Estimasi pemulihan/target $wishLabel mundur sekitar $wishlistDelayDays hari.")
        }

        val metrics = buildList {
            add("Buffer awal jendela: ${CuciMoneyHelpers.formatRp(startBuffer)} -> setelah aksi: ${CuciMoneyHelpers.formatRp(postSpendBuffer)}")
            add("Proyeksi akhir ${scenario.horizon.days}h: ${CuciMoneyHelpers.formatRp(projectedEndBuffer)} (net ${CuciMoneyHelpers.formatRp(adjustedMonthlyNet)}/bln)")
            if (budgetRatioPct != null) add("Proyeksi Master Budget: $budgetRatioPct%")
        }

        val headline = when (verdict) {
            StressVerdict.MERAH -> "Arus kas/buffer terancam jebol pada skenario ini."
            StressVerdict.KUNING -> "Keuangan masih positif tetapi cadangan menyusut atau target tertunda."
            StressVerdict.AMAN -> "Buffer dan arus kas tetap berada di zona aman."
        }

        return DomainImpact(
            domain = "Keuangan",
            verdict = verdict,
            isImpactedByScenario = true,
            headline = headline,
            metrics = metrics,
            risks = risks
        )
    }

    private fun estimateWishlistDelayDays(
        fin: FinancialBaseline,
        postSpendBuffer: Long,
        adjustedMonthlyNet: Long,
        scenario: StressTestScenario
    ): Int {
        var recoveryDays = 0
        if (fin.avgMonthlyOut > 0L && postSpendBuffer < fin.avgMonthlyOut && adjustedMonthlyNet > 0L) {
            val deficit = (fin.avgMonthlyOut - postSpendBuffer).coerceAtLeast(0L)
            recoveryDays = ((deficit.toDouble() / adjustedMonthlyNet.toDouble()) * 30.0).roundToInt()
        }
        var rateDelayDays = 0
        val netDrain = (scenario.monthlyCostDeltaRupiah - scenario.monthlyIncomeDeltaRupiah).coerceAtLeast(0L)
        if (netDrain > 0L && fin.baseSavingsRate > 0L && fin.topOtherWishlistRemaining > 0L) {
            val adjRate = (fin.baseSavingsRate - netDrain).coerceAtLeast(1L)
            if (adjRate < fin.baseSavingsRate) {
                val remaining = fin.topOtherWishlistRemaining
                val oldMonths = remaining.toDouble() / fin.baseSavingsRate.toDouble()
                val newMonths = remaining.toDouble() / adjRate.toDouble()
                rateDelayDays = ((newMonths - oldMonths) * 30.0).roundToInt().coerceAtLeast(0)
            }
        }
        return maxOf(recoveryDays, rateDelayDays)
    }

    private data class CapacityBaseline(
        val activeProjects: Int,
        val pendingTodos: Int,
        val urgentOrOverdue: Int,
        val habitRatePct: Int
    )

    private fun computeCapacityBaseline(
        snapshot: StressTestSnapshot,
        today: LocalDate,
        todayStr: String
    ): CapacityBaseline {
        val activeProjects = snapshot.ideas.count { it.type == "Idea" && it.status == "Proses" }
        val pending = snapshot.todos.filter { !it.done }
        val urgentOrOverdue = pending.count {
            it.priority.equals("urgent", ignoreCase = true) || DailyOsHelpers.isOverdue(it.deadline, todayStr)
        }
        val activeHabits = snapshot.habits.filter { !it.archived }
        val habitRatePct = if (activeHabits.isEmpty()) {
            100
        } else {
            val stats = DailyOsHelpers.getHabitStats30Days(activeHabits, todayStr)
            val scheduled = stats.sumOf { it.scheduledCount }
            val completed = stats.sumOf { it.completedCount }
            if (scheduled == 0) 100 else ((completed.toDouble() / scheduled.toDouble()) * 100.0).roundToInt()
        }
        return CapacityBaseline(
            activeProjects = activeProjects,
            pendingTodos = pending.size,
            urgentOrOverdue = urgentOrOverdue,
            habitRatePct = habitRatePct
        )
    }

    private fun evaluateCapacityDomain(
        cap: CapacityBaseline,
        scenario: StressTestScenario,
        effectiveWeeklyTodos: Int,
        effectiveWeeklyHours: Float
    ): DomainImpact {
        val impacted = scenario.addedActiveProjects != 0 ||
            effectiveWeeklyHours > 0f ||
            effectiveWeeklyTodos != 0 ||
            scenario.targetWeeklyContent != null

        if (!impacted) {
            return DomainImpact(
                domain = "Kapasitas & Habit",
                verdict = StressVerdict.AMAN,
                isImpactedByScenario = false,
                headline = "Tidak ada tambahan beban kerja atau proyek.",
                metrics = listOf("${cap.activeProjects} proyek Proses · Habit 30h ${cap.habitRatePct}%")
            )
        }

        val projectedProjects = (cap.activeProjects + scenario.addedActiveProjects).coerceAtLeast(0)
        val isRed = (projectedProjects >= 4 && cap.habitRatePct < 60) ||
            ((effectiveWeeklyHours >= 12f || effectiveWeeklyTodos >= 8) && cap.urgentOrOverdue >= 3)
        val isYellow = !isRed && (
            projectedProjects >= 3 ||
                ((effectiveWeeklyHours >= 6f || effectiveWeeklyTodos >= 4) && cap.habitRatePct < 80)
            )
        val verdict = when {
            isRed -> StressVerdict.MERAH
            isYellow -> StressVerdict.KUNING
            else -> StressVerdict.AMAN
        }

        val risks = mutableListOf<String>()
        if (projectedProjects >= 3) {
            risks.add("Jumlah proyek aktif menjadi $projectedProjects (risiko fokus terpecah).")
        }
        if (cap.urgentOrOverdue >= 3 && (effectiveWeeklyTodos > 0 || effectiveWeeklyHours > 0f)) {
            risks.add("Sudah ada ${cap.urgentOrOverdue} tugas urgent/lewat tenggat yang belum selesai.")
        }

        val metrics = buildList {
            add("Proyek Proses: ${cap.activeProjects} -> $projectedProjects")
            if (effectiveWeeklyTodos > 0 || effectiveWeeklyHours > 0f) {
                add("Tambahan beban: +$effectiveWeeklyTodos to-do/mgg (+${formatHours(effectiveWeeklyHours)} jam/mgg)")
            }
            add("Habit rate 30h: ${cap.habitRatePct}% · To-do urgent/lewat: ${cap.urgentOrOverdue}")
        }

        val headline = when (verdict) {
            StressVerdict.MERAH -> "Kapasitas tugas dan fokus berisiko overload."
            StressVerdict.KUNING -> "Beban bertambah cukup padat; jaga agar habit utama tidak tergeser."
            StressVerdict.AMAN -> "Tambahan beban masih masuk dalam kapasitas harianmu."
        }

        return DomainImpact(
            domain = "Kapasitas & Habit",
            verdict = verdict,
            isImpactedByScenario = true,
            headline = headline,
            metrics = metrics,
            risks = risks
        )
    }

    private data class KontenBaseline(
        val readyCount: Int,
        val scriptingCount: Int,
        val ideaCount: Int,
        val syncedThisWeek: Int,
        val historicalPublishedCount: Int,
        val historicalWeeklyPub: Double
    ) {
        fun netNewSlotsFor(targetWeekly: Int): Int = (targetWeekly - syncedThisWeek).coerceAtLeast(0)
    }

    private fun computeKontenBaseline(
        snapshot: StressTestSnapshot,
        today: LocalDate,
        windowStartStr: String,
        todayStr: String
    ): KontenBaseline {
        val ready = snapshot.kontenItems.count { it.status == "READY" }
        val scripting = snapshot.kontenItems.count { it.status == "SCRIPTING" }
        val idea = snapshot.kontenItems.count { it.status == "IDEA" }

        val weekStart = KontenKuHelpers.currentWeekStartDate(today)
        val weekDates = KontenKuHelpers.weekRangeDates(weekStart).toSet()
        val syncedThisWeek = snapshot.kontenItems.count {
            it.scheduledDate.trim() in weekDates && !it.dailyOsTodoId.isNullOrBlank()
        }

        val zone = ZoneId.systemDefault()
        val pubCount60d = snapshot.kontenItems.count { item ->
            if (item.status != "PUBLISHED") return@count false
            val sched = item.scheduledDate.trim()
            if (sched.isNotEmpty()) {
                sched in windowStartStr..todayStr
            } else {
                val updatedDate = Instant.ofEpochMilli(item.updatedAt).atZone(zone).toLocalDate().toString()
                updatedDate in windowStartStr..todayStr
            }
        }
        val historicalWeeklyPub = pubCount60d / (60.0 / 7.0)

        return KontenBaseline(
            readyCount = ready,
            scriptingCount = scripting,
            ideaCount = idea,
            syncedThisWeek = syncedThisWeek,
            historicalPublishedCount = pubCount60d,
            historicalWeeklyPub = historicalWeeklyPub
        )
    }

    private fun evaluateKontenDomain(
        kb: KontenBaseline,
        scenario: StressTestScenario
    ): DomainImpact {
        val target = scenario.targetWeeklyContent
        if (target == null) {
            return DomainImpact(
                domain = "KontenKu",
                verdict = StressVerdict.AMAN,
                isImpactedByScenario = false,
                headline = "Target produksi KontenKu tidak diubah.",
                metrics = listOf("Siap posting: ${kb.readyCount} · Lagi ditulis: ${kb.scriptingCount}")
            )
        }

        val readyPlusScripting = kb.readyCount + kb.scriptingCount
        val stockShort = target > 0 && readyPlusScripting < target
        val isRed = target > 0 && stockShort && (
            (kb.historicalWeeklyPub > 0.0 && target > kb.historicalWeeklyPub * 2.0) ||
                (kb.historicalWeeklyPub == 0.0 && readyPlusScripting == 0 && target >= 3)
            )
        val isYellow = !isRed && target > 0 && (
            (kb.historicalWeeklyPub == 0.0 && target in 1..2) ||
                (kb.historicalWeeklyPub > 0.0 && target > kb.historicalWeeklyPub * 1.3) ||
                stockShort
            )
        val verdict = when {
            isRed -> StressVerdict.MERAH
            isYellow -> StressVerdict.KUNING
            else -> StressVerdict.AMAN
        }

        val netNew = kb.netNewSlotsFor(target)
        val risks = mutableListOf<String>()
        if (stockShort) {
            risks.add("Stok Siap+Ditulis ($readyPlusScripting) belum cukup untuk target $target konten minggu ini.")
        }
        if (kb.historicalWeeklyPub == 0.0 && target > 0) {
            risks.add("Belum ada histori konten PUBLISHED 60h; butuh konsistensi baru dari nol.")
        }

        val headline = when (verdict) {
            StressVerdict.MERAH -> "Target $target konten/mgg berisiko macet karena stok draf belum siap."
            StressVerdict.KUNING -> "Target $target konten/mgg masih bisa dikejar tapi perlu isi stok mingguan."
            StressVerdict.AMAN -> "Stok draf dan ritme publikasi mendukung target $target konten/mgg."
        }

        return DomainImpact(
            domain = "KontenKu",
            verdict = verdict,
            isImpactedByScenario = true,
            headline = headline,
            metrics = listOf(
                "Target: $target/mgg (sudah sync Daily OS: ${kb.syncedThisWeek}, slot baru: +$netNew)",
                "Stok draf: ${kb.readyCount} READY + ${kb.scriptingCount} SCRIPTING + ${kb.ideaCount} IDEA"
            ),
            risks = risks
        )
    }

    private data class EnergyBaseline(
        val entriesCount: Int,
        val lowEnergyRatio: Double
    )

    private fun computeEnergyBaseline(
        snapshot: StressTestSnapshot,
        windowStartStr: String,
        todayStr: String
    ): EnergyBaseline {
        val visible = snapshot.kronikEntries.filter {
            !it.isArchived && !it.moodStatus.isNullOrBlank() && it.date in windowStartStr..todayStr
        }
        if (visible.isEmpty()) return EnergyBaseline(0, 0.0)
        val lowCount = visible.count { it.moodStatus?.trim() in LOW_ENERGY_MOODS }
        return EnergyBaseline(
            entriesCount = visible.size,
            lowEnergyRatio = lowCount.toDouble() / visible.size.toDouble()
        )
    }

    private fun evaluateEnergyDomain(
        energy: EnergyBaseline,
        kgSignals: List<String>,
        scenario: StressTestScenario,
        effectiveWeeklyTodos: Int,
        effectiveWeeklyHours: Float
    ): DomainImpact {
        val addsWorkload = scenario.addedActiveProjects > 0 ||
            effectiveWeeklyHours > 0f ||
            effectiveWeeklyTodos > 0 ||
            scenario.targetWeeklyContent != null

        if (!addsWorkload) {
            return DomainImpact(
                domain = "Energi & Kronik",
                verdict = StressVerdict.AMAN,
                isImpactedByScenario = false,
                headline = "Skenario tidak menambah beban waktu/energi rutin.",
                metrics = listOf("Entri mood 60h: ${energy.entriesCount}")
            )
        }

        val lowPct = (energy.lowEnergyRatio * 100.0).roundToInt()
        val isRed = energy.entriesCount > 0 && energy.lowEnergyRatio >= 0.45
        val isYellow = !isRed && ((energy.entriesCount > 0 && energy.lowEnergyRatio >= 0.25) || kgSignals.isNotEmpty())
        val verdict = when {
            isRed -> StressVerdict.MERAH
            isYellow -> StressVerdict.KUNING
            else -> StressVerdict.AMAN
        }

        val risks = mutableListOf<String>()
        if (isRed) risks.add("$lowPct% catatan Kronik 60 hari terakhir bermood Lelah/Berat/Kabur; rawan burnout.")
        if (kgSignals.isNotEmpty()) risks.add("Otak Digital mencatat sinyal: ${kgSignals.first()}.")

        val headline = when (verdict) {
            StressVerdict.MERAH -> "Energi historis sedang rentan lelah untuk menanggung beban baru."
            StressVerdict.KUNING -> "Ada sinyal kelelahan ringan atau pola konflik habit di Otak Digital."
            StressVerdict.AMAN -> "Kondisi energi mendukung penambahan komitmen baru."
        }

        return DomainImpact(
            domain = "Energi & Kronik",
            verdict = verdict,
            isImpactedByScenario = true,
            headline = headline,
            metrics = listOf("Mood berat/lelah 60h: $lowPct% (${energy.entriesCount} entri)"),
            risks = risks
        )
    }

    private fun buildDominoEffects(
        finBaseline: FinancialBaseline,
        financeImpact: DomainImpact,
        capBaseline: CapacityBaseline,
        capacityImpact: DomainImpact,
        energyBaseline: EnergyBaseline,
        scenario: StressTestScenario,
        effectiveWeeklyHours: Float
    ): List<String> {
        val out = mutableListOf<String>()
        if (financeImpact.isImpactedByScenario && financeImpact.verdict != StressVerdict.AMAN && finBaseline.avgMonthlyOut > 0L) {
            out.add("Cadangan kas menipis sehingga setoran tabungan Wishlist lain berisiko melambat.")
        }
        if (capacityImpact.isImpactedByScenario && effectiveWeeklyHours >= 6f && capBaseline.habitRatePct < 80) {
            out.add("Tambahan +${formatHours(effectiveWeeklyHours)} jam/mgg berisiko menurunkan habit 30h (${capBaseline.habitRatePct}%).")
        }
        if (scenario.addedActiveProjects > 0 && energyBaseline.lowEnergyRatio >= 0.25) {
            out.add("Menambah proyek saat Kronik menunjukkan mood berat/lelah dapat memicu penundaan to-do lain.")
        }
        return out
    }

    private fun buildAlternatives(
        snapshot: StressTestSnapshot,
        scenario: StressTestScenario,
        financeImpact: DomainImpact,
        capacityImpact: DomainImpact,
        kontenImpact: DomainImpact
    ): List<String> {
        val out = mutableListOf<String>()
        if (financeImpact.isImpactedByScenario && financeImpact.verdict != StressVerdict.AMAN && scenario.oneTimeSpendRupiah > 0L) {
            val cicilReport = evaluateInternal(
                snapshot = snapshot,
                scenario = scenario.copy(
                    title = "${scenario.title} (Cicil 6 Bln)",
                    oneTimeSpendRupiah = 0L,
                    monthlyCostDeltaRupiah = scenario.monthlyCostDeltaRupiah + (scenario.oneTimeSpendRupiah / 6L)
                ),
                includeAlternatives = false
            )
            val delayReport = evaluateInternal(
                snapshot = snapshot,
                scenario = scenario.copy(
                    title = "${scenario.title} (Tunda 2 Bln)",
                    delayStartMonths = scenario.delayStartMonths + 2
                ),
                includeAlternatives = false
            )
            out.add("Cicil 6 bln (${CuciMoneyHelpers.formatRp(scenario.oneTimeSpendRupiah / 6L)}/bln): ${cicilReport.overallVerdict.label}")
            out.add("Tunda ${scenario.delayStartMonths + 2} bln: ${delayReport.overallVerdict.label}")
        }
        if (capacityImpact.isImpactedByScenario && capacityImpact.verdict != StressVerdict.AMAN && scenario.addedActiveProjects > 0) {
            val parkReport = evaluateInternal(
                snapshot = snapshot,
                scenario = scenario.copy(addedActiveProjects = (scenario.addedActiveProjects - 1).coerceAtLeast(0)),
                includeAlternatives = false
            )
            out.add("Parkirkan 1 proyek Proses sebelum mulai: ${parkReport.overallVerdict.label}")
        }
        if (kontenImpact.isImpactedByScenario && kontenImpact.verdict != StressVerdict.AMAN && (scenario.targetWeeklyContent ?: 0) > 1) {
            val lowerTarget = (scenario.targetWeeklyContent ?: 2) - 1
            val lowerReport = evaluateInternal(
                snapshot = snapshot,
                scenario = scenario.copy(targetWeeklyContent = lowerTarget),
                includeAlternatives = false
            )
            out.add("Turunkan target ke $lowerTarget konten/mgg: ${lowerReport.overallVerdict.label}")
        }
        return out
    }

    private fun formatRate(v: Double): String {
        val rounded = (v * 10.0).roundToInt() / 10.0
        return if (rounded == rounded.toInt().toDouble()) rounded.toInt().toString() else rounded.toString()
    }

    private fun formatHours(h: Float): String {
        return if (h == h.toInt().toFloat()) h.toInt().toString() else String.format(java.util.Locale.US, "%.1f", h)
    }
}
