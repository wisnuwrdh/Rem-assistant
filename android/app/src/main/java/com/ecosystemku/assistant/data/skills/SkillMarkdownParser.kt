package com.ecosystemku.assistant.data.skills

import java.util.Locale

data class ParsedSkillMarkdown(
    val name: String,
    val description: String,
    val triggers: List<String>,
    val modules: List<String>,
    val hasFrontmatter: Boolean,
    val body: String,
    val rawMarkdown: String,
    val negativeTriggers: List<String> = emptyList()
)

object SkillMarkdownParser {

    fun parse(rawMarkdown: String, fallbackSlug: String = ""): ParsedSkillMarkdown {
        val normalized = rawMarkdown.replace("\r\n", "\n")
        val trimmedStart = normalized.trimStart()
        if (!trimmedStart.startsWith("---\n") && trimmedStart != "---") {
            return ParsedSkillMarkdown(
                name = fallbackSlug,
                description = "",
                triggers = emptyList(),
                modules = emptyList(),
                hasFrontmatter = false,
                body = normalized.trim(),
                rawMarkdown = normalized,
                negativeTriggers = emptyList()
            )
        }

        val closeIdx = trimmedStart.indexOf("\n---", startIndex = 3)
        if (closeIdx < 0) {
            return ParsedSkillMarkdown(
                name = fallbackSlug,
                description = "",
                triggers = emptyList(),
                modules = emptyList(),
                hasFrontmatter = false,
                body = normalized.trim(),
                rawMarkdown = normalized,
                negativeTriggers = emptyList()
            )
        }

        val yamlBlock = trimmedStart.substring(4, closeIdx)
        val afterClose = (closeIdx + 4).coerceAtMost(trimmedStart.length)
        val body = trimmedStart.substring(afterClose).trim()

        var name = ""
        var description = ""
        val triggers = mutableListOf<String>()
        val negativeTriggers = mutableListOf<String>()
        val modules = mutableListOf<String>()
        var currentListKey: String? = null

        yamlBlock.lines().forEach { rawLine ->
            val line = rawLine.trimEnd()
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach

            if (currentListKey != null && trimmed.startsWith("- ")) {
                val item = unquote(trimmed.removePrefix("- ").trim())
                if (item.isNotEmpty()) {
                    when (currentListKey) {
                        "triggers" -> triggers.add(item)
                        "negative_triggers" -> negativeTriggers.add(item)
                        "modules" -> modules.add(item.lowercase(Locale.ROOT))
                    }
                }
                return@forEach
            }

            val colonIdx = trimmed.indexOf(':')
            if (colonIdx <= 0) {
                currentListKey = null
                return@forEach
            }

            val key = trimmed.substring(0, colonIdx).trim().lowercase(Locale.ROOT)
            val rawValue = trimmed.substring(colonIdx + 1).trim()
            currentListKey = null

            when (key) {
                "name", "title" -> if (name.isBlank()) name = unquote(rawValue)
                "description" -> description = unquote(rawValue)
                "triggers", "trigger", "keywords" -> {
                    if (rawValue.isEmpty()) {
                        currentListKey = "triggers"
                    } else {
                        triggers.addAll(parseInlineList(rawValue))
                    }
                }
                "negative_triggers", "negative_trigger", "exclude_triggers", "exclude_trigger", "anti_triggers", "anti_trigger" -> {
                    if (rawValue.isEmpty()) {
                        currentListKey = "negative_triggers"
                    } else {
                        negativeTriggers.addAll(parseInlineList(rawValue))
                    }
                }
                "modules", "module" -> {
                    if (rawValue.isEmpty()) {
                        currentListKey = "modules"
                    } else {
                        modules.addAll(parseInlineList(rawValue).map { it.lowercase(Locale.ROOT) })
                    }
                }
            }
        }

        return ParsedSkillMarkdown(
            name = name.ifBlank { fallbackSlug },
            description = description,
            triggers = triggers.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            modules = modules.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            hasFrontmatter = true,
            body = body,
            rawMarkdown = normalized,
            negativeTriggers = negativeTriggers.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        )
    }

    fun stripFrontmatter(rawMarkdown: String): String = parse(rawMarkdown).body

    fun buildRawMarkdown(
        slug: String,
        title: String,
        description: String,
        triggers: List<String>,
        modules: List<String>,
        body: String,
        negativeTriggers: List<String> = emptyList()
    ): String {
        val cleanName = title.trim().ifBlank { slug.trim() }.ifBlank { "skill" }
        val cleanDesc = description.replace("\n", " ").trim()
        val cleanTriggers = triggers.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanNegative = negativeTriggers.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanModules = modules.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.distinct()
        val cleanBody = body.replace("\r\n", "\n").trim()

        return buildString {
            append("---\n")
            append("name: ").append(yamlScalar(cleanName)).append('\n')
            if (cleanDesc.isNotEmpty()) {
                append("description: ").append(yamlScalar(cleanDesc)).append('\n')
            }
            if (cleanTriggers.isNotEmpty()) {
                append("triggers: [")
                append(cleanTriggers.joinToString(", ") { yamlScalar(it) })
                append("]\n")
            }
            if (cleanNegative.isNotEmpty()) {
                append("negative_triggers: [")
                append(cleanNegative.joinToString(", ") { yamlScalar(it) })
                append("]\n")
            }
            if (cleanModules.isNotEmpty()) {
                append("modules: [")
                append(cleanModules.joinToString(", ") { yamlScalar(it) })
                append("]\n")
            }
            append("---\n\n")
            append(cleanBody)
            append('\n')
        }
    }

    fun slugify(input: String): String {
        val normalized = input.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
        return normalized.ifBlank { "skill" }
    }

    private fun parseInlineList(rawValue: String): List<String> {
        val inner = rawValue.trim().let {
            if (it.startsWith("[") && it.endsWith("]")) it.substring(1, it.length - 1) else it
        }
        return inner.split(',')
            .map { unquote(it.trim()) }
            .filter { it.isNotEmpty() }
    }

    private fun unquote(value: String): String {
        if (value.length >= 2) {
            if ((value.startsWith("\"") && value.endsWith("\"")) ||
                (value.startsWith("'") && value.endsWith("'"))
            ) {
                return value.substring(1, value.length - 1).trim()
            }
        }
        return value.trim()
    }

    private fun yamlScalar(value: String): String {
        val needsQuotes = value.any { it in charArrayOf(':', '#', ',', '[', ']', '"', '\'') }
        return if (needsQuotes) {
            "\"" + value.replace("\"", "\\\"") + "\""
        } else {
            value
        }
    }
}
