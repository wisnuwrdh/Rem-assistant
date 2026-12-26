package com.ecosystemku.assistant.data.kg

import com.ecosystemku.assistant.data.local.ConversationSummaryEntity
import com.ecosystemku.assistant.data.local.KgEdgeEntity
import com.ecosystemku.assistant.data.local.KgNodeEntity
import com.ecosystemku.assistant.data.local.UserMemoryEntity
import com.ecosystemku.assistant.data.search.IndonesianQueryExpander
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ExtractedTripleDto(
    val fromType: String = "SELF",
    val fromLabel: String = "Tuan",
    val relation: String = "TERKAIT",
    val toType: String = "POLA_PIKIR",
    val toLabel: String = "",
    val evidence: String = "",
    val confidence: Float = 0.8f,
    val replacesLabel: String = ""
)

data class KgTripleSummary(
    val fromNode: KgNodeEntity,
    val edge: KgEdgeEntity,
    val toNode: KgNodeEntity
)

@Serializable
data class DigitalTwinNodeDto(
    val nodeKey: String,
    val type: String,
    val label: String,
    val summary: String,
    val salience: Float,
    val sourceType: String,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val status: String = "active",
    val confidence: Float = 0.8f,
    val lastConfirmedAt: Long = 0L,
    val sourceRef: String = "",
    val validationState: String = "unverified"
)

@Serializable
data class DigitalTwinEdgeDto(
    val fromKey: String,
    val relation: String,
    val toKey: String,
    val evidence: String,
    val weight: Float,
    val confidence: Float,
    val updatedAt: Long,
    val isHistorical: Boolean = false,
    val status: String = "active",
    val createdAt: Long = 0L,
    val lastConfirmedAt: Long = 0L,
    val sourceType: String = "chat",
    val sourceRef: String = ""
)

@Serializable
data class DigitalTwinDecisionPolicyDto(
    val subject: String,
    val relation: String,
    val target: String,
    val rationale: String,
    val strength: Float
)

@Serializable
data class DigitalTwinMemoryDto(
    val category: String,
    val key: String,
    val value: String,
    val confidence: Float,
    val status: String = "active",
    val deprecatedAt: Long? = null,
    val supersededBy: String? = null
)

@Serializable
data class DigitalTwinStatsDto(
    val nodeCount: Int,
    val edgeCount: Int,
    val decisionPolicyCount: Int,
    val memoryCount: Int,
    val summaryCount: Int
)

@Serializable
data class DigitalTwinExportDto(
    val schema: String = "rem-digital-twin-kg-v1",
    val exportedAt: String,
    val profileName: String,
    val stats: DigitalTwinStatsDto,
    val nodes: List<DigitalTwinNodeDto>,
    val edges: List<DigitalTwinEdgeDto>,
    val decisionPolicies: List<DigitalTwinDecisionPolicyDto>,
    val flatMemories: List<DigitalTwinMemoryDto>,
    val sessionSummaries: List<String>
)

@Serializable
data class KgBackupNodeDto(
    val id: Long,
    val nodeKey: String,
    val nodeType: String,
    val label: String,
    val summary: String = "",
    val salience: Float = 0.6f,
    val sourceType: String = "chat",
    val firstSeenAt: Long = 0L,
    val lastSeenAt: Long = 0L,
    val status: String = "active",
    val confidence: Float = 0.8f,
    val lastConfirmedAt: Long = 0L,
    val sourceRef: String = "",
    val validationState: String = "unverified"
)

@Serializable
data class KgBackupEdgeDto(
    val fromKey: String,
    val toKey: String,
    val relation: String,
    val evidence: String = "",
    val weight: Float = 1.0f,
    val confidence: Float = 0.8f,
    val updatedAt: Long = 0L,
    val status: String = "active",
    val createdAt: Long = 0L,
    val lastConfirmedAt: Long = 0L,
    val sourceType: String = "chat",
    val sourceRef: String = ""
)

@Serializable
data class KgBackupWrapperDto(
    val nodes: List<KgBackupNodeDto> = emptyList(),
    val edges: List<KgBackupEdgeDto> = emptyList()
)

