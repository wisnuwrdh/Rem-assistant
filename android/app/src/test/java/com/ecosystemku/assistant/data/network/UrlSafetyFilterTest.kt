package com.ecosystemku.assistant.data.network

import java.net.InetAddress
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlSafetyFilterTest {

    private fun fakePublicResolver(@Suppress("UNUSED_PARAMETER") host: String): Array<InetAddress> {
        return arrayOf(InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 216.toByte(), 34)))
    }

    @Test
    fun blocksLocalhostPrivateIpsMetadataAndUnsafeSchemes() {
        val blockedInputs = listOf(
            "",
            "javascript:alert(1)",
            "file:///etc/passwd",
            "ftp://example.com/file",
            "http://user:pass@example.com/",
            "http://localhost/admin",
            "https://sub.localhost/api",
            "http://printer.local/status",
            "http://service.internal/health",
            "http://127.0.0.1:8080/test",
            "http://10.0.0.5/secret",
            "http://172.16.0.1/panel",
            "http://172.31.255.254/",
            "http://192.168.1.1/router",
            "http://169.254.169.254/latest/meta-data/",
            "http://100.64.0.1/",
            "http://0.0.0.0/",
            "http://[::1]:3000/",
            "http://[fe80::1]/",
            "http://[fc00::1]/"
        )

        blockedInputs.forEach { raw ->
            val res = UrlSafetyFilter.validatePublicHttpUrl(raw) { host ->
                when {
                    host == "127.0.0.1" -> arrayOf(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
                    host == "10.0.0.5" -> arrayOf(InetAddress.getByAddress(byteArrayOf(10, 0, 0, 5)))
                    host == "172.16.0.1" -> arrayOf(InetAddress.getByAddress(byteArrayOf(172.toByte(), 16, 0, 1)))
                    host == "172.31.255.254" -> arrayOf(InetAddress.getByAddress(byteArrayOf(172.toByte(), 31, 255.toByte(), 254.toByte())))
                    host == "192.168.1.1" -> arrayOf(InetAddress.getByAddress(byteArrayOf(192.toByte(), 168.toByte(), 1, 1)))
                    host == "169.254.169.254" -> arrayOf(InetAddress.getByAddress(byteArrayOf(169.toByte(), 254.toByte(), 169.toByte(), 254.toByte())))
                    host == "100.64.0.1" -> arrayOf(InetAddress.getByAddress(byteArrayOf(100, 64, 0, 1)))
                    host == "0.0.0.0" -> arrayOf(InetAddress.getByAddress(byteArrayOf(0, 0, 0, 0)))
                    host == "::1" -> arrayOf(InetAddress.getByName("::1"))
                    host == "fe80::1" -> arrayOf(InetAddress.getByName("fe80::1"))
                    host == "fc00::1" -> arrayOf(InetAddress.getByName("fc00::1"))
                    else -> fakePublicResolver(host)
                }
            }
            assertTrue("Expected $raw to be rejected, got $res", res is UrlValidationResult.Rejected)
        }
    }

    @Test
    fun blocksDomainWhenDnsResolvesToMixedPublicAndPrivateIp() {
        val res = UrlSafetyFilter.validatePublicHttpUrl("https://rebind.example.com/data") {
            arrayOf(
                InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 216.toByte(), 34)),
                InetAddress.getByAddress(byteArrayOf(192.toByte(), 168.toByte(), 0, 10))
            )
        }
        assertTrue(res is UrlValidationResult.Rejected)
    }

    @Test
    fun rejectsUnresolvableHostsAndAllowsPublicHosts() {
        val missing = UrlSafetyFilter.validatePublicHttpUrl("https://nonexistent.example.invalid") {
            throw UnknownHostException("nxdomain")
        }
        assertTrue(missing is UrlValidationResult.Rejected)

        val ok = UrlSafetyFilter.validatePublicHttpUrl("example.com/artikel?id=1", ::fakePublicResolver)
        assertTrue(ok is UrlValidationResult.Safe)
        val safe = ok as UrlValidationResult.Safe
        assertEquals("https://example.com/artikel?id=1", safe.normalizedUrl)
        assertEquals("example.com", safe.host)

        val okV6 = UrlSafetyFilter.validatePublicHttpUrl("https://ipv6.example.com") {
            arrayOf(InetAddress.getByName("2606:2800:220:1:248:1893:25c8:1946"))
        }
        assertTrue(okV6 is UrlValidationResult.Safe)
    }

    @Test
    fun extractReadableSummaryParsesTitleDescriptionStripsScriptsAndTruncates() {
        val longParagraph = "Ini kalimat artikel yang cukup panjang untuk menguji ekstraksi konten utama. ".repeat(60)
        val html = """
            <html>
              <head>
                <title>Fallback Title</title>
                <meta property="og:title" content="Belajar Kotlin &amp; Compose &#39;Modern&#39;">
                <meta name="description" content="Panduan ringkas membangun aplikasi Android.">
                <style>.hidden { display: none; }</style>
              </head>
              <body>
                <nav>Menu Utama | Login</nav>
                <script>console.log("ignore secret js");</script>
                <article>
                  <h1>Judul Artikel</h1>
                  <p>Paragraf pembuka tentang Kotlin Multiplatform &mdash; sangat praktis.</p>
                  <p>$longParagraph</p>
                </article>
                <footer>Hak Cipta 2026</footer>
              </body>
            </html>
        """.trimIndent()

        val summary = UrlSafetyFilter.extractReadableSummary("https://example.com/post", html)
        assertNull(summary.error)
        assertTrue(summary.isSuccess)
        assertEquals("Belajar Kotlin & Compose 'Modern'", summary.title)
        assertEquals("Panduan ringkas membangun aplikasi Android.", summary.description)
        assertTrue(summary.excerpt.contains("Judul Artikel"))
        assertTrue(summary.excerpt.contains("Paragraf pembuka tentang Kotlin Multiplatform - sangat praktis."))
        assertFalse(summary.excerpt.contains("ignore secret js"))
        assertFalse(summary.excerpt.contains("display: none"))
        assertFalse(summary.excerpt.contains("Menu Utama"))
        assertTrue(summary.excerpt.length <= UrlSafetyFilter.MAX_EXCERPT_CHARS)
    }
}
