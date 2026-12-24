package com.ecosystemku.assistant.data.backup

import android.content.Context
import com.ecosystemku.assistant.data.hesych.HesychBackupCodec
import com.ecosystemku.assistant.data.hesych.HesychBackupCodec.toEntity
import com.ecosystemku.assistant.data.kg.KgBackupWrapperDto
import com.ecosystemku.assistant.data.kg.KnowledgeGraphHelpers
import com.ecosystemku.assistant.data.local.AssistantDatabase
import com.ecosystemku.assistant.data.local.ChatMessageEntity
import com.ecosystemku.assistant.data.local.ChatSessionEntity
import com.ecosystemku.assistant.data.local.ConversationSummaryEntity
import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.data.local.CuciAccountEntity
import com.ecosystemku.assistant.data.local.CuciBookEntity
import com.ecosystemku.assistant.data.local.CuciCategoryEntity
import com.ecosystemku.assistant.data.local.CuciMasterBudgetEntity
import com.ecosystemku.assistant.data.local.CuciMemberEntity
import com.ecosystemku.assistant.data.local.CuciTransactionEntity
import com.ecosystemku.assistant.data.local.CuciWishlistEntity
import com.ecosystemku.assistant.data.local.HesychHistoryEntity
import com.ecosystemku.assistant.data.local.HesychMetaEntity
import com.ecosystemku.assistant.data.local.IdekuIdeaEntity
import com.ecosystemku.assistant.data.local.KgEdgeEntity
import com.ecosystemku.assistant.data.local.KgNodeEntity
import com.ecosystemku.assistant.data.local.KontenKuDao
import com.ecosystemku.assistant.data.local.LinkkuBackupWrapperDto
import com.ecosystemku.assistant.data.local.LinkkuCategoryEntity
import com.ecosystemku.assistant.data.local.LinkkuEncryptedPrivatePayloadDto
import com.ecosystemku.assistant.data.local.SkillReferenceOrigin
import com.ecosystemku.assistant.data.local.SkillSourceType
import com.ecosystemku.assistant.data.network.DailyOsCoachMemoryDto
import com.ecosystemku.assistant.data.skills.RemSkillRegistry
import com.ecosystemku.assistant.data.skills.SkillFileStore
import com.ecosystemku.assistant.live2d.AndroidCostumeBaseAssetsProvider
import com.ecosystemku.assistant.live2d.CostumePrefsKeys
import com.ecosystemku.assistant.live2d.CostumeStore
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyHelpers
import java.util.UUID
import com.ecosystemku.assistant.ui.apps.cucimoney.CuciMoneyUiState
import com.ecosystemku.assistant.ui.apps.dailyos.DailyOsHelpers
import com.ecosystemku.assistant.ui.apps.ideku.IdekuHelpers
import com.ecosystemku.assistant.ui.apps.kontenku.ContentHookBackupDto
import com.ecosystemku.assistant.ui.apps.kontenku.ContentItemBackupDto
import com.ecosystemku.assistant.ui.apps.kontenku.ContentProfileBackupDto
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuBackupWrapperDto
import com.ecosystemku.assistant.ui.apps.kronik.KronikHelpers
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuCrypto
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuHelpers
import com.ecosystemku.assistant.ui.apps.linkku.LinkkuHelpers.toEntity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

@Serializable
private data class EcosystemManifestDto(
    val version: Int = 3,
    val app: String = "asisten-rem",
    val exportedAt: String = "",
    val profileName: String = "Mahfud"
)

@Serializable
private data class AsistenBackupChatDto(
    val role: String,
    val content: String,
    val expressionTag: String? = null,
    val createdAt: Long = 0L,
    val choicesJson: String? = null,
    val sessionId: Long = 1L,
    val attachmentsJson: String? = null,
    val contextTraceJson: String? = null
)

@Serializable
private data class AsistenBackupSessionDto(
    val id: Long = 0L,
    val title: String = "Obrolan Baru",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val rollingSummary: String? = null,
    val summarizedCount: Int = 0,
    val activeSkillIdsJson: String = "[]"
)

@Serializable
private data class AsistenBackupMemoryDto(
    val category: String,
    val factKey: String,
    val factValue: String,
    val confidence: Float = 0.8f,
    val status: String = "active",
    val createdAt: Long = 0L,
    val deprecatedAt: Long? = null,
    val supersededBy: String? = null
)

@Serializable
private data class AsistenBackupSummaryDto(
    val summaryText: String,
    val turnCount: Int = 0,
    val createdAt: Long = 0L
)

@Serializable
private data class AsistenBackupWrapperDto(
    val profileName: String = "Mahfud",
    val autoLearnMemory: Boolean = true,
    val messages: List<AsistenBackupChatDto> = emptyList(),
    val sessions: List<AsistenBackupSessionDto> = emptyList(),
    val memories: List<AsistenBackupMemoryDto> = emptyList(),
    val summaries: List<AsistenBackupSummaryDto> = emptyList(),
    val memoryProfileJson: String? = null
)

object KontenKuBackupCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    fun encodeKontenKuBackup(
        profile: ContentProfileEntity?,
        items: List<ContentItemEntity>,
        hooks: List<ContentHookEntity>
    ): String {
        val wrapper = KontenKuBackupWrapperDto(
            version = 1,
            profile = profile?.toBackupDto(),
            items = items.map { it.toBackupDto() },
            hooks = hooks.map { it.toBackupDto() },
            exportedAt = Instant.now().toString()
        )
        return json.encodeToString(wrapper)
    }

    fun decodeKontenKuBackupOrNull(rawJson: String): KontenKuBackupWrapperDto? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val element = json.parseToJsonElement(rawJson)
            if (element !is JsonObject) return null
            json.decodeFromJsonElement(KontenKuBackupWrapperDto.serializer(), element)
        }.getOrNull()
    }

    fun decodeKontenKuBackup(rawJson: String): KontenKuBackupWrapperDto =
        decodeKontenKuBackupOrNull(rawJson) ?: KontenKuBackupWrapperDto()

    suspend fun restoreToDao(
        dao: KontenKuDao,
        wrapper: KontenKuBackupWrapperDto,
        replaceAll: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (replaceAll) {
            dao.deleteAllHooks()
            dao.deleteAllItems()
            dao.deleteAllProfiles()
            wrapper.profile?.let { incoming ->
                dao.upsertProfile(incoming.toEntity(fallbackTimestamp = nowMs).copy(id = 1L))
            }
        } else {
            val existingProfile = dao.getProfileOnce()
            if (wrapper.profile != null && (existingProfile == null || existingProfile.isEffectivelyEmpty())) {
                dao.upsertProfile(
                    wrapper.profile.toEntity(fallbackTimestamp = nowMs)
                        .copy(id = existingProfile?.id ?: 1L)
                )
            }
        }

        val existingItems = if (replaceAll) emptyList() else dao.getAllItemsOnce()
        val occupiedItemIds = existingItems.map { it.id }.toMutableSet()
        val existingKeyToId = mutableMapOf<String, Long>()
        existingItems.forEach { existing ->
            existingKeyToId.putIfAbsent(
                itemDedupeKey(existing.title, existing.platform, existing.createdAt),
                existing.id
            )
        }

        val idMap = mutableMapOf<Long, Long>()
        val itemsPendingParentRemap = mutableListOf<Pair<ContentItemEntity, Long>>()

        wrapper.items.forEach { dto ->
            val baseEntity = dto.toEntity(fallbackTimestamp = nowMs)
            if (baseEntity.title.isBlank() && baseEntity.hook.isBlank() && baseEntity.body.isBlank()) {
                return@forEach
            }
            val dedupeKey = itemDedupeKey(baseEntity.title, baseEntity.platform, baseEntity.createdAt)
            if (!replaceAll && dedupeKey in existingKeyToId) {
                val existingId = existingKeyToId.getValue(dedupeKey)
                if (dto.id > 0L) {
                    idMap.putIfAbsent(dto.id, existingId)
                }
                return@forEach
            }

            val targetId = if (dto.id > 0L && dto.id !in occupiedItemIds) dto.id else 0L
            val toInsert = baseEntity.copy(id = targetId, parentContentId = null)
            val newId = dao.insertItem(toInsert)
            occupiedItemIds.add(newId)
            existingKeyToId.putIfAbsent(dedupeKey, newId)
            if (dto.id > 0L) {
                idMap[dto.id] = newId
            }

            val oldParentId = dto.parentContentId?.takeIf { it > 0L }
            if (oldParentId != null) {
                itemsPendingParentRemap.add(toInsert.copy(id = newId) to oldParentId)
            }
        }

        itemsPendingParentRemap.forEach { (insertedEntity, oldParentId) ->
            val resolvedParentId = idMap[oldParentId]
            if (resolvedParentId != null && resolvedParentId != insertedEntity.id) {
                dao.updateItem(insertedEntity.copy(parentContentId = resolvedParentId))
            }
        }

        val existingHooks = if (replaceAll) emptyList() else dao.getAllHooksOnce()
        val occupiedHookIds = existingHooks.map { it.id }.toMutableSet()
        val existingHookKeys = existingHooks
            .map { hookDedupeKey(it.hookText) }
            .toMutableSet()

        wrapper.hooks.forEach { dto ->
            if (dto.hookText.isBlank()) {
                return@forEach
            }
            val hookKey = hookDedupeKey(dto.hookText)
            if (!replaceAll && hookKey in existingHookKeys) {
                return@forEach
            }
            val targetId = if (dto.id > 0L && dto.id !in occupiedHookIds) dto.id else 0L
            val newId = dao.insertHook(dto.toEntity(idOverride = targetId, fallbackTimestamp = nowMs))
            occupiedHookIds.add(newId)
            existingHookKeys.add(hookKey)
        }
    }

    private fun ContentProfileEntity.isEffectivelyEmpty(): Boolean {
        return audienceSummary.isBlank() &&
            brandTone.isBlank() &&
            guardrails.isBlank() &&
            (pillarsJson.isBlank() || pillarsJson.trim() == "[]") &&
            (personasJson.isBlank() || personasJson.trim() == "[]") &&
            (ctaTemplatesJson.isBlank() || ctaTemplatesJson.trim() == "[]") &&
            (reviewsJson.isBlank() || reviewsJson.trim() == "[]")
    }

    private fun itemDedupeKey(title: String, platform: String, createdAt: Long): String {
        return "${title.trim().lowercase(Locale.ROOT)}|${platform.trim().lowercase(Locale.ROOT)}|$createdAt"
    }

    private fun hookDedupeKey(hookText: String): String {
        return hookText.trim().lowercase(Locale.ROOT)
    }

    private fun ContentProfileEntity.toBackupDto(): ContentProfileBackupDto = ContentProfileBackupDto(
        id = id,
        audienceSummary = audienceSummary,
        brandTone = brandTone,
        guardrails = guardrails,
        pillarsJson = pillarsJson,
        personasJson = personasJson,
        ctaTemplatesJson = ctaTemplatesJson,
        reviewsJson = reviewsJson,
        updatedAt = updatedAt
    )

    private fun ContentProfileBackupDto.toEntity(fallbackTimestamp: Long): ContentProfileEntity = ContentProfileEntity(
        id = if (id > 0L) id else 1L,
        audienceSummary = audienceSummary,
        brandTone = brandTone,
        guardrails = guardrails,
        pillarsJson = pillarsJson.ifBlank { "[]" },
        personasJson = personasJson.ifBlank { "[]" },
        ctaTemplatesJson = ctaTemplatesJson.ifBlank { "[]" },
        reviewsJson = reviewsJson.ifBlank { "[]" },
        updatedAt = if (updatedAt > 0L) updatedAt else fallbackTimestamp
    )

    private fun ContentItemEntity.toBackupDto(): ContentItemBackupDto = ContentItemBackupDto(
        id = id,
        title = title,
        platform = platform,
        format = format,
        status = status,
        pillar = pillar,
        funnel = funnel,
        hook = hook,
        body = body,
        cta = cta,
        scheduledDate = scheduledDate,
        parentContentId = parentContentId,
        dailyOsTodoId = dailyOsTodoId,
        targetNote = targetNote,
        actualNote = actualNote,
        learningNote = learningNote,
        origin = origin,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun ContentItemBackupDto.toEntity(fallbackTimestamp: Long): ContentItemEntity {
        val resolvedCreated = if (createdAt > 0L) createdAt else fallbackTimestamp
        val resolvedUpdated = if (updatedAt > 0L) updatedAt else resolvedCreated
        return ContentItemEntity(
            id = id,
            title = title,
            platform = platform.ifBlank { "TikTok" },
            format = format.ifBlank { "Video" },
            status = status.ifBlank { "IDEA" },
            pillar = pillar,
            funnel = funnel.ifBlank { "TOFU" },
            hook = hook,
            body = body,
            cta = cta,
            scheduledDate = scheduledDate,
            parentContentId = parentContentId,
            dailyOsTodoId = dailyOsTodoId,
            targetNote = targetNote,
            actualNote = actualNote,
            learningNote = learningNote,
            origin = origin.ifBlank { "manual" },
            createdAt = resolvedCreated,
            updatedAt = resolvedUpdated
        )
    }

    private fun ContentHookEntity.toBackupDto(): ContentHookBackupDto = ContentHookBackupDto(
        id = id,
        patternType = patternType,
        hookText = hookText,
        sourceUrl = sourceUrl,
        notes = notes,
        createdAt = createdAt
    )

    private fun ContentHookBackupDto.toEntity(idOverride: Long, fallbackTimestamp: Long): ContentHookEntity =
        ContentHookEntity(
            id = idOverride,
            patternType = patternType.ifBlank { "OTHER" },
            hookText = hookText,
            sourceUrl = sourceUrl,
            notes = notes,
            createdAt = if (createdAt > 0L) createdAt else fallbackTimestamp
        )
}

