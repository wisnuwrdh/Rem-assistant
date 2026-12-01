package com.ecosystemku.assistant.data.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.BufferedSource
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class LinkkuMetaResult(
    val title: String = "",
    val thumb: String = ""
)

class LinkkuMetaClient(
    private val httpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val bitmapCache = object : LruCache<String, Bitmap>(48) {}

    private val safeUrlClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val addrs = Dns.SYSTEM.lookup(hostname)
                    if (addrs.any { !UrlSafetyFilter.isSafePublicAddress(it) }) {
                        throw UnknownHostException("Blocked non-public address for $hostname")
                    }
                    return addrs
                }
            })
            .build()
    }

    suspend fun fetchMetadata(rawUrl: String): LinkkuMetaResult = withContext(Dispatchers.IO) {
        val cleanUrl = rawUrl.trim()
        if (cleanUrl.isEmpty()) return@withContext LinkkuMetaResult()

        val ytId = extractYoutubeId(cleanUrl)
        if (ytId != null) {
            val ytThumb = "https://img.youtube.com/vi/$ytId/mqdefault.jpg"
            val ytTitle = runCatching {
                val encoded = URLEncoder.encode(cleanUrl, "UTF-8")
                val req = Request.Builder()
                    .url("https://www.youtube.com/oembed?url=$encoded&format=json")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) ""
                    else {
                        val body = resp.body?.string().orEmpty()
                        json.parseToJsonElement(body).jsonObject["title"]?.jsonPrimitive?.content.orEmpty()
                    }
                }
            }.getOrDefault("")
            return@withContext LinkkuMetaResult(title = ytTitle, thumb = ytThumb)
        }

        val validated = UrlSafetyFilter.validatePublicHttpUrl(cleanUrl) as? UrlValidationResult.Safe
            ?: return@withContext LinkkuMetaResult()

        runCatching {
            val req = Request.Builder()
                .url(validated.normalizedUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android) EcosystemKuLinkku/1.0")
                .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
                .get()
                .build()
            safeUrlClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use LinkkuMetaResult()
                val ctype = resp.header("Content-Type").orEmpty().lowercase()
                if (!ctype.contains("html") && ctype.isNotBlank()) return@use LinkkuMetaResult()
                val html = readBoundedUtf8(resp.body?.source(), 180_000)
                val ogTitle = UrlSafetyFilter.extractMeta(html, "property", "og:title")
                    .ifBlank { UrlSafetyFilter.extractMeta(html, "name", "twitter:title") }
                    .ifBlank { UrlSafetyFilter.extractTitleTag(html) }
                val rawThumb = UrlSafetyFilter.extractMeta(html, "property", "og:image")
                    .ifBlank { UrlSafetyFilter.extractMeta(html, "name", "twitter:image") }
                val resolvedThumb = if (rawThumb.isNotBlank()) {
                    runCatching { URL(URL(validated.normalizedUrl), rawThumb).toString() }.getOrDefault("")
                } else ""
                LinkkuMetaResult(title = ogTitle, thumb = resolvedThumb)
            }
        }.getOrDefault(LinkkuMetaResult())
    }

    suspend fun fetchReadableSummary(rawUrl: String): LinkkuPageSummary = withContext(Dispatchers.IO) {
        val initialCheck = UrlSafetyFilter.validatePublicHttpUrl(rawUrl)
        if (initialCheck is UrlValidationResult.Rejected) {
            return@withContext LinkkuPageSummary(url = rawUrl.trim(), error = initialCheck.reason)
        }
        var currentUrl = (initialCheck as UrlValidationResult.Safe).normalizedUrl

        for (hop in 0..MAX_REDIRECT_HOPS) {
            val outcome = runCatching {
                val req = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android) EcosystemKuLinkku/1.0")
                    .header("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.5")
                    .get()
                    .build()
                safeUrlClient.newCall(req).execute().use { resp ->
                    if (resp.code in 300..399) {
                        val location = resp.header("Location").orEmpty().trim()
                        if (location.isBlank()) {
                            return@use RedirectOrSummary.Summary(
                                LinkkuPageSummary(url = currentUrl, error = "Redirect tanpa alamat tujuan.")
                            )
                        }
                        val resolved = runCatching { URL(URL(currentUrl), location).toString() }.getOrNull()
                            ?: return@use RedirectOrSummary.Summary(
                                LinkkuPageSummary(url = currentUrl, error = "URL redirect tidak valid.")
                            )
                        return@use RedirectOrSummary.Redirect(resolved)
                    }
                    if (!resp.isSuccessful) {
                        return@use RedirectOrSummary.Summary(
                            LinkkuPageSummary(url = currentUrl, error = "Server mengembalikan HTTP ${resp.code}.")
                        )
                    }
                    val ctype = resp.header("Content-Type").orEmpty().lowercase()
                    val isPlain = ctype.contains("text/plain")
                    val isHtml = ctype.isBlank() || ctype.contains("html") || ctype.contains("xhtml")
                    if (!isHtml && !isPlain) {
                        return@use RedirectOrSummary.Summary(
                            LinkkuPageSummary(
                                url = currentUrl,
                                error = "Tipe konten ($ctype) bukan halaman teks/HTML."
                            )
                        )
                    }
                    val bodyText = readBoundedUtf8(resp.body?.source(), UrlSafetyFilter.MAX_HTML_BYTES)
                    if (bodyText.isBlank()) {
                        return@use RedirectOrSummary.Summary(
                            LinkkuPageSummary(url = currentUrl, error = "Halaman kosong atau tidak terbaca.")
                        )
                    }
                    val summary = if (isPlain) {
                        LinkkuPageSummary(
                            url = currentUrl,
                            excerpt = bodyText.take(UrlSafetyFilter.MAX_EXCERPT_CHARS).trim()
                        )
                    } else {
                        UrlSafetyFilter.extractReadableSummary(currentUrl, bodyText)
                    }
                    RedirectOrSummary.Summary(summary)
                }
            }.getOrElse { err ->
                return@withContext LinkkuPageSummary(
                    url = currentUrl,
                    error = err.message ?: "Gagal mengambil halaman web."
                )
            }

            when (outcome) {
                is RedirectOrSummary.Summary -> return@withContext outcome.summary
                is RedirectOrSummary.Redirect -> {
                    if (hop >= MAX_REDIRECT_HOPS) {
                        return@withContext LinkkuPageSummary(
                            url = currentUrl,
                            error = "Terlalu banyak redirect."
                        )
                    }
                    when (val nextCheck = UrlSafetyFilter.validatePublicHttpUrl(outcome.targetUrl)) {
                        is UrlValidationResult.Rejected -> {
                            return@withContext LinkkuPageSummary(url = outcome.targetUrl, error = nextCheck.reason)
                        }
                        is UrlValidationResult.Safe -> currentUrl = nextCheck.normalizedUrl
                    }
                }
            }
        }
        LinkkuPageSummary(url = currentUrl, error = "Terlalu banyak redirect.")
    }

    suspend fun loadBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        bitmapCache.get(url)?.let { return@withContext it }
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android) EcosystemKuLinkku/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                bitmapCache.put(url, bmp)
                bmp
            }
        }.getOrNull()
    }

    private fun readBoundedUtf8(source: BufferedSource?, maxBytes: Int): String {
        if (source == null) return ""
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buffer.size, maxBytes - total)
            val read = source.read(buffer, 0, toRead)
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray().toString(Charsets.UTF_8)
    }

    private fun extractYoutubeId(url: String): String? {
        val m = Regex("""(?:youtube\.com/watch\?v=|youtu\.be/|youtube\.com/shorts/)([a-zA-Z0-9_-]{11})""").find(url)
        return m?.groupValues?.getOrNull(1)
    }

    private sealed interface RedirectOrSummary {
        data class Redirect(val targetUrl: String) : RedirectOrSummary
        data class Summary(val summary: LinkkuPageSummary) : RedirectOrSummary
    }

    companion object {
        private const val MAX_REDIRECT_HOPS = 3
    }
}
