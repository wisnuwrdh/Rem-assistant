package com.ecosystemku.assistant.data.skills

import com.ecosystemku.assistant.data.local.SkillDao
import com.ecosystemku.assistant.data.local.SkillEntity
import com.ecosystemku.assistant.data.local.SkillJsonListCodec
import com.ecosystemku.assistant.data.local.SkillReferenceChunkEntity
import com.ecosystemku.assistant.data.local.SkillReferenceOrigin
import com.ecosystemku.assistant.data.local.SkillSourceType
import com.ecosystemku.assistant.data.search.HybridSearchScorer
import com.ecosystemku.assistant.data.search.IndonesianQueryExpander
import java.util.Locale

data class RetrievedReferenceChunk(
    val skillId: String,
    val skillTitle: String,
    val fileName: String,
    val sectionTitle: String,
    val content: String,
    val score: Float
)

data class RetrievedSkillMatch(
    val id: String,
    val title: String,
    val description: String,
    val triggers: List<String>,
    val referenceFiles: List<String>,
    val bodySnippet: String
)

data class SkillSearchBundle(
    val skills: List<RetrievedSkillMatch> = emptyList(),
    val chunks: List<RetrievedReferenceChunk> = emptyList(),
    val blockedByNegativeTrigger: List<String> = emptyList()
)

