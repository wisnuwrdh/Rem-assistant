package com.ecosystemku.assistant.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ChatChoicesData(
    val mode: String = "single", // "single" | "multi"
    val items: List<String> = emptyList(),
    val selected: List<String> = emptyList()
)

object ChatChoicesCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(data: ChatChoicesData?): String? {
        if (data == null || data.items.isEmpty()) return null
        return runCatching { json.encodeToString(data) }.getOrNull()
    }

    fun decode(raw: String?): ChatChoicesData? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<ChatChoicesData>(raw) }
            .getOrNull()
            ?.takeIf { it.items.isNotEmpty() }
    }
}

object ChatAttachmentsCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(filenames: List<String>?): String? {
        val clean = filenames?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        if (clean.isEmpty()) return null
        return runCatching { json.encodeToString(clean) }.getOrNull()
    }

    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }
            .getOrDefault(emptyList())
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
}

@Serializable
data class ChatContextTraceItem(
    val kind: String,
    val label: String,
    val detail: String = ""
)

@Serializable
data class ChatActionReceiptItem(
    val id: String = "",
    val kind: String,
    val action: String,
    val label: String,
    val detail: String = "",
    val targetId: String = "",
    val secondaryId: String = "",
    val undone: Boolean = false
)

@Serializable
data class ChatContextTraceData(
    val items: List<ChatContextTraceItem> = emptyList(),
    val actions: List<ChatActionReceiptItem> = emptyList()
)

object ChatContextTraceCodec {
    private val json = Json { ignoreUnknownKeys = true }
    const val MAX_ITEMS = 10
    const val MAX_ACTIONS = 8

    private val REVERSIBLE_ACTIONS = setOf(
        "cuci" to "add",
        "cuci" to "transfer",
        "dailyos" to "add_todo",
        "dailyos" to "add_habit",
        "dailyos" to "check",
        "kronik" to "add",
        "ideku" to "add",
        "linkku" to "add",
        "konten" to "add_draft"
    )

    fun normalizeItems(items: List<ChatContextTraceItem>): List<ChatContextTraceItem> {
        if (items.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        val result = ArrayList<ChatContextTraceItem>(minOf(items.size, MAX_ITEMS))
        for (raw in items) {
            val cleanKind = raw.kind.trim().lowercase()
            val cleanLabel = raw.label.trim().take(80)
            if (cleanKind.isEmpty() || cleanLabel.isEmpty()) continue
            val dedupeKey = "$cleanKind|${cleanLabel.lowercase()}"
            if (seen.add(dedupeKey)) {
                result.add(
                    ChatContextTraceItem(
                        kind = cleanKind,
                        label = cleanLabel,
                        detail = raw.detail.trim().take(120)
                    )
                )
                if (result.size >= MAX_ITEMS) break
            }
        }
        return result
    }

    fun normalizeActions(actions: List<ChatActionReceiptItem>): List<ChatActionReceiptItem> {
        if (actions.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        val result = ArrayList<ChatActionReceiptItem>(minOf(actions.size, MAX_ACTIONS))
        for ((idx, raw) in actions.withIndex()) {
            val cleanKind = raw.kind.trim().lowercase()
            val cleanAction = raw.action.trim().lowercase()
            val cleanLabel = raw.label.trim().take(90)
            if (cleanKind.isEmpty() || cleanAction.isEmpty() || cleanLabel.isEmpty()) continue
            val cleanTargetId = raw.targetId.trim().take(80)
            val cleanId = raw.id.trim().ifBlank { "${cleanKind}_${cleanAction}_${cleanTargetId.ifBlank { idx.toString() }}" }.take(96)
            val dedupeKey = "$cleanKind|$cleanAction|$cleanTargetId|${cleanLabel.lowercase()}"
            if (seen.add(dedupeKey)) {
                result.add(
                    ChatActionReceiptItem(
                        id = cleanId,
                        kind = cleanKind,
                        action = cleanAction,
                        label = cleanLabel,
                        detail = raw.detail.trim().take(120),
                        targetId = cleanTargetId,
                        secondaryId = raw.secondaryId.trim().take(100),
                        undone = raw.undone
                    )
                )
                if (result.size >= MAX_ACTIONS) break
            }
        }
        return result
    }

    fun canUndo(item: ChatActionReceiptItem): Boolean {
        if (item.undone || item.targetId.isBlank()) return false
        return (item.kind.trim().lowercase() to item.action.trim().lowercase()) in REVERSIBLE_ACTIONS
    }

    fun markActionUndone(rawJson: String?, receiptId: String): String? {
        val decoded = decode(rawJson) ?: return null
        val updatedActions = decoded.actions.map { item ->
            if (item.id == receiptId) item.copy(undone = true) else item
        }
        return encode(decoded.copy(actions = updatedActions))
    }

    fun encode(data: ChatContextTraceData?): String? {
        val normalizedItems = normalizeItems(data?.items.orEmpty())
        val normalizedActions = normalizeActions(data?.actions.orEmpty())
        if (normalizedItems.isEmpty() && normalizedActions.isEmpty()) return null
        return runCatching {
            json.encodeToString(
                ChatContextTraceData(
                    items = normalizedItems,
                    actions = normalizedActions
                )
            )
        }.getOrNull()
    }

    fun encodeItems(items: List<ChatContextTraceItem>): String? =
        encode(ChatContextTraceData(items = items))

    fun decode(raw: String?): ChatContextTraceData? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<ChatContextTraceData>(raw) }
            .getOrNull()
            ?.let { parsed ->
                val normalizedItems = normalizeItems(parsed.items)
                val normalizedActions = normalizeActions(parsed.actions)
                if (normalizedItems.isEmpty() && normalizedActions.isEmpty()) null
                else ChatContextTraceData(items = normalizedItems, actions = normalizedActions)
            }
    }

    fun kindLabel(kind: String): String = when (kind.trim().lowercase()) {
        "skill" -> "Skill"
        "ref" -> "Referensi"
        "kronik" -> "Kronik"
        "ideku" -> "IdeKu"
        "konten" -> "KontenKu"
        "linkku" -> "LinkKu"
        "cuci" -> "CuciMoney+"
        "dailyos" -> "Daily OS"
        "kg" -> "Otak Digital"
        "memory" -> "Memori"
        "url" -> "URL"
        "doc" -> "Dokumen"
        "chat" -> "Riwayat Chat"
        "device" -> "Perangkat"
        "stress_test" -> "Stress Test"
        else -> kind.replaceFirstChar { it.uppercase() }
    }

    fun moduleRoute(kind: String): String? = when (kind.trim().lowercase()) {
        "kronik" -> "kronik"
        "ideku" -> "ideku"
        "konten" -> "kontenku"
        "linkku" -> "linkku"
        "cuci" -> "cucimoney"
        "dailyos" -> "dailyos"
        "kg" -> "kg"
        else -> null
    }

    fun summarizeHeader(items: List<ChatContextTraceItem>): String {
        if (items.isEmpty()) return ""
        val first = items.first()
        val firstText = "${kindLabel(first.kind)}: ${first.label.take(26)}"
        return if (items.size == 1) {
            "Dipakai · $firstText"
        } else {
            "Dipakai · $firstText +${items.size - 1}"
        }
    }
}

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String = "Obrolan Baru",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val rollingSummary: String? = null,
    val summarizedCount: Int = 0,
    val activeSkillIdsJson: String = "[]"
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val role: String, // "user" | "assistant"
    val content: String,
    val expressionTag: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val choicesJson: String? = null,
    val sessionId: Long = 1L,
    val attachmentsJson: String? = null,
    val contextTraceJson: String? = null
)
