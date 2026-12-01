package com.ecosystemku.assistant.data.network

import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.Locale

data class LinkkuPageSummary(
    val url: String,
    val title: String = "",
    val description: String = "",
    val excerpt: String = "",
    val error: String? = null
) {
    val isSuccess: Boolean
        get() = error == null && (title.isNotBlank() || description.isNotBlank() || excerpt.isNotBlank())
}

sealed class UrlValidationResult {
    data class Safe(val normalizedUrl: String, val host: String) : UrlValidationResult()
    data class Rejected(val reason: String) : UrlValidationResult()
}

/**
 * Pure-JVM SSRF protection and lightweight HTML readability extractor for explicit URL reading.
 */
object UrlSafetyFilter {
    const val MAX_HTML_BYTES = 200 * 1024
    const val MAX_EXCERPT_CHARS = 3_000

    private val SCHEME_PREFIX_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:""")
    private val SCRIPT_STYLE_COMMENT_REGEX = Regex(
        """<!--[\s\S]*?-->|<(script|style|noscript|svg|iframe|nav|header|footer|aside)\b[^>]*>[\s\S]*?</\1>""",
        RegexOption.IGNORE_CASE
    )
    private val ARTICLE_REGEX = Regex("""<article\b[^>]*>([\s\S]*?)</article>""", RegexOption.IGNORE_CASE)
    private val MAIN_REGEX = Regex("""<main\b[^>]*>([\s\S]*?)</main>""", RegexOption.IGNORE_CASE)
    private val BODY_REGEX = Regex("""<body\b[^>]*>([\s\S]*?)</body>""", RegexOption.IGNORE_CASE)
    private val BLOCK_BREAK_REGEX = Regex(
        """</?(?:p|div|br|li|h[1-6]|tr|blockquote|section|article|pre)\b[^>]*>""",
        RegexOption.IGNORE_CASE
    )
    private val ANY_TAG_REGEX = Regex("""<[^>]+>""")
    private val NUMERIC_DEC_ENTITY_REGEX = Regex("""&#(\d{1,6});""")
    private val NUMERIC_HEX_ENTITY_REGEX = Regex("""&#x([0-9a-fA-F]{1,6});""")

