package com.ecosystemku.assistant.ui.apps.kronik

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.ecosystemku.assistant.data.local.KronikBackupEntryDto
import com.ecosystemku.assistant.data.local.KronikBackupWrapperDto
import com.ecosystemku.assistant.data.local.KronikDateMetaRow
import com.ecosystemku.assistant.data.local.KronikEntryEntity
import com.ecosystemku.assistant.data.local.KronikHabitLogDto
import com.ecosystemku.assistant.data.local.KronikMoodDto
import com.ecosystemku.assistant.data.network.KronikMoodDetectResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class KronikMood(
    val status: String,
    val svgKey: String,
    val tocAccentHex: Long
) {
    FOKUS("Fokus", "sword", 0xFF1A3A5C),
    LELAH("Lelah", "shield-crack", 0xFF3A3A3A),
    TERINSPIRASI("Terinspirasi", "star-glow", 0xFF3A2254),
    BERAT("Berat", "cloud-dark", 0xFF1A1A1A),
    STABIL("Stabil", "shield", 0xFF1A3A22),
    SEMANGAT("Semangat", "bolt", 0xFF3A3010),
    KABUR("Kabur", "spiral", 0xFF1E2A38);

    companion object {
        fun fromStatus(status: String?): KronikMood? {
            if (status.isNullOrBlank()) return null
            return entries.firstOrNull { it.status.equals(status.trim(), ignoreCase = true) }
        }
    }
}

data class KronikActions(
    val onCreateEntry: suspend () -> KronikEntryEntity,
    val onUpdateEntry: (id: String, title: String?, content: String?, date: String?) -> Unit = { _, _, _, _ -> },
    val onFlushEntry: (id: String, title: String, content: String, date: String) -> Unit = { _, _, _, _ -> },
    val onTogglePin: (id: String) -> Unit = {},
    val onArchiveEntry: (id: String) -> Unit = {},
    val onDeleteEntries: (Set<String>) -> Unit = {},
    val onSetMood: (id: String, mood: KronikMood?) -> Unit = { _, _ -> },
    val onDetectMoodAi: suspend (String) -> KronikMoodDetectResult = { KronikMoodDetectResult.Failure("Tidak tersedia") },
    val onExportJson: suspend () -> String = { "{}" },
    val onImportJson: suspend (String) -> Int = { 0 },
    val onResetKronik: () -> Unit = {}
)

object KronikHelpers {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val idLocale = Locale("in", "ID")
    private val fmtShortIdDate = DateTimeFormatter.ofPattern("d MMM yyyy", idLocale)
    private val fmtTimeHm = DateTimeFormatter.ofPattern("HH:mm", idLocale)

    fun todayDateStr(): String = LocalDate.now().toString()

    fun nowIsoStr(): String = Instant.now().toString()

    fun generateId(): String {
        val ts = System.currentTimeMillis().toString(36)
        val rand = (1000..9999).random().toString(36)
        return "$ts$rand"
    }

    fun formatShortIdDate(dateStr: String): String {
        if (dateStr.isBlank()) return "—"
        return runCatching {
            LocalDate.parse(dateStr).format(fmtShortIdDate)
        }.getOrDefault(dateStr)
    }

    fun formatTimeFromIso(iso: String): String {
        return runCatching {
            Instant.parse(iso).atZone(ZoneId.systemDefault()).format(fmtTimeHm)
        }.getOrDefault("")
    }

