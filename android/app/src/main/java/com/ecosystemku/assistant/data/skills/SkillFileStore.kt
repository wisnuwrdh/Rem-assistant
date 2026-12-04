package com.ecosystemku.assistant.data.skills

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.Locale

class SkillFileStore(val skillsRootDir: File) {

    constructor(context: Context) : this(File(context.filesDir, "skills"))

    fun skillDir(slug: String): File {
        val clean = safeSlug(slug)
        return File(skillsRootDir, clean)
    }

    fun referencesDir(slug: String): File = File(skillDir(slug), "references")

    fun writeSkillMarkdown(slug: String, rawMarkdown: String): String {
        val cleanSlug = safeSlug(slug)
        val dir = skillDir(cleanSlug)
        if (!dir.exists()) dir.mkdirs()
        File(dir, "SKILL.md").writeText(rawMarkdown, Charsets.UTF_8)
        return cleanSlug
    }

    fun writeReferenceFile(slug: String, fileName: String, content: String): String {
        val cleanSlug = safeSlug(slug)
        val cleanFile = safeFileName(fileName)
        val refDir = referencesDir(cleanSlug)
        if (!refDir.exists()) refDir.mkdirs()
        File(refDir, cleanFile).writeText(content, Charsets.UTF_8)
        return cleanFile
    }

    fun readSkillMarkdown(slug: String): String? {
        val f = File(skillDir(slug), "SKILL.md")
        return if (f.isFile) runCatching { f.readText(Charsets.UTF_8) }.getOrNull() else null
    }

    fun readReferenceFile(slug: String, fileName: String): String? {
        val f = File(referencesDir(slug), safeFileName(fileName))
        return if (f.isFile) runCatching { f.readText(Charsets.UTF_8) }.getOrNull() else null
    }

    fun referenceFileObject(slug: String, fileName: String): File =
        File(referencesDir(slug), safeFileName(fileName))

    fun skillMarkdownFileObject(slug: String): File =
        File(skillDir(slug), "SKILL.md")

    fun listSkillSlugs(): List<String> {
        if (!skillsRootDir.isDirectory) return emptyList()
        return skillsRootDir.listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()
    }

    fun listReferenceFiles(slug: String): List<String> {
        val refDir = referencesDir(slug)
        if (!refDir.isDirectory) return emptyList()
        return refDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()
    }

    fun deleteReferenceFile(slug: String, fileName: String): Boolean {
        val f = File(referencesDir(slug), safeFileName(fileName))
        return if (f.exists()) f.delete() else false
    }

    fun deleteSkillDir(slug: String): Boolean {
        val dir = skillDir(slug)
        return if (dir.exists()) dir.deleteRecursively() else false
    }

    fun deleteAll() {
        if (skillsRootDir.exists()) {
            skillsRootDir.deleteRecursively()
        }
    }

    fun safeSlug(raw: String): String = SkillMarkdownParser.slugify(raw)

    fun safeFileName(raw: String): String {
        val leaf = raw.trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]+"), "-")
            .trim('-', '.')
        val base = leaf.removeSuffix(".md").removeSuffix(".MD").trim('-', '.')
        val finalBase = if (base.isBlank()) "referensi" else base.lowercase(Locale.ROOT)
        return "$finalBase.md"
    }

    companion object {
        fun sha256(text: String): String {
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest(text.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
