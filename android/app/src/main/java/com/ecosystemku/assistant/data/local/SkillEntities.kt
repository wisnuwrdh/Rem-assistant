package com.ecosystemku.assistant.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object SkillSourceType {
    const val BUILTIN = "BUILTIN"
    const val EXTERNAL_SAF = "EXTERNAL_SAF"
    const val INTERNAL = "INTERNAL"
}

object SkillReferenceOrigin {
    const val EXTERNAL_SAF = "EXTERNAL_SAF"
    const val INTERNAL = "INTERNAL"
}

object SkillJsonListCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(items: List<String>): String {
        val clean = items.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return runCatching { json.encodeToString(clean) }.getOrDefault("[]")
    }

    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }
            .getOrDefault(emptyList())
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }
}

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val description: String = "",
    val sourceType: String = SkillSourceType.INTERNAL,
    val enabled: Boolean = true,
    val isExclusive: Boolean = false,
    val triggersJson: String = "[]",
    val modulesJson: String = "[]",
    val body: String = "",
    val rawMarkdown: String = "",
    val externalTreeUri: String? = null,
    val contentHash: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "skill_reference_chunks",
    indices = [Index(value = ["skillId"])]
)
data class SkillReferenceChunkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val skillId: String,
    val fileName: String,
    val sourceOrigin: String,
    val sectionTitle: String,
    val chunkIndex: Int,
    val content: String,
    val charCount: Int,
    val fileHash: String,
    val fileModifiedAt: Long
)
