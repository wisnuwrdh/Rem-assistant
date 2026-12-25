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
import java.util.Locale
import java.util.concurrent.TimeUnit

data class LinkkuMetaResult(
    val title: String = "",
    val thumb: String = ""
)

class LinkkuMetaClient(
    private val httpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val bitmapCache = object : LruCache<String, Bitmap>(BITMAP_CACHE_MAX_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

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

        val initialCheck = UrlSafetyFilter.validatePublicHttpUrl(url) as? UrlValidationResult.Safe
            ?: return@withContext null
        var currentUrl = initialCheck.normalizedUrl

        for (hop in 0..MAX_REDIRECT_HOPS) {
            val outcome = runCatching {
                val req = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android) EcosystemKuLinkku/1.0")
                    .header("Accept", "image/*,*/*;q=0.5")
                    .get()
                    .build()
                safeUrlClient.newCall(req).execute().use { resp ->
                    if (isRedirectStatus(resp.code)) {
                        val nextUrl = resolveSafeRedirectUrl(currentUrl, resp.header("Location"))
                            ?: return@use RedirectOrBitmap.Done(null)
                        return@use RedirectOrBitmap.Redirect(nextUrl)
                    }
                    if (!resp.isSuccessful) return@use RedirectOrBitmap.Done(null)
                    if (!isAllowedImageContentType(resp.header("Content-Type"))) {
                        return@use RedirectOrBitmap.Done(null)
                    }
                    val body = resp.body ?: return@use RedirectOrBitmap.Done(null)
                    if (body.contentLength() > MAX_IMAGE_BYTES.toLong()) {
                        return@use RedirectOrBitmap.Done(null)
                    }
                    val bytes = readBoundedBytesOrNull(body.source(), MAX_IMAGE_BYTES)
                        ?: return@use RedirectOrBitmap.Done(null)
                    if (bytes.isEmpty()) return@use RedirectOrBitmap.Done(null)

                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                        return@use RedirectOrBitmap.Done(null)
                    }
                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = computeInSampleSize(
                            bounds.outWidth,
                            bounds.outHeight,
                            TARGET_THUMB_MAX_PX
                        )
                    }
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                    RedirectOrBitmap.Done(bmp)
                }
            }.getOrElse {
                return@withContext null
            }

            when (outcome) {
                is RedirectOrBitmap.Done -> {
                    val bmp = outcome.bitmap ?: return@withContext null
                    bitmapCache.put(url, bmp)
                    return@withContext bmp
                }
                is RedirectOrBitmap.Redirect -> {
                    if (hop >= MAX_REDIRECT_HOPS) return@withContext null
                    currentUrl = outcome.targetUrl
                }
            }
        }
        null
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

    private sealed interface RedirectOrSummary {
        data class Redirect(val targetUrl: String) : RedirectOrSummary
        data class Summary(val summary: LinkkuPageSummary) : RedirectOrSummary
    }

    private sealed interface RedirectOrBitmap {
        data class Redirect(val targetUrl: String) : RedirectOrBitmap
        data class Done(val bitmap: Bitmap?) : RedirectOrBitmap
    }

    companion object {
        private const val MAX_REDIRECT_HOPS = 3
        const val MAX_IMAGE_BYTES = 4 * 1024 * 1024
        const val TARGET_THUMB_MAX_PX = 512
        const val BITMAP_CACHE_MAX_KB = 8 * 1024
        private val YOUTUBE_ID_REGEX =
            Regex("""(?:youtube\.com/watch\?v=|youtu\.be/|youtube\.com/shorts/)([a-zA-Z0-9_-]{11})""")

        internal fun isRedirectStatus(code: Int): Boolean {
            return code == 301 || code == 302 || code == 303 || code == 307 || code == 308
        }

        internal fun isAllowedImageContentType(contentType: String?): Boolean {
            val mime = contentType
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase(Locale.ROOT)
                .orEmpty()
            return mime.isEmpty() || mime.startsWith("image/")
        }

        internal fun computeInSampleSize(
            srcWidth: Int,
            srcHeight: Int,
            maxDimPx: Int = TARGET_THUMB_MAX_PX
        ): Int {
            if (srcWidth <= 0 || srcHeight <= 0 || maxDimPx <= 0) return 1
            val largest = maxOf(srcWidth, srcHeight)
            var inSampleSize = 1
            while ((largest / inSampleSize) > maxDimPx && inSampleSize < (1 shl 30)) {
                inSampleSize *= 2
            }
            return inSampleSize
        }

        internal fun readBoundedBytesOrNull(
            source: BufferedSource?,
            maxBytes: Int = MAX_IMAGE_BYTES
        ): ByteArray? {
            if (source == null || maxBytes <= 0) return null
            val buffer = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var total = 0L
            while (true) {
                val remaining = maxBytes.toLong() - total
                // Read up to remaining + 1 bytes so overflow is detected without draining the stream.
                val toRead = minOf(buffer.size.toLong(), remaining + 1L).toInt()
                val read = source.read(buffer, 0, toRead)
                if (read <= 0) break
                total += read
                if (total > maxBytes.toLong()) return null
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }

        internal fun resolveSafeRedirectUrl(
            currentUrl: String,
            locationHeader: String?,
            hostResolver: (String) -> Array<InetAddress> = { InetAddress.getAllByName(it) }
        ): String? {
            val location = locationHeader?.trim().orEmpty()
            if (location.isEmpty()) return null
            val resolved = runCatching { URL(URL(currentUrl), location).toString() }.getOrNull()
                ?: return null
            val validated = UrlSafetyFilter.validatePublicHttpUrl(resolved, hostResolver)
            return (validated as? UrlValidationResult.Safe)?.normalizedUrl
        }

        internal fun extractYoutubeId(url: String): String? {
            return YOUTUBE_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
        }
    }
}
