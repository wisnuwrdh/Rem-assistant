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
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import java.time.LocalDate

enum class StressHorizon(val days: Int) {
    DAYS_30(30),
    DAYS_60(60),
    DAYS_90(90);

    companion object {
        fun fromAny(raw: String?): StressHorizon {
            val clean = raw?.trim().orEmpty()
            return when {
                clean.contains("30") -> DAYS_30
                clean.contains("90") -> DAYS_90
                else -> DAYS_60
            }
        }
    }
}

enum class StressVerdict(val label: String, val severity: Int) {
    AMAN("Aman", 0),
    KUNING("Waspada", 1),
    MERAH("Risiko Tinggi", 2)
}

data class StressTestSnapshot(
    val today: LocalDate,
    val currentBookId: Long? = null,
    val books: List<CuciBookEntity> = emptyList(),
    val accounts: List<CuciAccountEntity> = emptyList(),
    val transactions: List<CuciTransactionEntity> = emptyList(),
    val masterBudgets: List<CuciMasterBudgetEntity> = emptyList(),
    val wishlists: List<CuciWishlistEntity> = emptyList(),
    val habits: List<DailyOsHabitEntity> = emptyList(),
    val todos: List<DailyOsTodoEntity> = emptyList(),
    val ideas: List<IdekuIdeaEntity> = emptyList(),
    val kontenItems: List<ContentItemEntity> = emptyList(),
    val kronikEntries: List<KronikEntryEntity> = emptyList(),
    val kgTriples: List<KgTripleSummary> = emptyList()
)

data class StressTestScenario(
    val title: String,
    val horizon: StressHorizon = StressHorizon.DAYS_60,
    val bookNameOrId: String? = null,
    val excludeWishlistTitleOrId: String? = null,
    val oneTimeSpendRupiah: Long = 0L,
    val monthlyCostDeltaRupiah: Long = 0L,
    val monthlyIncomeDeltaRupiah: Long = 0L,
    val delayStartMonths: Int = 0,
    val addedActiveProjects: Int = 0,
    val addedWeeklyHours: Float = 0f,
    val addedWeeklyTodos: Int = 0,
    val targetWeeklyContent: Int? = null
) {
    fun hasFinancialDelta(): Boolean =
        oneTimeSpendRupiah != 0L || monthlyCostDeltaRupiah != 0L || monthlyIncomeDeltaRupiah != 0L
}

data class DomainImpact(
    val domain: String,
    val verdict: StressVerdict,
    val isImpactedByScenario: Boolean,
    val headline: String,
    val metrics: List<String>,
    val risks: List<String> = emptyList()
)

data class StressTestReport(
    val scenarioTitle: String,
    val horizonDays: Int,
    val delayStartMonths: Int,
    val resolvedBookName: String?,
    val overallVerdict: StressVerdict,
    val confidenceNote: String,
    val baselineSummary: List<String>,
    val domainImpacts: List<DomainImpact>,
    val dominoEffects: List<String>,
    val alternativesSuggested: List<String>,
    val kgSignals: List<String>
)
