package com.ecosystemku.assistant.data.network

import com.ecosystemku.assistant.data.local.ApiKeyStore
import com.ecosystemku.assistant.data.local.ContentItemEntity
import com.ecosystemku.assistant.data.local.ContentProfileEntity
import com.ecosystemku.assistant.ui.apps.kontenku.ContentFunnel
import com.ecosystemku.assistant.ui.apps.kontenku.HookPattern
import com.ecosystemku.assistant.ui.apps.kontenku.KontenKuHelpers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient

data class HookVariationOption(
    val pattern: String,
    val hookText: String,
    val angleNote: String = ""
)

data class RepurposeDraftResult(
    val platform: String,
    val format: String,
    val title: String,
    val hook: String,
    val body: String,
    val cta: String
)

data class PlannedScheduleSuggestion(
    val itemId: Long,
    val scheduledDate: String,
    val reason: String = ""
)

/**
 * In-app AI helper for KontenKu actions using Rem's shared DirectLlmClient and ApiKeyStore.
 */
class KontenKuAiClient(
    private val httpClient: OkHttpClient
) {
    suspend fun generateHookVariations(
        item: ContentItemEntity,
        profile: ContentProfileEntity
    ): Result<List<HookVariationOption>> {
        if (item.title.isBlank() && item.hook.isBlank() && item.body.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Isi judul atau draf konten dulu sebelum membuat variasi pembuka.")
            )
        }

        val funnelInfo = ContentFunnel.fromKey(item.funnel)
        val systemPrompt =
            "Kamu adalah copywriter konten media sosial. Return HANYA JSON array valid tanpa teks tambahan, tanpa markdown, tanpa backtick."
        val userPrompt = """
Buat 3 variasi pembuka (hook) yang tajam dan natural dalam bahasa Indonesia untuk konten berikut.

${buildProfileContext(profile)}

KONTEKS KONTEN:
- Judul: ${item.title.trim().ifEmpty { "-" }}
- Platform & Format: ${item.platform.ifBlank { "TikTok" }} (${item.format.ifBlank { "Video" }})
- Pilar: ${item.pillar.trim().ifEmpty { "-" }}
- Tujuan Funnel: ${funnelInfo.key} (${funnelInfo.label})
- Hook saat ini: ${item.hook.trim().take(400).ifEmpty { "(belum ada)" }}
- Isi ringkas: ${item.body.trim().take(1000).ifEmpty { "(belum ada)" }}

Gunakan variasi pola dari: CURIOSITY, CONTRARIAN, PAIN_POINT, STORY.
Patuhi brandTone dan guardrails di atas.

Return HANYA JSON array:
[
  {
    "pattern": "CURIOSITY | CONTRARIAN | PAIN_POINT | STORY",
    "hookText": "kalimat pembuka siap pakai",
    "angleNote": "1 kalimat singkat alasan sudut pandang ini cocok"
  }
]
        """.trimIndent()

        return completePrompt(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            temperature = 0.7,
            maxTokens = 700,
            fallbackError = "Gagal membuat variasi pembuka."
        ).fold(
            onSuccess = { raw -> parseHookVariationsJson(raw) },
            onFailure = { Result.failure(it) }
        )
    }

    suspend fun repurposeContent(
        item: ContentItemEntity,
        targetPlatform: String,
        targetFormat: String,
        profile: ContentProfileEntity
    ): Result<RepurposeDraftResult> {
        if (item.title.isBlank() && item.hook.isBlank() && item.body.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Konten sumber masih kosong untuk di-repurpose.")
            )
        }

        val cleanPlatform = targetPlatform.trim().ifEmpty { item.platform.ifBlank { "TikTok" } }
        val cleanFormat = targetFormat.trim().ifEmpty {
            KontenKuHelpers.PLATFORM_FORMATS[cleanPlatform]?.firstOrNull() ?: "Post"
        }
        val funnelInfo = ContentFunnel.fromKey(item.funnel)

        val systemPrompt =
            "Kamu adalah content strategist yang mahir mengadaptasi konten lintas platform. Return HANYA JSON object valid tanpa teks lain, tanpa markdown, tanpa backtick."
        val userPrompt = """
Adaptasikan (repurpose) konten berikut agar pas untuk platform dan format target — jangan sekadar salin tempel, ubah struktur dan ritmenya agar natural untuk format baru.

${buildProfileContext(profile)}

KONTEN SUMBER:
- Platform & Format asal: ${item.platform.ifBlank { "-" }} (${item.format.ifBlank { "-" }})
- Pilar: ${item.pillar.trim().ifEmpty { "-" }}
- Funnel: ${funnelInfo.key} (${funnelInfo.label})
- Judul: ${item.title.trim().ifEmpty { "-" }}
- Pembuka: ${item.hook.trim().take(500).ifEmpty { "-" }}
- Isi: ${item.body.trim().take(1500).ifEmpty { "-" }}
- CTA: ${item.cta.trim().take(300).ifEmpty { "-" }}

TARGET ADAPTASI:
- Platform: $cleanPlatform
- Format: $cleanFormat

Return HANYA JSON object:
{
  "platform": "$cleanPlatform",
  "format": "$cleanFormat",
  "title": "judul baru yang relevan untuk target format",
  "hook": "pembuka yang disesuaikan dengan karakter $cleanPlatform",
  "body": "isi konten terstruktur sesuai format $cleanFormat",
  "cta": "ajakan bertindak yang natural"
}
        """.trimIndent()

        return completePrompt(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            temperature = 0.6,
            maxTokens = 900,
            fallbackError = "Gagal mengadaptasi konten."
        ).fold(
            onSuccess = { raw ->
                parseRepurposeJson(
                    raw = raw,
                    fallbackPlatform = cleanPlatform,
                    fallbackFormat = cleanFormat
                )
            },
            onFailure = { Result.failure(it) }
        )
    }

    suspend fun planWeeklySchedule(
        unscheduled: List<ContentItemEntity>,
        weekStartDate: String,
        profile: ContentProfileEntity
    ): Result<List<PlannedScheduleSuggestion>> {
        val validDates = KontenKuHelpers.weekRangeDates(weekStartDate)
        if (validDates.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Tanggal awal minggu tidak valid (gunakan format YYYY-MM-DD).")
            )
        }

        val candidates = unscheduled.filter { it.id > 0L }.take(25)
        if (candidates.isEmpty()) {
            return Result.success(emptyList())
        }

        val validIds = candidates.map { it.id }.toSet()
        val itemsSummary = candidates.joinToString("\n") { item ->
            val pillar = item.pillar.trim().ifEmpty { "-" }
            "- itemId=${item.id} | title=${item.title.trim().take(80)} | platform=${item.platform}/${item.format} | status=${item.status} | pillar=$pillar | funnel=${item.funnel}"
        }

        val systemPrompt =
            "Kamu adalah perencana jadwal editorial. Return HANYA JSON array valid tanpa teks lain, tanpa markdown, tanpa backtick."
        val userPrompt = """
Bantu jadwalkan konten yang belum terjadwal ke dalam rentang minggu ini ($weekStartDate s.d. ${validDates.last()}).
Tanggal valid yang boleh dipilih HANYA: ${validDates.joinToString(", ")}

${buildProfileContext(profile)}

DAFTAR KONTEN BELUM TERJADWAL:
$itemsSummary

Aturan penjadwalan:
1. Sebar konten secara seimbang sepanjang minggu; hindari menumpuk funnel atau pilar yang sama di hari berdekatan bila memungkinkan.
2. Prioritaskan item berstatus READY atau SCRIPTING untuk hari-hari awal minggu.
3. Hanya gunakan itemId yang tertulis di daftar dan tanggal dari daftar tanggal valid di atas.

Return HANYA JSON array:
[
  {
    "itemId": 123,
    "scheduledDate": "YYYY-MM-DD",
    "reason": "1 kalimat singkat alasan penjadwalan di tanggal ini"
  }
]
        """.trimIndent()

        return completePrompt(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            temperature = 0.35,
            maxTokens = 850,
            fallbackError = "Gagal menyusun rencana jadwal mingguan."
        ).fold(
            onSuccess = { raw ->
                parseSchedulePlanJson(
                    raw = raw,
                    validItemIds = validIds,
                    weekStartDate = weekStartDate
                )
            },
            onFailure = { Result.failure(it) }
        )
    }

    suspend fun suggestPillars(
        nicheHint: String,
        profile: ContentProfileEntity
    ): Result<List<String>> {
        val cleanHint = nicheHint.trim().take(400)
        val existingPillars = KontenKuHelpers.decodePillars(profile.pillarsJson)
        if (cleanHint.isEmpty() &&
            profile.audienceSummary.isBlank() &&
            profile.brandTone.isBlank() &&
            existingPillars.isEmpty()
        ) {
            return Result.failure(
                IllegalArgumentException("Isi petunjuk niche atau profil audiens dulu agar saran pilar relevan.")
            )
        }

        val systemPrompt =
            "Kamu adalah content strategist. Return HANYA JSON array of strings valid tanpa teks lain, tanpa markdown, tanpa backtick."
        val userPrompt = """
Sarankan 4 sampai 6 pilar konten yang tajam, jelas, dan mudah dipakai berulang (masing-masing 1-4 kata dalam bahasa Indonesia).

Petunjuk niche / topik utama: ${cleanHint.ifEmpty { "(gunakan konteks profil di bawah)" }}
${buildProfileContext(profile)}

Jika sudah ada pilar sebelumnya, buat saran yang melengkapi atau mempertajam tanpa duplikasi persis.
Return HANYA JSON array string, contoh: ["Edukasi Praktis", "Studi Kasus", "Cerita Proses"]
        """.trimIndent()

        return completePrompt(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            temperature = 0.65,
            maxTokens = 400,
            fallbackError = "Gagal menyarankan pilar konten."
        ).fold(
            onSuccess = { raw -> parsePillarsJson(raw) },
            onFailure = { Result.failure(it) }
        )
    }

    private suspend fun completePrompt(
        systemPrompt: String,
        userPrompt: String,
        temperature: Double,
        maxTokens: Int,
        fallbackError: String
    ): Result<String> {
        if (!ApiKeyStore.isLlmConfigured()) {
            return Result.failure(IllegalStateException(DirectLlmClient.LLM_MISSING_MESSAGE))
        }

        val result = DirectLlmClient.complete(
            httpClient = httpClient,
            messages = listOf(
                ChatTurnDto("system", systemPrompt),
                ChatTurnDto("user", userPrompt)
            ),
            temperature = temperature,
            maxTokens = maxTokens
        )

        return result.fold(
            onSuccess = { Result.success(it) },
            onFailure = { err ->
                val message = when (err.message) {
                    "quota" -> "Kuota AI habis, coba beberapa saat lagi."
                    else -> err.message ?: fallbackError
                }
                Result.failure(IllegalStateException(message, err))
            }
        )
    }

    private fun buildProfileContext(profile: ContentProfileEntity): String {
        val audience = profile.audienceSummary.trim().take(600).ifEmpty { "(belum diisi)" }
        val tone = profile.brandTone.trim().take(400).ifEmpty { "(belum diisi)" }
        val guardrails = profile.guardrails.trim().take(500).ifEmpty { "(belum diisi)" }
        val pillars = KontenKuHelpers.decodePillars(profile.pillarsJson)
        val pillarsText = if (pillars.isEmpty()) "(belum diisi)" else pillars.joinToString(", ")
        val personas = KontenKuHelpers.decodePersonas(profile.personasJson)
            .filter { it.name.isNotBlank() }
            .take(3)
        val personasLine = if (personas.isEmpty()) {
            ""
        } else {
            val summary = personas.joinToString("; ") { p ->
                val pains = p.painPoints.filter { it.isNotBlank() }.take(3).joinToString(", ")
                if (pains.isNotEmpty()) "${p.name} (pain: $pains)" else p.name
            }
            "\n- Persona Audiens: $summary"
        }

        return """
PROFIL KONTEN KREATOR:
- Target Audiens: $audience
- Brand Tone & Gaya Bahasa: $tone
- Guardrails / Batasan: $guardrails
- Pilar Konten: $pillarsText$personasLine
        """.trimIndent()
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parseHookVariationsJson(raw: String): Result<List<HookVariationOption>> {
            val elem = parseJsonElement(raw)
                ?: return Result.failure(IllegalArgumentException("Format JSON variasi pembuka tidak valid."))

            val items = unwrapArray(elem)
                ?: return Result.failure(IllegalArgumentException("Respons variasi pembuka bukan array JSON."))

            val options = items.mapNotNull { entry ->
                val obj = entry as? JsonObject ?: return@mapNotNull null
                val hookText = obj.stringField("hookText", "hook", "text")
                if (hookText.isBlank()) return@mapNotNull null
                val rawPattern = obj.stringField("pattern", "patternType", "type")
                val angleNote = obj.stringField("angleNote", "angle", "note", "reason")
                HookVariationOption(
                    pattern = HookPattern.fromKey(rawPattern).key,
                    hookText = hookText,
                    angleNote = angleNote
                )
            }.distinctBy { it.hookText.lowercase() }

            if (options.isEmpty()) {
                return Result.failure(IllegalStateException("Variasi pembuka dari AI kosong."))
            }
            return Result.success(options)
        }

        fun parseRepurposeJson(
            raw: String,
            fallbackPlatform: String = "",
            fallbackFormat: String = ""
        ): Result<RepurposeDraftResult> {
            val cleaned = DirectLlmClient.stripJsonObjectFences(raw)
            val elem = parseJsonElement(cleaned) ?: parseJsonElement(raw)
                ?: return Result.failure(IllegalArgumentException("Format JSON repurpose tidak valid."))

            val obj = when (elem) {
                is JsonObject -> elem
                is JsonArray -> elem.firstOrNull() as? JsonObject
                else -> null
            } ?: return Result.failure(IllegalArgumentException("Respons repurpose bukan object JSON."))

            val platform = obj.stringField("platform").ifBlank { fallbackPlatform.trim() }
            val format = obj.stringField("format").ifBlank { fallbackFormat.trim() }
            val title = obj.stringField("title")
            val hook = obj.stringField("hook")
            val body = obj.stringField("body")
            val cta = obj.stringField("cta")

            if (title.isBlank() && hook.isBlank() && body.isBlank()) {
                return Result.failure(IllegalStateException("Hasil repurpose dari AI kosong."))
            }

            return Result.success(
                RepurposeDraftResult(
                    platform = platform,
                    format = format,
                    title = title,
                    hook = hook,
                    body = body,
                    cta = cta
                )
            )
        }

        fun parseSchedulePlanJson(
            raw: String,
            validItemIds: Set<Long>,
            weekStartDate: String
        ): Result<List<PlannedScheduleSuggestion>> {
            val validDates = KontenKuHelpers.weekRangeDates(weekStartDate).toSet()
            if (validDates.isEmpty()) {
                return Result.failure(IllegalArgumentException("Tanggal awal minggu tidak valid."))
            }

            val elem = parseJsonElement(raw)
                ?: return Result.failure(IllegalArgumentException("Format JSON jadwal AI tidak valid."))

            val items = when (elem) {
                is JsonArray -> elem
                is JsonObject -> {
                    elem.values.firstNotNullOfOrNull { it as? JsonArray }
                        ?: if (elem.containsKey("itemId") || elem.containsKey("id")) listOf(elem) else null
                }
                else -> null
            } ?: return Result.failure(IllegalArgumentException("Respons jadwal AI bukan array JSON."))

            val suggestions = items.mapNotNull { entry ->
                val obj = entry as? JsonObject ?: return@mapNotNull null
                val itemId = obj.longField("itemId", "id") ?: return@mapNotNull null
                if (itemId <= 0L || itemId !in validItemIds) return@mapNotNull null
                val scheduledDate = obj.stringField("scheduledDate", "date")
                if (scheduledDate !in validDates) return@mapNotNull null
                val reason = obj.stringField("reason", "alasan", "note")
                PlannedScheduleSuggestion(
                    itemId = itemId,
                    scheduledDate = scheduledDate,
                    reason = reason
                )
            }.distinctBy { it.itemId }

            if (items.isNotEmpty() && suggestions.isEmpty()) {
                return Result.failure(IllegalStateException("Saran jadwal dari AI tidak valid atau di luar rentang minggu ini."))
            }
            return Result.success(suggestions)
        }

        fun parsePillarsJson(raw: String): Result<List<String>> {
            val elem = parseJsonElement(raw)
                ?: return Result.failure(IllegalArgumentException("Format JSON saran pilar tidak valid."))

            val items = unwrapArray(elem)
                ?: return Result.failure(IllegalArgumentException("Respons saran pilar bukan array JSON."))

            val pillars = items.mapNotNull { entry ->
                when (entry) {
                    is JsonPrimitive -> entry.takeIf { it.isString }?.content?.trim()
                    is JsonObject -> entry.stringField("name", "pillar", "title")
                    else -> null
                }?.takeIf { it.isNotBlank() }
            }.distinctBy { it.lowercase() }

            if (pillars.isEmpty()) {
                return Result.failure(IllegalStateException("Saran pilar dari AI kosong."))
            }
            return Result.success(pillars)
        }

        private fun parseJsonElement(raw: String): JsonElement? {
            if (raw.isBlank()) return null
            val stripped = DirectLlmClient.stripJsonFences(raw)
            runCatching { json.parseToJsonElement(stripped) }.getOrNull()?.let { return it }

            var searchFrom = 0
            while (searchFrom < raw.length) {
                val startIdx = raw.indexOfAny(charArrayOf('[', '{'), startIndex = searchFrom)
                if (startIdx == -1) break
                val slice = extractBalancedJsonSlice(raw, startIdx)
                if (slice != null) {
                    runCatching { json.parseToJsonElement(slice) }.getOrNull()?.let { return it }
                }
                searchFrom = startIdx + 1
            }
            return null
        }

        private fun extractBalancedJsonSlice(raw: String, startIdx: Int): String? {
            val openChar = raw[startIdx]
            val closeChar = if (openChar == '[') ']' else '}'

            var depth = 0
            var inString = false
            var escaped = false
            for (i in startIdx until raw.length) {
                val c = raw[i]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (c == '\\' && inString) {
                    escaped = true
                    continue
                }
                if (c == '"') {
                    inString = !inString
                    continue
                }
                if (inString) continue
                if (c == openChar) depth++
                if (c == closeChar) {
                    depth--
                    if (depth == 0) {
                        return raw.substring(startIdx, i + 1)
                    }
                }
            }
            return null
        }

        private fun unwrapArray(elem: JsonElement): List<JsonElement>? = when (elem) {
            is JsonArray -> elem
            is JsonObject -> {
                val nestedArray = elem.values.firstNotNullOfOrNull { it as? JsonArray }
                nestedArray ?: listOf(elem)
            }
            else -> null
        }

        private fun JsonObject.stringField(vararg keys: String): String {
            for (key in keys) {
                val primitive = this[key] as? JsonPrimitive ?: continue
                if (primitive.isString) {
                    val value = primitive.content.trim()
                    if (value.isNotEmpty()) return value
                }
            }
            return ""
        }

        private fun JsonObject.longField(vararg keys: String): Long? {
            for (key in keys) {
                val primitive = this[key] as? JsonPrimitive ?: continue
                val content = primitive.content.trim()
                content.toLongOrNull()?.let { return it }
                val asDouble = content.toDoubleOrNull()
                if (asDouble != null && asDouble % 1.0 == 0.0) {
                    return asDouble.toLong()
                }
            }
            return null
        }
    }
}
