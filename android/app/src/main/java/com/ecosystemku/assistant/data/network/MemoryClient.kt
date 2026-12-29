package com.ecosystemku.assistant.data.network

import com.ecosystemku.assistant.data.kg.ExtractedTripleDto
import com.ecosystemku.assistant.data.kg.KnowledgeGraphHelpers
import com.ecosystemku.assistant.data.local.ConversationSummaryEntity
import com.ecosystemku.assistant.data.local.UserMemoryEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import java.io.IOException

@Serializable
data class ExistingFactDto(
    val factKey: String,
    val factValue: String
)

@Serializable
data class ExistingKgNodeDto(
    val nodeKey: String,
    val nodeType: String,
    val label: String
)

@Serializable
data class ExtractedFactDto(
    val category: String = "catatan",
    val factKey: String = "",
    val factValue: String = "",
    val confidence: Float = 0.8f,
    val evidence: String = ""
)

@Serializable
data class MemoryExtractResponseDto(
    val facts: List<ExtractedFactDto> = emptyList(),
    val deleteKeys: List<String> = emptyList(),
    val summary: String? = null,
    val triples: List<ExtractedTripleDto> = emptyList()
)

@Serializable
data class MemoryProfileSectionDto(
    val title: String = "",
    val body: String = ""
)

@Serializable
data class MemoryProfileData(
    val sections: List<MemoryProfileSectionDto> = emptyList(),
    val updatedAt: Long = 0L,
    val manuallyEdited: Boolean = false
)