object KnowledgeGraphHelpers {
    const val BEHAVIORAL_STALE_NOTE = "sinyal berubah / tidak lagi aktif"
    const val BEHAVIORAL_STALE_PREFIX = "[Historis → $BEHAVIORAL_STALE_NOTE]"

    val VALID_NODE_TYPES = setOf(
        "SELF",
        "NILAI",
        "POLA_PIKIR",
        "KEBIASAAN",
        "TUJUAN",
        "EMOSI_PEMICU",
        "KEPUTUSAN",
        "MINAT",
        "ORANG",
        "KONTEKS"
    )

    val VALID_RELATIONS = setOf(
        "MENGUTAMAKAN",
        "MEMICU",
        "MENYEBABKAN",
        "MENURUNKAN",
        "MENDUKUNG",
        "MEMOTIVASI",
        "BERTENTANGAN",
        "CONTOH_DARI",
        "CENDERUNG_SAAT",
        "ALASANNYA",
        "MENGHINDARI",
        "TERCERMIN_DI",
        "KONSISTEN_PADA",
        "SEDANG_MEMBANGUN",
        "ALOKASI_UTAMA",
        "MENGGANTIKAN",
        "TERKAIT"
    )

    internal val DECISION_POLICY_RELATIONS = setOf(
        "ALASANNYA",
        "CENDERUNG_SAAT",
        "MENGUTAMAKAN",
        "MENGHINDARI",
        "MEMICU",
        "MENYEBABKAN",
        "MENURUNKAN",
        "MEMOTIVASI",
        "BERTENTANGAN",
        "CONTOH_DARI"
    )

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun normalizeNodeType(raw: String): String {
        val clean = raw.trim().uppercase().replace(' ', '_')
        return if (clean in VALID_NODE_TYPES) clean else "POLA_PIKIR"
    }

    fun normalizeRelation(raw: String): String {
        val clean = raw.trim().uppercase().replace(' ', '_')
        return if (clean in VALID_RELATIONS) clean else "TERKAIT"
    }

    fun canonicalNodeKey(type: String, label: String): String {
        val normType = normalizeNodeType(type)
        val cleanLabel = label.trim().lowercase()
        if (normType == "SELF" || cleanLabel in setOf("tuan", "saya", "aku", "user", "diri sendiri", "self")) {
            return "self"
        }
        val slug = cleanLabel
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(56)
            .ifEmpty { "item" }
        return "${normType.lowercase()}:$slug"
    }

    fun semanticTokens(label: String): Set<String> = IndonesianQueryExpander.semanticTokens(label)

    fun findSimilarActiveNode(
        nodes: List<KgNodeEntity>,
        candidateType: String,
        candidateLabel: String
    ): KgNodeEntity? {
        val normType = normalizeNodeType(candidateType)
        val exactKey = canonicalNodeKey(normType, candidateLabel)
        val activeNodes = nodes.filter { isActiveNode(it) }
        activeNodes.firstOrNull { it.nodeKey == exactKey }?.let { return it }
        if (exactKey == "self") return null

        val candTokens = semanticTokens(candidateLabel)
        if (candTokens.isEmpty()) return null

        var bestNode: KgNodeEntity? = null
        var bestScore = 0f
        activeNodes.forEach { node ->
            if (node.nodeType == "SELF") return@forEach
            val nodeTokens = semanticTokens(node.label)
            if (nodeTokens.isEmpty()) return@forEach
            val inter = candTokens.intersect(nodeTokens).size
            val union = candTokens.union(nodeTokens).size.coerceAtLeast(1)
            val jaccard = inter.toFloat() / union.toFloat()
            val dice = IndonesianQueryExpander.characterTrigramDice(candidateLabel, node.label)
            val sameType = node.nodeType == normType
            val sameTypeBonus = if (sameType) 0.12f else 0f
            val tokenMatch = inter > 0 && ((minOf(candTokens.size, nodeTokens.size) >= 2 && inter >= 2) || jaccard >= 0.55f)
            val trigramMatch = (sameType && dice >= 0.68f) || dice >= 0.78f
            val score = maxOf(jaccard, dice * 0.9f) + sameTypeBonus
            if ((tokenMatch || trigramMatch) && score > bestScore) {
                bestScore = score
                bestNode = node
            }
        }
        return bestNode
    }