    fun dateStrToUtcMillis(dateStr: String): Long {
        return runCatching {
            LocalDate.parse(dateStr).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrDefault(System.currentTimeMillis())
    }

    fun utcMillisToDateStr(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()

    fun parseHabitLogs(rawJson: String): List<KronikHabitLogDto> {
        if (rawJson.isBlank() || rawJson == "[]") return emptyList()
        return runCatching {
            json.decodeFromString<List<KronikHabitLogDto>>(rawJson)
        }.getOrDefault(emptyList())
    }

    fun encodeHabitLogs(list: List<KronikHabitLogDto>): String {
        return runCatching { json.encodeToString(list) }.getOrDefault("[]")
    }

    fun buildExportJson(entries: List<KronikEntryEntity>): String {
        val dtos = entries.mapIndexed { idx, e ->
            KronikBackupEntryDto(
                id = e.id,
                date = e.date,
                title = e.title,
                content = e.content,
                order = idx,
                mood = if (!e.moodStatus.isNullOrBlank() && !e.moodSvgKey.isNullOrBlank()) {
                    KronikMoodDto(e.moodStatus, e.moodSvgKey)
                } else {
                    null
                },
                habits_log = parseHabitLogs(e.habitsLogJson),
                source = e.source,
                generatedAt = e.generatedAt,
                createdAt = e.createdAt,
                updatedAt = e.updatedAt,
                completedAt = e.completedAt,
                archivedAt = e.archivedAt,
                isArchived = e.isArchived,
                pinned = e.pinned
            )
        }
        return json.encodeToString(
            KronikBackupWrapperDto(
                version = 2,
                entries = dtos,
                exportedAt = nowIsoStr()
            )
        )
    }

    fun parseImportEntries(raw: String): List<KronikEntryEntity> {
        val trimmed = raw.trim()
        val dtos: List<KronikBackupEntryDto> = if (trimmed.startsWith("[")) {
            json.decodeFromString(trimmed)
        } else {
            json.decodeFromString<KronikBackupWrapperDto>(trimmed).entries
        }
        val now = nowIsoStr()
        return dtos.mapIndexed { idx, d ->
            val resolvedMood = KronikMood.fromStatus(d.mood?.status)
            KronikEntryEntity(
                id = d.id.ifBlank { generateId() },
                date = d.date.ifBlank { todayDateStr() },
                title = d.title,
                content = d.content,
                sortOrder = if (d.order >= 0) d.order else idx,
                moodStatus = resolvedMood?.status ?: d.mood?.status,
                moodSvgKey = resolvedMood?.svgKey ?: d.mood?.svgKey,
                habitsLogJson = encodeHabitLogs(d.habits_log),
                source = d.source.ifBlank { "manual" },
                generatedAt = d.generatedAt,
                createdAt = d.createdAt.ifBlank { "${d.date.ifBlank { todayDateStr() }}T00:00:00.000Z" },
                updatedAt = now,
                completedAt = d.completedAt,
                archivedAt = d.archivedAt,
                isArchived = d.isArchived,
                pinned = d.pinned
            )
        }
    }

    fun toRomanNumeral(number: Int): String {
        if (number <= 0) return "I"
        val values = intArrayOf(1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1)
        val symbols = arrayOf("M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I")
        var remaining = number
        val sb = StringBuilder()
        for (i in values.indices) {
            while (remaining >= values[i]) {
                remaining -= values[i]
                sb.append(symbols[i])
            }
        }
        return sb.toString()
    }

    private fun resolveLocalDate(
        date: String,
        createdAt: String,
        fallbackDate: LocalDate
    ): LocalDate {
        val rawDate = date.trim()
        if (rawDate.isNotEmpty()) {
            runCatching { return LocalDate.parse(rawDate) }
        }
        val createdPrefix = createdAt.trim().take(10)
        if (createdPrefix.length == 10) {
            runCatching { return LocalDate.parse(createdPrefix) }
        }
        return fallbackDate
    }

    internal fun resolveEntryLocalDate(
        entry: KronikEntryEntity,
        fallbackDate: LocalDate = LocalDate.now()
    ): LocalDate = resolveLocalDate(entry.date, entry.createdAt, fallbackDate)

    private fun quarterPeriodLabel(year: Int, quarterIndex: Int): String = when (quarterIndex) {
        0 -> "Jan–Mar $year"
        1 -> "Apr–Jun $year"
        2 -> "Jul–Sep $year"
        else -> "Okt–Des $year"
    }

    fun computeGlobalQuarterWindow(
        allMeta: List<KronikDateMetaRow>,
        minEntries: Int = 200,
        extraQuarters: Int = 0,
        fallbackDate: LocalDate = LocalDate.now()
    ): KronikWindowPlan {
        if (allMeta.isEmpty()) {
            return KronikWindowPlan(
                cutoffDate = "",
                totalChapters = 0,
                totalPages = 0,
                startChapterIndex = 0,
                startPageNumber = 1,
                hasOlderQuarters = false
            )
        }

        val quarterCounts = allMeta
            .groupingBy { row ->
                val ld = resolveLocalDate(row.date, row.createdAt, fallbackDate)
                ld.year * 4 + (ld.monthValue - 1) / 3
            }
            .eachCount()
            .entries
            .sortedBy { it.key }

        val totalChapters = quarterCounts.size
        val totalPages = allMeta.size
        val targetMin = minEntries.coerceAtLeast(1)
        val safeExtra = extraQuarters.coerceAtLeast(0)

        var startIdx = totalChapters - 1
        var includedCount = quarterCounts[startIdx].value
        while (startIdx > 0 && includedCount < targetMin) {
            startIdx--
            includedCount += quarterCounts[startIdx].value
        }

        startIdx = (startIdx - safeExtra).coerceAtLeast(0)

        val cutoffQuarterKey = quarterCounts[startIdx].key
        val cutoffYear = Math.floorDiv(cutoffQuarterKey, 4)
        val cutoffQuarter = Math.floorMod(cutoffQuarterKey, 4)
        val cutoffMonth = cutoffQuarter * 3 + 1
        val cutoffDate = LocalDate.of(cutoffYear, cutoffMonth, 1).toString()

        var precedingPages = 0
        for (i in 0 until startIdx) {
            precedingPages += quarterCounts[i].value
        }

        return KronikWindowPlan(
            cutoffDate = cutoffDate,
            totalChapters = totalChapters,
            totalPages = totalPages,
            startChapterIndex = startIdx,
            startPageNumber = precedingPages + 1,
            hasOlderQuarters = startIdx > 0
        )
    }

    fun groupEntriesIntoChapters(
        entries: List<KronikEntryEntity>,
        fallbackDate: LocalDate = LocalDate.now(),
        startChapterIndex: Int = 0,
        startPageNumber: Int = 1
    ): List<KronikChapter> {
        if (entries.isEmpty()) return emptyList()

        data class DatedEntry(
            val entry: KronikEntryEntity,
            val localDate: LocalDate,
            val year: Int,
            val quarterIndex: Int
        )

        val dated = entries.map { entry ->
            val ld = resolveEntryLocalDate(entry, fallbackDate)
            DatedEntry(
                entry = entry,
                localDate = ld,
                year = ld.year,
                quarterIndex = (ld.monthValue - 1) / 3
            )
        }

        val sortedBuckets = dated
            .groupBy { it.year * 4 + it.quarterIndex }
            .entries
            .sortedBy { it.key }

        val safeStartChapterIndex = startChapterIndex.coerceAtLeast(0)
        var nextPage = startPageNumber.coerceAtLeast(1)
        return sortedBuckets.mapIndexed { chapterIdx, (_, bucketItems) ->
            val first = bucketItems.first()
            val sortedEntries = bucketItems
                .sortedWith(
                    compareBy<DatedEntry>(
                        { it.localDate },
                        { it.entry.createdAt },
                        { it.entry.sortOrder },
                        { it.entry.id }
                    )
                )
                .map { it.entry }
            val startPage = nextPage
            nextPage += sortedEntries.size
            KronikChapter(
                key = "${first.year}-Q${first.quarterIndex + 1}",
                romanNumeral = toRomanNumeral(safeStartChapterIndex + chapterIdx + 1),
                periodLabel = quarterPeriodLabel(first.year, first.quarterIndex),
                entries = sortedEntries,
                startPageNumber = startPage
            )
        }
    }
}

data class KronikWindowPlan(
    val cutoffDate: String,
    val totalChapters: Int,
    val totalPages: Int,
    val startChapterIndex: Int,
    val startPageNumber: Int,
    val hasOlderQuarters: Boolean
)

data class KronikWindowUiState(
    val entries: List<KronikEntryEntity> = emptyList(),
    val totalChapters: Int = 0,
    val totalPages: Int = 0,
    val startChapterIndex: Int = 0,
    val startPageNumber: Int = 1,
    val hasOlderQuarters: Boolean = false
)

data class KronikChapter(
    val key: String,
    val romanNumeral: String,
    val periodLabel: String,
    val entries: List<KronikEntryEntity>,
    val startPageNumber: Int
)

@Composable
fun KronikMoodIcon(
    mood: KronikMood?,
    tint: Color = Color(0xFFC9A84C),
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(
            width = (w * 0.085f).coerceAtLeast(1.8f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        fun px(x: Float) = w * (x / 24f)
        fun py(y: Float) = h * (y / 24f)

        when (mood) {
            KronikMood.FOKUS -> {
                // Sword
                drawLine(tint, Offset(px(4f), py(20f)), Offset(px(20f), py(4f)), stroke.width, StrokeCap.Round)
                val p1 = Path().apply {
                    moveTo(px(4f), py(20f))
                    lineTo(px(8f), py(19f))
                    lineTo(px(9f), py(15f))
                }
                drawPath(p1, tint, style = stroke)
                val p2 = Path().apply {
                    moveTo(px(20f), py(4f))
                    lineTo(px(16f), py(5f))
                    lineTo(px(15f), py(9f))
                }
                drawPath(p2, tint, style = stroke)
                drawLine(tint, Offset(px(7f), py(13f)), Offset(px(11f), py(17f)), stroke.width, StrokeCap.Round)
            }
            KronikMood.LELAH -> {
                // Cracked shield
                val shield = Path().apply {
                    moveTo(px(12f), py(3f))
                    lineTo(px(4f), py(7f))
                    lineTo(px(4f), py(13f))
                    cubicTo(px(4f), py(17f), px(7.5f), py(20.5f), px(12f), py(22f))
                    cubicTo(px(16.5f), py(20.5f), px(20f), py(17f), px(20f), py(13f))
                    lineTo(px(20f), py(7f))
                    close()
                }
                drawPath(shield, tint, style = stroke)
                val crack = Path().apply {
                    moveTo(px(10f), py(10f))
                    lineTo(px(12f), py(13f))
                    lineTo(px(14f), py(11f))
                }
                drawPath(crack, tint, style = stroke)
            }
            KronikMood.TERINSPIRASI -> {
                // Star glow
                val star = Path()
                val cx = w * 0.5f
                val cy = h * 0.54f
                val outerR = w * 0.42f
                val innerR = w * 0.19f
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) outerR else innerR
                    val angle = (-90.0 + i * 36.0) * PI / 180.0
                    val x = cx + (r * cos(angle)).toFloat()
                    val y = cy + (r * sin(angle)).toFloat()
                    if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
                }
                star.close()
                drawPath(star, tint, style = stroke)
                drawLine(tint, Offset(px(19.5f), py(4f)), Offset(px(21.2f), py(2.3f)), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(px(4.5f), py(4f)), Offset(px(2.8f), py(2.3f)), stroke.width, StrokeCap.Round)
            }
            KronikMood.BERAT -> {
                // Dark cloud + rain
                val cloud = Path().apply {
                    moveTo(px(6.5f), py(16.5f))
                    lineTo(px(17.5f), py(16.5f))
                    cubicTo(px(20f), py(16.5f), px(21f), py(14.5f), px(21f), py(12.5f))
                    cubicTo(px(21f), py(10.5f), px(19.2f), py(9f), px(17.2f), py(9f))
                    cubicTo(px(16.8f), py(6f), px(14.3f), py(4f), px(11.5f), py(4f))
                    cubicTo(px(8.5f), py(4f), px(6.5f), py(6.2f), px(6f), py(9f))
                    cubicTo(px(4f), py(9.5f), px(3f), py(11.2f), px(3f), py(13f))
                    cubicTo(px(3f), py(15f), px(4.5f), py(16.5f), px(6.5f), py(16.5f))
                }
                drawPath(cloud, tint, style = stroke)
                drawLine(tint, Offset(px(8.5f), py(19.5f)), Offset(px(8.5f), py(21.5f)), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(px(12f), py(19.5f)), Offset(px(12f), py(21.5f)), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(px(15.5f), py(19.5f)), Offset(px(15.5f), py(21.5f)), stroke.width, StrokeCap.Round)
            }
            KronikMood.STABIL -> {
                // Shield + check
                val shield = Path().apply {
                    moveTo(px(12f), py(3f))
                    lineTo(px(4f), py(7f))
                    lineTo(px(4f), py(13f))
                    cubicTo(px(4f), py(17f), px(7.5f), py(20.5f), px(12f), py(22f))
                    cubicTo(px(16.5f), py(20.5f), px(20f), py(17f), px(20f), py(13f))
                    lineTo(px(20f), py(7f))
                    close()
                }
                drawPath(shield, tint, style = stroke)
                val check = Path().apply {
                    moveTo(px(9f), py(12.2f))
                    lineTo(px(11.2f), py(14.4f))
                    lineTo(px(15.3f), py(10f))
                }
                drawPath(check, tint, style = stroke)
            }
            KronikMood.SEMANGAT -> {
                // Bolt
                val bolt = Path().apply {
                    moveTo(px(13f), py(2f))
                    lineTo(px(4f), py(14f))
                    lineTo(px(12f), py(14f))
                    lineTo(px(11f), py(22f))
                    lineTo(px(20f), py(10f))
                    lineTo(px(12f), py(10f))
                    close()
                }
                drawPath(bolt, tint, style = stroke)
            }
            KronikMood.KABUR -> {
                // Spiral
                val spiral = Path()
                val cx = w * 0.5f
                val cy = h * 0.5f
                val turns = 2.4f
                val steps = 42
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val angle = t * turns * 2f * PI.toFloat()
                    val r = t * (w * 0.38f)
                    val x = cx + r * cos(angle)
                    val y = cy + r * sin(angle)
                    if (i == 0) spiral.moveTo(x, y) else spiral.lineTo(x, y)
                }
                drawPath(spiral, tint, style = stroke)
            }
            null -> {
                // Neutral circle
                drawCircle(tint.copy(alpha = 0.35f), radius = w * 0.36f, style = stroke)
                drawCircle(tint.copy(alpha = 0.85f), radius = w * 0.16f, style = stroke)
            }
        }
    }
}