class SkillReferenceRetriever(
    private val skillDao: SkillDao
) {
    suspend fun retrieveTopChunks(
        query: String,
        activeSkills: List<ActiveRemSkill>,
        maxChunks: Int = 5,
        maxTotalChars: Int = 3200
    ): List<RetrievedReferenceChunk> {
        if (activeSkills.isEmpty() || maxChunks <= 0 || maxTotalChars <= 0) return emptyList()
        val skillIds = activeSkills.map { it.id }.distinct()
        if (skillDao.countChunksForSkills(skillIds) <= 0) return emptyList()

        val ftsQuery = IndonesianQueryExpander.buildFts4MatchQuery(query)
        val ftsHits = if (ftsQuery.isNotBlank()) {
            runCatching { skillDao.searchReferenceChunksFts(ftsQuery, limit = 80) }
                .getOrDefault(emptyList())
                .filter { it.skillId in skillIds }
        } else emptyList()

        val pool = if (skillIds.size <= 3) {
            val allForActive = skillDao.getChunksForSkills(skillIds).take(400)
            (ftsHits + allForActive).distinctBy { it.id }
        } else if (ftsHits.size >= maxChunks * 4) {
            ftsHits
        } else {
            val fallback = skillDao.getChunksForSkills(skillIds).take(200)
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
        maxTotalChars: Int = 3600
    ): List<RetrievedReferenceChunk> {
        val enabledSkills = skillDao.getEnabledSkills().filter { !it.isExclusive }
        val targetSkills = filterTargetSkills(enabledSkills, targetSkillId)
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

    suspend fun searchSkillsAndReferences(
        query: String,
        targetSkillId: String? = null,
        maxSkills: Int = 6,
        maxChunks: Int = 6,
        maxTotalChars: Int = 3800,
        userContextText: String = ""
    ): SkillSearchBundle {
        val enabledSkills = skillDao.getEnabledSkills().filter { !it.isExclusive }
        val rawCandidates = filterTargetSkills(enabledSkills, targetSkillId)
        if (rawCandidates.isEmpty()) return SkillSearchBundle()

        val qTrim = query.trim()
        val isListAllQuery = isListAllQuery(qTrim)
        val isSpecificLookup = !targetSkillId.isNullOrBlank() || !isListAllQuery
        val negFilterText = listOf(userContextText, qTrim).filter { it.isNotBlank() }.joinToString(" ")
        val (candidateSkills, blockedByNeg) = if (isSpecificLookup && negFilterText.isNotBlank()) {
            filterByNegativeTriggers(rawCandidates, negFilterText)
        } else {
            rawCandidates to emptyList()
        }
        if (candidateSkills.isEmpty()) {
            return SkillSearchBundle(blockedByNegativeTrigger = blockedByNeg.map { it.id })
        }

        val candidateIds = candidateSkills.map { it.id }
        val activeAllChunks = resolveActiveChunksWithoutShadowed(skillDao.getChunksForSkills(candidateIds))
        val refFilesBySkill = activeAllChunks.groupBy { it.skillId }
            .mapValues { (_, list) -> list.map { it.fileName }.distinct().sorted() }

        val matchedSkills = if (isListAllQuery || !targetSkillId.isNullOrBlank()) {
            candidateSkills
                .sortedWith(
                    compareBy<SkillEntity> { it.sourceType == SkillSourceType.BUILTIN }
                        .thenBy { it.title.lowercase(Locale.ROOT) }
                )
                .take(maxSkills)
        } else {
            candidateSkills.mapNotNull { s ->
                val triggers = SkillJsonListCodec.decode(s.triggersJson)
                val sc = HybridSearchScorer.scoreDocument(
                    rawQuery = qTrim,
                    title = "${s.title} ${s.id.replace('-', ' ')} ${triggers.joinToString(" ")}",
                    body = "${s.description}\n${s.body}",
                    timestampMs = 0L,
                    nowMs = 0L,
                    avgBodyLenTokens = 90f
                )
                if (sc > 0.12f) s to sc else null
            }
                .sortedByDescending { it.second }
                .take(maxSkills)
                .map { it.first }
        }

        val bodyCap = when {
            !targetSkillId.isNullOrBlank() && matchedSkills.size <= 1 -> RemSkillSelector.DEFAULT_MAX_TOTAL_CHARS
            matchedSkills.size <= 1 -> 1400
            else -> 320
        }
        val chunkTargets = (if (matchedSkills.isNotEmpty() && !isListAllQuery) matchedSkills else candidateSkills)
            .map { ActiveRemSkill(id = it.id, title = it.title, body = it.body) }
        val reservedForSkills = if (matchedSkills.isNotEmpty()) bodyCap.coerceAtMost(900) else 0
        val chunkBudget = (maxTotalChars - reservedForSkills).coerceAtLeast(1800)
        val chunks = if (!targetSkillId.isNullOrBlank() && qTrim.isBlank()) {
            emptyList()
        } else {
            retrieveTopChunks(
                query = if (isListAllQuery) "" else qTrim,
                activeSkills = chunkTargets,
                maxChunks = maxChunks,
                maxTotalChars = chunkBudget
            )
        }

        val skillMatches = matchedSkills.map { s ->
            val cleanBody = s.body.trim()
            val snippet = if (cleanBody.length <= bodyCap) {
                cleanBody
            } else {
                val nlIdx = cleanBody.lastIndexOf('\n', startIndex = bodyCap.coerceAtMost(cleanBody.length - 1))
                val cutAt = if (nlIdx >= bodyCap / 2) nlIdx else bodyCap
                cleanBody.take(cutAt).trimEnd() + "..."
            }
            RetrievedSkillMatch(
                id = s.id,
                title = s.title,
                description = s.description,
                triggers = SkillJsonListCodec.decode(s.triggersJson),
                referenceFiles = refFilesBySkill[s.id].orEmpty(),
                bodySnippet = snippet
            )
        }

        return SkillSearchBundle(
            skills = skillMatches,
            chunks = chunks,
            blockedByNegativeTrigger = blockedByNeg.map { it.id }
        )
    }

    private fun filterTargetSkills(
        enabledSkills: List<SkillEntity>,
        targetSkillId: String?
    ): List<SkillEntity> {
        val raw = targetSkillId?.trim().orEmpty()
        if (raw.isEmpty()) return enabledSkills
        val slugged = SkillMarkdownParser.slugify(raw)
        return enabledSkills.filter {
            it.id.equals(raw, ignoreCase = true) ||
                it.id.equals(slugged, ignoreCase = true) ||
                it.title.contains(raw, ignoreCase = true)
        }
    }

    companion object {
        fun isListAllQuery(query: String): Boolean {
            val qTrim = query.trim()
            val qLower = qTrim.lowercase(Locale.ROOT)
            return qTrim.isBlank() ||
                qLower in setOf("all", "semua", "daftar", "list", "skill", "skills", "keahlian", "terpasang", "referensi")
        }

        fun filterByNegativeTriggers(
            candidates: List<SkillEntity>,
            contextText: String
        ): Pair<List<SkillEntity>, List<SkillEntity>> {
            if (candidates.isEmpty() || contextText.isBlank()) return candidates to emptyList()
            val allowed = mutableListOf<SkillEntity>()
            val blocked = mutableListOf<SkillEntity>()
            candidates.forEach { skill ->
                if (RemSkillSelector.matchesNegativeTrigger(contextText, skill)) {
                    blocked.add(skill)
                } else {
                    allowed.add(skill)
                }
            }
            return allowed to blocked
        }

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
            }.sortedWith(
                if (expandedTokens.isEmpty()) {
                    compareBy<Pair<SkillReferenceChunkEntity, Float>> { it.first.fileName }
                        .thenBy { it.first.chunkIndex }
                } else {
                    compareByDescending<Pair<SkillReferenceChunkEntity, Float>> { it.second }
                        .thenBy { it.first.chunkIndex }
                }
            )

            val relevant = if (expandedTokens.isEmpty()) {
                scored.take(maxChunks)
            } else {
                scored.filter { it.second > 0.12f }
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
