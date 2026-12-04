package com.ecosystemku.assistant.data.skills

import android.content.Context
import com.ecosystemku.assistant.data.local.SkillDao
import com.ecosystemku.assistant.data.local.SkillEntity
import com.ecosystemku.assistant.data.local.SkillJsonListCodec
import com.ecosystemku.assistant.data.local.SkillReferenceChunkEntity
import com.ecosystemku.assistant.data.local.SkillReferenceOrigin
import com.ecosystemku.assistant.data.local.SkillSourceType
import com.ecosystemku.assistant.data.search.IndonesianQueryExpander
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class ActiveRemSkill(
    val id: String,
    val title: String,
    val body: String,
    val modules: List<String> = emptyList()
)

object RemSkillSelector {
    const val SKILL_DIGITAL_TWIN = "digital-twin-interviewer"
    const val SKILL_WEEKLY_REVIEW = "weekly-life-review"
    const val SKILL_FINANCIAL_ADVISOR = "cucimoney-financial-advisor"
    const val SKILL_KRONIK_THERAPIST = "kronik-reflection-therapist"
    const val SKILL_IDEKU_STRATEGIST = "ideku-execution-strategist"
    const val SKILL_ARCHITECT = "rem-skill-architect"

    val BUILTIN_IDS = listOf(
        SKILL_DIGITAL_TWIN,
        SKILL_WEEKLY_REVIEW,
        SKILL_FINANCIAL_ADVISOR,
        SKILL_KRONIK_THERAPIST,
        SKILL_IDEKU_STRATEGIST,
        SKILL_ARCHITECT
    )

    private val SKILL_TITLES = mapOf(
        SKILL_DIGITAL_TWIN to "Digital Twin Interviewer",
        SKILL_WEEKLY_REVIEW to "Weekly Life Review",
        SKILL_FINANCIAL_ADVISOR to "CuciMoney Financial Advisor",
        SKILL_KRONIK_THERAPIST to "Kronik Reflection Therapist",
        SKILL_IDEKU_STRATEGIST to "IdeKu Execution Strategist",
        SKILL_ARCHITECT to "Rem Skill Architect"
    )

    private val WEEKLY_REVIEW_PHRASES = listOf(
        "review mingguan",
        "review minggu ini",
        "evaluasi mingguan",
        "evaluasi minggu ini",
        "rekap mingguan",
        "rekap minggu ini",
        "rangkum minggu ini",
        "weekly review",
        "life review",
        "lintas modul",
        "semua modul"
    )

    private val FINANCIAL_PHRASES = listOf(
        "cashflow",
        "arus kas",
        "audit keuangan",
        "cek keuangan",
        "kondisi keuangan",
        "master budget",
        "over budget",
        "kebocoran",
        "duit cepet habis",
        "duit cepat habis",
        "uang cepat habis",
        "uang cepet habis",
        "strategi anggaran",
        "pembagian anggaran",
        "mampu beli",
        "worth it"
    )

    private val REFLECTION_PHRASES = listOf(
        "overthinking",
        "nyalahin diri",
        "salahin diri",
        "menyalahkan diri",
        "merasa gagal",
        "gagal total",
        "gak kompeten",
        "tidak kompeten",
        "burnout",
        "lelah mental",
        "capek mental",
        "pemicu emosi",
        "refleksi diri",
        "refleksi emosi",
        "curhat",
        "kepikiran"
    )

    private val IDEKU_PHRASES = listOf(
        "ideku menumpuk",
        "ideku numpuk",
        "ide menumpuk",
        "ide numpuk",
        "kebanyakan ide",
        "terlalu banyak ide",
        "fokus ke mana",
        "fokus kemana",
        "proyek mana dulu",
        "bingung mulai dari mana",
        "punya ide baru",
        "kepikiran ide",
        "next step",
        "langkah pertama",
        "proses vs parkir",
        "parkir ide"
    )

    private val ARCHITECT_PHRASES = listOf(
        "buatkan skill",
        "bikin skill",
        "buatin skill",
        "buat skill",
        "tambah skill",
        "simpan ke referensi",
        "tambah referensi skill",
        "tambahkan ke referensi",
        "masukkan ke referensi skill",
        "rangkum ke skill"
    )

