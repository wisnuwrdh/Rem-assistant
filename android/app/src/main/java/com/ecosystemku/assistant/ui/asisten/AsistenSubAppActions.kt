package com.ecosystemku.assistant.ui.asisten

import android.content.SharedPreferences
import com.ecosystemku.assistant.data.local.AssistantDatabase
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.network.DailyOsAiClient
import com.ecosystemku.assistant.data.network.IdekuAiClient
import com.ecosystemku.assistant.data.network.KronikMoodClient
import com.ecosystemku.assistant.data.network.LinkkuMetaClient
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyActions
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsActions
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsUiState
import com.ecosystemku.assistant.ui.apps.ideku.IdekuActions
import com.ecosystemku.assistant.ui.apps.ideku.IdekuUiState
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuActions
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuUiState
import com.ecosystemku.assistant.ui.apps.kronik.KronikActions
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuActions
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job

/**
 * Kontrak dependensi minimal agar pembuat aksi sub-aplikasi tetap terpisah
 * dari state internal dan lifecycle `AsistenViewModel`.
 */
internal class SubAppActionDeps(
    val scope: CoroutineScope,
    val db: AssistantDatabase,
    val dailyOsPrefs: SharedPreferences,
    val idekuPrefs: SharedPreferences,
    val cuciPrefs: SharedPreferences,
    val linkkuPrefs: SharedPreferences,
    val dailyOsAiClient: DailyOsAiClient,
    val idekuAiClient: IdekuAiClient,
    val kronikMoodClient: KronikMoodClient,
    val linkkuMetaClient: LinkkuMetaClient,
    val currentCuciMoneyState: () -> CuciMoneyUiState,
    val currentDailyOsState: () -> DailyOsUiState,
    val currentIdekuState: () -> IdekuUiState,
    val currentLinkkuState: () -> LinkkuUiState,
    val currentKontenKuState: () -> KontenKuUiState,
    val onRefreshDailyOsPrefs: () -> Unit,
    val onRefreshIdekuPrefs: () -> Unit,
    val onRefreshCuciPrefs: () -> Unit,
    val onRefreshLinkkuPrefs: () -> Unit,
    val onRefreshCoachMemory: () -> Unit,
    val onSyncKontenToDailyOs: suspend (ContentItemEntity) -> Unit,
    val onStartKontenHandoff: (item: ContentItemEntity?, evaluateMode: Boolean) -> Unit,
    val onResetCuciMoney: () -> Unit,
    val onResetLinkku: () -> Unit,
    val onResetKronik: () -> Unit
)

/**
 * Koordinator delegasi pembuat `Actions` untuk seluruh sub-aplikasi
 * (Daily OS, IdeKu, CuciMoney+, LinkKu, Kronik, dan KontenKu).
 */
internal class AsistenSubAppActions(
    private val deps: SubAppActionDeps
) {
    private var kronikSaveJob: Job? = null

    fun cancelKronikSaveJob() {
        kronikSaveJob?.cancel()
    }

    fun createDailyOsActions(): DailyOsActions = buildDailyOsActions(deps)

    fun createIdekuActions(): IdekuActions = buildIdekuActions(deps)

    fun createCuciMoneyActions(): CuciMoneyActions = buildCuciMoneyActions(deps)

    fun createLinkkuActions(): LinkkuActions = buildLinkkuActions(deps)

    fun createKronikActions(): KronikActions = buildKronikActions(
        deps = deps,
        getSaveJob = { kronikSaveJob },
        setSaveJob = { kronikSaveJob = it }
    )

    fun createKontenKuActions(): KontenKuActions = buildKontenKuActions(deps)
}
