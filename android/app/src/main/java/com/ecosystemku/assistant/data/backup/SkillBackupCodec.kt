package com.ecosystemku.assistant.data.backup

import com.ecosystemku.assistant.data.skills.SkillFileStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SkillsBackupMetaDto(
    val enabledBySkillId: Map<String, Boolean> = emptyMap()
)

object SkillBackupCodec {
    private val json = Json { ignoreUnknownKeys = true }
    const val SKILL_ZIP_PREFIX = "assistant/skills/"

    fun encodeMeta(meta: SkillsBackupMetaDto): String = json.encodeToString(meta)

    fun decodeMeta(raw: String): SkillsBackupMetaDto? =
        runCatching { json.decodeFromString<SkillsBackupMetaDto>(raw) }.getOrNull()

    fun packSkillFiles(fileStore: SkillFileStore): Map<String, ByteArray> {
        val out = linkedMapOf<String, ByteArray>()
        fileStore.listSkillSlugs().forEach { slug ->
            fileStore.readSkillMarkdown(slug)?.let { skillMd ->
                out["$SKILL_ZIP_PREFIX$slug/SKILL.md"] = skillMd.toByteArray(Charsets.UTF_8)
            }
            fileStore.listReferenceFiles(slug).forEach { refName ->
                fileStore.readReferenceFile(slug, refName)?.let { refContent ->
                    out["$SKILL_ZIP_PREFIX$slug/references/$refName"] = refContent.toByteArray(Charsets.UTF_8)
                }
            }
        }
        return out
    }

    fun unpackSkillFiles(
        entries: Map<String, ByteArray>,
        fileStore: SkillFileStore,
        replaceAll: Boolean
    ): Int {
        if (replaceAll) {
            fileStore.deleteAll()
        }
        var written = 0
        entries.forEach { (rawPath, bytes) ->
            val rel = rawPath.replace('\\', '/').trimStart('/')
            if (!rel.startsWith(SKILL_ZIP_PREFIX)) return@forEach
            val sub = rel.removePrefix(SKILL_ZIP_PREFIX)
            val segments = sub.split('/').filter { it.isNotEmpty() }
            if (segments.any { it == ".." || it == "." }) return@forEach

            if (segments.size == 2 && segments[1].equals("SKILL.md", ignoreCase = true)) {
                val slug = fileStore.safeSlug(segments[0])
                val target = fileStore.skillMarkdownFileObject(slug)
                if (replaceAll || !target.exists()) {
                    fileStore.writeSkillMarkdown(slug, bytes.toString(Charsets.UTF_8))
                    written++
                }
            } else if (segments.size == 3 &&
                segments[1].equals("references", ignoreCase = true) &&
                segments[2].endsWith(".md", ignoreCase = true)
            ) {
                val slug = fileStore.safeSlug(segments[0])
                val fname = fileStore.safeFileName(segments[2])
                val target = fileStore.referenceFileObject(slug, fname)
                if (replaceAll || !target.exists()) {
                    fileStore.writeReferenceFile(slug, fname, bytes.toString(Charsets.UTF_8))
                    written++
                }
            }
        }
        return written
    }
}