    private val CANCEL_OR_RESET_REGEX = Regex(
        """\b(batal|cancel|tidak jadi|gak jadi|nggak jadi|lupakan|ganti topik|topik baru|stop buat skill)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CASUAL_GREETING_OR_DEVICE_REGEX = Regex(
        """^(selamat (pagi|siang|sore|malam)|halo|hai|hi|makasih|terima kasih|thanks|oke makasih|pasang alarm|set alarm|pasang timer)\b""",
        RegexOption.IGNORE_CASE
    )

    fun titleFor(skillId: String): String = SKILL_TITLES[skillId] ?: skillId

    fun stripFrontmatter(rawMarkdown: String): String = SkillMarkdownParser.stripFrontmatter(rawMarkdown)

    fun selectSkillId(
        userMessage: String,
        sessionTitle: String?,
        isKenaliAku: Boolean
    ): String? {
        return selectSkills(
            userMessage = userMessage,
            sessionTitle = sessionTitle,
            isKenaliAku = isKenaliAku,
            maxSkills = 1
        ).firstOrNull()
    }

    fun selectSkills(
        userMessage: String,
        sessionTitle: String?,
        isKenaliAku: Boolean,
        maxSkills: Int = 2
    ): List<String> {
        if (isKenaliAku || sessionTitle?.contains("Kenali Aku", ignoreCase = true) == true) {
            return listOf(SKILL_DIGITAL_TWIN)
        }
        val text = userMessage.trim().lowercase(Locale.ROOT)
        if (text.isEmpty() || maxSkills <= 0) return emptyList()

        val selected = mutableListOf<String>()
        if (matchesSkillArchitect(text, sessionTitle)) {
            selected.add(SKILL_ARCHITECT)
        }
        if (WEEKLY_REVIEW_PHRASES.any { text.contains(it) }) {
            selected.add(SKILL_WEEKLY_REVIEW)
        }
        if (matchesFinancialAdvice(text)) {
            selected.add(SKILL_FINANCIAL_ADVISOR)
        }
        if (matchesKronikReflection(text)) {
            selected.add(SKILL_KRONIK_THERAPIST)
        }
        if (matchesIdekuStrategy(text)) {
            selected.add(SKILL_IDEKU_STRATEGIST)
        }
        return selected.distinct().take(maxSkills)
    }

    fun selectSkillsDynamic(
        userMessage: String,
        sessionTitle: String?,
        isKenaliAku: Boolean,
        sessionActiveSkillIds: List<String>,
        candidates: List<SkillEntity>,
        maxSkills: Int = 2
    ): List<SkillEntity> {
        if (maxSkills <= 0 || candidates.isEmpty()) return emptyList()

        if (isKenaliAku || sessionTitle?.contains("Kenali Aku", ignoreCase = true) == true) {
            val digitalTwin = candidates.firstOrNull { it.id == SKILL_DIGITAL_TWIN && it.enabled }
            return listOfNotNull(digitalTwin)
        }

        val activePool = candidates.filter { it.enabled && !it.isExclusive }
        if (activePool.isEmpty()) return emptyList()

        val text = userMessage.trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) {
            if (sessionTitle?.equals("Buat Skill Baru", ignoreCase = true) == true) {
                return listOfNotNull(activePool.firstOrNull { it.id == SKILL_ARCHITECT })
            }
            return emptyList()
        }

        val isCancelOrTopicReset = CANCEL_OR_RESET_REGEX.containsMatchIn(text)
        val hasStickyArchitect = SKILL_ARCHITECT in sessionActiveSkillIds
        val explicitStrongOverride = WEEKLY_REVIEW_PHRASES.any { text.contains(it) } ||
            text.startsWith("catat ") ||
            CASUAL_GREETING_OR_DEVICE_REGEX.containsMatchIn(text)

        if (hasStickyArchitect && !isCancelOrTopicReset && !explicitStrongOverride) {
            val arch = activePool.firstOrNull { it.id == SKILL_ARCHITECT }
            if (arch != null) return listOf(arch)
        }

        if (isCancelOrTopicReset) {
            return emptyList()
        }

        val queryTokens = IndonesianQueryExpander.extractQueryTokens(text)
        val queryCanon = IndonesianQueryExpander.semanticTokens(text)

        val scored = activePool.mapNotNull { skill ->
            var score = 0f

            if (skill.id == SKILL_ARCHITECT && matchesSkillArchitect(text, sessionTitle)) {
                score = maxOf(score, 100f)
            }
            if (skill.id == SKILL_WEEKLY_REVIEW && WEEKLY_REVIEW_PHRASES.any { text.contains(it) }) {
                score = maxOf(score, 85f)
            }
            if (skill.id == SKILL_FINANCIAL_ADVISOR && matchesFinancialAdvice(text)) {
                score = maxOf(score, 80f)
            }
            if (skill.id == SKILL_KRONIK_THERAPIST && matchesKronikReflection(text)) {
                score = maxOf(score, 80f)
            }
            if (skill.id == SKILL_IDEKU_STRATEGIST && matchesIdekuStrategy(text)) {
                score = maxOf(score, 80f)
            }

            val triggers = SkillJsonListCodec.decode(skill.triggersJson)
                .map { it.lowercase(Locale.ROOT) }
                .filter { it.isNotBlank() }
            if (triggers.isNotEmpty()) {
                val hits = triggers.filter { text.contains(it) }
                if (hits.isNotEmpty()) {
                    val maxLen = hits.maxOf { it.length }
                    score = maxOf(score, 55f + (hits.size * 15f) + (maxLen * 0.2f))
                }
            }

            // Fallback matching against title + description when no trigger/heuristic matched
            if (score == 0f && skill.id !in BUILTIN_IDS) {
                val descText = "${skill.title} ${skill.description}".lowercase(Locale.ROOT)
                val descCanon = IndonesianQueryExpander.semanticTokens(descText)
                val titleTokens = IndonesianQueryExpander.extractQueryTokens(skill.title)
                val canonHits = queryCanon.count { it in descCanon }
                val exactTitleHit = queryTokens.any { tok ->
                    tok.length >= 5 && titleTokens.any { it == tok || it.contains(tok) }
                }
                if (canonHits >= 2 || exactTitleHit) {
                    score = 28f + (canonHits * 8f) + if (exactTitleHit) 12f else 0f
                }
            }

            if (score > 0f) skill to score else null
        }.sortedWith(compareByDescending<Pair<SkillEntity, Float>> { it.second }.thenBy { it.first.title })

        if (scored.isNotEmpty()) {
            return scored.take(maxSkills).map { it.first }
        }

        // Sticky continuity for brief follow-up turns inside a session
        if (sessionActiveSkillIds.isNotEmpty() && !CASUAL_GREETING_OR_DEVICE_REGEX.containsMatchIn(text)) {
            val byId = activePool.associateBy { it.id }
            val sticky = sessionActiveSkillIds.mapNotNull { byId[it] }.take(maxSkills)
            if (sticky.isNotEmpty()) return sticky
        }

        return emptyList()
    }

    private fun matchesSkillArchitect(text: String, sessionTitle: String?): Boolean {
        if (sessionTitle?.equals("Buat Skill Baru", ignoreCase = true) == true) return true
        if (ARCHITECT_PHRASES.any { text.contains(it) }) return true
        val mentionsSkill = text.contains("skill") || text.contains("keahlian")
        return mentionsSkill && hasAny(text, "buat", "bikin", "tambah", "simpan", "rangkum", "sarikan", "perbarui", "update", "catat")
    }

    private fun matchesFinancialAdvice(text: String): Boolean {
        if (FINANCIAL_PHRASES.any { text.contains(it) }) return true

        val asksWishlistDecision = text.contains("wishlist") && hasAny(
            text,
            "beli", "boleh", "layak", "cukup", "tahan", "tunda", "cicil", "menurut", "gimana"
        )
        if (asksWishlistDecision) return true

        val asksBudgetAnalysis = (text.contains("keuangan") || text.contains("pengeluaran") || text.contains("budget") || text.contains("anggaran")) &&
            hasAny(text, "analisis", "evaluasi", "bocor", "boros", "hemat", "saran", "menurut", "kenapa", "cek", "atur", "bagi")
        return asksBudgetAnalysis
    }

    private fun matchesKronikReflection(text: String): Boolean {
        if (REFLECTION_PHRASES.any { text.contains(it) }) return true

        val mentionsJournal = text.contains("kronik") || text.contains("jurnal")
        if (mentionsJournal && hasAny(text, "refleksi", "mood", "emosi", "pola", "baca ulang", "evaluasi", "sedih", "stres", "stress", "berat", "tertekan")) {
            return true
        }

        return hasAny(text, "stres", "stress", "tertekan", "cemas", "frustrasi", "kecewa berat", "down banget", "sedih banget")
    }

    private fun matchesIdekuStrategy(text: String): Boolean {
        if (IDEKU_PHRASES.any { text.contains(it) }) return true

        val mentionsIde = text.contains("ideku") || Regex("""\bide\b""").containsMatchIn(text) || text.contains("proyek")
        return mentionsIde && hasAny(
            text,
            "rapikan", "rapihin", "pilah", "fokus", "prioritas", "parkir", "validasi", "layak", "eksekusi", "pecah", "gabung"
        )
    }

    private fun hasAny(text: String, vararg terms: String): Boolean = terms.any { text.contains(it) }
}

class RemSkillRegistry(
    private val context: Context,
    private val skillDao: SkillDao,
    private val fileStore: SkillFileStore = SkillFileStore(context)
) {
    private val assetCache = ConcurrentHashMap<String, ParsedSkillMarkdown>()

    @Volatile
    private var builtinsSeeded = false

    suspend fun ensureBuiltinsSeeded() {
        if (builtinsSeeded && skillDao.getAllSkills().any { it.sourceType == SkillSourceType.BUILTIN }) return
        val existingById = skillDao.getAllSkills().associateBy { it.id }
        val now = System.currentTimeMillis()
        val toUpsert = mutableListOf<SkillEntity>()

        RemSkillSelector.BUILTIN_IDS.forEach { skillId ->
            val raw = runCatching {
                context.assets.open("skills/$skillId.md").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull() ?: return@forEach

            val parsed = SkillMarkdownParser.parse(raw, fallbackSlug = skillId)
            assetCache[skillId] = parsed
            val hash = SkillFileStore.sha256(raw)
            val existing = existingById[skillId]
            val title = RemSkillSelector.titleFor(skillId)

            if (existing == null || existing.contentHash != hash || existing.sourceType != SkillSourceType.BUILTIN) {
                toUpsert.add(
                    SkillEntity(
                        id = skillId,
                        title = title,
                        description = parsed.description,
                        sourceType = SkillSourceType.BUILTIN,
                        enabled = existing?.enabled ?: true,
                        isExclusive = (skillId == RemSkillSelector.SKILL_DIGITAL_TWIN),
                        triggersJson = SkillJsonListCodec.encode(parsed.triggers),
                        modulesJson = SkillJsonListCodec.encode(parsed.modules),
                        body = parsed.body,
                        rawMarkdown = raw,
                        externalTreeUri = null,
                        contentHash = hash,
                        updatedAt = existing?.updatedAt ?: now
                    )
                )
            }
        }
        if (toUpsert.isNotEmpty()) {
            skillDao.upsertSkills(toUpsert)
        }
        builtinsSeeded = true
    }

    suspend fun syncInternalFilesToDb() {
        ensureBuiltinsSeeded()
        val now = System.currentTimeMillis()
        val existingById = skillDao.getAllSkills().associateBy { it.id }
        val diskSlugs = fileStore.listSkillSlugs()
        val diskSlugSet = diskSlugs.toSet()

        // Remove stale INTERNAL skills that no longer exist on disk
        existingById.values
            .filter { it.sourceType == SkillSourceType.INTERNAL && it.id !in diskSlugSet }
            .forEach { stale ->
                skillDao.deleteAllChunksForSkill(stale.id)
                skillDao.deleteSkillById(stale.id)
            }

        diskSlugs.forEach { slug ->
            val rawSkill = fileStore.readSkillMarkdown(slug)
            val refFiles = fileStore.listReferenceFiles(slug)
            val existing = existingById[slug]

            if (rawSkill != null && slug !in RemSkillSelector.BUILTIN_IDS) {
                val parsed = SkillMarkdownParser.parse(rawSkill, fallbackSlug = slug)
                val hash = SkillFileStore.sha256(rawSkill)
                // Re-key colliding EXTERNAL_SAF skill if needed
                if (existing != null && existing.sourceType == SkillSourceType.EXTERNAL_SAF) {
                    val extId = resolveExternalCollisionId(slug, existingById.keys)
                    skillDao.rekeyExternalSkill(
                        oldSkillId = slug,
                        newSkill = existing.copy(id = extId, updatedAt = now)
                    )
                }
                val preservedEnabled = existing?.takeIf { it.sourceType == SkillSourceType.INTERNAL }?.enabled ?: true
                skillDao.upsertSkill(
                    SkillEntity(
                        id = slug,
                        title = parsed.name.ifBlank { slugToTitle(slug) },
                        description = parsed.description,
                        sourceType = SkillSourceType.INTERNAL,
                        enabled = preservedEnabled,
                        isExclusive = false,
                        triggersJson = SkillJsonListCodec.encode(parsed.triggers),
                        modulesJson = SkillJsonListCodec.encode(parsed.modules),
                        body = parsed.body,
                        rawMarkdown = rawSkill,
                        externalTreeUri = null,
                        contentHash = hash,
                        updatedAt = now
                    )
                )
            } else if (refFiles.isNotEmpty() && existing == null) {
                // Orphan-prevention placeholder if backup restored references/*.md without SKILL.md
                skillDao.upsertSkill(
                    SkillEntity(
                        id = slug,
                        title = slugToTitle(slug),
                        description = "Skill placeholder untuk referensi tersimpan.",
                        sourceType = SkillSourceType.INTERNAL,
                        enabled = true,
                        isExclusive = false,
                        triggersJson = "[]",
                        modulesJson = "[]",
                        body = "# ${slugToTitle(slug)}\nGunakan referensi yang terindeks untuk menjawab pertanyaan terkait topik ini.",
                        rawMarkdown = "",
                        externalTreeUri = null,
                        contentHash = "",
                        updatedAt = now
                    )
                )
            }

            // Reconcile INTERNAL reference chunks for this slug
            val existingInternalChunks = skillDao.getChunksBySkillAndOrigin(slug, SkillReferenceOrigin.INTERNAL)
            val existingHashesByFile = existingInternalChunks.groupBy { it.fileName }
                .mapValues { (_, list) -> list.firstOrNull()?.fileHash.orEmpty() }
            val diskRefSet = refFiles.toSet()

            existingHashesByFile.keys
                .filter { it !in diskRefSet }
                .forEach { removedFile ->
                    skillDao.deleteFileChunks(slug, removedFile, SkillReferenceOrigin.INTERNAL)
                }

            refFiles.forEach { fileName ->
                val content = fileStore.readReferenceFile(slug, fileName).orEmpty()
                val hash = SkillFileStore.sha256(content)
                if (existingHashesByFile[fileName] != hash) {
                    val fileObj = fileStore.referenceFileObject(slug, fileName)
                    val modAt = if (fileObj.exists()) fileObj.lastModified() else now
                    val drafts = MarkdownReferenceChunker.chunk(content, fileName)
                    val entities = drafts.map { draft ->
                        SkillReferenceChunkEntity(
                            skillId = slug,
                            fileName = fileName,
                            sourceOrigin = SkillReferenceOrigin.INTERNAL,
                            sectionTitle = draft.sectionTitle,
                            chunkIndex = draft.chunkIndex,
                            content = draft.content,
                            charCount = draft.charCount,
                            fileHash = hash,
                            fileModifiedAt = modAt
                        )
                    }
                    skillDao.replaceFileChunks(slug, fileName, SkillReferenceOrigin.INTERNAL, entities)
                }
            }
        }
    }

    suspend fun resolveSkillsForTurn(
        userMessage: String,
        sessionTitle: String?,
        isKenaliAku: Boolean,
        sessionActiveSkillIds: List<String> = emptyList(),
        maxSkills: Int = 2,
        maxTotalChars: Int = 2600
    ): List<ActiveRemSkill> {
        ensureBuiltinsSeeded()
        val allSkills = skillDao.getAllSkills()
        val chosen = RemSkillSelector.selectSkillsDynamic(
            userMessage = userMessage,
            sessionTitle = sessionTitle,
            isKenaliAku = isKenaliAku,
            sessionActiveSkillIds = sessionActiveSkillIds,
            candidates = allSkills,
            maxSkills = maxSkills
        )
        if (chosen.isEmpty()) return emptyList()

        val perSkillBudget = if (chosen.size <= 1) maxTotalChars else (maxTotalChars / chosen.size).coerceAtLeast(600)
        return chosen.mapNotNull { entity ->
            val body = entity.body.trim().ifBlank { return@mapNotNull null }
            val trimmedBody = if (body.length <= perSkillBudget) body else body.take(perSkillBudget).trimEnd() + "\n..."
            ActiveRemSkill(
                id = entity.id,
                title = entity.title,
                body = trimmedBody,
                modules = SkillJsonListCodec.decode(entity.modulesJson)
            )
        }
    }

    suspend fun saveInternalSkill(
        requestedSlug: String?,
        title: String,
        description: String,
        triggers: List<String>,
        modules: List<String>,
        body: String
    ): SkillEntity {
        ensureBuiltinsSeeded()
        val allSkills = skillDao.getAllSkills().associateBy { it.id }
        val baseSlug = SkillMarkdownParser.slugify(requestedSlug?.takeIf { it.isNotBlank() } ?: title)
        val existing = allSkills[baseSlug]
        val finalSlug = when {
            existing == null || existing.sourceType == SkillSourceType.INTERNAL -> baseSlug
            existing.sourceType == SkillSourceType.EXTERNAL_SAF -> {
                val extId = resolveExternalCollisionId(baseSlug, allSkills.keys)
                skillDao.rekeyExternalSkill(baseSlug, existing.copy(id = extId, updatedAt = System.currentTimeMillis()))
                baseSlug
            }
            else -> uniqueSlug("${baseSlug}-custom", allSkills.keys)
        }

        val cleanTitle = title.trim().ifBlank { slugToTitle(finalSlug) }
        val rawMarkdown = SkillMarkdownParser.buildRawMarkdown(
            slug = finalSlug,
            title = cleanTitle,
            description = description,
            triggers = triggers,
            modules = modules,
            body = body
        )
        val parsed = SkillMarkdownParser.parse(rawMarkdown, fallbackSlug = finalSlug)
        fileStore.writeSkillMarkdown(finalSlug, rawMarkdown)
        val now = System.currentTimeMillis()
        val entity = SkillEntity(
            id = finalSlug,
            title = cleanTitle,
            description = parsed.description,
            sourceType = SkillSourceType.INTERNAL,
            enabled = existing?.takeIf { it.id == finalSlug && it.sourceType == SkillSourceType.INTERNAL }?.enabled ?: true,
            isExclusive = false,
            triggersJson = SkillJsonListCodec.encode(parsed.triggers),
            modulesJson = SkillJsonListCodec.encode(parsed.modules),
            body = parsed.body,
            rawMarkdown = rawMarkdown,
            externalTreeUri = null,
            contentHash = SkillFileStore.sha256(rawMarkdown),
            updatedAt = now
        )
        skillDao.upsertSkill(entity)
        return entity
    }

    suspend fun forkSkillToInternal(sourceSkillId: String): SkillEntity? {
        ensureBuiltinsSeeded()
        val src = skillDao.getSkillById(sourceSkillId) ?: return null
        if (src.sourceType == SkillSourceType.INTERNAL) return src
        val allIds = skillDao.getAllSkills().map { it.id }.toSet()
        val forkSlug = uniqueSlug("${src.id.removePrefix("ext-")}-custom", allIds)
        val saved = saveInternalSkill(
            requestedSlug = forkSlug,
            title = "${src.title} (Custom)",
            description = src.description,
            triggers = SkillJsonListCodec.decode(src.triggersJson),
            modules = SkillJsonListCodec.decode(src.modulesJson),
            body = src.body
        )
        // Copy active reference files (preferring internal over shadowed external)
        val srcChunks = SkillReferenceRetriever.resolveActiveChunksWithoutShadowed(
            skillDao.getChunksForSkill(src.id)
        )
        if (srcChunks.isNotEmpty()) {
            srcChunks.groupBy { it.fileName }.forEach { (fileName, chunks) ->
                val combined = chunks.sortedBy { it.chunkIndex }.joinToString("\n\n") { c ->
                    "## ${c.sectionTitle}\n\n${c.content}"
                }
                appendOrReplaceReference(
                    skillId = saved.id,
                    fileName = fileName,
                    sectionTitle = null,
                    content = combined,
                    append = false
                )
            }
        }
        return saved
    }

    suspend fun appendOrReplaceReference(
        skillId: String,
        fileName: String,
        sectionTitle: String?,
        content: String,
        append: Boolean
    ): Pair<SkillEntity, Int> {
        ensureBuiltinsSeeded()
        val allSkills = skillDao.getAllSkills()
        val resolvedSkill = allSkills.firstOrNull { it.id.equals(skillId, ignoreCase = true) }
            ?: allSkills.firstOrNull { it.title.equals(skillId, ignoreCase = true) }
            ?: run {
                val slug = SkillMarkdownParser.slugify(skillId)
                saveInternalSkill(
                    requestedSlug = slug,
                    title = slugToTitle(slug),
                    description = "Skill dengan referensi catatan.",
                    triggers = listOf(slug.replace('-', ' ')),
                    modules = emptyList(),
                    body = "# ${slugToTitle(slug)}\nGunakan referensi terindeks untuk menjawab pertanyaan terkait."
                )
            }

        val cleanFile = fileStore.safeFileName(fileName)
        val cleanBody = content.replace("\r\n", "\n").trim()
        val newText = if (append) {
            val existing = fileStore.readReferenceFile(resolvedSkill.id, cleanFile).orEmpty().trim()
            val sectionHeader = sectionTitle?.trim()?.takeIf { it.isNotBlank() }?.let { "## $it\n\n" } ?: ""
            val block = "$sectionHeader$cleanBody".trim()
            if (existing.isEmpty()) block else "$existing\n\n$block"
        } else {
            if (!sectionTitle.isNullOrBlank() && !cleanBody.startsWith("#")) {
                "## ${sectionTitle.trim()}\n\n$cleanBody"
            } else {
                cleanBody
            }
        }

        fileStore.writeReferenceFile(resolvedSkill.id, cleanFile, newText)
        val fileHash = SkillFileStore.sha256(newText)
        val now = System.currentTimeMillis()
        val drafts = MarkdownReferenceChunker.chunk(newText, cleanFile)
        val chunkEntities = drafts.map { d ->
            SkillReferenceChunkEntity(
                skillId = resolvedSkill.id,
                fileName = cleanFile,
                sourceOrigin = SkillReferenceOrigin.INTERNAL,
                sectionTitle = d.sectionTitle,
                chunkIndex = d.chunkIndex,
                content = d.content,
                charCount = d.charCount,
                fileHash = fileHash,
                fileModifiedAt = now
            )
        }
        skillDao.replaceFileChunks(resolvedSkill.id, cleanFile, SkillReferenceOrigin.INTERNAL, chunkEntities)
        return resolvedSkill to chunkEntities.size
    }

    suspend fun deleteInternalReference(skillId: String, fileName: String) {
        val cleanFile = fileStore.safeFileName(fileName)
        fileStore.deleteReferenceFile(skillId, cleanFile)
        skillDao.deleteFileChunks(skillId, cleanFile, SkillReferenceOrigin.INTERNAL)
    }

    suspend fun deleteInternalSkill(skillId: String): Boolean {
        val skill = skillDao.getSkillById(skillId) ?: return false
        if (skill.sourceType != SkillSourceType.INTERNAL) return false
        fileStore.deleteSkillDir(skillId)
        skillDao.deleteAllChunksForSkill(skillId)
        skillDao.deleteSkillById(skillId)
        return true
    }

    private fun resolveExternalCollisionId(baseSlug: String, existingIds: Set<String>): String {
        var candidate = "ext-$baseSlug"
        var n = 2
        while (candidate in existingIds) {
            candidate = "ext-$baseSlug-$n"
            n++
        }
        return candidate
    }

    private fun uniqueSlug(base: String, existingIds: Set<String>): String {
        if (base !in existingIds) return base
        var n = 2
        while ("$base-$n" in existingIds) n++
        return "$base-$n"
    }

    private fun slugToTitle(slug: String): String {
        return slug.split('-')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part ->
                part.replaceFirstChar { ch -> ch.titlecase(Locale.ROOT) }
            }
            .ifBlank { slug }
    }
}