sealed interface EcosystemZipImportResult {
    data class Success(val summary: String, val latestSessionId: Long? = null) : EcosystemZipImportResult
    data class NeedsPin(val zipBytes: ByteArray, val replaceAll: Boolean) : EcosystemZipImportResult
    data class Error(val message: String) : EcosystemZipImportResult
}

/**
 * Mengelola ekspor dan impor arsip Ecosystem ZIP v3 secara mandiri dari Room SQLite & SharedPreferences,
 * sehingga dapat dipanggil oleh UI maupun WorkManager di latar belakang.
 */
class EcosystemBackupRepository(private val appContext: Context) {

    private val db = AssistantDatabase.getInstance(appContext)
    private val chatDao = db.chatDao()
    private val userMemoryDao = db.userMemoryDao()
    private val kronikDao = db.kronikDao()
    private val linkkuDao = db.linkkuDao()
    private val cuciMoneyDao = db.cuciMoneyDao()
    private val idekuDao = db.idekuDao()
    private val dailyOsDao = db.dailyOsDao()
    private val kgDao = db.knowledgeGraphDao()
    private val hesychDao = db.hesychDao()
    private val skillDao = db.skillDao()
    private val kontenKuDao = db.kontenKuDao()

    private val asistenPrefs = appContext.getSharedPreferences("asisten_prefs", Context.MODE_PRIVATE)
    private val linkkuPrefs = appContext.getSharedPreferences("linkku_prefs", Context.MODE_PRIVATE)
    private val cuciPrefs = appContext.getSharedPreferences("cucimoney_prefs", Context.MODE_PRIVATE)
    private val dailyOsPrefs = appContext.getSharedPreferences("dailyos_prefs", Context.MODE_PRIVATE)
    private val costumeStore by lazy {
        CostumeStore(File(appContext.filesDir, "costumes"), AndroidCostumeBaseAssetsProvider(appContext))
    }

