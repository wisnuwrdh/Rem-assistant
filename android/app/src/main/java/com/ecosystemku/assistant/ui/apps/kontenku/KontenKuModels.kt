package com.ecosystemku.assistant.ui.apps.kontenku

import com.ecosystemku.assistant.data.local.ContentHookEntity
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class KontenKuTab(val label: String) {
    DAPUR("Dapur Konten"),
    JADWAL("Jadwal"),
    PROFIL("Profil & Catatan")
}

enum class ContentStage(val key: String, val label: String) {
    IDEA("IDEA", "Masih Ide"),
    SCRIPTING("SCRIPTING", "Lagi Ditulis"),
    READY("READY", "Siap Posting"),
    PUBLISHED("PUBLISHED", "Sudah Tayang");

    companion object {
        fun fromKey(raw: String?): ContentStage {
            val normalized = raw?.trim().orEmpty()
            if (normalized.isEmpty()) return IDEA
            return entries.firstOrNull {
                it.key.equals(normalized, ignoreCase = true) ||
                    it.label.equals(normalized, ignoreCase = true)
            } ?: IDEA
        }
    }
}

enum class ContentFunnel(val key: String, val label: String) {
    TOFU("TOFU", "Tarik Orang Baru"),
    MOFU("MOFU", "Beri Edukasi"),
    BOFU("BOFU", "Jualan / Ajak Beli");

    companion object {
        fun fromKey(raw: String?): ContentFunnel {
            val normalized = raw?.trim().orEmpty()
            if (normalized.isEmpty()) return TOFU
            return entries.firstOrNull {
                it.key.equals(normalized, ignoreCase = true) ||
                    it.label.equals(normalized, ignoreCase = true)
            } ?: TOFU
        }
    }
}

enum class HookPattern(val key: String, val label: String) {
    CURIOSITY("CURIOSITY", "Curiosity"),
    CONTRARIAN("CONTRARIAN", "Contrarian"),
    PAIN_POINT("PAIN_POINT", "Pain-Point"),
    STORY("STORY", "Story/Result"),
    OTHER("OTHER", "Lainnya");

    companion object {
        fun fromKey(raw: String?): HookPattern {
            val normalized = raw?.trim().orEmpty()
            if (normalized.isEmpty()) return OTHER
            val upper = normalized.uppercase().replace('-', '_').replace(' ', '_')
            return when (upper) {
                "CURIOSITY" -> CURIOSITY
                "CONTRARIAN" -> CONTRARIAN
                "PAIN_POINT", "PAINPOINT" -> PAIN_POINT
                "STORY", "STORY/RESULT", "STORY_RESULT", "RESULT" -> STORY
                "OTHER", "LAINNYA" -> OTHER
                else -> entries.firstOrNull {
                    it.key.equals(normalized, ignoreCase = true) ||
                        it.label.equals(normalized, ignoreCase = true)
                } ?: OTHER
            }
        }
    }
}

@Serializable
data class ContentPersonaDto(
    val id: String = "",
    val name: String = "",
    val ageRange: String = "",
    val painPoints: List<String> = emptyList(),
    val favoriteWords: String = ""
)

@Serializable
data class ContentCtaTemplateDto(
    val id: String = "",
    val label: String = "",
    val funnel: String = "BOFU",
    val text: String = ""
)

@Serializable
data class ContentReviewEntryDto(
    val date: String = "",
    val kept: List<String> = emptyList(),
    val stopped: List<String> = emptyList(),
    val iterate: List<String> = emptyList(),
    val summary: String = ""
)

@Serializable
data class ContentProfileBackupDto(
    val id: Long = 1L,
    val audienceSummary: String = "",
    val brandTone: String = "",
    val guardrails: String = "",
    val pillarsJson: String = "[]",
    val personasJson: String = "[]",
    val ctaTemplatesJson: String = "[]",
    val reviewsJson: String = "[]",
    val updatedAt: Long = 0L
)