class MemoryClient(
    private val httpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val llmRequestMutex = Mutex()

    private suspend fun completeWithRetryMeta(
        messages: List<ChatTurnDto>,
        temperature: Double,
        maxTokens: Int
    ): Result<CompletionPayload> = llmRequestMutex.withLock {
        val backoffs = listOf(1200L, 2500L)
        var lastResult = DirectLlmClient.completeWithMeta(
            httpClient = httpClient,
            messages = messages,
            temperature = temperature,
            maxTokens = maxTokens
        )
        for (waitMs in backoffs) {
            if (lastResult.isSuccess) break
            val ex = lastResult.exceptionOrNull()
            val errMsg = ex?.message.orEmpty()
            val isTransient = ex is IOException ||
                errMsg.contains("quota", ignoreCase = true) ||
                errMsg.contains("429") ||
                errMsg.contains("Respons AI kosong", ignoreCase = true) ||
                errMsg.contains("AI provider error (5", ignoreCase = true) ||
                errMsg.contains("timeout", ignoreCase = true) ||
                errMsg.contains("timed out", ignoreCase = true) ||
                errMsg.contains("reset", ignoreCase = true) ||
                errMsg.contains("eof", ignoreCase = true)
            if (!isTransient) break
            delay(waitMs)
            lastResult = DirectLlmClient.completeWithMeta(
                httpClient = httpClient,
                messages = messages,
                temperature = temperature,
                maxTokens = maxTokens
            )
        }
        lastResult
    }

    private suspend fun completeWithRetry(
        messages: List<ChatTurnDto>,
        temperature: Double,
        maxTokens: Int
    ): Result<String> = completeWithRetryMeta(
        messages = messages,
        temperature = temperature,
        maxTokens = maxTokens
    ).map { it.content }

    suspend fun extractMemories(
        messages: List<ChatTurnDto>,
        existingFacts: List<ExistingFactDto>,
        existingKgNodes: List<ExistingKgNodeDto> = emptyList(),
        newTurnCount: Int = 0,
        newUserText: String = ""
    ): MemoryExtractResponseDto? {
        val rawLimited = messages
            .filter { it.content.isNotBlank() }
            .takeLast(8)
        val sanitizedTurns = rawLimited
            .map { "${if (it.role == "assistant") "Rem" else "User"}: ${it.content.trim().take(600)}" }

        if (sanitizedTurns.isEmpty()) return MemoryExtractResponseDto()

        val effectiveNewCount = if (newTurnCount > 0) {
            messages.takeLast(newTurnCount).count { it.content.isNotBlank() }.coerceIn(0, sanitizedTurns.size)
        } else {
            0
        }
        val conversationBlock = if (effectiveNewCount in 1 until sanitizedTurns.size) {
            val contextPart = sanitizedTurns.dropLast(effectiveNewCount)
            val newPart = sanitizedTurns.takeLast(effectiveNewCount)
            "Konteks sebelumnya (hanya referensi, JANGAN ekstrak ulang fakta dari bagian ini):\n" +
                contextPart.joinToString("\n") +
                "\n\nGiliran terbaru yang boleh diekstrak:\n" +
                newPart.joinToString("\n")
        } else {
            "Percakapan terbaru:\n${sanitizedTurns.joinToString("\n")}"
        }

        val knownFactsText = if (existingFacts.isNotEmpty()) {
            existingFacts.take(MAX_EXISTING_FACTS_FOR_EXTRACT).joinToString("\n") { "- ${it.factKey}: ${it.factValue}" }
        } else {
            "(belum ada memori tersimpan)"
        }

        val knownKgText = if (existingKgNodes.isNotEmpty()) {
            existingKgNodes.take(35).joinToString("\n") { "- [${it.nodeType}] ${it.label} (${it.nodeKey})" }
        } else {
            "(belum ada simpul Otak Digital)"
        }

        val systemPrompt = """
Kamu adalah modul ekstraksi memori personal & Knowledge Graph untuk asisten virtual bernama Rem.
Tugasmu: baca giliran terbaru dan ekstrak HANYA informasi personal JANGKA PANJANG yang EKSPLISIT dan NYATA diungkapkan oleh User tentang DIRINYA SENDIRI (bukan ucapan fiksi/roleplay/perumpamaan/framing Rem, bukan asumsi atau tebakan).

Kategori facts valid:
- identitas (nama, panggilan, pekerjaan, domisili, umur, perangkat)
- preferensi (kesukaan, ketidaksukaan, makanan/minuman, gaya bicara, musik, hobi)
- kebiasaan (rutinitas harian, jam tidur/bangun, pola kerja)
- tujuan (rencana, target belajar, proyek, cita-cita)
- catatan (prinsip/aturan pribadi atau fakta penting jangka panjang)

Tipe node triples valid:
SELF, NILAI, POLA_PIKIR, KEBIASAAN, TUJUAN, EMOSI_PEMICU, KEPUTUSAN, MINAT, ORANG, KONTEKS
Relasi triples valid:
MENGUTAMAKAN, MEMICU, MENYEBABKAN, MENURUNKAN, MENDUKUNG, MEMOTIVASI, BERTENTANGAN, CONTOH_DARI, CENDERUNG_SAAT, ALASANNYA, MENGHINDARI, TERCERMIN_DI, TERKAIT

Aturan ketat:
1. Jawab HANYA dengan objek JSON valid tanpa teks tambahan atau markdown.
2. Format JSON: {"facts":[{"category":"identitas|preferensi|kebiasaan|tujuan|catatan","factKey":"snake_case_singkat","factValue":"nilai ringkas bahasa Indonesia","confidence":0.85,"evidence":"kutipan pendek asli dari pesan User terbaru"}],"deleteKeys":["fact_key_yang_diminta_dihapus"],"summary":"ringkasan 1 kalimat topik reflektif atau null","triples":[{"fromType":"NILAI|EMOSI_PEMICU|SELF|...","fromLabel":"label singkat","relation":"MENYEBABKAN|BERTENTANGAN|MEMOTIVASI|CONTOH_DARI|MENGUTAMAKAN|ALASANNYA|...","toType":"KEPUTUSAN|KEBIASAAN|POLA_PIKIR|...","toLabel":"label singkat","evidence":"kutipan/konteks singkat dari User","confidence":0.85,"replacesLabel":""}]}
3. LARANGAN KERAS (JANGAN PERNAH EKSTRAK ke facts, summary, maupun triples):
   - Status atau perasaan sesaat hari ini (mis. "hari ini uang aman", "pekerjaan hari ini selesai", "barusan capek").
   - Angka saldo akun, aset bersih, atau nominal transaksi sesaat (mis. "Dana Cash Rp526.500", "pemasukan Rp10.000").
   - Log aksi satuan yang sudah tersimpan di modul aplikasi (transaksi CuciMoney+, bookmark/URL LinkKu, entri Kronik, to-do/centang Daily OS, item satuan IdeKu).
   - Perumpamaan, metafora, analogi, kiasan, atau hiperbola (mis. "rasanya kayak tenggelam", "ibarat kapal tanpa nahkoda", "pengen pindah ke Mars aja", "paling mati kelaparan kalau begini").
   - Cerita fiksi, plot/tokoh anime, film, novel, game, roleplay, atau cerita tentang teman/orang lain (mis. "di anime X karakternya...", "temanku suka begadang").
   - Candaan, sarkasme, pengandaian diri, atau wacana ragu sementara (mis. "andai aku punya 1M...", "misalnya aku jadi CEO...", "kayaknya seru sih kapan-kapan", "cuma bercanda").
   - Pertanyaan umum, hipotetis, atau diskusi studi kasus tentang orang lain/konsep/teknik, kecuali User secara eksplisit menyatakan itu berlaku nyata pada dirinya sendiri.
   - Asumsi atau proyeksi dari balasan Rem (mis. Rem bilang "Wajar kalau Tuan merasa begitu" padahal User tidak menyatakan perasaannya sendiri).
   - Fakta yang hanya muncul di bagian "Konteks sebelumnya" dan tidak diperbarui di "Giliran terbaru yang boleh diekstrak".
4. WAJIB BUKTI: setiap item "facts" wajib menyertakan "evidence" berupa kutipan pendek asli dari kalimat User terbaru yang secara harfiah mendukung fakta itu. Berikan "confidence" >= 0.75 HANYA untuk fakta nyata yang jelas; jika masih meragukan, jangan diekstrak.
5. Isi "summary" dengan null untuk sapaan singkat, obrolan ringan, candaan, cerita fiksi, atau perintah catat/cari/ubah/hapus rutin; isi "summary" HANYA jika ada diskusi reflektif, perencanaan nyata, atau sesi Kenali Aku yang bermakna jangka panjang.
6. Isi "triples" (maks 4 item) HANYA untuk pola pikir, nilai hidup, keputusan jangka panjang beserta alasannya, pemicu emosi berulang, atau kebiasaan nyata — JANGAN membuat triples dari transaksi/kejadian sesaat, metafora, cerita fiksi, atau simulasi hipotetis. Jika tidak ada, isi "triples": [].
7. Prioritaskan koneksi ANTAR-SIMPUL non-SELF bila ada hubungan nyata (mis. EMOSI_PEMICU -> MENYEBABKAN -> KEPUTUSAN, NILAI -> BERTENTANGAN -> KEBIASAAN, NILAI -> MEMOTIVASI -> TUJUAN, KEPUTUSAN -> CONTOH_DARI -> POLA_PIKIR), jangan semuanya ditarik dari SELF.
8. PENCEGAHAN DUPLIKAT: Periksa daftar "Memori saat ini" dan "Simpul Otak Digital saat ini". Jika konsep yang disebut User bermakna sama atau hanya memperbarui fakta/simpul yang sudah ada (walau beda kata/kalimat), WAJIB gunakan "factKey" atau "nodeType"+"label" yang PERSIS SAMA atau jangan ekstrak lagi (jangan membuat key sinonim baru).
9. Jika User menyatakan perubahan/evolusi dari pola lama ke pola baru (mis. dulu begadang, sekarang tidur jam 10; dulu fokus X, sekarang beralih ke Y), isi "replacesLabel" dengan label pola lama agar node lama ditandai historis.
10. Jika User secara eksplisit meminta menonaktifkan/melupakan info tertentu atau menyatakan suatu fakta lama tidak lagi berlaku, masukkan factKey yang cocok dari daftar Memori saat ini ke "deleteKeys". Jika tidak ada, isi "deleteKeys": [].
11. Jika tidak ada info jangka panjang nyata yang layak disimpan dari giliran terbaru ini (termasuk bila hanya diskusi teori, perumpamaan, cerita fiksi, candaan, atau latihan skill), kembalikan {"facts":[],"deleteKeys":[],"summary":null,"triples":[]}.
12. Jangan ulangi fakta yang nilainya bermakna sama dengan memori yang sudah ada.
        """.trimIndent()

        val userPayload = "Memori saat ini:\n$knownFactsText\n\nSimpul Otak Digital saat ini:\n$knownKgText\n\n$conversationBlock"

        val rawContent = completeWithRetry(
            messages = listOf(
                ChatTurnDto("system", systemPrompt),
                ChatTurnDto("user", userPayload)
            ),
            temperature = 0.1,
            maxTokens = 1100
        ).getOrNull() ?: return null

        val effectiveNewUserText = newUserText.ifBlank {
            val slice = if (effectiveNewCount in 1 until rawLimited.size) rawLimited.takeLast(effectiveNewCount) else rawLimited
            slice.filter { it.role != "assistant" }.joinToString(" ") { it.content }
        }
        return parseAndFilterExtraction(rawContent, effectiveNewUserText)
    }

    internal fun parseAndFilterExtraction(
        rawContent: String,
        newUserText: String = ""
    ): MemoryExtractResponseDto? {
        val cleaned = DirectLlmClient.stripJsonObjectFences(rawContent)
        val parsed = runCatching {
            json.decodeFromString<MemoryExtractResponseDto>(cleaned)
        }.getOrNull() ?: return null

        val hasUserRef = newUserText.isNotBlank()
        val normalizedFacts = parsed.facts
            .mapNotNull { f ->
                val normalizedKey = f.factKey
                    .trim()
                    .lowercase()
                    .replace(Regex("[^a-z0-9_]+"), "_")
                    .trim('_')
                    .take(48)
                val value = f.factValue.trim().take(180)
                if (normalizedKey.length < 2 || value.isEmpty()) return@mapNotNull null
                val confidence = f.confidence.coerceIn(0f, 1.0f)
                if (confidence < MIN_AUTO_SAVE_FACT_CONFIDENCE) return@mapNotNull null
                val catLower = f.category.trim().lowercase()
                val category = if (catLower in VALID_CATEGORIES) catLower else "catatan"
                val evidence = sanitizePlainText(f.evidence).take(160)
                if (MemoryNoiseFilter.isNoisyFact(category, normalizedKey, value)) return@mapNotNull null
                if (evidence.isNotBlank() && MemoryNoiseFilter.hasNonFactualFraming(evidence)) return@mapNotNull null
                if (hasUserRef) {
                    if (evidence.isNotBlank()) {
                        if (!isEvidenceGroundedInUserText(evidence, newUserText)) return@mapNotNull null
                    } else if (confidence < HIGH_CONFIDENCE_NO_EVIDENCE_THRESHOLD) {
                        return@mapNotNull null
                    }
                }
                ExtractedFactDto(
                    category = category,
                    factKey = normalizedKey,
                    factValue = value,
                    confidence = confidence,
                    evidence = evidence
                )
            }
            .take(6)

        val normalizedDeleteKeys = parsed.deleteKeys
            .map {
                it.trim()
                    .lowercase()
                    .replace(Regex("[^a-z0-9_]+"), "_")
                    .trim('_')
                    .take(48)
            }
            .filter { it.length >= 2 }
            .distinct()
            .take(8)

        val normalizedTriples = parsed.triples
            .mapNotNull { t ->
                val fromLbl = sanitizePlainText(t.fromLabel).take(64)
                val toLbl = sanitizePlainText(t.toLabel).take(64)
                val ev = sanitizePlainText(t.evidence).take(200)
                val confidence = t.confidence.coerceIn(0f, 1.0f)
                if (fromLbl.length < 2 || toLbl.length < 2) return@mapNotNull null
                if (confidence < MIN_AUTO_SAVE_TRIPLE_CONFIDENCE) return@mapNotNull null
                if (MemoryNoiseFilter.isNoisyTriple(fromLbl, toLbl, ev)) return@mapNotNull null
                ExtractedTripleDto(
                    fromType = KnowledgeGraphHelpers.normalizeNodeType(t.fromType),
                    fromLabel = fromLbl,
                    relation = KnowledgeGraphHelpers.normalizeRelation(t.relation),
                    toType = KnowledgeGraphHelpers.normalizeNodeType(t.toType),
                    toLabel = toLbl,
                    evidence = ev,
                    confidence = confidence,
                    replacesLabel = sanitizePlainText(t.replacesLabel).take(64)
                )
            }
            .take(4)

        val summary = parsed.summary
            ?.trim()
            ?.takeIf { it.length > 4 && !it.equals("null", ignoreCase = true) }
            ?.take(220)
            ?.takeUnless { MemoryNoiseFilter.isNoisySummary(it) }

        return MemoryExtractResponseDto(
            facts = normalizedFacts,
            deleteKeys = normalizedDeleteKeys,
            summary = summary,
            triples = normalizedTriples
        )
    }

    suspend fun synthesizeProfileSummary(
        memories: List<UserMemoryEntity>,
        summaries: List<ConversationSummaryEntity>,
        existingProfile: MemoryProfileData? = null
    ): MemoryProfileData? = synthesizeProfileSummaryResult(memories, summaries, existingProfile).getOrNull()

    suspend fun synthesizeProfileSummaryResult(
        memories: List<UserMemoryEntity>,
        summaries: List<ConversationSummaryEntity>,
        existingProfile: MemoryProfileData? = null
    ): Result<MemoryProfileData> = synthesizeProfileSummaryWith(
        memories = memories,
        summaries = summaries,
        existingProfile = existingProfile,
        completeFn = ::completeWithRetryMeta
    )

    internal suspend fun synthesizeProfileSummaryWith(
        memories: List<UserMemoryEntity>,
        summaries: List<ConversationSummaryEntity>,
        existingProfile: MemoryProfileData? = null,
        completeFn: suspend (messages: List<ChatTurnDto>, temperature: Double, maxTokens: Int) -> Result<CompletionPayload>
    ): Result<MemoryProfileData> {
        if (memories.isEmpty() && summaries.isEmpty()) {
            return Result.success(MemoryProfileData(sections = emptyList(), updatedAt = 0L))
        }

        val selectedMemories = selectMemoriesForProfile(memories, MAX_PROFILE_SOURCE_FACTS)
        val factsText = if (selectedMemories.isNotEmpty()) {
            selectedMemories.joinToString("\n") { "- [${it.category}] ${it.factKey}: ${it.factValue}" }
        } else "(belum ada fakta)"

        val selectedSummaries = summaries
            .sortedWith(compareByDescending<ConversationSummaryEntity> { it.createdAt }.thenByDescending { it.id })
            .take(MAX_PROFILE_SOURCE_SUMMARIES)
        val sumText = if (selectedSummaries.isNotEmpty()) {
            selectedSummaries.joinToString("\n") { "- ${it.summaryText}" }
        } else "(tidak ada)"

        val existingSections = existingProfile?.sections.orEmpty()
            .filter { it.title.isNotBlank() && it.body.isNotBlank() }
        val existingBlock = if (existingSections.isNotEmpty()) {
            "\n\nRingkasan Memori sebelumnya (pertahankan tonggak perjalanan dan perkembangan penting yang masih relevan, padatkan agar tetap ringkas):\n" +
                existingSections.joinToString("\n") { "- [${it.title}] ${it.body.take(MAX_PROFILE_SECTION_BODY_CHARS)}" }
        } else ""

        val systemPrompt = """
Kamu adalah modul penyusun Ringkasan Memori personal untuk asisten virtual bernama Rem.
Tugasmu: rangkum dan perbarui profil naratif pengguna secara rapi, hangat, dan irit token agar Rem tetap mengingat jati diri sekaligus perjalanan panjang pengguna dari waktu ke waktu.

Aturan ketat:
1. Jawab HANYA dengan objek JSON valid tanpa teks tambahan atau markdown:
   {"sections":[{"title":"Judul Bagian","body":"Paragraf naratif bahasa Indonesia"}]}
2. Gunakan sudut pandang orang kedua ("Kamu...", "Fokusmu...", "Saat ini kamu...").
3. Buat 1 sampai 5 bagian yang paling relevan dengan data nyata (misalnya "Gambaran Umum", "Karier & Tujuan", "Kebiasaan & Preferensi", "Jejak Perjalanan", "Catatan Penting"). Jangan mengarang bagian kalau datanya tidak ada.
4. Jika ada "Ringkasan Memori sebelumnya", lakukan pembaruan INKREMENTAL: pertahankan poin penting dan tonggak perjalanan/perjuangan lama yang masih bermakna (kecuali jelas dibatalkan atau digantikan oleh fakta baru), lalu padatkan agar total ringkasan tetap ringkas meski riwayat sudah lama.
5. Setiap body berupa 1 paragraf padat dan natural (2-5 kalimat), teks biasa tanpa markdown (**tebal**, *miring*, bullet) dan tanpa tanda em dash (—).
6. Jangan pernah mengarang fakta di luar data yang diberikan.
        """.trimIndent()

        val userPayload = "Fakta personal pengguna:\n$factsText\n\nRangkuman sesi percakapan:\n$sumText$existingBlock"

        val requestMessages = listOf(
            ChatTurnDto("system", systemPrompt),
            ChatTurnDto("user", userPayload)
        )
        val llmRes = completeFn(
            requestMessages,
            0.25,
            2800
        )
        val firstPayload = llmRes.getOrElse { err ->
            val msg = err.message.orEmpty()
            val friendly = when {
                msg.contains("quota", ignoreCase = true) ->
                    "Kuota atau rate limit API tercapai (429). Coba lagi sebentar."
                else -> msg.ifBlank { "Gagal menghubungi LLM" }
            }
            return Result.failure(IllegalStateException(friendly))
        }

        val firstSections = if (!firstPayload.isTruncated) {
            parseProfileSections(firstPayload.content)
        } else {
            null
        }
        val rawSections = firstSections ?: run {
            val retryPayload = completeFn(
                requestMessages,
                0.15,
                4096
            ).getOrNull()
            if (retryPayload?.isTruncated == true || (firstPayload.isTruncated && retryPayload == null)) {
                return Result.failure(
                    IllegalStateException("Respons AI terpotong batas token. Ringkasan lama tetap dipertahankan.")
                )
            }
            retryPayload?.let { parseProfileSections(it.content) }
        } ?: return Result.failure(IllegalStateException("Respons AI bukan format JSON ringkasan yang valid"))

        val sections = rawSections
            .mapNotNull { s ->
                val title = sanitizePlainText(s.title).take(MAX_PROFILE_SECTION_TITLE_CHARS)
                val body = sanitizePlainText(s.body).take(MAX_PROFILE_SECTION_BODY_CHARS)
                if (title.isBlank() || body.isBlank()) null
                else MemoryProfileSectionDto(title = title, body = body)
            }
            .take(5)

        if (sections.isEmpty()) {
            return Result.failure(IllegalStateException("AI tidak menghasilkan bagian ringkasan yang berisi"))
        }

        return Result.success(
            MemoryProfileData(
                sections = sections,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    internal fun parseProfileSections(rawContent: String): List<MemoryProfileSectionDto>? {
        val clean = DirectLlmClient.unwrapThinkAndCodeFence(rawContent)
        if (clean.isBlank()) return null

        val objectJson = DirectLlmClient.stripJsonObjectFences(clean)
        runCatching {
            json.decodeFromString<MemoryProfileData>(objectJson)
        }.getOrNull()?.let { obj ->
            if (obj.sections.isNotEmpty() && obj.sections.all { it.title.isNotBlank() && it.body.isNotBlank() }) {
                return obj.sections
            }
        }

        val genericJson = DirectLlmClient.stripJsonFences(clean)
        runCatching {
            json.decodeFromString<List<MemoryProfileSectionDto>>(genericJson)
        }.getOrNull()?.let { list ->
            if (list.isNotEmpty() && list.all { it.title.isNotBlank() && it.body.isNotBlank() }) {
                return list
            }
        }

        DirectLlmClient.extractFirstValidJsonElement(clean, json)?.let { el ->
            extractSectionsFromJsonElement(el, depth = 0, allowSingleObject = false)?.let { return it }
        }

        recoverTruncatedJsonSections(clean)?.let { return it }

        return parseMarkdownHeadingSections(clean)
    }

    private fun extractSectionsFromJsonElement(
        element: JsonElement,
        depth: Int,
        allowSingleObject: Boolean = true
    ): List<MemoryProfileSectionDto>? {
        if (depth > 2) return null
        return when (element) {
            is JsonArray -> element.mapNotNull { parseSingleSectionElement(it) }.takeIf { it.isNotEmpty() }
            is JsonObject -> {
                val arrayKeys = listOf("sections", "ringkasan", "bagian", "items", "profile")
                for (key in arrayKeys) {
                    val found = element.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
                    if (found is JsonArray) {
                        val list = found.mapNotNull { parseSingleSectionElement(it) }
                        if (list.isNotEmpty()) return list
                    }
                }
                val wrapperKeys = listOf("data", "profile", "result")
                for (key in wrapperKeys) {
                    val nested = element.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
                    if (nested is JsonObject) {
                        extractSectionsFromJsonElement(nested, depth + 1, allowSingleObject)?.let { return it }
                    }
                }
                if (allowSingleObject) parseSingleSectionElement(element)?.let { listOf(it) } else null
            }
            else -> null
        }
    }

    private fun parseSingleSectionElement(element: JsonElement): MemoryProfileSectionDto? {
        val obj = element as? JsonObject ?: return null
        fun pickText(vararg keys: String): String {
            for (k in keys) {
                val value = obj.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value
                val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
                if (text.isNotEmpty()) return text
            }
            return ""
        }
        val title = pickText("title", "judul", "heading", "name", "bagian", "topic")
        val body = pickText("body", "content", "isi", "text", "summary", "ringkasan", "description")
        if (title.isBlank() || body.isBlank()) return null
        return MemoryProfileSectionDto(title = title, body = body)
    }

    private fun recoverTruncatedJsonSections(text: String): List<MemoryProfileSectionDto>? {
        val recovered = mutableListOf<MemoryProfileSectionDto>()
        var idx = 0
        while (idx < text.length) {
            val start = text.indexOf('{', startIndex = idx)
            if (start == -1) break
            val slice = DirectLlmClient.extractBalancedJsonSlice(text, start)
            if (slice == null) {
                idx = start + 1
                continue
            }
            val parsedObj = runCatching { json.parseToJsonElement(slice) }.getOrNull()
            val sec = parsedObj?.let(::parseSingleSectionElement)
            if (sec != null) {
                recovered.add(sec)
                idx = start + slice.length
            } else {
                idx = start + 1
            }
        }
        return recovered.takeIf { it.isNotEmpty() }
    }

    private fun parseMarkdownHeadingSections(text: String): List<MemoryProfileSectionDto>? {
        val headingRegex = Regex("""^#{1,3}\s+(.+)$""")
        val sections = mutableListOf<MemoryProfileSectionDto>()
        var currentTitle = ""
        val bodyBuf = StringBuilder()

        fun flush() {
            val t = sanitizePlainText(currentTitle)
            val b = sanitizePlainText(bodyBuf.toString())
            if (t.isNotBlank() && b.length >= 20) {
                sections.add(MemoryProfileSectionDto(title = t, body = b))
            }
            bodyBuf.setLength(0)
        }

        text.lines().forEach { line ->
            val trimmed = line.trim()
            val m = headingRegex.matchEntire(trimmed)
            if (m != null) {
                flush()
                currentTitle = m.groupValues[1].trim()
            } else if (currentTitle.isNotBlank() && trimmed.isNotEmpty()) {
                if (bodyBuf.isNotEmpty()) bodyBuf.append(' ')
                bodyBuf.append(trimmed)
            }
        }
        flush()
        return sections.takeIf { it.isNotEmpty() }
    }

    suspend fun compactSessionMessages(
        previousSummary: String?,
        messages: List<ChatTurnDto>
    ): String? {
        val turns = messages
            .filter { it.content.isNotBlank() }
            .take(24)
            .map { "${if (it.role == "assistant") "Rem" else "Tuan"}: ${it.content.trim().take(500)}" }

        if (turns.isEmpty()) return previousSummary?.let(::sanitizePlainText)

        val prevBlock = previousSummary
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { "Ringkasan konteks sebelumnya:\n$it\n\n" }
            .orEmpty()

        val systemPrompt = """
Kamu adalah modul peringkas konteks obrolan (rolling context compaction) untuk asisten virtual bernama Rem.
Tugasmu: gabungkan ringkasan sebelumnya (jika ada) dengan potongan percakapan lama berikut menjadi satu ringkasan padat agar konteks obrolan panjang tetap nyambung.

Aturan ketat:
1. Jawab HANYA teks ringkasan biasa bahasa Indonesia (tanpa JSON, tanpa markdown **tebal**/*miring*/bullet, tanpa tanda em dash —).
2. Pertahankan topik utama, keputusan penting, angka/nama spesifik, pertanyaan terbuka, janji/rencana yang disebut, serta kesepakatan atau aturan sementara di sesi ini (mis. panggilan sementara, roleplay, atau batas waktu).
3. Panjang 3 sampai 6 kalimat ringkas (maksimal 650 karakter).
4. Jangan mengarang fakta di luar isi percakapan.
        """.trimIndent()

        val userPayload = "${prevBlock}Potongan percakapan yang perlu dipadatkan:\n${turns.joinToString("\n")}"

        val rawContent = completeWithRetry(
            messages = listOf(
                ChatTurnDto("system", systemPrompt),
                ChatTurnDto("user", userPayload)
            ),
            temperature = 0.2,
            maxTokens = 550
        ).getOrNull() ?: return null

        val cleaned = sanitizePlainText(rawContent).take(700)
        return cleaned.takeIf { it.length >= 8 }
    }

    private fun sanitizePlainText(text: String): String {
        return text
            .replace("**", "")
            .replace("__", "")
            .replace(Regex("""\*([^*\r\n]+)\*"""), "$1")
            .replace(Regex("""`([^`\r\n]+)`"""), "$1")
            .replace(Regex("""(^|\n)\s*\u2014\s*"""), "$1")
            .replace(Regex("""([.!?,:;(\[])\s*\u2014\s*"""), "$1 ")
            .replace(Regex("""\s*\u2014\s*"""), ", ")
            .trim()
    }

    companion object {
        const val MAX_PROFILE_SECTION_TITLE_CHARS = 60
        const val MAX_PROFILE_SECTION_BODY_CHARS = 1200
        const val MAX_PROFILE_SOURCE_FACTS = 60
        const val MAX_PROFILE_SOURCE_SUMMARIES = 10
        const val MAX_EXISTING_FACTS_FOR_EXTRACT = 60
        const val PROFILE_AUTO_REFRESH_COOLDOWN_MS = 45_000L
        const val MIN_AUTO_SAVE_FACT_CONFIDENCE = 0.72f
        const val MIN_AUTO_SAVE_TRIPLE_CONFIDENCE = 0.72f
        const val HIGH_CONFIDENCE_NO_EVIDENCE_THRESHOLD = 0.85f
        private val VALID_CATEGORIES = setOf("identitas", "preferensi", "kebiasaan", "tujuan", "catatan")
        private val URL_STRIP_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
        private val TRIVIAL_EXTRACTION_TURN_REGEX = Regex(
            """^(?:(?:hai|halo|hello|hi|p|permisi|pagi|siang|sore|malam|selamat\s+(?:pagi|siang|sore|malam|tidur)|good\s+(?:morning|afternoon|evening|night)|oyasumi|ok|oke|okay|sip|siap|baik|ya|iya|yup|enggak|engga|gak|ga|nggak|tidak|makasih|terima\s?kasih|thanks|thank\s?you|thx|sama-?sama|lanjut|gas|cukup|haha+|wkwk+|hehe+|heh|hmm+|oh+|ohh+|ooh+|yaudah|capek|lelah|ngantuk|rem|nih|deh|sih|dong|banget|aja)(?:[\s!.,?~]+|$)){1,3}$"""
        )
        private val IDENTITY_CUE_REGEX = Regex("""\b(nama|namaku|panggil|umur|usia|tinggal|kerja|kuliah|profesi|hobi)\b""")

        internal fun shouldSkipExtraction(
            newUserTexts: List<String>,
            isKenaliSession: Boolean = false
        ): Boolean {
            if (isKenaliSession) return false
            val cleanedMessages = newUserTexts
                .map { it.replace(URL_STRIP_REGEX, " ").trim().lowercase() }
                .filter { it.isNotEmpty() }
            if (cleanedMessages.isEmpty()) return true
            return cleanedMessages.all { msg ->
                if (TRIVIAL_EXTRACTION_TURN_REGEX.containsMatchIn(msg)) return@all true
                if (IDENTITY_CUE_REGEX.containsMatchIn(msg)) return@all false
                val wordTokens = normalizeComparableText(msg)
                    .split(' ')
                    .filter { it.length >= 2 }
                wordTokens.size < 2 && msg.length < 8
            }
        }

        internal fun isEvidenceGroundedInUserText(
            evidence: String,
            newUserText: String
        ): Boolean {
            val evNorm = normalizeComparableText(evidence)
            val userNorm = normalizeComparableText(newUserText)
            if (evNorm.length < 2 || userNorm.isEmpty()) return false
            if (userNorm.contains(evNorm)) return true
            val evTokens = tokenizeForSimilarity(evNorm)
            val userTokens = tokenizeForSimilarity(userNorm)
            if (evTokens.isEmpty() || userTokens.isEmpty()) return false
            val overlap = evTokens.count { it in userTokens }
            return if (evTokens.size == 1) overlap >= 1 else overlap >= 2 || (overlap.toDouble() / evTokens.size) >= 0.5
        }

        private val DEDUPE_STOPWORDS = setOf(
            "yang", "dan", "di", "ke", "dari", "untuk", "pada", "dengan", "jika", "kalau",
            "karena", "bila", "saat", "ketika", "akan", "sudah", "telah", "sedang", "masih",
            "sangat", "lebih", "adalah", "itu", "ini", "juga", "atau", "agar", "supaya",
            "bisa", "dapat", "user", "tuan", "saya", "aku", "kamu", "merasa", "secara",
            "terus", "menerus", "gaya", "seperti", "oleh", "dalam", "ada", "jadi", "terasa",
            "dipakai", "memakai", "pakai", "nya", "hal", "orang", "memang", "terlalu", "sering"
        )
        private val NEGATION_TOKENS = setOf(
            "tidak", "tak", "gk", "ga", "nggak", "gak", "enggak", "bukan",
            "benci", "anti", "risih", "enggan", "tanpa", "jangan"
        )
        private val DI_PREFIX_EXCLUSIONS = setOf(
            "diskusi", "disiplin", "digital", "diagram", "dimensi", "dinamis", "direktur", "distribusi"
        )
        private val DIGIT_GROUP_REGEX = Regex("""\d+""")

        internal fun shouldSkipAutoProfileRefresh(
            current: MemoryProfileData,
            nowMs: Long,
            cooldownMs: Long = PROFILE_AUTO_REFRESH_COOLDOWN_MS
        ): Boolean {
            if (current.manuallyEdited) return true
            return current.sections.isNotEmpty() && (nowMs - current.updatedAt) < cooldownMs
        }

        internal fun shouldAcceptAutoProfileUpdate(
            current: MemoryProfileData,
            synthesized: MemoryProfileData,
            force: Boolean
        ): Boolean {
            if (synthesized.sections.isEmpty()) return false
            if (force) return true
            if (current.manuallyEdited) return false
            if (current.sections.size >= 3 && synthesized.sections.size < 2) return false
            val currentBodyChars = current.sections.sumOf { it.body.length }
            val nextBodyChars = synthesized.sections.sumOf { it.body.length }
            if (currentBodyChars >= 300 && nextBodyChars < (currentBodyChars * 4) / 10) {
                return false
            }
            return true
        }

        internal fun selectMemoriesForProfile(
            memories: List<UserMemoryEntity>,
            limit: Int = MAX_PROFILE_SOURCE_FACTS
        ): List<UserMemoryEntity> = memories
            .sortedWith(
                compareByDescending<UserMemoryEntity> { it.updatedAt }
                    .thenByDescending { it.confidence }
                    .thenByDescending { it.id }
            )
            .take(limit.coerceAtLeast(0))

        internal fun selectExistingFactsForExtraction(
            activeMemories: List<UserMemoryEntity>,
            queryText: String,
            limit: Int = MAX_EXISTING_FACTS_FOR_EXTRACT
        ): List<UserMemoryEntity> {
            val maxItems = limit.coerceAtLeast(0)
            if (activeMemories.isEmpty() || maxItems == 0) return emptyList()

            val queryTokens = tokenizeForSimilarity(queryText)
            val chosen = LinkedHashMap<String, UserMemoryEntity>(maxItems)

            if (queryTokens.isNotEmpty()) {
                val relevantBudget = (maxItems / 3).coerceAtLeast(1)
                activeMemories
                    .mapNotNull { mem ->
                        val memTokens = tokenizeForSimilarity("${mem.factKey} ${mem.factValue}")
                        val overlap = memTokens.count { it in queryTokens }
                        if (overlap > 0) mem to overlap else null
                    }
                    .sortedWith(
                        compareByDescending<Pair<UserMemoryEntity, Int>> { it.second }
                            .thenByDescending { it.first.updatedAt }
                            .thenByDescending { it.first.id }
                    )
                    .take(relevantBudget)
                    .forEach { (mem, _) -> chosen.putIfAbsent(mem.factKey, mem) }
            }

            val recentBudget = ((maxItems * 5) / 12).coerceAtLeast(1)
            activeMemories
                .sortedWith(compareByDescending<UserMemoryEntity> { it.updatedAt }.thenByDescending { it.id })
                .take(recentBudget)
                .forEach { mem ->
                    if (chosen.size < maxItems) chosen.putIfAbsent(mem.factKey, mem)
                }

            if (chosen.size < maxItems) {
                activeMemories
                    .sortedWith(
                        compareByDescending<UserMemoryEntity> { it.confidence }
                            .thenByDescending { it.updatedAt }
                            .thenByDescending { it.id }
                    )
                    .forEach { mem ->
                        if (chosen.size < maxItems) chosen.putIfAbsent(mem.factKey, mem)
                    }
            }

            return chosen.values.toList()
        }

        internal fun findNearDuplicateFact(
            candidate: ExtractedFactDto,
            existingActive: List<UserMemoryEntity>
        ): UserMemoryEntity? {
            if (existingActive.any { it.factKey.equals(candidate.factKey, ignoreCase = true) }) {
                return null
            }
            val candCat = candidate.category.trim().lowercase()
            val candNorm = normalizeComparableText(candidate.factValue)
            if (candNorm.isEmpty()) return null
            val candTokens = tokenizeForSimilarity(candidate.factValue)
            val candNegative = candTokens.any { it in NEGATION_TOKENS }
            val candDigits = DIGIT_GROUP_REGEX.findAll(candNorm).map { it.value }.toSet()

            return existingActive.firstOrNull { ex ->
                if (!ex.category.trim().equals(candCat, ignoreCase = true)) return@firstOrNull false
                val exNorm = normalizeComparableText(ex.factValue)
                if (exNorm.isEmpty()) return@firstOrNull false
                if (candNorm == exNorm) return@firstOrNull true
                if (candCat == "identitas") return@firstOrNull false

                val exTokens = tokenizeForSimilarity(ex.factValue)
                val exNegative = exTokens.any { it in NEGATION_TOKENS }
                if (candNegative != exNegative) return@firstOrNull false

                val exDigits = DIGIT_GROUP_REGEX.findAll(exNorm).map { it.value }.toSet()
                if (candDigits != exDigits) return@firstOrNull false

                if (candTokens.isEmpty() || exTokens.isEmpty()) return@firstOrNull false
                val overlap = candTokens.count { it in exTokens }
                val union = candTokens.size + exTokens.size - overlap
                val minSize = minOf(candTokens.size, exTokens.size)
                val jaccard = if (union > 0) overlap.toDouble() / union else 0.0
                val containment = if (minSize > 0) overlap.toDouble() / minSize else 0.0
                overlap >= 3 && (jaccard >= 0.55 || containment >= 0.80)
            }
        }

        private fun normalizeComparableText(text: String): String =
            text.lowercase()
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim()

        private fun tokenizeForSimilarity(text: String): Set<String> =
            normalizeComparableText(text)
                .split(' ')
                .filter { it.length >= 2 && it !in DEDUPE_STOPWORDS }
                .map { tok ->
                    if (tok.length >= 7 && tok.startsWith("di") && tok !in DI_PREFIX_EXCLUSIONS) {
                        tok.removePrefix("di")
                    } else {
                        tok
                    }
                }
                .filter { it.length >= 2 && it !in DEDUPE_STOPWORDS }
                .toSet()
    }
}

internal object MemoryNoiseFilter {
    private val URL_OR_LINKKU_KEY_REGEX = Regex("""^(?:link|bookmark|tautan|url)_""")
    private val URL_OR_LINKKU_VAL_REGEX = Regex("""https?://|\bdi\s+linkku\b|\bmenyimpan\s+(?:link|tautan|bookmark)\b""")
    private val TRANSIENT_KEY_PREFIX_REGEX = Regex("""^(?:pemasukan|pengeluaran|transaksi|saldo|aset|dana_cash|dompet|pengingat|todo|tugas)_""")
    private val TRANSIENT_KEY_SUFFIX_REGEX = Regex("""_(?:hari_ini|today|tadi|barusan|saat_ini|malam_ini|pagi_ini|siang_ini|sore_ini)$""")
    private val RP_AMOUNT_REGEX = Regex("""\brp\.?\s*\d[\d.,]*""")
    private val FINANCE_TRANSIENT_WORDS_REGEX = Regex(
        """\b(?:pemasukan|pengeluaran|transaksi|kategori|ke\s+akun|dari\s+akun|saldo|aset\s+bersih|dana\s+cash|hari\s+ini|barusan|tadi|membeli|beli|bayar|dapat)\b"""
    )
    private val TODAY_EPHEMERAL_WORDS_REGEX = Regex(
        """\b(?:aman|selesai|belum|merasa|uang|uangnya|pekerjaan|tugas|capek|lelah|bete|senang|sedih|lancar)\b"""
    )
    private val MODULE_ACTION_LOG_REGEX = Regex(
        """\b(?:di\s+cucimoney|di\s+linkku|di\s+kronik|di\s+daily\s*os|di\s+ideku|mencatat\s+pemasukan|mencatat\s+pengeluaran|mendapat\s+pemasukan|menyimpan\s+link|menyimpan\s+catatan|menambahkan\s+to-?do|mencentang\s+habit)\b"""
    )
    private val REFLECTIVE_SUMMARY_KEEP_REGEX = Regex(
        """\b(?:kenali\s+aku|pola\s+pikir|prinsip|nilai|alasan|strategi|evaluasi|trade-off|tujuan\s+jangka\s+panjang|refleksi|kebiasaan)\b"""
    )
    private val ROUTINE_SUMMARY_REGEX = Regex(
        """\b(?:menambahkan\s+pemasukan|mencatat\s+pemasukan|mendapat\s+pemasukan|menambahkan\s+pengeluaran|mencatat\s+pengeluaran|menghapus\s+pengeluaran|membatalkan\s+pengeluaran|menyimpan\s+link|menyimpan\s+bookmark|menyapa\s+(?:pagi|siang|sore|malam)|pekerjaan\s+hari\s+ini\s+sudah\s+selesai|mengonfirmasi\s+pekerjaan\s+hari\s+ini|kondisi\s+keuangannya\s+hari\s+ini)\b"""
    )
    private val NON_FACTUAL_FRAMING_REGEX = Regex(
        """\b(?:ibarat|ibaratnya|umpama|perumpamaan|metafora|analogi|pengandaian|seandainya|andai\s+saja|andaikan|misalnya\s+(?:aku|saya|gue|kita|ada)|kalau\s+misal|misal(?:nya)?\s+jadi|anggap\s+saja|bayangkan\s+kalau|di\s+(?:anime|film|drama|novel|komik|game|cerita)|karakter\s+(?:di|anime|film|novel|game)|tokoh\s+(?:di|anime|film|novel|game)|cerita\s+(?:fiksi|teman|orang)|kata\s+(?:temanku|teman)|roleplay|cuma\s+cerita|cuma\s+bercanda|bercanda|candaan|guyonan|sarkas|sarkasme|hiperbola|seolah(?:-olah)?)\b"""
    )

    fun hasNonFactualFraming(text: String): Boolean {
        val lower = text.trim().lowercase()
        if (lower.isEmpty()) return false
        return NON_FACTUAL_FRAMING_REGEX.containsMatchIn(lower)
    }

    fun isNoisyFact(category: String, factKey: String, factValue: String): Boolean {
        val cat = category.trim().lowercase()
        val key = factKey.trim().lowercase()
        val valLower = factValue.trim().lowercase()
        if (valLower.isEmpty()) return true

        if (URL_OR_LINKKU_KEY_REGEX.containsMatchIn(key) || URL_OR_LINKKU_VAL_REGEX.containsMatchIn(valLower)) {
            return true
        }
        if (TRANSIENT_KEY_PREFIX_REGEX.containsMatchIn(key) || TRANSIENT_KEY_SUFFIX_REGEX.containsMatchIn(key)) {
            return true
        }
        if (RP_AMOUNT_REGEX.containsMatchIn(valLower) && FINANCE_TRANSIENT_WORDS_REGEX.containsMatchIn(valLower)) {
            return true
        }
        if (MODULE_ACTION_LOG_REGEX.containsMatchIn(valLower)) {
            return true
        }
        if (hasNonFactualFraming(valLower)) {
            return true
        }
        if (cat == "catatan" &&
            Regex("""\bhari\s+ini\b""").containsMatchIn(valLower) &&
            TODAY_EPHEMERAL_WORDS_REGEX.containsMatchIn(valLower)
        ) {
            return true
        }
        return false
    }

    fun isNoisySummary(summaryText: String): Boolean {
        val lower = summaryText.trim().lowercase()
        if (lower.length <= 8) return true
        if (REFLECTIVE_SUMMARY_KEEP_REGEX.containsMatchIn(lower)) return false
        return ROUTINE_SUMMARY_REGEX.containsMatchIn(lower)
    }

    fun isNoisyTriple(fromLabel: String, toLabel: String, evidence: String): Boolean {
        val combined = "$fromLabel $toLabel $evidence".lowercase()
        if (combined.contains("http://") || combined.contains("https://")) return true
        if (hasNonFactualFraming(combined)) return true
        if (RP_AMOUNT_REGEX.containsMatchIn(combined) &&
            Regex("""\b(?:pemasukan|pengeluaran|transaksi|saldo|dana\s+cash|aset\s+bersih|hari\s+ini)\b""").containsMatchIn(combined)
        ) {
            return true
        }
        return false
    }
}

