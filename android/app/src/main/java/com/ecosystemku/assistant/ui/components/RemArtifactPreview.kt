package com.ecosystemku.assistant.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.SemanticWarning
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.TextSubtle
import com.ecosystemku.assistant.ui.theme.UiSans
import com.ecosystemku.assistant.ui.theme.isEcosystemLightTheme
import java.io.ByteArrayInputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class RemArtifactKind(
    val shortLabel: String,
    val defaultTitle: String,
    val fileExtension: String,
    val mimeType: String
) {
    SVG(
        shortLabel = "SVG",
        defaultTitle = "Gambar SVG",
        fileExtension = "svg",
        mimeType = "image/svg+xml"
    ),
    HTML(
        shortLabel = "HTML",
        defaultTitle = "Halaman HTML",
        fileExtension = "html",
        mimeType = "text/html"
    )
}

data class RemArtifactSpec(
    val kind: RemArtifactKind,
    val title: String,
    val fileName: String,
    val lineCount: Int,
    val code: String
)

object RemArtifactHelper {
    private val SVG_OPEN_REGEX = Regex("""<svg\b""", RegexOption.IGNORE_CASE)
    private val HTML_DOC_START_REGEX = Regex("""^\s*(?:<!doctype\s+html\b|<html\b)""", RegexOption.IGNORE_CASE)
    private val TITLE_TAG_REGEX = Regex("""(?is)<title\b[^>]*>(.*?)</title>""")
    private val SCRIPT_PAIR_REGEX = Regex("""(?is)<script\b[^>]*>.*?</script\s*>""")
    private val SCRIPT_SELF_CLOSE_REGEX = Regex("""(?is)<script\b[^>]*/\s*>""")
    private val INLINE_HANDLER_REGEX = Regex("""(?is)\s+on[a-z]+\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)""")
    private val HEAD_OPEN_REGEX = Regex("""(?i)<head\b[^>]*>""")
    private val HTML_OPEN_REGEX = Regex("""(?i)<html\b[^>]*>""")
    private val FILE_SLUG_REGEX = Regex("""[^a-z0-9]+""")

    private const val SVG_CSP_META =
        """<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; img-src data:;">"""
    private const val HTML_CSP_META =
        """<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; img-src data: blob:; font-src data:; script-src 'unsafe-inline';">"""

    fun resolveArtifact(language: String, code: String): RemArtifactSpec? {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return null
        val lang = language.trim().lowercase(Locale.ROOT)

        val kind = when {
            lang == "svg" -> RemArtifactKind.SVG
            (lang == "xml" || lang.isEmpty()) &&
                SVG_OPEN_REGEX.containsMatchIn(trimmed) &&
                trimmed.contains("</svg>", ignoreCase = true) -> RemArtifactKind.SVG
            lang == "html" || lang == "htm" -> RemArtifactKind.HTML
            lang.isEmpty() && HTML_DOC_START_REGEX.containsMatchIn(trimmed) -> RemArtifactKind.HTML
            else -> return null
        }

        val extractedTitle = extractTitle(trimmed)
        val title = extractedTitle ?: kind.defaultTitle
        val fileName = buildSuggestedFileName(kind, extractedTitle)
        val lineCount = trimmed.count { it == '\n' } + 1

        return RemArtifactSpec(
            kind = kind,
            title = title,
            fileName = fileName,
            lineCount = lineCount,
            code = trimmed
        )
    }

    fun isPreviewReady(spec: RemArtifactSpec): Boolean {
        return when (spec.kind) {
            RemArtifactKind.SVG -> {
                SVG_OPEN_REGEX.containsMatchIn(spec.code) &&
                    spec.code.contains("</svg>", ignoreCase = true)
            }
            RemArtifactKind.HTML -> {
                val hasRoot = HTML_DOC_START_REGEX.containsMatchIn(spec.code)
                if (hasRoot) {
                    spec.code.contains("</html>", ignoreCase = true)
                } else {
                    spec.code.contains('<') && spec.code.contains('>')
                }
            }
        }
    }

    private fun extractTitle(code: String): String? {
        val raw = TITLE_TAG_REGEX.find(code)?.groupValues?.getOrNull(1) ?: return null
        val clean = raw
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
        return clean.takeIf { it.isNotEmpty() }?.take(40)
    }

    fun buildSuggestedFileName(kind: RemArtifactKind, title: String?): String {
        val slug = title
            ?.lowercase(Locale.ROOT)
            ?.let { FILE_SLUG_REGEX.replace(it, "_") }
            ?.trim('_')
            ?.take(32)
            ?.takeIf { it.isNotEmpty() }
            ?: "karya_rem"
        return "$slug.${kind.fileExtension}"
    }