    fun selectRelevantTriples(
        nodes: List<KgNodeEntity>,
        edges: List<KgEdgeEntity>,
        userMessage: String,
        maxEdges: Int = 14,
        includeHistorical: Boolean = false
    ): List<KgTripleSummary> {
        if (nodes.isEmpty() || edges.isEmpty()) return emptyList()
        val nodeById = nodes.associateBy { it.id }

        val expandedTokens = IndonesianQueryExpander.expandTokens(userMessage)
        val semanticQuery = IndonesianQueryExpander.semanticTokens(userMessage)

        val hop1SeedIds = if (expandedTokens.isEmpty() && semanticQuery.isEmpty()) {
            emptySet()
        } else {
            nodes.filter { node ->
                if (node.nodeKey == "self" || !isActiveNode(node)) return@filter false
                val hay = "${node.label} ${node.summary}".lowercase()
                val nodeSem = IndonesianQueryExpander.semanticTokens("${node.label} ${node.summary}")
                expandedTokens.any { token -> hay.contains(token) } ||
                    (semanticQuery.isNotEmpty() && semanticQuery.intersect(nodeSem).isNotEmpty())
            }.map { it.id }.toSet()
        }

        val hop2NodeIds = mutableSetOf<Long>().apply { addAll(hop1SeedIds) }
        if (hop1SeedIds.isNotEmpty()) {
            edges.forEach { edge ->
                if (!includeHistorical && isHistoricalEdge(edge)) return@forEach
                val from = nodeById[edge.fromNodeId] ?: return@forEach
                val to = nodeById[edge.toNodeId] ?: return@forEach
                if (!isActiveNode(from) || !isActiveNode(to)) return@forEach
                if (edge.fromNodeId in hop1SeedIds) hop2NodeIds.add(edge.toNodeId)
                if (edge.toNodeId in hop1SeedIds) hop2NodeIds.add(edge.fromNodeId)
            }
        }

        val scored = edges.mapNotNull { edge ->
            val from = nodeById[edge.fromNodeId] ?: return@mapNotNull null
            val to = nodeById[edge.toNodeId] ?: return@mapNotNull null
            val isHist = isHistoricalEdge(edge)
            if (!includeHistorical && (isHist || !isActiveNode(from) || !isActiveNode(to))) {
                return@mapNotNull null
            }
            val baseScore = edge.weight * ((from.salience + to.salience) * 0.5f) * edge.confidence
            val hopBonus = when {
                edge.fromNodeId in hop1SeedIds || edge.toNodeId in hop1SeedIds -> 4.0f
                edge.fromNodeId in hop2NodeIds || edge.toNodeId in hop2NodeIds -> 1.6f
                else -> 0f
            }
            val factor = if (isHist) 0.25f else 1.0f
            Triple(KgTripleSummary(from, edge, to), (baseScore + hopBonus) * factor, edge.updatedAt)
        }

        return scored
            .sortedWith(compareByDescending<Triple<KgTripleSummary, Float, Long>> { it.second }.thenByDescending { it.third })
            .take(maxEdges)
            .map { it.first }
    }

    fun isActiveNode(node: KgNodeEntity): Boolean {
        return node.status == "active"
    }

    fun isActiveEdge(edge: KgEdgeEntity): Boolean {
        return !isHistoricalEdge(edge)
    }

    fun isHistoricalEdge(edge: KgEdgeEntity): Boolean {
        return edge.status != "active" ||
            edge.relation == "MENGGANTIKAN" ||
            edge.weight < 0.4f ||
            edge.evidence.startsWith("[Historis")
    }

