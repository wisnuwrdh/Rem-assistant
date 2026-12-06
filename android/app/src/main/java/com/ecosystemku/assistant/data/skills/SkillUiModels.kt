package com.ecosystemku.assistant.data.skills

data class SkillUiItem(
    val id: String,
    val title: String,
    val description: String,
    val sourceType: String,
    val enabled: Boolean,
    val isExclusive: Boolean,
    val triggers: List<String>,
    val negativeTriggers: List<String> = emptyList(),
    val modules: List<String>,
    val rawMarkdown: String,
    val body: String,
    val refFileCount: Int,
    val refChunkCount: Int
)

data class SkillReferenceFileUiItem(
    val fileName: String,
    val sourceOrigin: String,
    val chunkCount: Int,
    val content: String,
    val isShadowed: Boolean
)

data class MarkdownImportCandidate(
    val fileName: String,
    val rawText: String,
    val parsed: ParsedSkillMarkdown,
    val looksLikeSkillDefinition: Boolean
)