    fun sanitizeSvgForPreview(rawSvg: String): String = rawSvg
        .replace(SCRIPT_PAIR_REGEX, "")
        .replace(SCRIPT_SELF_CLOSE_REGEX, "")
        .replace(INLINE_HANDLER_REGEX, "")

    fun buildPreviewHtml(spec: RemArtifactSpec, darkBackdrop: Boolean): String {
        return when (spec.kind) {
            RemArtifactKind.SVG -> {
                val safeSvg = sanitizeSvgForPreview(spec.code)
                val bg = if (darkBackdrop) "#161513" else "#F4F6FA"
                val checker = if (darkBackdrop) "#201F1C" else "#E6EAF2"
                """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes">
                  $SVG_CSP_META
                  <style>
                    html {
                      margin: 0;
                      padding: 0;
                      width: 100%;
                      height: 100%;
                      background-color: $bg;
                      background-image:
                        linear-gradient(45deg, $checker 25%, transparent 25%),
                        linear-gradient(-45deg, $checker 25%, transparent 25%),
                        linear-gradient(45deg, transparent 75%, $checker 75%),
                        linear-gradient(-45deg, transparent 75%, $checker 75%);
                      background-size: 24px 24px;
                      background-position: 0 0, 0 12px, 12px -12px, -12px 0;
                    }
                    body {
                      margin: 0;
                      padding: 20px;
                      width: 100%;
                      height: 100%;
                      box-sizing: border-box;
                      display: flex;
                      align-items: center;
                      justify-content: center;
                      background: transparent;
                      overflow: auto;
                    }
                    svg {
                      display: block;
                      max-width: 100%;
                      max-height: 100%;
                    }
                    svg[viewBox] {
                      width: 100%;
                      height: 100%;
                    }
                  </style>
                </head>
                <body>
                  $safeSvg
                </body>
                </html>
                """.trimIndent()
            }
            RemArtifactKind.HTML -> {
                val raw = spec.code
                val headMatch = HEAD_OPEN_REGEX.find(raw)
                val htmlMatch = HTML_OPEN_REGEX.find(raw)
                when {
                    headMatch != null -> {
                        raw.replaceRange(headMatch.range, "${headMatch.value}\n$HTML_CSP_META")
                    }
                    htmlMatch != null -> {
                        raw.replaceRange(htmlMatch.range, "${htmlMatch.value}\n<head>$HTML_CSP_META</head>")
                    }
                    else -> {
                        """
                        <!DOCTYPE html>
                        <html>
                        <head>
                          <meta charset="utf-8">
                          <meta name="viewport" content="width=device-width, initial-scale=1.0">
                          $HTML_CSP_META
                        </head>
                        <body>
                          $raw
                        </body>
                        </html>
                        """.trimIndent()
                    }
                }
            }
        }
    }

    fun isAllowedPreviewUrl(scheme: String?): Boolean {
        val clean = scheme?.trim()?.lowercase(Locale.ROOT) ?: return false
        return clean == "data" || clean == "blob"
    }
}