    fun validatePublicHttpUrl(
        rawUrl: String,
        hostResolver: (String) -> Array<InetAddress> = { InetAddress.getAllByName(it) }
    ): UrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Rejected("URL kosong.")
        }

        val normalized = when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            SCHEME_PREFIX_REGEX.containsMatchIn(trimmed) ->
                return UrlValidationResult.Rejected("Hanya URL http/https yang diizinkan.")
            else -> "https://$trimmed"
        }

        val uri = runCatching { URI(normalized) }.getOrNull()
            ?: return UrlValidationResult.Rejected("Format URL tidak valid.")

        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return UrlValidationResult.Rejected("Hanya skema http/https yang diizinkan.")
        }

        if (!uri.rawUserInfo.isNullOrBlank()) {
            return UrlValidationResult.Rejected("URL dengan kredensial userinfo tidak diizinkan.")
        }

        val rawHost = uri.host?.trim()?.removePrefix("[")?.removeSuffix("]")?.trimEnd('.')
            .orEmpty()
        if (rawHost.isBlank()) {
            return UrlValidationResult.Rejected("Host URL tidak valid.")
        }

        val hostLower = rawHost.lowercase(Locale.ROOT)
        if (isBlockedHostName(hostLower)) {
            return UrlValidationResult.Rejected("Akses ke host lokal/internal ($rawHost) diblokir.")
        }

        val addresses = try {
            hostResolver(rawHost)
        } catch (_: UnknownHostException) {
            return UrlValidationResult.Rejected("Host \"$rawHost\" tidak ditemukan.")
        } catch (_: SecurityException) {
            return UrlValidationResult.Rejected("Resolusi host \"$rawHost\" ditolak.")
        } catch (_: Exception) {
            return UrlValidationResult.Rejected("Gagal memverifikasi host \"$rawHost\".")
        }

        if (addresses.isEmpty()) {
            return UrlValidationResult.Rejected("Host \"$rawHost\" tidak memiliki alamat IP valid.")
        }

        if (addresses.any { !isSafePublicAddress(it) }) {
            return UrlValidationResult.Rejected("Akses ke alamat IP privat/lokal ($rawHost) diblokir demi keamanan.")
        }

        return UrlValidationResult.Safe(normalizedUrl = uri.toASCIIString(), host = rawHost)
    }

    fun isBlockedHostName(hostLower: String): Boolean {
        return hostLower == "localhost" ||
            hostLower.endsWith(".localhost") ||
            hostLower.endsWith(".local") ||
            hostLower.endsWith(".internal") ||
            hostLower.endsWith(".localdomain") ||
            hostLower == "ip6-localhost" ||
            hostLower == "ip6-loopback" ||
            hostLower == "0.0.0.0"
    }

    fun isSafePublicAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
        ) {
            return false
        }

        val bytes = addr.address
        return when (bytes.size) {
            4 -> isSafePublicIpv4(bytes)
            16 -> isSafePublicIpv6(bytes)
            else -> false
        }
    }

    private fun isSafePublicIpv4(b: ByteArray): Boolean {
        val b0 = b[0].toInt() and 0xFF
        val b1 = b[1].toInt() and 0xFF
        val b2 = b[2].toInt() and 0xFF

        return when {
            b0 == 0 -> false // 0.0.0.0/8 "this network"
            b0 == 10 -> false // 10.0.0.0/8 RFC1918
            b0 == 100 && b1 in 64..127 -> false // 100.64.0.0/10 CGNAT
            b0 == 127 -> false // 127.0.0.0/8 loopback
            b0 == 169 && b1 == 254 -> false // 169.254.0.0/16 link-local / cloud metadata
            b0 == 172 && b1 in 16..31 -> false // 172.16.0.0/12 RFC1918
            b0 == 192 && b1 == 0 && b2 == 0 -> false // 192.0.0.0/24 IETF protocol assignments
            b0 == 192 && b1 == 168 -> false // 192.168.0.0/16 RFC1918
            b0 == 198 && (b1 == 18 || b1 == 19) -> false // 198.18.0.0/15 benchmark
            b0 >= 224 -> false // 224.0.0.0/4 multicast + 240.0.0.0/4 reserved/broadcast
            else -> true
        }
    }

    private fun isSafePublicIpv6(b: ByteArray): Boolean {
        val b0 = b[0].toInt() and 0xFF
        val b1 = b[1].toInt() and 0xFF

        // Unique Local Address fc00::/7
        if ((b0 and 0xFE) == 0xFC) return false
        // Link-local fe80::/10
        if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return false
        // Site-local deprecated fec0::/10
        if (b0 == 0xFE && (b1 and 0xC0) == 0xC0) return false

        // All-zero (::) or ::1 loopback
        val allZeroPrefix15 = (0..14).all { b[it].toInt() == 0 }
        if (allZeroPrefix15 && (b[15].toInt() == 0 || b[15].toInt() == 1)) return false

        // IPv4-mapped IPv6 ::ffff:0:0/96
        val isV4Mapped = (0..9).all { b[it].toInt() == 0 } &&
            (b[10].toInt() and 0xFF) == 0xFF &&
            (b[11].toInt() and 0xFF) == 0xFF
        if (isV4Mapped) {
            val v4 = byteArrayOf(b[12], b[13], b[14], b[15])
            return isSafePublicIpv4(v4)
        }

        return true
    }

    fun extractReadableSummary(url: String, rawHtml: String): LinkkuPageSummary {
        val html = rawHtml.take(MAX_HTML_BYTES)
        val title = extractMeta(html, "property", "og:title")
            .ifBlank { extractMeta(html, "name", "twitter:title") }
            .ifBlank { extractTitleTag(html) }

        val description = extractMeta(html, "name", "description")
            .ifBlank { extractMeta(html, "property", "og:description") }
            .ifBlank { extractMeta(html, "name", "twitter:description") }

        val articleBody = ARTICLE_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?.let(::htmlToReadableText)
            ?.takeIf { it.length >= 120 }
        val mainBody = if (articleBody == null) {
            MAIN_REGEX.find(html)?.groupValues?.getOrNull(1)
                ?.let(::htmlToReadableText)
                ?.takeIf { it.length >= 120 }
        } else null
        val fullBody = if (articleBody == null && mainBody == null) {
            val bodySlice = BODY_REGEX.find(html)?.groupValues?.getOrNull(1) ?: html
            htmlToReadableText(bodySlice)
        } else null

        val excerpt = (articleBody ?: mainBody ?: fullBody.orEmpty()).take(MAX_EXCERPT_CHARS).trim()
        return LinkkuPageSummary(
            url = url,
            title = title,
            description = description,
            excerpt = excerpt
        )
    }

    fun htmlToReadableText(rawFragment: String): String {
        val withoutScripts = SCRIPT_STYLE_COMMENT_REGEX.replace(rawFragment, " ")
        val withBreaks = BLOCK_BREAK_REGEX.replace(withoutScripts, "\n")
        val withoutTags = ANY_TAG_REGEX.replace(withBreaks, " ")
        val decoded = decodeHtml(withoutTags)
        return decoded
            .lineSequence()
            .map { it.replace(Regex("""[ \t\r\u00A0]+"""), " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .take(MAX_EXCERPT_CHARS)
            .trim()
    }

    fun extractMeta(html: String, attr: String, name: String): String {
        val esc = Regex.escape(name)
        val r1 = Regex("""<meta[^>]+$attr=["']$esc["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val r2 = Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+$attr=["']$esc["']""", RegexOption.IGNORE_CASE)
        val raw = r1.find(html)?.groupValues?.getOrNull(1) ?: r2.find(html)?.groupValues?.getOrNull(1) ?: ""
        return decodeHtml(raw)
    }

    fun extractTitleTag(html: String): String {
        val m = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE).find(html)
        return decodeHtml(m?.groupValues?.getOrNull(1).orEmpty())
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun decodeHtml(s: String): String {
        if (s.isEmpty()) return ""
        var out = s.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&apos;", "'")
            .replace("&quot;", "\"")
            .replace("&nbsp;", " ")
            .replace("&mdash;", " - ")
            .replace("&ndash;", "-")
            .replace("&hellip;", "...")
        out = NUMERIC_DEC_ENTITY_REGEX.replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 32..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        out = NUMERIC_HEX_ENTITY_REGEX.replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 32..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        return out.trim()
    }
}