    fun searchTriples(
        nodes: List<KgNodeEntity>,
        edges: List<KgEdgeEntity>,
        query: String,
        maxResults: Int = 18
    ): List<KgTripleSummary> {
        val nodeById = nodes.associateBy { it.id }
        val clean = query.trim().lowercase()
        val expanded = IndonesianQueryExpander.expandTokens(clean)
        val semQuery = IndonesianQueryExpander.semanticTokens(clean)
        val matchingNodeIds = if (clean.isEmpty()) {
            nodes.map { it.id }.toSet()
        } else {
            nodes.filter { node ->
                val hay = "${node.label} ${node.summary} ${node.nodeType}".lowercase()
                val nodeSem = IndonesianQueryExpander.semanticTokens("${node.label} ${node.summary}")
                hay.contains(clean) ||
                    expanded.any { hay.contains(it) } ||
                    (semQuery.isNotEmpty() && semQuery.intersect(nodeSem).isNotEmpty())
            }.map { it.id }.toSet()
        }

        return edges.mapNotNull { edge ->
            val from = nodeById[edge.fromNodeId] ?: return@mapNotNull null
            val to = nodeById[edge.toNodeId] ?: return@mapNotNull null
            val evLower = edge.evidence.lowercase()
            val matches = clean.isEmpty() ||
                edge.fromNodeId in matchingNodeIds ||
                edge.toNodeId in matchingNodeIds ||
                edge.relation.contains(clean, ignoreCase = true) ||
                evLower.contains(clean) ||
                expanded.any { evLower.contains(it) }
            if (!matches) null else KgTripleSummary(from, edge, to)
        }.sortedWith(
            compareBy<KgTripleSummary> {
                if (!isHistoricalEdge(it.edge) && isActiveNode(it.fromNode) && isActiveNode(it.toNode)) 0 else 1
            }.thenByDescending { it.edge.weight * it.edge.confidence }
        ).take(maxResults)
    }

    fun buildDigitalTwinJson(
        profileName: String,
        nodes: List<KgNodeEntity>,
        edges: List<KgEdgeEntity>,
        memories: List<UserMemoryEntity>,
        summaries: List<ConversationSummaryEntity>
    ): String {
        val nodeById = nodes.associateBy { it.id }
        val nodeDtos = nodes.map { n ->
            DigitalTwinNodeDto(
                nodeKey = n.nodeKey,
                type = n.nodeType,
                label = n.label,
                summary = n.summary,
                salience = n.salience,
                sourceType = n.sourceType,
                firstSeenAt = n.firstSeenAt,
                lastSeenAt = n.lastSeenAt,
                status = n.status,
                confidence = n.confidence,
                lastConfirmedAt = n.lastConfirmedAt,
                sourceRef = n.sourceRef,
                validationState = n.validationState
            )
        }
        val edgeDtos = edges.mapNotNull { e ->
            val from = nodeById[e.fromNodeId] ?: return@mapNotNull null
            val to = nodeById[e.toNodeId] ?: return@mapNotNull null
            DigitalTwinEdgeDto(
                fromKey = from.nodeKey,
                relation = e.relation,
                toKey = to.nodeKey,
                evidence = e.evidence,
                weight = e.weight,
                confidence = e.confidence,
                updatedAt = e.updatedAt,
                isHistorical = isHistoricalEdge(e),
                status = e.status,
                createdAt = e.createdAt,
                lastConfirmedAt = e.lastConfirmedAt,
                sourceType = e.sourceType,
                sourceRef = e.sourceRef
            )
        }
        val policies = edges.mapNotNull { e ->
            if (isHistoricalEdge(e) || e.relation !in DECISION_POLICY_RELATIONS) return@mapNotNull null
            val from = nodeById[e.fromNodeId] ?: return@mapNotNull null
            val to = nodeById[e.toNodeId] ?: return@mapNotNull null
            if (!isActiveNode(from) || !isActiveNode(to)) return@mapNotNull null
            DigitalTwinDecisionPolicyDto(
                subject = from.label,
                relation = e.relation,
                target = to.label,
                rationale = e.evidence,
                strength = e.weight
            )
        }
        val export = DigitalTwinExportDto(
            exportedAt = Instant.now().toString(),
            profileName = profileName.ifBlank { "Tuan" },
            stats = DigitalTwinStatsDto(
                nodeCount = nodeDtos.size,
                edgeCount = edgeDtos.size,
                decisionPolicyCount = policies.size,
                memoryCount = memories.size,
                summaryCount = summaries.size
            ),
            nodes = nodeDtos,
            edges = edgeDtos,
            decisionPolicies = policies,
            flatMemories = memories.map {
                DigitalTwinMemoryDto(
                    category = it.category,
                    key = it.factKey,
                    value = it.factValue,
                    confidence = it.confidence,
                    status = it.status,
                    deprecatedAt = it.deprecatedAt,
                    supersededBy = it.supersededBy
                )
            },
            sessionSummaries = summaries.map { it.summaryText }
        )
        return json.encodeToString(export)
    }