@Composable
internal fun RemArtifactCard(
    spec: RemArtifactSpec,
    isReady: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSvg = spec.kind == RemArtifactKind.SVG
    val iconTint = if (isSvg) AccentBlue else SemanticWarning
    val iconBg = iconTint.copy(alpha = 0.13f)
    val subtitle = if (isReady) {
        "${spec.kind.shortLabel} · ${spec.lineCount} baris · Pratinjau"
    } else {
        "${spec.kind.shortLabel} · Menyusun..."
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SecondarySurface)
            .border(1.dp, BorderLight, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(iconBg)
                .border(1.dp, iconTint.copy(alpha = 0.25f), RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isSvg) Icons.Outlined.Image else Icons.Outlined.Code,
                contentDescription = spec.kind.defaultTitle,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = spec.title,
                fontFamily = UiSans,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontFamily = UiSans,
                fontSize = 11.sp,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Outlined.NorthEast,
            contentDescription = "Buka Pratinjau",
            tint = TextMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun RemArtifactViewerDialog(
    spec: RemArtifactSpec,
    initialTabPreview: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var showPreview by remember(spec) { mutableStateOf(initialTabPreview) }
    var darkBackdrop by remember(spec) { mutableStateOf(!isEcosystemLightTheme) }
    var copied by remember(spec) { mutableStateOf(false) }
    var saveStatus by remember(spec) { mutableStateOf<String?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(spec.kind.mimeType)
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(spec.code.toByteArray(Charsets.UTF_8))
                        } != null
                    }.getOrDefault(false)
                }
                saveStatus = if (ok) "Tersimpan" else "Gagal"
            }
        }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    LaunchedEffect(saveStatus) {
        if (saveStatus != null) {
            delay(2200L)
            saveStatus = null
        }
    }

    val isReady = remember(spec) { RemArtifactHelper.isPreviewReady(spec) }
    val previewHtml = remember(spec, darkBackdrop) {
        RemArtifactHelper.buildPreviewHtml(spec, darkBackdrop)
    }
    val highlightedCode = remember(spec.code, isEcosystemLightTheme) {
        highlightMarkupCode(spec.code, lightTheme = isEcosystemLightTheme)
    }
    val lineNumbersText = remember(spec.lineCount) {
        (1..spec.lineCount).joinToString("\n")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DominantBg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SecondarySurface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(ElevatedSurface)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Tutup",
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.fileName,
                        fontFamily = UiSans,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${spec.kind.defaultTitle} · ${spec.lineCount} baris",
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (saveStatus != null) {
                    Text(
                        text = saveStatus.orEmpty(),
                        fontFamily = UiSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (saveStatus == "Tersimpan") SemanticSuccess else SemanticWarning
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(ElevatedSurface)
                        .clickable {
                            clipboard.setText(AnnotatedString(spec.code))
                            copied = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = "Salin Kode",
                        tint = if (copied) SemanticSuccess else TextPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(ElevatedSurface)
                        .clickable { saveLauncher.launch(spec.fileName) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = "Simpan File",
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)

            // Segmented tabs: Pratinjau | Kode (+ backdrop toggle for SVG)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DominantBg)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(SecondarySurface)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(11.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ArtifactTabPill(
                        label = "Pratinjau",
                        active = showPreview,
                        modifier = Modifier.weight(1f),
                        onClick = { showPreview = true }
                    )
                    ArtifactTabPill(
                        label = "Kode",
                        active = !showPreview,
                        modifier = Modifier.weight(1f),
                        onClick = { showPreview = false }
                    )
                }
                if (showPreview && spec.kind == RemArtifactKind.SVG) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SecondarySurface)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            .clickable { darkBackdrop = !darkBackdrop },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (darkBackdrop) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = "Ganti Latar Pratinjau",
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Content body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SecondarySurface)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
            ) {
                if (showPreview) {
                    if (!isReady) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Pratinjau belum lengkap. Buka tab Kode untuk melihat draf saat ini.",
                                fontFamily = UiSans,
                                fontSize = 12.5.sp,
                                color = TextMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else {
                        val webBgColorInt = AndroidColor.parseColor(
                            when {
                                spec.kind == RemArtifactKind.SVG && darkBackdrop -> "#161513"
                                spec.kind == RemArtifactKind.SVG -> "#F4F6FA"
                                isEcosystemLightTheme -> "#FFFFFF"
                                else -> "#1A1917"
                            }
                        )
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                val state = ArtifactWebViewState(pendingHtml = previewHtml)
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    setBackgroundColor(webBgColorInt)
                                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                                    settings.apply {
                                        javaScriptEnabled = spec.kind == RemArtifactKind.HTML
                                        allowFileAccess = false
                                        allowContentAccess = false
                                        blockNetworkLoads = true
                                        blockNetworkImage = true
                                        domStorageEnabled = false
                                        useWideViewPort = false
                                        loadWithOverviewMode = false
                                        setSupportMultipleWindows(false)
                                        javaScriptCanOpenWindowsAutomatically = false
                                        builtInZoomControls = true
                                        displayZoomControls = false
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean = true

                                        override fun shouldInterceptRequest(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): WebResourceResponse? {
                                            return if (RemArtifactHelper.isAllowedPreviewUrl(request?.url?.scheme)) {
                                                null
                                            } else {
                                                WebResourceResponse(
                                                    "text/plain",
                                                    "utf-8",
                                                    ByteArrayInputStream(ByteArray(0))
                                                )
                                            }
                                        }
                                    }
                                    tag = state
                                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                                        v.post {
                                            loadArtifactIfMeasured(v as WebView, state)
                                        }
                                    }
                                    post {
                                        loadArtifactIfMeasured(this, state)
                                    }
                                }
                            },
                            update = { view ->
                                view.setBackgroundColor(webBgColorInt)
                                val state = view.tag as? ArtifactWebViewState ?: return@AndroidView
                                if (state.pendingHtml != previewHtml) {
                                    state.pendingHtml = previewHtml
                                    loadArtifactIfMeasured(view, state)
                                }
                            },
                            onRelease = { view ->
                                (view.tag as? ArtifactWebViewState)?.released = true
                                view.stopLoading()
                                view.destroy()
                            }
                        )
                    }
                } else {
                    val vScroll = rememberScrollState()
                    val hScroll = rememberScrollState()
                    val gutterWidth = (spec.lineCount.toString().length.coerceAtLeast(2) * 10 + 16).dp
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(vScroll)
                            .padding(vertical = 12.dp)
                    ) {
                        Text(
                            text = lineNumbersText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = TextSubtle,
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .width(gutterWidth)
                                .padding(end = 10.dp)
                        )
                        SelectionContainer(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(hScroll)
                        ) {
                            Text(
                                text = highlightedCode,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = TextPrimary,
                                softWrap = false,
                                modifier = Modifier.padding(end = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private class ArtifactWebViewState(
    var pendingHtml: String,
    var loadedHtml: String = "",
    var released: Boolean = false
)

private fun loadArtifactIfMeasured(view: WebView, state: ArtifactWebViewState) {
    if (state.released || view.width <= 0 || view.height <= 0) return
    val html = state.pendingHtml
    if (state.loadedHtml == html) return
    state.loadedHtml = html
    view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
}

@Composable
private fun ArtifactTabPill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) AccentBlue else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = UiSans,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) DominantBg else TextMuted,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun highlightMarkupCode(code: String, lightTheme: Boolean): AnnotatedString {
    val tagColor = if (lightTheme) Color(0xFF116329) else Color(0xFF7EE787)
    val attrColor = if (lightTheme) Color(0xFF0550AE) else Color(0xFF79C0FF)
    val valueColor = if (lightTheme) Color(0xFF9A6700) else Color(0xFFF2CC60)
    val commentColor = if (lightTheme) Color(0xFF6E7781) else Color(0xFF8B949E)

    return buildAnnotatedString {
        append(code)
        val n = code.length
        var i = 0
        while (i < n) {
            if (code.startsWith("<!--", i)) {
                val end = code.indexOf("-->", i + 4).let { if (it >= 0) it + 3 else n }
                addStyle(SpanStyle(color = commentColor), i, end)
                i = end
                continue
            }
            if (code[i] == '<') {
                val tagEnd = findTagEnd(code, i + 1)
                if (tagEnd > i) {
                    styleMarkupTag(
                        code = code,
                        start = i,
                        end = tagEnd,
                        tagColor = tagColor,
                        attrColor = attrColor,
                        valueColor = valueColor,
                        add = { s, e, style -> addStyle(style, s, e) }
                    )
                    i = tagEnd
                    continue
                }
            }
            i++
        }
    }
}

private fun findTagEnd(code: String, from: Int): Int {
    val n = code.length
    var quote: Char? = null
    var i = from
    while (i < n) {
        val ch = code[i]
        if (quote != null) {
            if (ch == quote) quote = null
        } else if (ch == '"' || ch == '\'') {
            quote = ch
        } else if (ch == '>') {
            return i + 1
        }
        i++
    }
    return n
}

private inline fun styleMarkupTag(
    code: String,
    start: Int,
    end: Int,
    tagColor: Color,
    attrColor: Color,
    valueColor: Color,
    add: (Int, Int, SpanStyle) -> Unit
) {
    var i = start + 1
    if (i < end && (code[i] == '/' || code[i] == '!')) i++
    val nameStart = start
    while (i < end && !code[i].isWhitespace() && code[i] != '>' && code[i] != '/') {
        i++
    }
    add(nameStart, i, SpanStyle(color = tagColor))

    while (i < end) {
        while (i < end && code[i].isWhitespace()) i++
        if (i >= end) break
        if (code[i] == '>' || code[i] == '/') {
            add(i, i + 1, SpanStyle(color = tagColor))
            i++
            continue
        }
        val attrStart = i
        while (i < end && !code[i].isWhitespace() && code[i] != '=' && code[i] != '>' && code[i] != '/') {
            i++
        }
        if (i > attrStart) {
            add(attrStart, i, SpanStyle(color = attrColor))
        }
        while (i < end && code[i].isWhitespace()) i++
        if (i < end && code[i] == '=') {
            i++
            while (i < end && code[i].isWhitespace()) i++
            if (i < end && (code[i] == '"' || code[i] == '\'')) {
                val q = code[i]
                val valStart = i
                i++
                while (i < end && code[i] != q) i++
                if (i < end) i++
                add(valStart, i, SpanStyle(color = valueColor))
            }
        }
    }
}