@Serializable
data class ContentItemBackupDto(
    val id: Long = 0L,
    val title: String = "",
    val platform: String = "TikTok",
    val format: String = "Video",
    val status: String = "IDEA",
    val pillar: String = "",
    val funnel: String = "TOFU",
    val hook: String = "",
    val body: String = "",
    val cta: String = "",
    val scheduledDate: String = "",
    val parentContentId: Long? = null,
    val dailyOsTodoId: String? = null,
    val targetNote: String = "",
    val actualNote: String = "",
    val learningNote: String = "",
    val origin: String = "manual",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Serializable
data class ContentHookBackupDto(
    val id: Long = 0L,
    val patternType: String = "OTHER",
    val hookText: String = "",
    val sourceUrl: String = "",
    val notes: String = "",
    val createdAt: Long = 0L
)

@Serializable
data class KontenKuBackupWrapperDto(
    val version: Int = 1,
    val profile: ContentProfileBackupDto? = null,
    val items: List<ContentItemBackupDto> = emptyList(),
    val hooks: List<ContentHookBackupDto> = emptyList(),
    val exportedAt: String = ""
)

data class KontenKuUiState(
    val profile: ContentProfileEntity = ContentProfileEntity(),
    val items: List<ContentItemEntity> = emptyList(),
    val hooks: List<ContentHookEntity> = emptyList()
)

data class KontenKuActions(
    val onSaveItem: suspend (ContentItemEntity) -> Long = { 0L },
    val onDeleteItem: suspend (Long) -> Unit = {},
    val onUpdateItemStage: suspend (Long, ContentStage) -> Unit = { _, _ -> },
    val onUpdateItemSchedule: suspend (Long, String) -> Unit = { _, _ -> },
    val onSaveProfile: suspend (ContentProfileEntity) -> Unit = {},
    val onSaveHook: suspend (ContentHookEntity) -> Long = { 0L },
    val onDeleteHook: suspend (Long) -> Unit = {},
    val onSyncToDailyOs: suspend (ContentItemEntity) -> Unit = {},
    val onStartHandoff: (item: ContentItemEntity?, evaluateMode: Boolean) -> Unit = { _, _ -> }
)

object KontenKuHelpers {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val PLATFORM_FORMATS: Map<String, List<String>> = linkedMapOf(
        "TikTok" to listOf("Video", "Foto/Carousel"),
        "Instagram" to listOf("Reels", "Carousel", "Foto"),
        "Threads" to listOf("Post", "Thread"),
        "X" to listOf("Post", "Thread"),
        "YouTube" to listOf("Shorts", "Video")
    )

    fun currentWeekStartDate(today: LocalDate = LocalDate.now()): String {
        return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
    }

    fun weekRangeDates(weekStartDate: String): List<String> {
        val start = runCatching { LocalDate.parse(weekStartDate.trim()) }.getOrNull() ?: return emptyList()
        return (0L..6L).map { offset -> start.plusDays(offset).toString() }
    }

    fun weeklyFunnelCounts(
        items: List<ContentItemEntity>,
        weekStartDate: String
    ): Map<ContentFunnel, Int> {
        val counts = ContentFunnel.entries.associateWith { 0 }.toMutableMap()
        val validDates = weekRangeDates(weekStartDate).toSet()
        if (validDates.isEmpty()) return counts

        for (item in items) {
            val date = item.scheduledDate.trim()
            if (date.isEmpty() || date !in validDates) continue
            val funnel = ContentFunnel.fromKey(item.funnel)
            counts[funnel] = (counts[funnel] ?: 0) + 1
        }
        return counts
    }

    fun weeklyPillarCounts(
        items: List<ContentItemEntity>,
        weekStartDate: String
    ): Map<String, Int> {
        val validDates = weekRangeDates(weekStartDate).toSet()
        if (validDates.isEmpty()) return emptyMap()

        val counts = linkedMapOf<String, Int>()
        for (item in items) {
            val date = item.scheduledDate.trim()
            if (date.isEmpty() || date !in validDates) continue
            val pillar = item.pillar.trim()
            if (pillar.isEmpty()) continue
            counts[pillar] = (counts[pillar] ?: 0) + 1
        }
        return counts
    }

    fun decodePillars(rawJson: String?): List<String> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(rawJson) }
            .getOrDefault(emptyList())
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun encodePillars(pillars: List<String>): String {
        val clean = pillars.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return runCatching { json.encodeToString(clean) }.getOrDefault("[]")
    }

    fun decodePersonas(rawJson: String?): List<ContentPersonaDto> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<ContentPersonaDto>>(rawJson) }
            .getOrDefault(emptyList())
    }

    fun encodePersonas(personas: List<ContentPersonaDto>): String {
        return runCatching { json.encodeToString(personas) }.getOrDefault("[]")
    }

    fun decodeCtas(rawJson: String?): List<ContentCtaTemplateDto> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<ContentCtaTemplateDto>>(rawJson) }
            .getOrDefault(emptyList())
    }

    fun encodeCtas(ctas: List<ContentCtaTemplateDto>): String {
        return runCatching { json.encodeToString(ctas) }.getOrDefault("[]")
    }

    fun decodeReviews(rawJson: String?): List<ContentReviewEntryDto> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<ContentReviewEntryDto>>(rawJson) }
            .getOrDefault(emptyList())
    }

    fun encodeReviews(reviews: List<ContentReviewEntryDto>): String {
        return runCatching { json.encodeToString(reviews) }.getOrDefault("[]")
    }
}