    fun buildBackupDto(nodes: List<KgNodeEntity>, edges: List<KgEdgeEntity>): KgBackupWrapperDto {
        val nodeById = nodes.associateBy { it.id }
        return KgBackupWrapperDto(
            nodes = nodes.map {
                KgBackupNodeDto(
                    id = it.id,
                    nodeKey = it.nodeKey,
                    nodeType = it.nodeType,
                    label = it.label,
                    summary = it.summary,
                    salience = it.salience,
                    sourceType = it.sourceType,
                    firstSeenAt = it.firstSeenAt,
                    lastSeenAt = it.lastSeenAt,
                    status = it.status,
                    confidence = it.confidence,
                    lastConfirmedAt = it.lastConfirmedAt,
                    sourceRef = it.sourceRef,
                    validationState = it.validationState
                )
            },
            edges = edges.mapNotNull { e ->
                val from = nodeById[e.fromNodeId] ?: return@mapNotNull null
                val to = nodeById[e.toNodeId] ?: return@mapNotNull null
                KgBackupEdgeDto(
                    fromKey = from.nodeKey,
                    toKey = to.nodeKey,
                    relation = e.relation,
                    evidence = e.evidence,
                    weight = e.weight,
                    confidence = e.confidence,
                    updatedAt = e.updatedAt,
                    status = e.status,
                    createdAt = e.createdAt,
                    lastConfirmedAt = e.lastConfirmedAt,
                    sourceType = e.sourceType,
                    sourceRef = e.sourceRef
                )
            }
        )
    }

    /**
     * Menggabungkan riwayat simpul terpadatkan sambil menjaga entri terbaru tetap utuh
     * dan membuang duplikat agar tidak terpotong di tengah kata saat melampaui maxChars.
     */
    fun mergeCompactedSummary(
        existingSummary: String,
        nodeType: String,
        newItems: List<String>,
        maxChars: Int = 1200
    ): String {
        val header = "Riwayat $nodeType lama: "
        val droppedPrefixRegex = Regex("""^\+(\d+)\s+lama;\s*""")

        var priorDropped = 0
        var body = existingSummary.trim()
        if (body.startsWith(header, ignoreCase = true)) {
            body = body.substring(header.length).trim()
        }
        droppedPrefixRegex.find(body)?.let { match ->
            priorDropped = match.groupValues[1].toIntOrNull() ?: 0
            body = body.substring(match.range.last + 1).trim()
        }

        val existingItems = if (body.isBlank()) {
            emptyList()
        } else {
            body.split(";").map { it.trim() }.filter { it.isNotEmpty() }
        }
        val mergedItems = (existingItems + newItems.map { it.trim() }.filter { it.isNotEmpty() }).distinct()
        if (mergedItems.isEmpty()) return ""

        val safeMax = maxChars.coerceAtLeast(80)
        val kept = ArrayDeque<String>()
        var keptLen = 0
        var droppedFromMerged = 0

        for (i in mergedItems.indices.reversed()) {
            val item = mergedItems[i]
            val addedLen = if (kept.isEmpty()) item.length else item.length + 2
            val totalDropped = priorDropped + droppedFromMerged + i
            val reservePrefix = if (totalDropped > 0) "+${totalDropped} lama; ".length else 0
            val budget = safeMax - header.length - reservePrefix
            if (keptLen + addedLen <= budget) {
                kept.addFirst(item)
                keptLen += addedLen
            } else {
                droppedFromMerged = i + 1
                break
            }
        }

        val totalDropped = priorDropped + droppedFromMerged
        if (kept.isEmpty()) {
            val fallback = mergedItems.last()
            return (header + fallback).take(safeMax)
        }
        val prefix = if (totalDropped > 0) "+$totalDropped lama; " else ""
        return (header + prefix + kept.joinToString("; ")).take(safeMax)
    }
}
