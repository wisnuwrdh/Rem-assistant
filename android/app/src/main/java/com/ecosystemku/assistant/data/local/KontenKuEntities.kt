package com.ecosystemku.assistant.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "content_profiles")
data class ContentProfileEntity(
    @PrimaryKey val id: Long = 1L,
    val audienceSummary: String = "",
    val brandTone: String = "",
    val guardrails: String = "",
    val pillarsJson: String = "[]",
    val personasJson: String = "[]",
    val ctaTemplatesJson: String = "[]",
    val reviewsJson: String = "[]",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "content_items",
    indices = [
        Index(value = ["scheduledDate", "status"]),
        Index(value = ["updatedAt"])
    ]
)
data class ContentItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String = "",
    val platform: String = "TikTok",
    val format: String = "Video",
    val status: String = "IDEA",
    val pillar: String = "",
    val funnel: String = "TOFU",
    val hook: String = "",
    val body: String = "",
    val cta: String = "",
    val scheduledDate: String = "",
    val parentContentId: Long? = null,
    val dailyOsTodoId: String? = null,
    val targetNote: String = "",
    val actualNote: String = "",
    val learningNote: String = "",
    val origin: String = "manual",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "content_hooks")
data class ContentHookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val patternType: String = "OTHER",
    val hookText: String = "",
    val sourceUrl: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
