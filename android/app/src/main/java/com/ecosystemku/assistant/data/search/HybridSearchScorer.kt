package com.ecosystemku.assistant.data.search

import java.util.Locale
import kotlin.math.ln

/**
 * Penilai relevansi hibrida lokal (BM25-inspired + pencocokan frasa + ekspansi sinonim + recency decay)
 * tanpa memerlukan pemanggilan API LLM atau embedding.
 */
object HybridSearchScorer {

    fun scoreDocument(
        rawQuery: String,
        title: String,
        body: String,
        timestampMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        avgBodyLenTokens: Float = 60f
    ): Float {
        val queryTokens = IndonesianQueryExpander.extractQueryTokens(rawQuery)
        val expandedTokens = IndonesianQueryExpander.expandTokens(rawQuery)
        if (queryTokens.isEmpty() && expandedTokens.isEmpty()) {
            return recencyBoost(timestampMs, nowMs)
        }

        val titleLower = title.lowercase(Locale.ROOT)
        val bodyLower = body.lowercase(Locale.ROOT)
        val titleTokens = tokenizeForScoring(titleLower)
        val bodyTokens = tokenizeForScoring(bodyLower)

        val titleCanon = titleTokens.map { IndonesianQueryExpander.canonicalizeToken(it) }.toSet()
        val bodyCanon = bodyTokens.map { IndonesianQueryExpander.canonicalizeToken(it) }.toSet()
        val docNorm = (bodyTokens.size.coerceAtLeast(1) / avgBodyLenTokens.coerceAtLeast(10f))

        val k1 = 1.2f
        val b = 0.75f
        var bm25 = 0f

        for (term in expandedTokens) {
            val tfTitle = titleTokens.count { it == term || it.contains(term) }.toFloat()
            val tfBody = bodyTokens.count { it == term || it.contains(term) }.toFloat()
            val weightedTf = (tfTitle * 2.2f) + tfBody
            if (weightedTf > 0f) {
                val idfApprox = if (term in queryTokens) 1.35f else 0.95f
                val denom = weightedTf + k1 * (1f - b + b * docNorm)
                bm25 += idfApprox * ((weightedTf * (k1 + 1f)) / denom.coerceAtLeast(0.01f))
            }
        }

        val queryCanon = queryTokens.map { IndonesianQueryExpander.canonicalizeToken(it) }.toSet()
        val canonHits = queryCanon.count { it in titleCanon || it in bodyCanon }
        val canonRatio = if (queryCanon.isNotEmpty()) {
            canonHits.toFloat() / queryCanon.size.toFloat()
        } else 0f

        val cleanQuery = rawQuery.trim().lowercase(Locale.ROOT)
        val phraseBonus = when {
            cleanQuery.length >= 3 && titleLower.contains(cleanQuery) -> 1.6f
            cleanQuery.length >= 3 && bodyLower.contains(cleanQuery) -> 0.8f
            else -> 0f
        }

        val recency = recencyBoost(timestampMs, nowMs)
        val rawScore = (bm25 * 0.55f) + (canonRatio * 1.4f) + phraseBonus + (recency * 0.6f)
        return rawScore.coerceAtLeast(0f)
    }

    fun recencyBoost(timestampMs: Long, nowMs: Long): Float {
        if (timestampMs <= 0L || nowMs <= 0L) return 0f
        val ageDays = ((nowMs - timestampMs).coerceAtLeast(0L) / 86_400_000.0)
        return (1.0 / (1.0 + ln(1.0 + ageDays / 14.0))).toFloat().coerceIn(0f, 1f)
    }

    private fun tokenizeForScoring(lowerText: String): List<String> {
        return lowerText
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
    }
}
