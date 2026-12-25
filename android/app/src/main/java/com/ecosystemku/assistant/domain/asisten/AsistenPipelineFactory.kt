package com.ecosystemku.assistant.domain.asisten

import android.content.Context
import android.content.SharedPreferences
import com.ecosystemku.assistant.data.audio.TtsAudioManager
import com.ecosystemku.assistant.data.kg.BehavioralSignalSync
import com.ecosystemku.assistant.data.kg.KnowledgeGraphRepository
import com.ecosystemku.assistant.data.local.AssistantDatabase
import com.ecosystemku.assistant.data.network.ChatSseClient
import com.ecosystemku.assistant.data.network.LinkkuMetaClient
import com.ecosystemku.assistant.data.network.MemoryClient
import com.ecosystemku.assistant.data.skills.RemSkillRegistry
import com.ecosystemku.assistant.data.skills.SkillFileStore
import com.ecosystemku.assistant.data.skills.SkillReferenceRetriever
import com.ecosystemku.assistant.device.DeviceActionEvent
import kotlinx.coroutines.CoroutineScope

data class AsistenPipelineBundle(
    val db: AssistantDatabase,
    val asistenPrefs: SharedPreferences,
    val cuciPrefs: SharedPreferences,
    val subAppSnapshotLoader: SubAppSnapshotLoader,
    val kgRepository: KnowledgeGraphRepository,
    val behavioralSignalSync: BehavioralSignalSync,
    val skillFileStore: SkillFileStore,
    val skillRegistry: RemSkillRegistry,
    val skillReferenceRetriever: SkillReferenceRetriever,
    val memoryClient: MemoryClient,
    val linkkuMetaClient: LinkkuMetaClient,
    val promptBuilder: RemPromptBuilder,
    val searchEngine: LocalArchiveSearchEngine,
    val actionDispatcher: RemActionDispatcher,
    val orchestrator: RemChatOrchestrator
)

/**
 * Factory tunggal untuk merangkai seluruh pipeline asisten Rem (prompt builder,
 * hybrid search engine, action dispatcher, dan chat orchestrator) agar konfigurasi
 * antara AsistenViewModel dan AssistOverlayViewModel selalu konsisten.
 */
object AsistenPipelineFactory {
    fun create(
        appContext: Context,
        scope: CoroutineScope,
        sseClient: ChatSseClient,
        audioManager: TtsAudioManager,
        callbacks: OrchestratorUiCallbacks,
        onDeviceEvent: (DeviceActionEvent) -> Unit,
        onLastCuciAccSaved: (() -> Unit)? = null
    ): AsistenPipelineBundle {
        val context = appContext.applicationContext
        val db = AssistantDatabase.getInstance(context)
        val asistenPrefs = context.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
        val cuciPrefs = context.getSharedPreferences("cucimoney_prefs", Context.MODE_PRIVATE)
        val dailyOsPrefs = context.getSharedPreferences("dailyos_prefs", Context.MODE_PRIVATE)
        val idekuPrefs = context.getSharedPreferences("ideku_prefs", Context.MODE_PRIVATE)
        val linkkuPrefs = context.getSharedPreferences("linkku_prefs", Context.MODE_PRIVATE)
        val subAppSnapshotLoader = SubAppSnapshotLoader(
            db = db,
            cuciPrefs = cuciPrefs,
            dailyOsPrefs = dailyOsPrefs,
            idekuPrefs = idekuPrefs,
            linkkuPrefs = linkkuPrefs
        )

        val chatDao = db.chatDao()
        val userMemoryDao = db.userMemoryDao()
        val kronikDao = db.kronikDao()
        val linkkuDao = db.linkkuDao()
        val cuciMoneyDao = db.cuciMoneyDao()
        val idekuDao = db.idekuDao()
        val dailyOsDao = db.dailyOsDao()
        val kontenKuDao = db.kontenKuDao()
        val remReminderDao = db.remReminderDao()
        val kgDao = db.knowledgeGraphDao()
        val skillDao = db.skillDao()

        val kgRepository = KnowledgeGraphRepository(kgDao)
        val behavioralSignalSync = BehavioralSignalSync(db, kgRepository)
        val skillFileStore = SkillFileStore(context)
        val skillRegistry = RemSkillRegistry(context, skillDao, skillFileStore)
        val skillReferenceRetriever = SkillReferenceRetriever(skillDao)
        val memoryClient = MemoryClient(sseClient.httpClient)
        val linkkuMetaClient = LinkkuMetaClient(sseClient.httpClient)

        val promptBuilder = RemPromptBuilder(
            chatDao = chatDao,
            userMemoryDao = userMemoryDao,
            kgRepository = kgRepository,
            kronikDao = kronikDao,
            linkkuDao = linkkuDao,
            remReminderDao = remReminderDao,
            skillRegistry = skillRegistry,
            skillReferenceRetriever = skillReferenceRetriever
        )

        val searchEngine = LocalArchiveSearchEngine(
            appContext = context,
            kronikDao = kronikDao,
            idekuDao = idekuDao,
            chatDao = chatDao,
            userMemoryDao = userMemoryDao,
            remReminderDao = remReminderDao,
            kgRepository = kgRepository,
            linkkuMetaClient = linkkuMetaClient,
            skillReferenceRetriever = skillReferenceRetriever,
            kontenKuDao = kontenKuDao
        )

        val actionDispatcher = RemActionDispatcher(
            appContext = context,
            backgroundScope = scope,
            userMemoryDao = userMemoryDao,
            kgRepository = kgRepository,
            kronikDao = kronikDao,
            linkkuDao = linkkuDao,
            linkkuMetaClient = linkkuMetaClient,
            cuciMoneyDao = cuciMoneyDao,
            idekuDao = idekuDao,
            dailyOsDao = dailyOsDao,
            remReminderDao = remReminderDao,
            wishlistCallbacks = RemSessionStore.createWishlistCallbacks(
                cuciPrefs = cuciPrefs,
                db = db,
                onLastAccSaved = onLastCuciAccSaved
            ),
            onDeviceEvent = onDeviceEvent,
            skillRegistry = skillRegistry,
            chatDao = chatDao,
            kontenKuDao = kontenKuDao
        )

        val orchestrator = RemChatOrchestrator(
            appContext = context,
            scope = scope,
            asistenPrefs = asistenPrefs,
            chatDao = chatDao,
            userMemoryDao = userMemoryDao,
            kgRepository = kgRepository,
            behavioralSignalSync = behavioralSignalSync,
            sseClient = sseClient,
            memoryClient = memoryClient,
            audioManager = audioManager,
            promptBuilder = promptBuilder,
            searchEngine = searchEngine,
            actionDispatcher = actionDispatcher,
            callbacks = callbacks,
            subAppContextProvider = subAppSnapshotLoader
        )

        return AsistenPipelineBundle(
            db = db,
            asistenPrefs = asistenPrefs,
            cuciPrefs = cuciPrefs,
            subAppSnapshotLoader = subAppSnapshotLoader,
            kgRepository = kgRepository,
            behavioralSignalSync = behavioralSignalSync,
            skillFileStore = skillFileStore,
            skillRegistry = skillRegistry,
            skillReferenceRetriever = skillReferenceRetriever,
            memoryClient = memoryClient,
            linkkuMetaClient = linkkuMetaClient,
            promptBuilder = promptBuilder,
            searchEngine = searchEngine,
            actionDispatcher = actionDispatcher,
            orchestrator = orchestrator
        )
    }
}
