package com.ecosystemku.assistant.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemArtifactHelperTest {

    @Test
    fun resolveArtifactDetectsSvgAndHtmlAndIgnoresOtherLanguages() {
        val svg = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
              <title>Kucing Oranye</title>
              <circle cx="50" cy="50" r="40" fill="orange"/>
            </svg>
        """.trimIndent()

        val svgSpec = RemArtifactHelper.resolveArtifact("svg", svg)
        assertNotNull(svgSpec)
        assertEquals(RemArtifactKind.SVG, svgSpec?.kind)
        assertEquals("Kucing Oranye", svgSpec?.title)
        assertEquals("kucing_oranye.svg", svgSpec?.fileName)
        assertTrue(RemArtifactHelper.isPreviewReady(svgSpec!!))

        val xmlSvg = RemArtifactHelper.resolveArtifact("xml", svg)
        assertEquals(RemArtifactKind.SVG, xmlSvg?.kind)

        val bareSvg = RemArtifactHelper.resolveArtifact("", svg)
        assertEquals(RemArtifactKind.SVG, bareSvg?.kind)

        val html = "<!DOCTYPE html><html><head><title>Kalkulator Mini!</title></head><body><h1>Hi</h1></body></html>"
        val htmlSpec = RemArtifactHelper.resolveArtifact("html", html)
        assertNotNull(htmlSpec)
        assertEquals(RemArtifactKind.HTML, htmlSpec?.kind)
        assertEquals("Kalkulator Mini!", htmlSpec?.title)
        assertEquals("kalkulator_mini.html", htmlSpec?.fileName)
        assertTrue(RemArtifactHelper.isPreviewReady(htmlSpec!!))

        assertEquals(RemArtifactKind.HTML, RemArtifactHelper.resolveArtifact("htm", "<div>Halo</div>")?.kind)
        assertEquals(RemArtifactKind.HTML, RemArtifactHelper.resolveArtifact("", html)?.kind)

        assertNull(RemArtifactHelper.resolveArtifact("kotlin", "fun main() {}"))
        assertNull(RemArtifactHelper.resolveArtifact("python", "print('hi')"))
        assertNull(RemArtifactHelper.resolveArtifact("xml", "<config><item/></config>"))
        assertNull(RemArtifactHelper.resolveArtifact("svg", "   "))
    }

    @Test
    fun isPreviewReadyDetectsIncompleteStreamingMarkup() {
        val partialSvg = RemArtifactHelper.resolveArtifact("svg", "<svg viewBox=\"0 0 100 100\"><circle cx=\"50\"")
        assertNotNull(partialSvg)
        assertFalse(RemArtifactHelper.isPreviewReady(partialSvg!!))

        val partialHtml = RemArtifactHelper.resolveArtifact("html", "<!DOCTYPE html><html><body><p>halo")
        assertNotNull(partialHtml)
        assertFalse(RemArtifactHelper.isPreviewReady(partialHtml!!))
    }

    @Test
    fun buildPreviewHtmlSanitizesSvgAndInjectsStrictCsp() {
        val evilSvg = """
            <svg xmlns="http://www.w3.org/2000/svg" onload="alert(1)">
              <script>alert('xss')</script>
              <rect width="100" height="100" onclick="hack()"/>
            </svg>
        """.trimIndent()
        val spec = RemArtifactHelper.resolveArtifact("svg", evilSvg)!!
        val html = RemArtifactHelper.buildPreviewHtml(spec, darkBackdrop = true)

        assertTrue(html.contains("Content-Security-Policy"))
        assertTrue(html.contains("default-src 'none'"))
        assertFalse(html.contains("<script", ignoreCase = true))
        assertFalse(html.contains("onload=", ignoreCase = true))
        assertFalse(html.contains("onclick=", ignoreCase = true))
        assertTrue(html.contains("svg[viewBox]"))
        assertTrue(html.contains("background-image:"))
        assertFalse(html.contains("92vh"))
        assertFalse(html.contains("svg:not([viewBox])"))
    }

    @Test
    fun buildPreviewHtmlInjectsOfflineCspIntoHtmlDocumentAndFragment() {
        val docSpec = RemArtifactHelper.resolveArtifact(
            "html",
            "<!DOCTYPE html><html><head><title>Demo</title></head><body><p>Harga \$100</p></body></html>"
        )!!
        val docHtml = RemArtifactHelper.buildPreviewHtml(docSpec, darkBackdrop = false)
        assertTrue(docHtml.contains("Content-Security-Policy"))
        assertTrue(docHtml.contains("Harga \$100"))

        val fragSpec = RemArtifactHelper.resolveArtifact("html", "<div>Fragment</div>")!!
        val fragHtml = RemArtifactHelper.buildPreviewHtml(fragSpec, darkBackdrop = false)
        assertTrue(fragHtml.contains("Content-Security-Policy"))
        assertTrue(fragHtml.contains("<div>Fragment</div>"))
    }

    @Test
    fun isAllowedPreviewUrlAllowsOnlyDataAndBlobSchemes() {
        assertTrue(RemArtifactHelper.isAllowedPreviewUrl("data"))
        assertTrue(RemArtifactHelper.isAllowedPreviewUrl("BLOB"))
        assertFalse(RemArtifactHelper.isAllowedPreviewUrl("https"))
        assertFalse(RemArtifactHelper.isAllowedPreviewUrl("http"))
        assertFalse(RemArtifactHelper.isAllowedPreviewUrl("file"))
        assertFalse(RemArtifactHelper.isAllowedPreviewUrl("content"))
        assertFalse(RemArtifactHelper.isAllowedPreviewUrl(null))
    }
}
