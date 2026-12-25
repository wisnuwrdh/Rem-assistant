package com.ecosystemku.assistant.data.network

import java.net.InetAddress
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkkuMetaClientHelpersTest {

    private fun fakePublicResolver(@Suppress("UNUSED_PARAMETER") host: String): Array<InetAddress> {
        return arrayOf(InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 216.toByte(), 34)))
    }

    @Test
    fun computeInSampleSize_returnsSmallestPowerOfTwoFittingTargetMaxDim() {
        assertEquals(1, LinkkuMetaClient.computeInSampleSize(400, 300, 512))
        assertEquals(2, LinkkuMetaClient.computeInSampleSize(1000, 800, 512))
        assertEquals(4, LinkkuMetaClient.computeInSampleSize(1200, 800, 512))
        assertEquals(8, LinkkuMetaClient.computeInSampleSize(4000, 3000, 512))
        assertEquals(1, LinkkuMetaClient.computeInSampleSize(0, 0, 512))
    }

    @Test
    fun computeInSampleSize_handlesEdgeAndPortraitDimensions() {
        assertEquals(1, LinkkuMetaClient.computeInSampleSize(512, 512, 512))
        assertEquals(2, LinkkuMetaClient.computeInSampleSize(512, 1000, 512))
        assertEquals(8, LinkkuMetaClient.computeInSampleSize(512, 4000, 512))
        assertEquals(1, LinkkuMetaClient.computeInSampleSize(-10, 800, 512))
        assertEquals(1, LinkkuMetaClient.computeInSampleSize(800, -10, 512))
        assertEquals(1, LinkkuMetaClient.computeInSampleSize(4000, 3000, 0))
        assertEquals(1, LinkkuMetaClient.computeInSampleSize(4000, 3000, -5))
        assertEquals(1, LinkkuMetaClient.computeInSampleSize(400, 300))
    }

    @Test
    fun readBoundedBytesOrNull_rejectsPayloadExceedingCap() {
        val ok = Buffer().write(ByteArray(1024))
        assertEquals(1024, LinkkuMetaClient.readBoundedBytesOrNull(ok, 1024)?.size)
        val tooLarge = Buffer().write(ByteArray(1025))
        assertNull(LinkkuMetaClient.readBoundedBytesOrNull(tooLarge, 1024))
    }

    @Test
    fun readBoundedBytesOrNull_preservesExactBytesAndStopsReadingEarly() {
        val payload = ByteArray(1024) { (it % 127).toByte() }
        val exact = LinkkuMetaClient.readBoundedBytesOrNull(Buffer().write(payload), 1024)
        assertArrayEquals(payload, exact)

        val multiChunkExact = ByteArray(20_000) { (it % 127).toByte() }
        val exactResult = LinkkuMetaClient.readBoundedBytesOrNull(Buffer().write(multiChunkExact), 20_000)
        assertArrayEquals(multiChunkExact, exactResult)

        val multiChunkOverflow = Buffer().write(ByteArray(25_000))
        assertNull(LinkkuMetaClient.readBoundedBytesOrNull(multiChunkOverflow, 20_000))
        // Stops as soon as byte 20_001 is observed rather than draining the full body.
        assertEquals(4_999L, multiChunkOverflow.size)

        assertNull(LinkkuMetaClient.readBoundedBytesOrNull(null, 1024))
        assertNull(LinkkuMetaClient.readBoundedBytesOrNull(Buffer().write(ByteArray(16)), 0))
        assertNull(LinkkuMetaClient.readBoundedBytesOrNull(Buffer().write(ByteArray(16)), -1))
        assertEquals(0, LinkkuMetaClient.readBoundedBytesOrNull(Buffer(), 1024)?.size)
    }

    @Test
    fun isAllowedImageContentType_acceptsImageAndBlankRejectsHtml() {
        assertTrue(LinkkuMetaClient.isAllowedImageContentType("image/jpeg; charset=utf-8"))
        assertTrue(LinkkuMetaClient.isAllowedImageContentType("IMAGE/PNG"))
        assertTrue(LinkkuMetaClient.isAllowedImageContentType(""))
        assertTrue(LinkkuMetaClient.isAllowedImageContentType("   "))
        assertTrue(LinkkuMetaClient.isAllowedImageContentType(null))
        assertFalse(LinkkuMetaClient.isAllowedImageContentType("text/html"))
        assertFalse(LinkkuMetaClient.isAllowedImageContentType("application/octet-stream"))
        assertFalse(LinkkuMetaClient.isAllowedImageContentType("text/plain; fallback=image/png"))
    }

    @Test
    fun isRedirectStatus_matchesStandardRedirectCodesOnly() {
        assertTrue(LinkkuMetaClient.isRedirectStatus(301))
        assertTrue(LinkkuMetaClient.isRedirectStatus(302))
        assertTrue(LinkkuMetaClient.isRedirectStatus(303))
        assertTrue(LinkkuMetaClient.isRedirectStatus(307))
        assertTrue(LinkkuMetaClient.isRedirectStatus(308))
        assertFalse(LinkkuMetaClient.isRedirectStatus(200))
        assertFalse(LinkkuMetaClient.isRedirectStatus(304))
        assertFalse(LinkkuMetaClient.isRedirectStatus(404))
        assertFalse(LinkkuMetaClient.isRedirectStatus(500))
    }

    @Test
    fun resolveSafeRedirectUrl_blocksPrivateIpAndLocalhostTargets() {
        // Review Focus #1: SSRF redirect bypass
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "http://127.0.0.1/secret.png"))
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "http://169.254.169.254/latest/meta-data"))
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "file:///etc/passwd"))
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "http://localhost/admin.png"))
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "//127.0.0.1/secret.png"))
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "http://[::1]/secret.png"))
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "http://user:pass@example.com/a.png"))
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "javascript:alert(1)"))
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", null))
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", ""))
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "   "))
        assertNull(LinkkuMetaClient.resolveSafeRedirectUrl("", "/cdn/thumb.webp", ::fakePublicResolver))
        assertNull(
            LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "https://rebind.example.com/img.png") {
                arrayOf(
                    InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 216.toByte(), 34)),
                    InetAddress.getByAddress(byteArrayOf(192.toByte(), 168.toByte(), 1, 10))
                )
            }
        )
        assertEquals(
            "https://example.com/cdn/thumb.webp",
            LinkkuMetaClient.resolveSafeRedirectUrl("https://example.com/a.jpg", "/cdn/thumb.webp", ::fakePublicResolver)
        )
        assertEquals(
            "https://cdn.example.com/thumb.webp?w=512",
            LinkkuMetaClient.resolveSafeRedirectUrl(
                "https://example.com/a.jpg",
                "https://cdn.example.com/thumb.webp?w=512",
                ::fakePublicResolver
            )
        )
    }

    @Test
    fun extractYoutubeId_parsesWatchShortAndYoutuBe() {
        assertEquals("dQw4w9WgXcQ", LinkkuMetaClient.extractYoutubeId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", LinkkuMetaClient.extractYoutubeId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", LinkkuMetaClient.extractYoutubeId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(LinkkuMetaClient.extractYoutubeId("https://example.com/video"))
    }
}
