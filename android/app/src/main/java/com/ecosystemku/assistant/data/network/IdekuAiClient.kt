package com.ecosystemku.assistant.data.network

import okhttp3.OkHttpClient

sealed interface IdekuAiResult {
    data class Success(val text: String) : IdekuAiResult
    data class Failure(val message: String) : IdekuAiResult
}

class IdekuAiClient(
    private val httpClient: OkHttpClient
) {
    suspend fun generate(
        title: String,
        notes: String,
        category: String,
        priority: String,
        mode: String
    ): IdekuAiResult {
        val cleanTitle = title.trim().take(200)
        if (cleanTitle.isEmpty()) {
            return IdekuAiResult.Failure("Judul ide kosong")
        }

        val cleanNotes = notes.trim().take(1500)
        val cleanCategory = category.ifBlank { "Personal" }
        val cleanPriority = priority.ifBlank { "Nanti" }
        val isBreakdown = mode == "breakdown"

        val priorityCtx = when (cleanPriority) {
            "Penting" -> "tinggi — eksekusi dalam 1–2 minggu"
            "Nanti" -> "sedang — bisa dimulai bulan ini"
            "Kapan-kapan" -> "rendah — tanpa deadline ketat"
            else -> "fleksibel"
        }

        val systemPrompt = if (isBreakdown) {
            "Kamu adalah asisten yang membantu merapikan dan menyusun ide menjadi prompt breakdown yang siap dipakai di AI lain (ChatGPT, Gemini, dll). Tugasmu bukan mengeksekusi breakdown, tapi menghasilkan prompt yang terstruktur, jelas, dan kaya konteks — supaya AI yang menerima prompt ini bisa langsung menghasilkan rencana eksekusi yang konkret dan actionable. Gunakan bahasa Indonesia yang santai."
        } else {
            "Kamu adalah asisten kreatif dan strategis yang membantu memperkaya ide singkat menjadi catatan yang tajam, konkret, dan siap dieksekusi dalam bahasa Indonesia yang ringkas dan natural."
        }

        val userPrompt = if (isBreakdown) {
            val notesLine = if (cleanNotes.isNotEmpty()) "\nCatatan: $cleanNotes" else ""
            """
Rapikan ide berikut menjadi prompt breakdown yang siap di-paste ke AI lain:

Judul: $cleanTitle
Kategori: $cleanCategory
Prioritas: $cleanPriority ($priorityCtx)$notesLine

Hasilkan prompt yang:
1. Punya konteks ide yang jelas dan lengkap
2. Meminta rencana eksekusi 5–8 langkah konkret dengan estimasi waktu
3. Menyebutkan kategori "$cleanCategory" supaya AI bisa menyesuaikan saran tools/platform yang relevan
4. Mencerminkan urgensi berdasarkan prioritas "$cleanPriority"
5. Meminta langkah pertama yang bisa dilakukan hari ini atau minggu ini

Keluarkan hanya teks prompt-nya saja, tanpa pembuka atau penutup tambahan.
            """.trimIndent()
        } else {
            val notesLine = if (cleanNotes.isNotEmpty()) "\nCatatan awal: $cleanNotes" else ""
            """
Perkaya ide berikut menjadi catatan ringkas namun kaya wawasan:

Judul: $cleanTitle
Kategori: $cleanCategory
Prioritas: $cleanPriority$notesLine

Berikan:
- Inti konsep & nilai utamanya (2 kalimat)
- 3 langkah awal paling konkret untuk memulai
- Potensi tantangan atau tools/referensi yang relevan

Tulis rapi, padat, langsung ke poin dalam bahasa Indonesia.
            """.trimIndent()
        }

        val result = DirectLlmClient.complete(
            httpClient = httpClient,
            messages = listOf(
                ChatTurnDto("system", systemPrompt),
                ChatTurnDto("user", userPrompt)
            ),
            temperature = 0.65,
            maxTokens = 700
        )

        return result.fold(
            onSuccess = { text ->
                val cleaned = cleanResponseText(text)
                if (cleaned.isNotBlank()) {
                    IdekuAiResult.Success(cleaned)
                } else {
                    IdekuAiResult.Failure("Respons AI kosong.")
                }
            },
            onFailure = { err -> IdekuAiResult.Failure(mapFailureMessage(err)) }
        )
    }

    companion object {
        private val THINK_BLOCK_REGEX = Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE)
        private val ORPHAN_THINK_END_REGEX = Regex("""^[\s\S]*?</think>""", RegexOption.IGNORE_CASE)
        private val OPEN_FENCE_REGEX = Regex("""^ {0,3}(`{3,})([^`\r\n]*)$""")
        private val CLOSE_FENCE_REGEX = Regex("""^ {0,3}(`{3,})[ \t]*$""")

        internal fun mapFailureMessage(err: Throwable): String =
            when (err.message) {
                "quota" -> "Kuota AI habis, coba beberapa saat lagi."
                else -> err.message ?: "Gagal menghubungi AI. Periksa koneksi internet."
            }

        internal fun cleanResponseText(raw: String): String {
            val noThink = raw
                .replace(THINK_BLOCK_REGEX, "")
                .replace(ORPHAN_THINK_END_REGEX, "")
                .trim()
            if (noThink.isEmpty()) return ""

            val lines = noThink.lines()
            if (lines.size < 2) return noThink

            val openingFence = OPEN_FENCE_REGEX.matchEntire(lines[0]) ?: return noThink
            val fenceStack = mutableListOf(openingFence.groupValues[1].length)

            for (i in 1..lines.lastIndex) {
                val line = lines[i]
                val closeMatch = CLOSE_FENCE_REGEX.matchEntire(line)
                if (closeMatch != null) {
                    if (closeMatch.groupValues[1].length >= fenceStack.last()) {
                        fenceStack.removeAt(fenceStack.lastIndex)
                        if (fenceStack.isEmpty()) {
                            return if (i == lines.lastIndex) {
                                lines.subList(1, lines.lastIndex).joinToString("\n").trim()
                            } else {
                                noThink
                            }
                        }
                    }
                    continue
                }

                val openMatch = OPEN_FENCE_REGEX.matchEntire(line)
                if (openMatch != null && openMatch.groupValues[2].isNotBlank()) {
                    fenceStack.add(openMatch.groupValues[1].length)
                }
            }

            return if (fenceStack.size == 1) {
                lines.subList(1, lines.size).joinToString("\n").trim()
            } else {
                noThink
            }
        }
    }
}
