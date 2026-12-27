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

data class SkillCatalogEntry(
    val id: String,
    val title: String,
    val description: String,
    val triggers: List<String>,
    val negativeTriggers: List<String> = emptyList(),
    val modules: List<String>,
    val referenceFiles: List<String>
)

data class ResolvedSkillsTurn(
    val activeSkills: List<ActiveRemSkill>,
    val isTopicRelevant: Boolean
)

object RemSkillSelector {
    const val SKILL_DIGITAL_TWIN = "digital-twin-interviewer"
    const val SKILL_WEEKLY_REVIEW = "weekly-life-review"
    const val SKILL_FINANCIAL_ADVISOR = "cucimoney-financial-advisor"
    const val SKILL_KRONIK_THERAPIST = "kronik-reflection-therapist"
    const val SKILL_IDEKU_STRATEGIST = "ideku-execution-strategist"
    const val SKILL_KONTENKU_STRATEGIST = "kontenku-strategist"
    const val SKILL_STRESS_TEST = "future-stress-test"
    const val SKILL_ARCHITECT = "rem-skill-architect"
    const val HYBRID_AUTO_TRIGGER_MIN_SCORE = 64f
    const val DEFAULT_MAX_TOTAL_CHARS = 3400

    private val negativeTriggersCache = ConcurrentHashMap<String, Pair<String, List<String>>>()

    val BUILTIN_IDS = listOf(
        SKILL_DIGITAL_TWIN,
        SKILL_WEEKLY_REVIEW,
        SKILL_FINANCIAL_ADVISOR,
        SKILL_KRONIK_THERAPIST,
        SKILL_IDEKU_STRATEGIST,
        SKILL_KONTENKU_STRATEGIST,
        SKILL_STRESS_TEST,
        SKILL_ARCHITECT
    )

