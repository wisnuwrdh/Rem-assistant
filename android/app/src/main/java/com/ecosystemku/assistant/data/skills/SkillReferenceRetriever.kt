package com.ecosystemku.assistant.data.skills

import com.ecosystemku.assistant.data.local.SkillDao
import com.ecosystemku.assistant.data.local.SkillReferenceChunkEntity
import com.ecosystemku.assistant.data.local.SkillReferenceOrigin
import com.ecosystemku.assistant.data.search.HybridSearchScorer
import com.ecosystemku.assistant.data.search.IndonesianQueryExpander

data class RetrievedReferenceChunk(
    val skillId: String,
    val skillTitle: String,
    val fileName: String,
    val sectionTitle: String,
    val content: String,
    val score: Float
)

class SkillReferenceRetriever(
    private val skillDao: SkillDao
) {
    suspend fun retrieveTopChunks(
        query: String,
        activeSkills: List<ActiveRemSkill>,
        maxChunks: Int = 3,
        maxTotalChars: Int = 1800
    ): List<RetrievedReferenceChunk> {
        if (activeSkills.isEmpty() || maxChunks <= 0 || maxTotalChars <= 0) return emptyList()
        val skillIds = activeSkills.map { it.id }.distinct()
        if (skillDao.countChunksForSkills(skillIds) <= 0) return emptyList()

        val ftsQuery = IndonesianQueryExpander.buildFts4MatchQuery(query)
        val ftsHits = if (ftsQuery.isNotBlank()) {
            runCatching { skillDao.searchReferenceChunksFts(ftsQuery, limit = 40) }
                .getOrDefault(emptyList())
                .filter { it.skillId in skillIds }
        } else emptyList()

        val pool = if (ftsHits.size >= maxChunks) {
            ftsHits
        } else {
            val fallback = skillDao.getChunksForSkills(skillIds).take(60)
            (ftsHits + fallback).distinctBy { it.id }
        }

        val titleMap = activeSkills.associate { it.id to it.title }
        return rankChunks(
            query = query,
            candidates = pool,
            skillTitles = titleMap,
            maxChunks = maxChunks,
            maxTotalChars = maxTotalChars
        )
    }

    suspend fun searchAllEnabledChunks(
        query: String,
        targetSkillId: String? = null,
        maxChunks: Int = 6,
        maxTotalChars: Int = 2600
    ): List<RetrievedReferenceChunk> {
        val enabledSkills = skillDao.getEnabledSkills().filter { !it.isExclusive }
        val targetSkills = if (!targetSkillId.isNullOrBlank()) {
            enabledSkills.filter { it.id.equals(targetSkillId, ignoreCase = true) || it.title.contains(targetSkillId, ignoreCase = true) }
        } else {
            enabledSkills
        }
        if (targetSkills.isEmpty()) return emptyList()

        val activeList = targetSkills.map {
            ActiveRemSkill(
                id = it.id,
                title = it.title,
                body = it.body
            )
        }
        return retrieveTopChunks(
            query = query,
            activeSkills = activeList,
            maxChunks = maxChunks,
            maxTotalChars = maxTotalChars
        )
    }

    companion object {
        fun resolveActiveChunksWithoutShadowed(
            candidates: List<SkillReferenceChunkEntity>
        ): List<SkillReferenceChunkEntity> {
            val internalKeys = candidates
                .filter { it.sourceOrigin == SkillReferenceOrigin.INTERNAL }
                .map { it.skillId to it.fileName }
                .toSet()
            return candidates.filterNot {
                it.sourceOrigin == SkillReferenceOrigin.EXTERNAL_SAF && (it.skillId to it.fileName) in internalKeys
            }
        }

        fun rankChunks(
            query: String,
            candidates: List<SkillReferenceChunkEntity>,
            skillTitles: Map<String, String>,
            maxChunks: Int = 3,
            maxTotalChars: Int = 1800
        ): List<RetrievedReferenceChunk> {
            if (candidates.isEmpty() || maxChunks <= 0 || maxTotalChars <= 0) return emptyList()
            val effectiveCandidates = resolveActiveChunksWithoutShadowed(candidates)
            val expandedTokens = IndonesianQueryExpander.expandTokens(query)

            val scored = effectiveCandidates.map { chunk ->
                val titleClean = chunk.fileName.removeSuffix(".md")
                val score = if (expandedTokens.isEmpty()) {
                    0.2f - (chunk.chunkIndex * 0.01f)
                } else {
                    val baseScore = HybridSearchScorer.scoreDocument(
                        rawQuery = query,
                        title = "$titleClean ${chunk.sectionTitle}",
                        body = chunk.content,
                        timestampMs = 0L,
                        nowMs = 0L,
                        avgBodyLenTokens = 70f
                    )
                    val secLower = chunk.sectionTitle.lowercase()
                    val secHits = expandedTokens.count { secLower.contains(it) }
                    baseScore + (secHits * 0.45f)
                }
                chunk to score
            }.sortedWith(compareByDescending<Pair<SkillReferenceChunkEntity, Float>> { it.second }.thenBy { it.first.chunkIndex })

            val relevant = scored.filter { it.second > 0.12f }.ifEmpty {
                scored.take(minOf(2, maxChunks))
            }

            val selected = mutableListOf<RetrievedReferenceChunk>()
            var usedChars = 0
            for ((chunk, score) in relevant) {
                if (selected.size >= maxChunks) break
                val addLen = chunk.content.length
                if (selected.isNotEmpty() && usedChars + addLen > maxTotalChars) continue
                val trimmedContent = if (addLen > maxTotalChars) {
                    chunk.content.take(maxTotalChars).trimEnd() + "..."
                } else {
                    chunk.content
                }
                selected.add(
                    RetrievedReferenceChunk(
                        skillId = chunk.skillId,
                        skillTitle = skillTitles[chunk.skillId] ?: chunk.skillId,
                        fileName = chunk.fileName,
                        sectionTitle = chunk.sectionTitle,
                        content = trimmedContent,
                        score = score
                    )
                )
                usedChars += trimmedContent.length
            }
            return selected
        }
    }
}
