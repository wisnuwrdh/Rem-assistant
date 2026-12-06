package com.ecosystemku.assistant.data.local

import androidx.room.Entity
import androidx.room.Fts4

@Fts4(contentEntity = KronikEntryEntity::class)
@Entity(tableName = "kronik_fts")
data class KronikFtsEntity(
    val title: String,
    val content: String,
    val moodStatus: String?
)

@Fts4(contentEntity = IdekuIdeaEntity::class)
@Entity(tableName = "ideku_fts")
data class IdekuFtsEntity(
    val title: String,
    val notes: String,
    val category: String,
    val jalur: String
)

@Fts4(contentEntity = ChatMessageEntity::class)
@Entity(tableName = "chat_messages_fts")
data class ChatMessageFtsEntity(
    val content: String
)

@Fts4(contentEntity = KgNodeEntity::class)
@Entity(tableName = "kg_nodes_fts")
data class KgNodeFtsEntity(
    val label: String,
    val summary: String,
    val nodeType: String
)

@Fts4(contentEntity = UserMemoryEntity::class)
@Entity(tableName = "user_memories_fts")
data class UserMemoryFtsEntity(
    val factKey: String,
    val factValue: String,
    val category: String
)

@Fts4(contentEntity = SkillReferenceChunkEntity::class)
@Entity(tableName = "skill_reference_fts")
data class SkillReferenceFtsEntity(
    val skillId: String,
    val fileName: String,
    val sectionTitle: String,
    val content: String
)

@Fts4(contentEntity = ContentItemEntity::class)
@Entity(tableName = "content_items_fts")
data class ContentItemFtsEntity(
    val title: String,
    val pillar: String,
    val hook: String,
    val body: String,
    val learningNote: String
)