    suspend fun buildEcosystemZipBytes(
        updateLocalStamp: Boolean = true,
        includeCostumes: Boolean = false
    ): ByteArray = withContext(Dispatchers.IO) {
        val nowIso = Instant.now().toString()
        val profileName = asistenPrefs.getString("asisten_profile_name", "Mahfud")
            ?.trim()
            ?.ifBlank { "Mahfud" }
            ?: "Mahfud"
        val autoLearnMemory = asistenPrefs.getBoolean("asisten_auto_learn", true)

        val manifestJson = DailyOsHelpers.json.encodeToString(
            EcosystemManifestDto(
                version = 3,
                app = "asisten-rem",
                exportedAt = nowIso,
                profileName = profileName
            )
        )

        val coachMemRaw = dailyOsPrefs.getString("do_coach_memory", null)
        val coachMemory = if (!coachMemRaw.isNullOrBlank()) {
            runCatching { DailyOsHelpers.json.decodeFromString<DailyOsCoachMemoryDto>(coachMemRaw) }.getOrNull()
        } else null
        val dailyJson = DailyOsHelpers.buildBackupJson(
            habits = dailyOsDao.getAllHabits(),
            todos = dailyOsDao.getAllTodos(),
            coachMemory = coachMemory
        )

        val idekuJson = IdekuHelpers.buildExportJson(idekuDao.getAll())
        val kronikJson = KronikHelpers.buildExportJson(kronikDao.getAllEntries())

        val cuciLastAccRaw = cuciPrefs.getString("cm_last_acc", "{}").orEmpty()
        val cuciLastAcc = runCatching {
            CuciMoneyHelpers.json.decodeFromString<Map<Long, Long>>(cuciLastAccRaw)
        }.getOrDefault(emptyMap())
        val cuciState = CuciMoneyUiState(
            books = cuciMoneyDao.getAllBooks(),
            accounts = cuciMoneyDao.getAllAccounts(),
            categories = cuciMoneyDao.getAllCategories(),
            members = cuciMoneyDao.getAllMembers(),
            transactions = cuciMoneyDao.getAllTransactions(),
            masterBudgets = cuciMoneyDao.getAllMasterBudgets(),
            wishlists = cuciMoneyDao.getAllWishlists(),
            currentBookId = cuciPrefs.getLong("cm_book_id", 1L),
            visibility = cuciPrefs.getBoolean("cm_vis", true),
            budgetCollapsed = cuciPrefs.getBoolean("cm_budget_collapsed", false),
            lastAccByBook = cuciLastAcc
        )
        val cuciJson = CuciMoneyHelpers.buildBackupJson(cuciState)

        val linkkuJson = LinkkuHelpers.buildExportJson(
            links = linkkuDao.getAllLinks(),
            categories = linkkuDao.getAllCategories(),
            pinHash = linkkuPrefs.getString("lk_pin", null)
        )

        val allChatMsgs = chatDao.getAll()
        val asistenWrapper = AsistenBackupWrapperDto(
            profileName = profileName,
            autoLearnMemory = autoLearnMemory,
            sessions = chatDao.getAllSessions().map {
                AsistenBackupSessionDto(
                    id = it.id,
                    title = it.title,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                    rollingSummary = it.rollingSummary,
                    summarizedCount = it.summarizedCount,
                    activeSkillIdsJson = it.activeSkillIdsJson
                )
            },
            messages = allChatMsgs.map {
                AsistenBackupChatDto(
                    role = it.role,
                    content = it.content,
                    expressionTag = it.expressionTag,
                    createdAt = it.createdAt,
                    choicesJson = it.choicesJson,
                    sessionId = it.sessionId,
                    attachmentsJson = it.attachmentsJson,
                    contextTraceJson = it.contextTraceJson
                )
            },
            memories = userMemoryDao.getAllMemories().map {
                AsistenBackupMemoryDto(
                    category = it.category,
                    factKey = it.factKey,
                    factValue = it.factValue,
                    confidence = it.confidence,
                    status = it.status,
                    createdAt = it.createdAt,
                    deprecatedAt = it.deprecatedAt,
                    supersededBy = it.supersededBy
                )
            },
            summaries = userMemoryDao.getAllSummaries().map {
                AsistenBackupSummaryDto(it.summaryText, it.turnCount, it.createdAt)
            },
            memoryProfileJson = asistenPrefs.getString("asisten_memory_profile_json", null)
        )
        val asistenJson = DailyOsHelpers.json.encodeToString(asistenWrapper)
        val kgJson = DailyOsHelpers.json.encodeToString(
            KnowledgeGraphHelpers.buildBackupDto(kgDao.getAllNodes(), kgDao.getAllEdges())
        )
        val hesychJson = HesychBackupCodec.encodeEcosystemZipDto(
            items = hesychDao.getAllItems(),
            history = hesychDao.getAllHistory(),
            meta = hesychDao.getAllMeta()
        )
        val kontenKuJson = KontenKuBackupCodec.encodeKontenKuBackup(
            profile = kontenKuDao.getProfileOnce(),
            items = kontenKuDao.getAllItemsOnce(),
            hooks = kontenKuDao.getAllHooksOnce()
        )

        val skillFileStore = SkillFileStore(appContext)
        val skillFilesMap = SkillBackupCodec.packSkillFiles(skillFileStore)
        val skillsMetaJson = SkillBackupCodec.encodeMeta(
            SkillsBackupMetaDto(
                enabledBySkillId = skillDao.getAllSkills().associate { it.id to it.enabled }
            )
        )

        val entries = mapOf(
            "manifest.json" to manifestJson,
            "dailyos.json" to dailyJson,
            "ideku.json" to idekuJson,
            "kronik.json" to kronikJson,
            "cucimoney.json" to cuciJson,
            "linkku.json" to linkkuJson,
            "asisten.json" to asistenJson,
            "knowledge_graph.json" to kgJson,
            "hesych.json" to hesychJson,
            "kontenku.json" to kontenKuJson,
            "skills_meta.json" to skillsMetaJson
        )

        val referencedAttachments = allChatMsgs
            .flatMap { com.ecosystemku.assistant.data.local.ChatAttachmentsCodec.decode(it.attachmentsJson) }
            .distinct()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (filename, content) ->
                zos.putNextEntry(ZipEntry(filename))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            referencedAttachments.forEach { filename ->
                val file = com.ecosystemku.assistant.data.local.ChatAttachmentStorage.fileFor(appContext, filename)
                if (file.exists() && file.length() > 0L) {
                    zos.putNextEntry(ZipEntry("assistant/attachments/${file.name}"))
                    zos.write(file.readBytes())
                    zos.closeEntry()
                }
            }
            skillFilesMap.forEach { (entryPath, bytes) ->
                zos.putNextEntry(ZipEntry(entryPath))
                zos.write(bytes)
                zos.closeEntry()
            }
            if (includeCostumes) {
                val activeCostume = asistenPrefs.getString(
                    CostumePrefsKeys.PREF_ACTIVE_COSTUME,
                    CostumePrefsKeys.COSTUME_MAID_ID
                ) ?: CostumePrefsKeys.COSTUME_MAID_ID
                val costumeMeta = CostumesBackupMetaDto(
                    version = 1,
                    activeCostumeId = activeCostume,
                    costumes = costumeStore.listCostumeRecords()
                )
                zos.putNextEntry(ZipEntry(CostumeBackupCodec.COSTUME_META_FILENAME))
                zos.write(CostumeBackupCodec.encodeMeta(costumeMeta).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                CostumeBackupCodec.packCostumeFiles(costumeStore, zos)
            }
        }

        if (updateLocalStamp) {
            val stamp = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("in", "ID")).format(Date())
            asistenPrefs.edit().putString("asisten_last_backup", stamp).apply()
        }
        baos.toByteArray()
    }

    suspend fun importEcosystemZipBytes(
        zipBytes: ByteArray,
        replaceAll: Boolean,
        linkkuPin: String? = null
    ): EcosystemZipImportResult = withContext(Dispatchers.IO) {
        val stagedCostumesDir = File(appContext.cacheDir, "costumes_restore_${UUID.randomUUID()}")
        try {
            runCatching {
            val files = mutableMapOf<String, String>()
            val attachmentBytes = mutableMapOf<String, ByteArray>()
            val skillEntryBytes = mutableMapOf<String, ByteArray>()
            var costumeBudgetLeft = CostumeStore.MAX_TOTAL_BYTES
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val normalized = entry.name.replace('\\', '/').trimStart('/')
                        if (normalized.startsWith("assistant/attachments/")) {
                            val attName = File(normalized).name
                            if (attName.isNotBlank()) {
                                attachmentBytes[attName] = zis.readBytes()
                            }
                        } else if (normalized.startsWith("assistant/supertonic_styles/")) {
                            // Abaikan berkas style Supertonic dari backup versi lama.
                        } else if (normalized.startsWith(SkillBackupCodec.SKILL_ZIP_PREFIX)) {
                            skillEntryBytes[normalized] = zis.readBytes()
                        } else if (normalized.startsWith(CostumeBackupCodec.COSTUME_ZIP_PREFIX)) {
                            val written = CostumeBackupCodec.extractStagedCostumeEntry(
                                rawEntryName = normalized,
                                zis = zis,
                                stagingRoot = stagedCostumesDir,
                                remainingBudgetBytes = costumeBudgetLeft
                            )
                            costumeBudgetLeft = (costumeBudgetLeft - written).coerceAtLeast(0L)
                        } else {
                            val name = normalized.substringAfterLast('/')
                            files[name] = zis.readBytes().toString(Charsets.UTF_8)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            if (files.isEmpty()) {
                return@withContext EcosystemZipImportResult.Error("File ZIP kosong atau tidak valid")
            }

            // Pre-validasi & dekripsi LinkKu sebelum mengubah tabel database mana pun,
            // agar PIN salah di mode Replace tidak meninggalkan database setengah ter-restore.
            val linkkuRaw = files["linkku.json"]
            val parsedLinkkuWrapper = if (!linkkuRaw.isNullOrBlank()) {
                runCatching {
                    LinkkuHelpers.json.decodeFromString<LinkkuBackupWrapperDto>(linkkuRaw)
                }.getOrNull()
            } else null
            val linkkuEncryptedPayload = parsedLinkkuWrapper?.ep?.takeIf { it.isNotBlank() }
            val preUnlockedLinkku: Pair<String, LinkkuEncryptedPrivatePayloadDto>? =
                if (linkkuEncryptedPayload != null) {
                    if (linkkuPin == null) {
                        return@withContext EcosystemZipImportResult.NeedsPin(zipBytes, replaceAll)
                    }
                    if (linkkuPin.isNotBlank()) {
                        val pinHash = LinkkuCrypto.hashPin(linkkuPin)
                        val decJson = runCatching {
                            LinkkuCrypto.decryptPrivatePayload(linkkuEncryptedPayload, pinHash)
                        }.getOrElse {
                            return@withContext EcosystemZipImportResult.Error("PIN LinkKu salah atau gagal membuka tautan privat")
                        }
                        val privPayload = runCatching {
                            LinkkuHelpers.json.decodeFromString<LinkkuEncryptedPrivatePayloadDto>(decJson)
                        }.getOrElse {
                            return@withContext EcosystemZipImportResult.Error("Data tautan privat LinkKu rusak atau tidak valid")
                        }
                        pinHash to privPayload
                    } else {
                        null
                    }
                } else {
                    null
                }

            var restoredModules = 0
            val failedModules = mutableListOf<String>()
            val warnings = mutableListOf<String>()
            var latestSessionId: Long? = null

            files["dailyos.json"]?.let { raw ->
                runCatching {
                    val (habits, todos, mem) = DailyOsHelpers.parseBackupJson(raw)
                    if (replaceAll) {
                        dailyOsDao.replaceAllData(habits, todos)
                    } else {
                        val existingHabits = dailyOsDao.getAllHabits().map { it.id }.toSet()
                        val newHabits = habits.filter { it.id !in existingHabits }
                        if (newHabits.isNotEmpty()) dailyOsDao.upsertHabits(newHabits)
                        val existingTodos = dailyOsDao.getAllTodos().map { it.id }.toSet()
                        val newTodos = todos.filter { it.id !in existingTodos }
                        if (newTodos.isNotEmpty()) dailyOsDao.upsertTodos(newTodos)
                    }
                    val existingCoach = dailyOsPrefs.getString("do_coach_memory", null)
                    if (mem != null && (replaceAll || existingCoach.isNullOrBlank())) {
                        dailyOsPrefs.edit()
                            .putString("do_coach_memory", DailyOsHelpers.json.encodeToString(mem))
                            .putString("do_memory_date", DailyOsHelpers.todayStr())
                            .apply()
                    }
                    restoredModules++
                }.onFailure { failedModules.add("Daily OS") }
            }

            files["kronik.json"]?.let { raw ->
                runCatching {
                    val imported = KronikHelpers.parseImportEntries(raw)
                    if (replaceAll) kronikDao.clearAll()
                    val existingIds = if (replaceAll) emptySet() else kronikDao.getAllEntries().map { it.id }.toSet()
                    val fresh = imported.filter { it.id !in existingIds }
                    if (fresh.isNotEmpty()) kronikDao.upsertAll(fresh)
                    restoredModules++
                }.onFailure { failedModules.add("Kronik") }
            }

            // Pulihkan CuciMoney+ SEBELUM IdeKu agar syncIdekuWishlistToCuciMoney melihat saldo/riwayat pot yang asli.
            files["cucimoney.json"]?.let { raw ->
                runCatching {
                    val wrapper = CuciMoneyHelpers.parseBackupJson(raw)
                    val books = wrapper.db.books.map {
                        CuciBookEntity(it.id, it.name, CuciMoneyHelpers.encodeAccountIds(it.accountIds))
                    }.ifEmpty { CuciMoneyHelpers.DEFAULT_BOOKS }
                    val accounts = wrapper.db.accounts.map {
                        CuciAccountEntity(it.id, it.name, it.type, it.icon, it.balance, it.notes, it.useInBook, it.includeAsset, it.isSavings)
                    }.ifEmpty { CuciMoneyHelpers.DEFAULT_ACCOUNTS }
                    val categories = wrapper.db.categories.mapIndexed { idx, c ->
                        CuciCategoryEntity(c.id, c.name, c.type, c.emoji, idx)
                    }.ifEmpty { CuciMoneyHelpers.DEFAULT_CATEGORIES }
                    val members = wrapper.db.members.mapIndexed { idx, m ->
                        CuciMemberEntity(m.id, m.name, m.emoji, idx)
                    }.ifEmpty { CuciMoneyHelpers.DEFAULT_MEMBERS }
                    val transactions = wrapper.db.transactions.map {
                        CuciTransactionEntity(it.id, it.bookId, it.title, it.amount, it.direction, it.categoryId, it.accountId, it.date, it.memberId, it.transferPair, it.savingsPot, it.createdAt)
                    }
                    val budgets = wrapper.masterBudgets.map {
                        CuciMasterBudgetEntity(it.id, it.bookId, it.month, it.year, it.limit, it.startDate, it.endDate, it.note)
                    }
                    val nowMs = System.currentTimeMillis()
                    val wishlists = wrapper.savings.pots.values.map { p ->
                        CuciWishlistEntity(
                            id = p.wishId.ifBlank { "wish_${CuciMoneyHelpers.generateId()}" },
                            title = p.snap?.title ?: "Wishlist",
                            price = p.snap?.price ?: 0L,
                            priority = p.priority.ifBlank { "Nanti" },
                            image = p.snap?.image ?: "bag",
                            status = p.status?.takeIf { it.isNotBlank() }
                                ?: if (p.realizedAt != null) "Selesai" else "Belum",
                            saved = p.saved,
                            realizedAt = p.realizedAt,
                            realizedAmount = p.realizedAmount,
                            historyJson = CuciMoneyHelpers.encodeWishlistHistory(p.history),
                            createdAt = if (p.createdAt > 0L) p.createdAt else nowMs
                        )
                    }
                    if (replaceAll) {
                        cuciMoneyDao.replaceAllData(books, accounts, categories, members, transactions, budgets, wishlists)
                        val validBookIds = books.map { it.id }.toSet()
                        val targetBookId = wrapper.prefs?.currentBookId?.takeIf { it in validBookIds } ?: books.first().id
                        cuciPrefs.edit().apply {
                            putLong("cm_book_id", targetBookId)
                            wrapper.prefs?.visibility?.let { putBoolean("cm_vis", it) }
                            wrapper.prefs?.budgetCollapsed?.let { putBoolean("cm_budget_collapsed", it) }
                            wrapper.prefs?.let { p ->
                                val encoded = runCatching { CuciMoneyHelpers.json.encodeToString(p.lastAccByBook) }.getOrDefault("{}")
                                putString("cm_last_acc", encoded)
                            }
                        }.apply()
                    } else {
                        val existingBookIds = cuciMoneyDao.getAllBooks().map { it.id }.toSet()
                        books.filter { it.id !in existingBookIds }.forEach { cuciMoneyDao.upsertBook(it) }
                        val existingAccIds = cuciMoneyDao.getAllAccounts().map { it.id }.toSet()
                        accounts.filter { it.id !in existingAccIds }.forEach { cuciMoneyDao.upsertAccount(it) }
                        val existingCatIds = cuciMoneyDao.getAllCategories().map { it.id }.toSet()
                        val newCats = categories.filter { it.id !in existingCatIds }
                        if (newCats.isNotEmpty()) cuciMoneyDao.upsertCategories(newCats)
                        val existingMemberIds = cuciMoneyDao.getAllMembers().map { it.id }.toSet()
                        val newMembers = members.filter { it.id !in existingMemberIds }
                        if (newMembers.isNotEmpty()) cuciMoneyDao.upsertMembers(newMembers)
                        val existingTrxIds = cuciMoneyDao.getAllTransactions().map { it.id }.toSet()
                        val newTrxs = transactions.filter { it.id !in existingTrxIds }
                        if (newTrxs.isNotEmpty()) cuciMoneyDao.upsertTransactions(newTrxs)
                        val existingBudgetIds = cuciMoneyDao.getAllMasterBudgets().map { it.id }.toSet()
                        val newBudgets = budgets.filter { it.id !in existingBudgetIds }
                        if (newBudgets.isNotEmpty()) cuciMoneyDao.upsertMasterBudgets(newBudgets)
                        val existingWishIds = cuciMoneyDao.getAllWishlists().map { it.id }.toSet()
                        wishlists.filter { it.id !in existingWishIds }.forEach { cuciMoneyDao.upsertWishlist(it) }
                        val allBookIds = cuciMoneyDao.getAllBooks().map { it.id }.toSet()
                        val currentBookId = cuciPrefs.getLong("cm_book_id", -1L)
                        if (currentBookId !in allBookIds && allBookIds.isNotEmpty()) {
                            val fallbackBookId = wrapper.prefs?.currentBookId?.takeIf { it in allBookIds } ?: allBookIds.first()
                            cuciPrefs.edit().putLong("cm_book_id", fallbackBookId).apply()
                        }
                    }
                    restoredModules++
                }.onFailure { failedModules.add("CuciMoney+") }
            }

            files["ideku.json"]?.let { raw ->
                runCatching {
                    val imported = IdekuHelpers.parseImportJson(raw)
                    if (replaceAll) idekuDao.clearAll()
                    val existingIds = if (replaceAll) emptySet() else idekuDao.getAll().map { it.id }.toSet()
                    val fresh = imported.filter { it.id !in existingIds }
                    if (fresh.isNotEmpty()) {
                        idekuDao.upsertAll(fresh)
                        fresh.filter { it.type == "Wishlist" }.forEach { syncIdekuWishlistToCuciMoney(it) }
                    }
                    restoredModules++
                }.onFailure { failedModules.add("IdeKu") }
            }

            if (!linkkuRaw.isNullOrBlank()) {
                val wrapper = parsedLinkkuWrapper
                if (wrapper == null) {
                    failedModules.add("LinkKu")
                } else {
                    runCatching {
                        if (replaceAll) {
                            linkkuDao.clearAllLinks()
                            linkkuDao.clearAllCategories()
                        }
                        val pubDtos = wrapper.L.ifEmpty { wrapper.links }
                        var incomingLinks = pubDtos.map { it.toEntity() }
                        var incomingPrivCats = wrapper.PC.map {
                            LinkkuCategoryEntity(id = it.id, name = it.n, isPrivate = true)
                        }
                        preUnlockedLinkku?.let { (pinHash, privPayload) ->
                            incomingLinks = incomingLinks + privPayload.links.map { it.toEntity() }
                            incomingPrivCats = privPayload.cats.map {
                                LinkkuCategoryEntity(id = it.id, name = it.n, isPrivate = true)
                            }
                            linkkuPrefs.edit().putString("lk_pin", pinHash).apply()
                        }
                        val existingLinkIds = linkkuDao.getAllLinks().map { it.id }.toSet()
                        val newLinks = incomingLinks.filter { it.id !in existingLinkIds }
                        if (newLinks.isNotEmpty()) linkkuDao.upsertLinks(newLinks)
                        val existingCatIds = linkkuDao.getAllCategories().map { it.id }.toSet()
                        val pubCats = wrapper.C.ifEmpty { wrapper.cats }
                            .map { LinkkuCategoryEntity(id = it.id, name = it.n, isPrivate = false) }
                        val newCats = (pubCats + incomingPrivCats).filter { it.id.isNotBlank() && it.id !in existingCatIds }
                        if (newCats.isNotEmpty()) linkkuDao.upsertCategories(newCats)
                        restoredModules++
                    }.onFailure { failedModules.add("LinkKu") }
                }
            }

            files["asisten.json"]?.let { raw ->
                runCatching {
                    val wrapper = DailyOsHelpers.json.decodeFromString<AsistenBackupWrapperDto>(raw)
                    if (wrapper.profileName.isNotBlank()) {
                        asistenPrefs.edit().putString("asisten_profile_name", wrapper.profileName.trim()).apply()
                    }
                    asistenPrefs.edit().putBoolean("asisten_auto_learn", wrapper.autoLearnMemory).apply()
                    if (!wrapper.memoryProfileJson.isNullOrBlank()) {
                        asistenPrefs.edit().putString("asisten_memory_profile_json", wrapper.memoryProfileJson).apply()
                    } else if (replaceAll) {
                        asistenPrefs.edit().remove("asisten_memory_profile_json").apply()
                    }

                    if (replaceAll) {
                        chatDao.clearAll()
                        chatDao.clearAllSessions()
                        userMemoryDao.clearAll()
                        userMemoryDao.clearSummaries()
                        com.ecosystemku.assistant.data.local.ChatAttachmentStorage.deleteAll(appContext)
                    }
                    attachmentBytes.forEach { (attName, bytes) ->
                        runCatching {
                            val outFile = com.ecosystemku.assistant.data.local.ChatAttachmentStorage.fileFor(appContext, attName)
                            if (replaceAll || !outFile.exists()) {
                                outFile.writeBytes(bytes)
                            }
                        }
                    }
                    val seenMemoryFactKeys = mutableSetOf<String>()
                    wrapper.memories.forEach { m ->
                        if (m.factKey.isNotBlank() && m.factValue.isNotBlank()) {
                            if (m.status != "active") {
                                if (replaceAll) {
                                    if (seenMemoryFactKeys.add(m.factKey)) {
                                        val tsNow = System.currentTimeMillis()
                                        userMemoryDao.insertMemory(
                                            com.ecosystemku.assistant.data.local.UserMemoryEntity(
                                                category = m.category,
                                                factKey = m.factKey,
                                                factValue = m.factValue,
                                                confidence = m.confidence,
                                                sourceMessageId = null,
                                                updatedAt = m.deprecatedAt ?: tsNow,
                                                status = m.status,
                                                createdAt = if (m.createdAt > 0L) m.createdAt else tsNow,
                                                deprecatedAt = m.deprecatedAt ?: tsNow,
                                                supersededBy = m.supersededBy
                                            )
                                        )
                                    }
                                } else if (userMemoryDao.getByFactKey(m.factKey) == null) {
                                    val tsNow = System.currentTimeMillis()
                                    userMemoryDao.insertMemory(
                                        com.ecosystemku.assistant.data.local.UserMemoryEntity(
                                            category = m.category,
                                            factKey = m.factKey,
                                            factValue = m.factValue,
                                            confidence = m.confidence,
                                            sourceMessageId = null,
                                            updatedAt = m.deprecatedAt ?: tsNow,
                                            status = m.status,
                                            createdAt = if (m.createdAt > 0L) m.createdAt else tsNow,
                                            deprecatedAt = m.deprecatedAt ?: tsNow,
                                            supersededBy = m.supersededBy
                                        )
                                    )
                                }
                            } else if (replaceAll) {
                                if (seenMemoryFactKeys.add(m.factKey)) {
                                    val tsNow = System.currentTimeMillis()
                                    userMemoryDao.insertMemory(
                                        com.ecosystemku.assistant.data.local.UserMemoryEntity(
                                            category = m.category,
                                            factKey = m.factKey,
                                            factValue = m.factValue,
                                            confidence = m.confidence,
                                            sourceMessageId = null,
                                            updatedAt = if (m.createdAt > 0L) m.createdAt else tsNow,
                                            status = "active",
                                            createdAt = if (m.createdAt > 0L) m.createdAt else tsNow,
                                            deprecatedAt = null,
                                            supersededBy = null
                                        )
                                    )
                                }
                            } else {
                                userMemoryDao.upsertByFactKey(m.category, m.factKey, m.factValue, m.confidence, null)
                            }
                        }
                    }
                    val existingSummaries = userMemoryDao.getAllSummaries().map { it.summaryText }.toSet()
                    wrapper.summaries.filter { it.summaryText !in existingSummaries }.forEach { s ->
                        userMemoryDao.insertSummary(
                            ConversationSummaryEntity(
                                summaryText = s.summaryText,
                                turnCount = s.turnCount,
                                createdAt = if (s.createdAt > 0L) s.createdAt else System.currentTimeMillis()
                            )
                        )
                    }
                    val existingSessions = chatDao.getAllSessions().associateBy { it.id }
                    val sessionIdMap = mutableMapOf<Long, Long>()
                    val nowTs = System.currentTimeMillis()
                    wrapper.sessions.forEach { s ->
                        val title = s.title.ifBlank { "Obrolan" }
                        val created = if (s.createdAt > 0L) s.createdAt else nowTs
                        val updated = if (s.updatedAt > 0L) s.updatedAt else created
                        val existing = existingSessions[s.id]
                        if (s.id > 0L && existing == null) {
                            chatDao.insertSession(
                                ChatSessionEntity(
                                    id = s.id,
                                    title = title,
                                    createdAt = created,
                                    updatedAt = updated,
                                    rollingSummary = s.rollingSummary,
                                    summarizedCount = s.summarizedCount,
                                    activeSkillIdsJson = s.activeSkillIdsJson
                                )
                            )
                            sessionIdMap[s.id] = s.id
                        } else if (existing != null && existing.title == title) {
                            sessionIdMap[s.id] = existing.id
                        } else {
                            val newId = chatDao.insertSession(
                                ChatSessionEntity(
                                    title = title,
                                    createdAt = created,
                                    updatedAt = updated,
                                    rollingSummary = s.rollingSummary,
                                    summarizedCount = s.summarizedCount,
                                    activeSkillIdsJson = s.activeSkillIdsJson
                                )
                            )
                            sessionIdMap[s.id] = newId
                        }
                    }
                    var fallbackSessionId = sessionIdMap.values.firstOrNull() ?: chatDao.getAllSessions().firstOrNull()?.id
                    if (fallbackSessionId == null && wrapper.messages.isNotEmpty()) {
                        val minTs = wrapper.messages.minOfOrNull { it.createdAt }?.takeIf { it > 0L } ?: nowTs
                        val maxTs = wrapper.messages.maxOfOrNull { it.createdAt }?.takeIf { it > 0L } ?: minTs
                        fallbackSessionId = chatDao.insertSession(
                            ChatSessionEntity(title = "Obrolan Sebelumnya", createdAt = minTs, updatedAt = maxTs)
                        )
                    }
                    val existingMsgKeys = chatDao.getAll().map { "${it.createdAt}_${it.role}" }.toSet()
                    val freshMsgs = wrapper.messages
                        .filter { "${it.createdAt}_${it.role}" !in existingMsgKeys }
                        .map {
                            val resolvedSid = sessionIdMap[it.sessionId] ?: fallbackSessionId ?: 1L
                            ChatMessageEntity(
                                sessionId = resolvedSid,
                                role = it.role,
                                content = it.content,
                                expressionTag = it.expressionTag,
                                createdAt = if (it.createdAt > 0L) it.createdAt else nowTs,
                                choicesJson = it.choicesJson,
                                attachmentsJson = it.attachmentsJson,
                                contextTraceJson = it.contextTraceJson
                            )
                        }
                    if (freshMsgs.isNotEmpty()) {
                        chatDao.insertAll(freshMsgs)
                    }
                    latestSessionId = chatDao.getAllSessions().firstOrNull()?.id
                    restoredModules++
                }.onFailure { failedModules.add("Asisten") }
            }

            val kgRaw = files["knowledge_graph.json"]
            if (kgRaw != null) {
                runCatching {
                    val wrapper = DailyOsHelpers.json.decodeFromString<KgBackupWrapperDto>(kgRaw)
                    if (replaceAll) {
                        kgDao.clearAll()
                    }
                    val nowMs = System.currentTimeMillis()
                    val keyToId = kgDao.getAllNodes().associate { it.nodeKey to it.id }.toMutableMap()
                    wrapper.nodes.forEach { n ->
                        if (n.nodeKey.isBlank() || n.label.isBlank()) return@forEach
                        if (!keyToId.containsKey(n.nodeKey)) {
                            val firstAt = if (n.firstSeenAt > 0L) n.firstSeenAt else nowMs
                            val lastAt = if (n.lastSeenAt > 0L) n.lastSeenAt else nowMs
                            val newId = kgDao.insertNode(
                                KgNodeEntity(
                                    nodeKey = n.nodeKey,
                                    nodeType = KnowledgeGraphHelpers.normalizeNodeType(n.nodeType),
                                    label = n.label.take(120),
                                    summary = n.summary.take(300),
                                    salience = n.salience.coerceIn(0.1f, 1.0f),
                                    sourceType = n.sourceType.ifBlank { "chat" },
                                    firstSeenAt = firstAt,
                                    lastSeenAt = lastAt,
                                    status = n.status.ifBlank { "active" },
                                    confidence = n.confidence.coerceIn(0.3f, 1.0f),
                                    lastConfirmedAt = if (n.lastConfirmedAt > 0L) n.lastConfirmedAt else lastAt,
                                    sourceRef = n.sourceRef,
                                    validationState = n.validationState.ifBlank { "unverified" }
                                )
                            )
                            keyToId[n.nodeKey] = newId
                        }
                    }
                    wrapper.edges.forEach { e ->
                        val fromId = keyToId[e.fromKey] ?: return@forEach
                        val toId = keyToId[e.toKey] ?: return@forEach
                        if (fromId == toId) return@forEach
                        val rel = KnowledgeGraphHelpers.normalizeRelation(e.relation)
                        if (kgDao.getEdgeByTriple(fromId, toId, rel) == null) {
                            val updAt = if (e.updatedAt > 0L) e.updatedAt else nowMs
                            val resolvedStatus = if (
                                e.status != "active" ||
                                rel == "MENGGANTIKAN" ||
                                e.weight < 0.4f ||
                                e.evidence.startsWith("[Historis")
                            ) "historical" else "active"
                            kgDao.insertEdge(
                                KgEdgeEntity(
                                    fromNodeId = fromId,
                                    toNodeId = toId,
                                    relation = rel,
                                    evidence = e.evidence.take(240),
                                    weight = e.weight.coerceIn(0.15f, 5.0f),
                                    confidence = e.confidence.coerceIn(0.3f, 1.0f),
                                    updatedAt = updAt,
                                    status = resolvedStatus,
                                    createdAt = if (e.createdAt > 0L) e.createdAt else updAt,
                                    lastConfirmedAt = if (e.lastConfirmedAt > 0L) e.lastConfirmedAt else updAt,
                                    sourceType = e.sourceType.ifBlank { "chat" },
                                    sourceRef = e.sourceRef
                                )
                            )
                        }
                    }
                    restoredModules++
                }.onFailure { failedModules.add("Knowledge Graph") }
            } else if (replaceAll && files["asisten.json"] != null) {
                kgDao.clearAll()
            }

            files["hesych.json"]?.let { raw ->
                val dto = HesychBackupCodec.decodeEcosystemZipDto(raw)
                if (dto == null) {
                    failedModules.add("Hesych")
                } else {
                    runCatching {
                        val items = dto.items.map { it.toEntity() }
                        val history = dto.history.map {
                            HesychHistoryEntity(it.hid, it.itemId, it.encPassword, it.changedAt)
                        }
                        val meta = dto.meta.entries.map { HesychMetaEntity(it.key, it.value) }
                        if (replaceAll) {
                            hesychDao.replaceAllData(items, history, meta)
                            restoredModules++
                        } else {
                            val existingEnv = hesychDao.getMeta("pw_envelope")?.value
                            val incomingEnv = dto.meta["pw_envelope"]
                            if (existingEnv == null || existingEnv == incomingEnv) {
                                if (existingEnv == null && meta.isNotEmpty()) {
                                    hesychDao.upsertMetaAll(meta)
                                }
                                val existingIds = hesychDao.getAllItems().map { it.id }.toSet()
                                val freshItems = items.filter { it.id !in existingIds }
                                if (freshItems.isNotEmpty()) hesychDao.upsertItems(freshItems)
                                val existingHistIds = hesychDao.getAllHistory().map { it.hid }.toSet()
                                val freshHist = history.filter { it.hid !in existingHistIds }
                                if (freshHist.isNotEmpty()) hesychDao.insertHistoryAll(freshHist)
                                restoredModules++
                            } else {
                                warnings.add("Hesych dilewati (kunci vault berbeda)")
                            }
                        }
                    }.onFailure { failedModules.add("Hesych") }
                }
            }

            files["kontenku.json"]?.let { raw ->
                val wrapper = KontenKuBackupCodec.decodeKontenKuBackupOrNull(raw)
                if (wrapper == null) {
                    failedModules.add("KontenKu")
                } else {
                    runCatching {
                        KontenKuBackupCodec.restoreToDao(kontenKuDao, wrapper, replaceAll = replaceAll)
                        restoredModules++
                    }.onFailure { failedModules.add("KontenKu") }
                }
            }

            if (skillEntryBytes.isNotEmpty() || files["skills_meta.json"] != null || replaceAll) {
                val skillFileStore = SkillFileStore(appContext)
                if (replaceAll) {
                    skillDao.deleteAllChunksByOrigin(SkillReferenceOrigin.INTERNAL)
                    skillDao.deleteAllSkillsBySource(SkillSourceType.INTERNAL)
                }
                if (skillEntryBytes.isNotEmpty()) {
                    SkillBackupCodec.unpackSkillFiles(skillEntryBytes, skillFileStore, replaceAll = replaceAll)
                    restoredModules++
                }
                val skillReg = RemSkillRegistry(appContext, skillDao, skillFileStore)
                skillReg.syncInternalFilesToDb()
                files["skills_meta.json"]?.let { rawMeta ->
                    SkillBackupCodec.decodeMeta(rawMeta)?.let { meta ->
                        val nowMeta = System.currentTimeMillis()
                        meta.enabledBySkillId.forEach { (id, enabled) ->
                            skillDao.setSkillEnabled(id, enabled, nowMeta)
                        }
                        if (skillEntryBytes.isEmpty()) restoredModules++
                    }
                }
            }

            val costumeMeta = files[CostumeBackupCodec.COSTUME_META_FILENAME]?.let {
                CostumeBackupCodec.decodeMeta(it)
            }
            val currentActiveCostume = asistenPrefs.getString(
                CostumePrefsKeys.PREF_ACTIVE_COSTUME,
                CostumePrefsKeys.COSTUME_MAID_ID
            ) ?: CostumePrefsKeys.COSTUME_MAID_ID
            val costumeRes = CostumeBackupCodec.unpackCostumeFiles(
                stagedCostumesDir = stagedCostumesDir.takeIf { it.isDirectory },
                meta = costumeMeta,
                store = costumeStore,
                currentActiveCostumeId = currentActiveCostume,
                replaceAll = replaceAll
            )
            if (costumeRes.restoredCount > 0) {
                restoredModules++
            }
            costumeRes.nextActiveCostumeId?.let { nextId ->
                asistenPrefs.edit().putString(CostumePrefsKeys.PREF_ACTIVE_COSTUME, nextId).apply()
            }

            if (restoredModules == 0) {
                val errorMsg = when {
                    failedModules.isNotEmpty() ->
                        "Restore ZIP gagal untuk modul: ${failedModules.joinToString(", ")}"
                    warnings.isNotEmpty() ->
                        warnings.joinToString("; ")
                    else ->
                        "Tidak ada modul Asisten Rem yang dikenali di dalam ZIP"
                }
                EcosystemZipImportResult.Error(errorMsg)
            } else {
                val modeLabel = if (replaceAll) "Replace" else "Merge"
                val notes = buildList {
                    if (failedModules.isNotEmpty()) add("gagal: ${failedModules.joinToString(", ")}")
                    addAll(warnings)
                }
                val suffix = if (notes.isNotEmpty()) " (${notes.joinToString("; ")})" else ""
                EcosystemZipImportResult.Success(
                    summary = "Restore ZIP ($modeLabel) berhasil untuk $restoredModules modul$suffix",
                    latestSessionId = latestSessionId
                )
            }
        }.getOrElse { err ->
            EcosystemZipImportResult.Error("Gagal membaca ZIP: ${err.message}")
        }
        } finally {
            if (stagedCostumesDir.exists()) {
                stagedCostumesDir.deleteRecursively()
            }
        }
    }

    private suspend fun syncIdekuWishlistToCuciMoney(item: IdekuIdeaEntity) {
        if (item.type != "Wishlist") return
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
}