    private val SKILL_TITLES = mapOf(
        SKILL_DIGITAL_TWIN to "Digital Twin Interviewer",
        SKILL_WEEKLY_REVIEW to "Weekly Life Review",
        SKILL_FINANCIAL_ADVISOR to "CuciMoney Financial Advisor",
        SKILL_KRONIK_THERAPIST to "Kronik Reflection Therapist",
        SKILL_IDEKU_STRATEGIST to "IdeKu Execution Strategist",
        SKILL_KONTENKU_STRATEGIST to "KontenKu Strategist",
        SKILL_STRESS_TEST to "Future-Self Stress Test",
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

    private val STRESS_TEST_PHRASES = listOf(
        "stress test",
        "uji dampak",
        "simulasi keputusan",
        "mampu beli",
        "worth it",
        "cicil vs tunai",
        "tunai vs cicil",
        "tunda beli",
        "kuat beli",
        "uji kapasitas",
        "uji target"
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
        "pembagian anggaran"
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

    private val KONTENKU_PHRASES = listOf(
        "buatin hook",
        "buat hook",
        "bikin hook",
        "skrip reels",
        "skrip tiktok",
        "naskah konten",
        "ide konten",
        "kontenku",
        "bank hook",
        "pilar konten",
        "funnel konten",
        "tofu mofu bofu",
        "repurpose konten",
        "jadwal posting",
        "jadwal konten",
        "review konten",
        "evaluasi konten",
        "bedah insight",
        "screenshot insight",
        "brand iq",
        "voice to script"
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

    private val SKILL_OPT_OUT_REGEX = Regex(
        """\b((jangan|jngn|gak|ga|nggak|ndak|tak|tidak|usah)\s+(pakai|pake|gunakan|aktifkan|nyalakan)|tanpa|nonaktifkan|matikan|lepas|hapus|keluarkan|stop)\s+(semua\s+|apapun\s+)?(skill|keahlian)\b|\bskill\s+(apapun\s+)?(jangan|jngn|tidak\s+usah|off|mati)\b""",
        RegexOption.IGNORE_CASE
    )

    private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    private val DEVICE_COMMAND_REGEX = Regex(
        """^(pasang alarm|set alarm|pasang timer|set timer|pasang pengingat)\b""",
        RegexOption.IGNORE_CASE
    )

    private val GREETING_START_REGEX = Regex(
        """^(selamat (pagi|siang|sore|malam)|halo|hai|hi|makasih|terima kasih|thanks|oke makasih)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CONTINUATION_OR_SKILL_HINT_REGEX = Regex(
        """\b(skill|keahlian|referensi|lanjut|lanjutkan|teruskan|pakai|gunakan|ingat|inget|cek|buat|bikin|buatin|tolong|bantu)\b""",
        RegexOption.IGNORE_CASE
    )

    private val EXPLICIT_SKILL_INVOKE_REGEX = Regex(
        """\b(pakai|pake|gunakan|aktifkan|nyalakan|buka)\s+(skill|keahlian)\b|\b(skill|keahlian)\s+([a-z0-9_-]+)\b""",
        RegexOption.IGNORE_CASE
    )

    private val MANAGE_SKILL_INTENT_REGEX = Regex(
        """\b(buat|buatkan|bikin|buatin|edit|ubah|perbarui|update|tambah|tambahkan|simpan|hapus|rangkum|sarikan|masukkan)\b.*\b(skill|keahlian|referensi)\b|\b(skill|keahlian|referensi)\b.*\b(baru|buat|bikin|edit|ubah|perbarui|update|tambah|simpan|hapus)\b""",
        RegexOption.IGNORE_CASE
    )

    internal fun stripUrlsForMatching(raw: String): String = URL_REGEX.replace(raw, " ")

    fun isExplicitSkillDismissal(userMessage: String): Boolean {
        val cleaned = stripUrlsForMatching(userMessage).trim()
        if (cleaned.isEmpty()) return false
        return CANCEL_OR_RESET_REGEX.containsMatchIn(cleaned) ||
            SKILL_OPT_OUT_REGEX.containsMatchIn(cleaned)
    }

    fun shouldIncludeManageSkill(activeSkillIds: List<String>, userMessage: String): Boolean {
        if (SKILL_ARCHITECT in activeSkillIds) return true
        val cleaned = stripUrlsForMatching(userMessage).trim().lowercase(Locale.ROOT)
        if (cleaned.isEmpty()) return false
        return matchesSkillArchitect(cleaned, sessionTitle = null, includePhraseList = true) ||
            MANAGE_SKILL_INTENT_REGEX.containsMatchIn(cleaned)
    }

    fun detectMessageTargetModules(userMessage: String): Set<String> {
        val text = stripUrlsForMatching(userMessage).trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) return emptySet()
        val found = linkedSetOf<String>()
        if (Regex("""\b(cucimoney|transaksi|pengeluaran|pemasukan|dompet|saldo|budget|anggaran|transfer|wishlist)\b""").containsMatchIn(text)) {
            found.add("cuci")
        }
        if (Regex("""\b(kronik|jurnal|diary|mood)\b""").containsMatchIn(text)) {
            found.add("kronik")
        }
        if (Regex("""\b(dailyos|daily os|habit|kebiasaan|to-do|todo)\b""").containsMatchIn(text)) {
            found.add("dailyos")
        }
        if (Regex("""\b(ideku|ide baru|parkir ide)\b""").containsMatchIn(text)) {
            found.add("ideku")
        }
        if (Regex("""\b(linkku|bookmark|tautan)\b""").containsMatchIn(text) || URL_REGEX.containsMatchIn(userMessage)) {
            found.add("linkku")
        }
        if (Regex("""\b(kontenku|reels|tiktok|shorts|carousel|hook|skrip|naskah konten)\b""").containsMatchIn(text)) {
            found.add("kontenku")
        }
        return found
    }

    fun shouldDecayStickySkills(
        userMessage: String,
        activeStickySkills: List<SkillEntity>,
        idleTurns: Int
    ): Boolean {
        if (activeStickySkills.isEmpty()) return false
        if (isExplicitSkillDismissal(userMessage)) return true
        val cleaned = stripUrlsForMatching(userMessage).trim().lowercase(Locale.ROOT)
        if (cleaned.isNotEmpty() && isCasualOrDeviceTurn(cleaned)) return true
        if (idleTurns >= 2) return true

        val msgModules = detectMessageTargetModules(userMessage)
        if (msgModules.isNotEmpty()) {
            val allDisjoint = activeStickySkills.all { skill ->
                if (skill.id == SKILL_WEEKLY_REVIEW || skill.id == SKILL_ARCHITECT) return@all false
                val skillModules = SkillJsonListCodec.decode(skill.modulesJson)
                    .map { it.lowercase(Locale.ROOT) }
                    .filter { it.isNotBlank() && it != "none" }
                    .toSet()
                skillModules.isNotEmpty() && skillModules.none { it in msgModules }
            }
            if (allDisjoint) return true
        }
        return false
    }

    fun selectSkillsProgressive(
        userMessage: String,
        sessionTitle: String?,
        isKenaliAku: Boolean,
        sessionActiveSkillIds: List<String>,
        pinnedSkillIds: Set<String> = emptySet(),
        idleTurns: Int = 0,
        candidates: List<SkillEntity>,
        maxSkills: Int = 2,
        enableHybridAutoTrigger: Boolean = false
    ): List<SkillEntity> {
        if (maxSkills <= 0 || candidates.isEmpty()) return emptyList()

        if (isKenaliAku || sessionTitle?.contains("Kenali Aku", ignoreCase = true) == true) {
            val digitalTwin = candidates.firstOrNull { it.id == SKILL_DIGITAL_TWIN && it.enabled }
            return listOfNotNull(digitalTwin)
        }

        val activePool = candidates.filter { it.enabled && !it.isExclusive }
        if (activePool.isEmpty()) return emptyList()

        val rawTrimmed = userMessage.trim()
        val text = stripUrlsForMatching(rawTrimmed).trim().lowercase(Locale.ROOT)
        val textNorm = normalizeSpaces(text)
        val queryTokens = IndonesianQueryExpander.extractQueryTokens(text)
        val queryTokenSet = queryTokens.toSet()
        val queryCanon = IndonesianQueryExpander.semanticTokens(text)
        val mentionsSkillContext = textNorm.contains("skill") ||
            textNorm.contains("keahlian") ||
            textNorm.contains("referensi")

        val eligiblePool = activePool.filterNot { skill ->
            matchesNegativeTrigger(
                text = text,
                textNorm = textNorm,
                queryTokenSet = queryTokenSet,
                queryCanon = queryCanon,
                negativeTriggers = extractNegativeTriggers(skill)
            )
        }
        if (eligiblePool.isEmpty()) return emptyList()
        val byId = eligiblePool.associateBy { it.id }

        val pinnedList = pinnedSkillIds.mapNotNull { byId[it] }
        val isDismissal = isExplicitSkillDismissal(text)

        val selected = linkedSetOf<SkillEntity>()
        selected.addAll(pinnedList)

        val isGuidedArchitectSession = sessionTitle?.equals("Buat Skill Baru", ignoreCase = true) == true
        val hasStickyArchitect = SKILL_ARCHITECT in sessionActiveSkillIds
        val explicitStrongOverride = WEEKLY_REVIEW_PHRASES.any { text.contains(it) } ||
            text.startsWith("catat ") ||
            isCasualOrDeviceTurn(text)

        if ((isGuidedArchitectSession || (hasStickyArchitect && !explicitStrongOverride)) && !isDismissal) {
            byId[SKILL_ARCHITECT]?.let { selected.add(it) }
        }

        if (isDismissal) {
            return selected.take(maxSkills)
        }

        if (rawTrimmed.isNotEmpty() && text.isNotEmpty()) {
            val hasExplicitSkillInvoke = EXPLICIT_SKILL_INVOKE_REGEX.containsMatchIn(text) ||
                matchesSkillArchitect(text, sessionTitle, includePhraseList = true)
            if (hasExplicitSkillInvoke) {
                eligiblePool.forEach { skill ->
                    val slugNorm = normalizeSpaces(skill.id.replace('-', ' '))
                    val titleNorm = normalizeSpaces(skill.title)
                    val matchedByName = (slugNorm.length >= 3 && containsWholePhrase(textNorm, slugNorm)) ||
                        (titleNorm.length >= 3 && containsWholePhrase(textNorm, titleNorm))
                    val matchedArch = skill.id == SKILL_ARCHITECT &&
                        matchesSkillArchitect(text, sessionTitle, includePhraseList = true)
                    if (matchedByName || matchedArch) {
                        selected.add(skill)
                    }
                }
            }
        }

        val inArchitectFlow = isGuidedArchitectSession || (hasStickyArchitect && !explicitStrongOverride)
        if (enableHybridAutoTrigger &&
            selected.size < maxSkills &&
            !inArchitectFlow &&
            rawTrimmed.isNotEmpty() &&
            text.isNotEmpty() &&
            !isCasualOrDeviceTurn(text) &&
            !text.startsWith("catat ")
        ) {
            val autoMatched = scoreEligibleSkills(
                text = text,
                textNorm = textNorm,
                queryTokens = queryTokens,
                queryTokenSet = queryTokenSet,
                queryCanon = queryCanon,
                mentionsSkillContext = mentionsSkillContext,
                sessionTitle = sessionTitle,
                eligiblePool = eligiblePool
            ).filter { (skill, score) ->
                score >= HYBRID_AUTO_TRIGGER_MIN_SCORE && skill !in selected
            }
            autoMatched.take(maxSkills - selected.size).forEach { (skill, _) ->
                selected.add(skill)
            }
        }

        val nonPinnedSticky = sessionActiveSkillIds
            .filter { it !in pinnedSkillIds && it != SKILL_ARCHITECT }
            .mapNotNull { byId[it] }
        if (nonPinnedSticky.isNotEmpty() && !shouldDecayStickySkills(rawTrimmed, nonPinnedSticky, idleTurns)) {
            selected.addAll(nonPinnedSticky)
        }

        return selected.take(maxSkills)
    }

    fun isMessageRelevantToSkills(
        userMessage: String,
        skills: List<SkillEntity>
    ): Boolean {
        if (skills.isEmpty()) return false
        val rawTrimmed = userMessage.trim()
        val text = stripUrlsForMatching(rawTrimmed).trim().lowercase(Locale.ROOT)
        if (text.isEmpty() || isExplicitSkillDismissal(text) || isCasualOrDeviceTurn(text)) return false
        val textNorm = normalizeSpaces(text)
        val queryTokens = IndonesianQueryExpander.extractQueryTokens(text)
        val queryTokenSet = queryTokens.toSet()
        val queryCanon = IndonesianQueryExpander.semanticTokens(text)
        val eligible = skills.filterNot { skill ->
            matchesNegativeTrigger(
                text = text,
                textNorm = textNorm,
                queryTokenSet = queryTokenSet,
                queryCanon = queryCanon,
                negativeTriggers = extractNegativeTriggers(skill)
            )
        }
        if (eligible.isEmpty()) return false

        val msgModules = detectMessageTargetModules(rawTrimmed)
        if (msgModules.isNotEmpty()) {
            val sharesModule = eligible.any { skill ->
                val skillModules = SkillJsonListCodec.decode(skill.modulesJson)
                    .map { it.lowercase(Locale.ROOT) }
                    .filter { it.isNotBlank() && it != "none" }
                    .toSet()
                skill.id == SKILL_WEEKLY_REVIEW || skillModules.any { it in msgModules }
            }
            if (sharesModule) return true
        }

        val mentionsSkillContext = textNorm.contains("skill") ||
            textNorm.contains("keahlian") ||
            textNorm.contains("referensi")
        val scored = scoreEligibleSkills(
            text = text,
            textNorm = textNorm,
            queryTokens = queryTokens,
            queryTokenSet = queryTokenSet,
            queryCanon = queryCanon,
            mentionsSkillContext = mentionsSkillContext,
            sessionTitle = null,
            eligiblePool = eligible
        )
        return scored.any { it.second >= 44f }
    }

    private fun isCasualOrDeviceTurn(text: String): Boolean {
        if (DEVICE_COMMAND_REGEX.containsMatchIn(text)) return true
        if (!GREETING_START_REGEX.containsMatchIn(text)) return false
        val wordCount = text.split(Regex("\\s+")).count { it.isNotBlank() }
        return wordCount <= 7 && !CONTINUATION_OR_SKILL_HINT_REGEX.containsMatchIn(text)
    }

    private fun normalizeSpaces(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun containsWholePhrase(normalizedHaystack: String, normalizedPhrase: String): Boolean {
        if (normalizedPhrase.isBlank()) return false
        return (" $normalizedHaystack ").contains(" $normalizedPhrase ")
    }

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
        val text = stripUrlsForMatching(userMessage).trim().lowercase(Locale.ROOT)
        if (text.isEmpty() || maxSkills <= 0) return emptyList()
        if (isExplicitSkillDismissal(text)) return emptyList()

        val selected = mutableListOf<String>()
        if (matchesSkillArchitect(text, sessionTitle)) {
            selected.add(SKILL_ARCHITECT)
        }
        if (WEEKLY_REVIEW_PHRASES.any { text.contains(it) }) {
            selected.add(SKILL_WEEKLY_REVIEW)
        }
        if (matchesStressTest(text)) {
            selected.add(SKILL_STRESS_TEST)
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
        if (matchesKontenkuStrategy(text)) {
            selected.add(SKILL_KONTENKU_STRATEGIST)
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

        val rawTrimmed = userMessage.trim()
        val text = stripUrlsForMatching(rawTrimmed).trim().lowercase(Locale.ROOT)
        val textNorm = normalizeSpaces(text)
        val queryTokens = IndonesianQueryExpander.extractQueryTokens(text)
        val queryTokenSet = queryTokens.toSet()
        val queryCanon = IndonesianQueryExpander.semanticTokens(text)
        val mentionsSkillContext = textNorm.contains("skill") ||
            textNorm.contains("keahlian") ||
            textNorm.contains("referensi")

        val eligiblePool = activePool.filterNot { skill ->
            matchesNegativeTrigger(
                text = text,
                textNorm = textNorm,
                queryTokenSet = queryTokenSet,
                queryCanon = queryCanon,
                negativeTriggers = extractNegativeTriggers(skill)
            )
        }
        if (eligiblePool.isEmpty()) return emptyList()

        if (rawTrimmed.isEmpty()) {
            if (sessionTitle?.equals("Buat Skill Baru", ignoreCase = true) == true) {
                return listOfNotNull(eligiblePool.firstOrNull { it.id == SKILL_ARCHITECT })
            }
            return emptyList()
        }

        val isCancelOrTopicReset = isExplicitSkillDismissal(text)
        val hasStickyArchitect = SKILL_ARCHITECT in sessionActiveSkillIds
        val explicitStrongOverride = WEEKLY_REVIEW_PHRASES.any { text.contains(it) } ||
            text.startsWith("catat ") ||
            isCasualOrDeviceTurn(text)

        if (hasStickyArchitect && !isCancelOrTopicReset && !explicitStrongOverride) {
            val arch = eligiblePool.firstOrNull { it.id == SKILL_ARCHITECT }
            if (arch != null) return listOf(arch)
        }

        if (isCancelOrTopicReset) {
            return emptyList()
        }

        val scored = scoreEligibleSkills(
            text = text,
            textNorm = textNorm,
            queryTokens = queryTokens,
            queryTokenSet = queryTokenSet,
            queryCanon = queryCanon,
            mentionsSkillContext = mentionsSkillContext,
            sessionTitle = sessionTitle,
            eligiblePool = eligiblePool
        )

        if (scored.isNotEmpty()) {
            return scored.take(maxSkills).map { it.first }
        }

        // Sticky continuity for brief follow-up turns inside a session
        if (sessionActiveSkillIds.isNotEmpty() && !isCasualOrDeviceTurn(text)) {
            val byId = eligiblePool.associateBy { it.id }
            val sticky = sessionActiveSkillIds.mapNotNull { byId[it] }.take(maxSkills)
            if (sticky.isNotEmpty()) return sticky
        }

        return emptyList()
    }

    private fun scoreEligibleSkills(
        text: String,
        textNorm: String,
        queryTokens: List<String>,
        queryTokenSet: Set<String>,
        queryCanon: Set<String>,
        mentionsSkillContext: Boolean,
        sessionTitle: String?,
        eligiblePool: List<SkillEntity>
    ): List<Pair<SkillEntity, Float>> {
        return eligiblePool.mapNotNull { skill ->
            var score = 0f

            val triggers = SkillJsonListCodec.decode(skill.triggersJson)
                .map { it.lowercase(Locale.ROOT) }
                .filter { it.isNotBlank() }
            val hasConfiguredTriggers = triggers.isNotEmpty()

            if (triggers.isNotEmpty()) {
                val exactHits = triggers.filter { trig ->
                    val trigNorm = normalizeSpaces(trig)
                    text.contains(trig) || (trigNorm.length >= 2 && containsWholePhrase(textNorm, trigNorm))
                }
                if (exactHits.isNotEmpty()) {
                    val maxLen = exactHits.maxOf { it.length }
                    score = maxOf(score, 55f + (exactHits.size * 15f) + (maxLen * 0.2f))
                } else {
                    val stemTriggerHits = triggers.count { trig ->
                        val trigTokens = IndonesianQueryExpander.extractQueryTokens(trig)
                        val trigCanon = IndonesianQueryExpander.semanticTokens(trig)
                        when {
                            trigCanon.size == 1 -> {
                                val c = trigCanon.first()
                                c in queryCanon || trigTokens.any { it in queryTokenSet }
                            }
                            trigCanon.size >= 2 -> {
                                val matched = trigCanon.count { it in queryCanon }
                                matched == trigCanon.size || (matched >= 2 && matched * 3 >= trigCanon.size * 2)
                            }
                            trigTokens.isNotEmpty() -> trigTokens.all { it in queryTokenSet }
                            else -> false
                        }
                    }
                    if (stemTriggerHits > 0) {
                        score = maxOf(score, 46f + (stemTriggerHits * 12f))
                    }
                }
            }

            // Built-in contextual/compound rules (fallback penuh jika triggers frontmatter belum ada;
            // atau untuk pola pasangan kata kontekstual & prioritas cross-module/skill-architect)
            when (skill.id) {
                SKILL_ARCHITECT -> {
                    if (matchesSkillArchitect(text, sessionTitle, includePhraseList = !hasConfiguredTriggers) ||
                        score > 0f && text.contains("skill")
                    ) {
                        score = maxOf(score, 95f)
                    }
                }
                SKILL_WEEKLY_REVIEW -> {
                    if (score > 0f || (!hasConfiguredTriggers && WEEKLY_REVIEW_PHRASES.any { text.contains(it) })) {
                        score = maxOf(score, 78f)
                    }
                }
                SKILL_STRESS_TEST -> {
                    if (matchesStressTest(text, includePhraseList = !hasConfiguredTriggers)) {
                        score = maxOf(score, 76f)
                    }
                }
                SKILL_FINANCIAL_ADVISOR -> {
                    if (matchesFinancialAdvice(text, includePhraseList = !hasConfiguredTriggers)) {
                        score = maxOf(score, 64f)
                    }
                }
                SKILL_KRONIK_THERAPIST -> {
                    if (matchesKronikReflection(text, includePhraseList = !hasConfiguredTriggers)) {
                        score = maxOf(score, 64f)
                    }
                }
                SKILL_IDEKU_STRATEGIST -> {
                    if (matchesIdekuStrategy(text, includePhraseList = !hasConfiguredTriggers)) {
                        score = maxOf(score, 64f)
                    }
                }
                SKILL_KONTENKU_STRATEGIST -> {
                    if (matchesKontenkuStrategy(text, includePhraseList = !hasConfiguredTriggers)) {
                        score = maxOf(score, 64f)
                    }
                }
            }

            // Explicit mention of custom skill slug or title (e.g., "pakai skill seo" or "ingat skill copywriting-jualan")
            if (skill.id !in BUILTIN_IDS) {
                val slugNorm = normalizeSpaces(skill.id.replace('-', ' '))
                val titleNorm = normalizeSpaces(skill.title)
                if ((slugNorm.length >= 3 && containsWholePhrase(textNorm, slugNorm)) ||
                    (titleNorm.length >= 3 && containsWholePhrase(textNorm, titleNorm))
                ) {
                    score = maxOf(score, if (mentionsSkillContext) 75f else 58f)
                }
            }

            // Fallback matching against title + slug + description + triggers when no trigger/heuristic matched
            if (score == 0f && skill.id !in BUILTIN_IDS) {
                val slugWords = skill.id.replace('-', ' ')
                val descText = "${skill.title} $slugWords ${skill.description} ${triggers.joinToString(" ")}".lowercase(Locale.ROOT)
                val descCanon = IndonesianQueryExpander.semanticTokens(descText)
                val titleTokens = IndonesianQueryExpander.extractQueryTokens("${skill.title} $slugWords")
                val canonHits = queryCanon.count { it in descCanon }
                val exactTitleHit = queryTokens.any { tok ->
                    (tok.length >= 5 && titleTokens.any { it == tok || it.contains(tok) }) ||
                        (tok.length >= 3 && tok in titleTokens && (mentionsSkillContext || canonHits >= 2))
                }
                if (canonHits >= 2 || exactTitleHit) {
                    score = 28f + (canonHits * 8f) + if (exactTitleHit) 14f else 0f
                }
            }

            if (score > 0f) skill to score else null
        }.sortedWith(compareByDescending<Pair<SkillEntity, Float>> { it.second }.thenBy { it.first.title })
    }

    fun extractNegativeTriggers(skill: SkillEntity): List<String> {
        if (skill.rawMarkdown.isBlank()) return emptyList()
        val cacheKey = if (skill.contentHash.isNotBlank()) {
            "h:${skill.contentHash}"
        } else {
            "r:${skill.rawMarkdown.length}:${skill.rawMarkdown.hashCode()}"
        }
        val cached = negativeTriggersCache[skill.id]
        if (cached != null && cached.first == cacheKey) {
            return cached.second
        }
        val parsed = SkillMarkdownParser.parse(skill.rawMarkdown, fallbackSlug = skill.id).negativeTriggers
        negativeTriggersCache[skill.id] = cacheKey to parsed
        return parsed
    }

    fun matchesNegativeTrigger(rawText: String, skill: SkillEntity): Boolean {
        val negativeTriggers = extractNegativeTriggers(skill)
        if (negativeTriggers.isEmpty()) return false
        val text = stripUrlsForMatching(rawText).trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) return false
        return matchesNegativeTrigger(
            text = text,
            textNorm = normalizeSpaces(text),
            queryTokenSet = IndonesianQueryExpander.extractQueryTokens(text).toSet(),
            queryCanon = IndonesianQueryExpander.semanticTokens(text),
            negativeTriggers = negativeTriggers
        )
    }

    private fun matchesNegativeTrigger(
        text: String,
        textNorm: String,
        queryTokenSet: Set<String>,
        queryCanon: Set<String>,
        negativeTriggers: List<String>
    ): Boolean {
        if (negativeTriggers.isEmpty() || text.isEmpty()) return false
        return negativeTriggers.any { rawNeg ->
            val neg = rawNeg.trim().lowercase(Locale.ROOT)
            if (neg.isEmpty()) return@any false
            val negNorm = normalizeSpaces(neg)
            if (text.contains(neg) || (negNorm.length >= 2 && containsWholePhrase(textNorm, negNorm))) {
                return@any true
            }
            val negTokens = IndonesianQueryExpander.extractQueryTokens(neg)
            val negCanon = IndonesianQueryExpander.semanticTokens(neg)
            when {
                negCanon.size == 1 -> {
                    val c = negCanon.first()
                    c in queryCanon || negTokens.any { it in queryTokenSet }
                }
                negCanon.size >= 2 -> negCanon.all { it in queryCanon }
                negTokens.isNotEmpty() -> negTokens.all { it in queryTokenSet }
                else -> false
            }
        }
    }

    fun allocateSkillBodies(
        chosen: List<SkillEntity>,
        maxTotalChars: Int = DEFAULT_MAX_TOTAL_CHARS
    ): List<ActiveRemSkill> {
        val candidates = chosen.mapNotNull { entity ->
            val clean = entity.body.trim().ifBlank { return@mapNotNull null }
            entity to clean
        }
        if (candidates.isEmpty() || maxTotalChars <= 0) return emptyList()

        // Water-filling: skill yang pendek tidak membuang jatah karakter skill lain yang lebih panjang.
        val sortedAsc = candidates.sortedBy { it.second.length }
        var remainingBudget = maxTotalChars
        var remainingCount = sortedAsc.size
        val capById = HashMap<String, Int>(sortedAsc.size)
        for ((entity, body) in sortedAsc) {
            val fairShare = (remainingBudget / remainingCount).coerceAtLeast(1)
            val alloc = minOf(body.length, fairShare)
            capById[entity.id] = alloc
            remainingBudget -= alloc
            remainingCount--
        }

        return candidates.map { (entity, body) ->
            val cap = capById[entity.id] ?: body.length
            val trimmedBody = if (body.length <= cap) {
                body
            } else {
                val safeLimit = cap.coerceAtLeast(1)
                val nlIdx = body.lastIndexOf('\n', startIndex = safeLimit.coerceAtMost(body.length - 1))
                val spaceIdx = body.lastIndexOf(' ', startIndex = safeLimit.coerceAtMost(body.length - 1))
                val cutAt = when {
                    nlIdx >= safeLimit / 2 -> nlIdx
                    spaceIdx >= safeLimit / 2 -> spaceIdx
                    else -> safeLimit
                }
                body.take(cutAt).trimEnd() +
                    "\n... (instruksi dipotong karena panjang; panggil [SEARCH:skills|skill=${entity.id}] atau pindahkan detail ke references/*.md)"
            }
            ActiveRemSkill(
                id = entity.id,
                title = entity.title,
                body = trimmedBody,
                modules = SkillJsonListCodec.decode(entity.modulesJson)
            )
        }
    }

    private fun matchesSkillArchitect(
        text: String,
        sessionTitle: String?,
        includePhraseList: Boolean = true
    ): Boolean {
        if (sessionTitle?.equals("Buat Skill Baru", ignoreCase = true) == true) return true
        if (includePhraseList && ARCHITECT_PHRASES.any { text.contains(it) }) return true
        val mentionsSkill = text.contains("skill") || text.contains("keahlian")
        return mentionsSkill && hasAny(text, "buat", "bikin", "tambah", "simpan", "rangkum", "sarikan", "perbarui", "update", "catat")
    }

    private fun matchesStressTest(text: String, includePhraseList: Boolean = true): Boolean {
        if (includePhraseList && STRESS_TEST_PHRASES.any { text.contains(it) }) return true
        val asksAffordability = hasAny(text, "beli", "cicil", "langganan", "ambil proyek", "target konten") &&
            hasAny(text, "mampu", "kuat", "worth it", "aman gak", "aman nggak", "aman tidak", "dampak", "risiko", "tunda")
        return asksAffordability
    }

    private fun matchesFinancialAdvice(text: String, includePhraseList: Boolean = true): Boolean {
        if (includePhraseList && FINANCIAL_PHRASES.any { text.contains(it) }) return true

        val asksWishlistDecision = text.contains("wishlist") && hasAny(
            text,
            "beli", "boleh", "layak", "cukup", "tahan", "tunda", "cicil", "menurut", "gimana"
        )
        if (asksWishlistDecision) return true

        val asksBudgetAnalysis = (text.contains("keuangan") || text.contains("pengeluaran") || text.contains("budget") || text.contains("anggaran")) &&
            hasAny(text, "analisis", "evaluasi", "bocor", "boros", "hemat", "saran", "menurut", "kenapa", "cek", "atur", "bagi")
        return asksBudgetAnalysis
    }

    private fun matchesKronikReflection(text: String, includePhraseList: Boolean = true): Boolean {
        if (includePhraseList && REFLECTION_PHRASES.any { text.contains(it) }) return true

        val mentionsJournal = text.contains("kronik") || text.contains("jurnal")
        if (mentionsJournal && hasAny(text, "refleksi", "mood", "emosi", "pola", "baca ulang", "evaluasi", "sedih", "stres", "stress", "berat", "tertekan")) {
            return true
        }

        return includePhraseList &&
            hasAny(text, "stres", "stress", "tertekan", "cemas", "frustrasi", "kecewa berat", "down banget", "sedih banget")
    }

    private fun matchesIdekuStrategy(text: String, includePhraseList: Boolean = true): Boolean {
        if (includePhraseList && IDEKU_PHRASES.any { text.contains(it) }) return true

        val mentionsIde = text.contains("ideku") || Regex("""\bide\b""").containsMatchIn(text) || text.contains("proyek")
        return mentionsIde && hasAny(
            text,
            "rapikan", "rapihin", "pilah", "fokus", "prioritas", "parkir", "validasi", "layak", "eksekusi", "pecah", "gabung"
        )
    }

    private fun matchesKontenkuStrategy(text: String, includePhraseList: Boolean = true): Boolean {
        if (includePhraseList && KONTENKU_PHRASES.any { text.contains(it) }) return true

        val mentionsContentSurface = hasAny(
            text,
            "konten", "kontenku", "reels", "tiktok", "shorts", "carousel", "threads", "hook", "skrip", "naskah", "cta"
        )
        val mentionsContentAction = hasAny(
            text,
            "buat", "buatin", "bikin", "tulis", "susun", "draft", "draf", "jadwal",
            "repurpose", "turunan", "review", "evaluasi", "bedah", "insight", "posting", "upload", "pilar", "funnel"
        ) || Regex("""\bide\b""").containsMatchIn(text)
        return mentionsContentSurface && mentionsContentAction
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
        pinnedSkillIds: Set<String> = emptySet(),
        idleTurns: Int = 0,
        progressiveMode: Boolean = false,
        maxSkills: Int = 2,
        maxTotalChars: Int = RemSkillSelector.DEFAULT_MAX_TOTAL_CHARS,
        enableHybridAutoTrigger: Boolean = false
    ): List<ActiveRemSkill> {
        return resolveSkillsForTurnWithMeta(
            userMessage = userMessage,
            sessionTitle = sessionTitle,
            isKenaliAku = isKenaliAku,
            sessionActiveSkillIds = sessionActiveSkillIds,
            pinnedSkillIds = pinnedSkillIds,
            idleTurns = idleTurns,
            progressiveMode = progressiveMode,
            maxSkills = maxSkills,
            maxTotalChars = maxTotalChars,
            enableHybridAutoTrigger = enableHybridAutoTrigger
        ).activeSkills
    }

    suspend fun resolveSkillsForTurnWithMeta(
        userMessage: String,
        sessionTitle: String?,
        isKenaliAku: Boolean,
        sessionActiveSkillIds: List<String> = emptyList(),
        pinnedSkillIds: Set<String> = emptySet(),
        idleTurns: Int = 0,
        progressiveMode: Boolean = false,
        maxSkills: Int = 2,
        maxTotalChars: Int = RemSkillSelector.DEFAULT_MAX_TOTAL_CHARS,
        enableHybridAutoTrigger: Boolean = false
    ): ResolvedSkillsTurn {
        ensureBuiltinsSeeded()
        val allSkills = skillDao.getAllSkills()
        val chosen = if (progressiveMode) {
            RemSkillSelector.selectSkillsProgressive(
                userMessage = userMessage,
                sessionTitle = sessionTitle,
                isKenaliAku = isKenaliAku,
                sessionActiveSkillIds = sessionActiveSkillIds,
                pinnedSkillIds = pinnedSkillIds,
                idleTurns = idleTurns,
                candidates = allSkills,
                maxSkills = maxSkills,
                enableHybridAutoTrigger = enableHybridAutoTrigger
            )
        } else {
            RemSkillSelector.selectSkillsDynamic(
                userMessage = userMessage,
                sessionTitle = sessionTitle,
                isKenaliAku = isKenaliAku,
                sessionActiveSkillIds = sessionActiveSkillIds,
                candidates = allSkills,
                maxSkills = maxSkills
            )
        }
        if (chosen.isEmpty()) return ResolvedSkillsTurn(emptyList(), isTopicRelevant = false)

        val isTopicRelevant = RemSkillSelector.isMessageRelevantToSkills(userMessage, chosen)
        val allocated = RemSkillSelector.allocateSkillBodies(chosen = chosen, maxTotalChars = maxTotalChars)
        return ResolvedSkillsTurn(
            activeSkills = allocated,
            isTopicRelevant = isTopicRelevant
        )
    }

    suspend fun getEnabledSkillCatalog(): List<SkillCatalogEntry> {
        ensureBuiltinsSeeded()
        val enabledSkills = skillDao.getEnabledSkills().filter { !it.isExclusive }
        if (enabledSkills.isEmpty()) return emptyList()
        val activeChunks = SkillReferenceRetriever.resolveActiveChunksWithoutShadowed(skillDao.getAllChunks())
        val refsBySkill = activeChunks.groupBy { it.skillId }
            .mapValues { (_, list) -> list.map { it.fileName }.distinct().sorted() }
        return enabledSkills
            .sortedWith(
                compareBy<SkillEntity> { it.sourceType == SkillSourceType.BUILTIN }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
            .map { entity ->
                SkillCatalogEntry(
                    id = entity.id,
                    title = entity.title,
                    description = entity.description,
                    triggers = SkillJsonListCodec.decode(entity.triggersJson),
                    negativeTriggers = RemSkillSelector.extractNegativeTriggers(entity),
                    modules = SkillJsonListCodec.decode(entity.modulesJson),
                    referenceFiles = refsBySkill[entity.id].orEmpty()
                )
            }
    }

    suspend fun getReferenceFileNames(skillIds: List<String>): Map<String, List<String>> {
        if (skillIds.isEmpty()) return emptyMap()
        val active = SkillReferenceRetriever.resolveActiveChunksWithoutShadowed(
            skillDao.getChunksForSkills(skillIds.distinct())
        )
        return active.groupBy { it.skillId }
            .mapValues { (_, list) -> list.map { it.fileName }.distinct().sorted() }
    }

    suspend fun saveInternalSkill(
        requestedSlug: String?,
        title: String,
        description: String,
        triggers: List<String>,
        modules: List<String>,
        body: String,
        negativeTriggers: List<String> = emptyList()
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
            body = body,
            negativeTriggers = negativeTriggers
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
            body = src.body,
            negativeTriggers = RemSkillSelector.extractNegativeTriggers(src)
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
