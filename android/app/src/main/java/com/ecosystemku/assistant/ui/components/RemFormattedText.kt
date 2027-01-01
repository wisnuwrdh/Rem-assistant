package com.ecosystemku.assistant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.SemanticSuccess
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.UiSans
import kotlinx.coroutines.delay

internal sealed class RemRichBlock {
    data class Prose(val text: String) : RemRichBlock()
    data class Code(val language: String, val code: String) : RemRichBlock()
    data class Table(
        val headers: List<String>,
        val alignments: List<RemTableAlign>,
        val rows: List<List<String>>
    ) : RemRichBlock()
}

internal data class RemFormattedSegment(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val code: Boolean = false,
    val heading: Boolean = false,
    val linkUrl: String? = null
)

internal object RemRichTextParser {
    private val HEADING_LINE_REGEX = Regex("""^\s{0,3}#{1,4}\s+(.+?)\s*$""")
    private val BULLET_LINE_REGEX = Regex("""^(\s*)[-*]\s+(.+)$""")
    private val FENCE_OPEN_REGEX = Regex("""^\s*```([A-Za-z0-9_+#-]*)\s*$""")
    private val FENCE_CLOSE_REGEX = Regex("""^\s*```\s*$""")
    private val MD_LINK_REGEX = Regex("""\[([^\]\n]+)\]\((https?://[^\s)]+)\)""")
    private val BARE_URL_REGEX = Regex("""https?://[^\s<>\]]+""")

    fun parseBlocks(raw: String): List<RemRichBlock> {
        if (raw.isEmpty()) return emptyList()
        val lines = raw.split('\n')
        val out = mutableListOf<RemRichBlock>()
        val proseBuf = mutableListOf<String>()
        val codeBuf = mutableListOf<String>()
        var inCode = false
        var codeLang = ""

        fun flushProse() {
            while (proseBuf.isNotEmpty() && proseBuf.first().isBlank()) proseBuf.removeAt(0)
            while (proseBuf.isNotEmpty() && proseBuf.last().isBlank()) proseBuf.removeAt(proseBuf.lastIndex)
            if (proseBuf.isNotEmpty()) {
                out.add(RemRichBlock.Prose(proseBuf.joinToString("\n")))
            }
            proseBuf.clear()
        }

        fun flushCode() {
            out.add(RemRichBlock.Code(language = codeLang, code = codeBuf.joinToString("\n")))
            codeBuf.clear()
            codeLang = ""
        }

        var lineIdx = 0
        while (lineIdx < lines.size) {
            val line = lines[lineIdx]
            if (!inCode) {
                val open = FENCE_OPEN_REGEX.matchEntire(line)
                if (open != null) {
                    flushProse()
                    inCode = true
                    codeLang = open.groupValues[1].trim()
                    lineIdx++
                    continue
                }
                val parsedTable = RemMarkdownTableHelper.parseTableAt(lines, lineIdx)
                if (parsedTable != null) {
                    flushProse()
                    out.add(parsedTable.first)
                    lineIdx = parsedTable.second
                    continue
                }
                proseBuf.add(line)
            } else {
                if (FENCE_CLOSE_REGEX.matches(line)) {
                    flushCode()
                    inCode = false
                } else {
                    codeBuf.add(line)
                }
            }
            lineIdx++
        }
        if (inCode) {
            flushCode()
        } else {
            flushProse()
        }
        return out
    }

    fun parseSegments(raw: String): List<RemFormattedSegment> {
        if (raw.isEmpty()) return emptyList()
        val out = mutableListOf<RemFormattedSegment>()
        val lines = raw.split('\n')
        lines.forEachIndexed { idx, rawLine ->
            val headingMatch = HEADING_LINE_REGEX.matchEntire(rawLine)
            if (headingMatch != null) {
                parseInlineLine(
                    line = headingMatch.groupValues[1],
                    isHeading = true,
                    out = out
                )
            } else {
                val bulletMatch = BULLET_LINE_REGEX.matchEntire(rawLine)
                val normalizedLine = if (bulletMatch != null) {
                    "${bulletMatch.groupValues[1]}• ${bulletMatch.groupValues[2]}"
                } else {
                    rawLine
                }
                parseInlineLine(line = normalizedLine, isHeading = false, out = out)
            }
            if (idx < lines.lastIndex) {
                appendMergedSegment(out, RemFormattedSegment(text = "\n"))
            }
        }
        return out
    }

    private fun parseInlineLine(
        line: String,
        isHeading: Boolean,
        out: MutableList<RemFormattedSegment>
    ) {
        if (line.isEmpty()) return
        val n = line.length
        var i = 0
        val plainBuf = StringBuilder()

        fun flushPlain() {
            if (plainBuf.isNotEmpty()) {
                appendMergedSegment(
                    out,
                    RemFormattedSegment(
                        text = plainBuf.toString(),
                        bold = isHeading,
                        heading = isHeading
                    )
                )
                plainBuf.setLength(0)
            }
        }

        while (i < n) {
            if (line[i] == '`') {
                val close = line.indexOf('`', i + 1)
                if (close > i + 1) {
                    flushPlain()
                    appendMergedSegment(
                        out,
                        RemFormattedSegment(
                            text = line.substring(i + 1, close),
                            bold = isHeading,
                            code = true,
                            heading = isHeading
                        )
                    )
                    i = close + 1
                    continue
                }
            }

            if (line[i] == '[') {
                val mdMatch = MD_LINK_REGEX.matchAt(line, i)
                if (mdMatch != null) {
                    val label = mdMatch.groupValues[1]
                    val url = mdMatch.groupValues[2]
                    flushPlain()
                    appendMergedSegment(
                        out,
                        RemFormattedSegment(
                            text = label,
                            bold = isHeading,
                            heading = isHeading,
                            linkUrl = url
                        )
                    )
                    i = mdMatch.range.last + 1
                    continue
                }
            }

            if (line[i] == 'h' && (line.startsWith("https://", i) || line.startsWith("http://", i))) {
                val urlMatch = BARE_URL_REGEX.matchAt(line, i)
                if (urlMatch != null) {
                    val rawUrl = urlMatch.value
                    val cleanUrl = rawUrl.trimEnd('.', ',', ')', ';', ':', '!', '?')
                    val trailing = rawUrl.substring(cleanUrl.length)
                    if (cleanUrl.length > 8) {
                        flushPlain()
                        appendMergedSegment(
                            out,
                            RemFormattedSegment(
                                text = cleanUrl,
                                bold = isHeading,
                                heading = isHeading,
                                linkUrl = cleanUrl
                            )
                        )
                        if (trailing.isNotEmpty()) {
                            plainBuf.append(trailing)
                        }
                        i = urlMatch.range.last + 1
                        continue
                    }
                }
            }

            if (i + 1 < n && line[i] == '*' && line[i + 1] == '*') {
                val close = findClosingDoubleDelimiter(line, i + 2, '*')
                if (close > i + 2) {
                    flushPlain()
                    appendMergedSegment(
                        out,
                        RemFormattedSegment(
                            text = line.substring(i + 2, close),
                            bold = true,
                            heading = isHeading
                        )
                    )
                    i = close + 2
                    continue
                }
            }

            if (i + 1 < n && line[i] == '_' && line[i + 1] == '_') {
                val close = findClosingDoubleDelimiter(line, i + 2, '_')
                if (close > i + 2) {
                    flushPlain()
                    appendMergedSegment(
                        out,
                        RemFormattedSegment(
                            text = line.substring(i + 2, close),
                            bold = true,
                            heading = isHeading
                        )
                    )
                    i = close + 2
                    continue
                }
            }

            if (line[i] == '*' && (i + 1 >= n || line[i + 1] != '*') &&
                (i + 1 < n && !line[i + 1].isWhitespace())
            ) {
                val close = findClosingSingleStar(line, i + 1)
                if (close > i + 1) {
                    flushPlain()
                    appendMergedSegment(
                        out,
                        RemFormattedSegment(
                            text = line.substring(i + 1, close),
                            bold = isHeading,
                            italic = true,
                            heading = isHeading
                        )
                    )
                    i = close + 1
                    continue
                }
            }

            plainBuf.append(line[i])
            i++
        }
        flushPlain()
    }

    private fun findClosingDoubleDelimiter(line: String, start: Int, delim: Char): Int {
        if (start >= line.length || line[start].isWhitespace()) return -1
        var idx = start
        while (idx + 1 < line.length) {
            if (line[idx] == delim && line[idx + 1] == delim && !line[idx - 1].isWhitespace()) {
                return idx
            }
            idx++
        }
        return -1
    }

    private fun findClosingSingleStar(line: String, start: Int): Int {
        var idx = start
        while (idx < line.length) {
            if (line[idx] == '*') {
                val prevNotSpace = idx > start && !line[idx - 1].isWhitespace()
                val nextNotStar = idx + 1 >= line.length || line[idx + 1] != '*'
                if (prevNotSpace && nextNotStar) {
                    return idx
                }
            }
            idx++
        }
        return -1
    }

    private fun appendMergedSegment(out: MutableList<RemFormattedSegment>, seg: RemFormattedSegment) {
        if (seg.text.isEmpty()) return
        val prev = out.lastOrNull()
        if (prev != null &&
            prev.bold == seg.bold &&
            prev.italic == seg.italic &&
            prev.code == seg.code &&
            prev.heading == seg.heading &&
            prev.linkUrl == seg.linkUrl
        ) {
            out[out.lastIndex] = prev.copy(text = prev.text + seg.text)
        } else {
            out.add(seg)
        }
    }
}

private val INLINE_CODE_GLUE_PUNCTUATION = charArrayOf(',', '.', ';', ':', '!', '?', ')', ']')

internal fun shouldGlueCodeToNext(nextText: String?): Boolean =
    !nextText.isNullOrEmpty() && nextText[0] in INLINE_CODE_GLUE_PUNCTUATION

fun buildRemRichAnnotatedString(
    text: String,
    baseFontSize: TextUnit,
    codeBgColor: Color,
    linkColor: Color = AccentBlue
): AnnotatedString {
    val segments = RemRichTextParser.parseSegments(text)
    if (segments.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        segments.forEachIndexed { idx, seg ->
            val hasStyle = seg.bold || seg.italic || seg.code || seg.heading
            if (hasStyle) {
                val resolvedFontSize = when {
                    seg.heading -> (baseFontSize.value + 1f).sp
                    seg.code -> (baseFontSize.value * 0.90f).sp
                    else -> TextUnit.Unspecified
                }
                pushStyle(
                    SpanStyle(
                        fontWeight = if (seg.bold || seg.heading) FontWeight.SemiBold else null,
                        fontStyle = if (seg.italic) FontStyle.Italic else null,
                        fontFamily = if (seg.code) FontFamily.Monospace else null,
                        background = if (seg.code) codeBgColor else Color.Unspecified,
                        fontSize = resolvedFontSize
                    )
                )
            }
            val url = seg.linkUrl
            if (url != null) {
                val linkIdx = pushLink(
                    LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                    )
                )
                append(seg.text)
                pop(linkIdx)
            } else {
                append(seg.text)
            }
            if (hasStyle) {
                pop()
            }
            if (seg.code && shouldGlueCodeToNext(segments.getOrNull(idx + 1)?.text)) {
                append('\u2060')
            }
        }
    }
}

@Composable
fun RemFormattedText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 13.5.sp,
    lineHeight: TextUnit = 20.sp,
    color: Color = TextPrimary,
    fontFamily: FontFamily = UiSans,
    codeBgColor: Color = SecondarySurface.copy(alpha = 0.85f),
    linkColor: Color = AccentBlue,
    selectable: Boolean = true
) {
    val blocks = remember(text) { RemRichTextParser.parseBlocks(text) }
    var openedArtifact by remember { mutableStateOf<RemArtifactSpec?>(null) }

    val content: @Composable () -> Unit = {
        if (blocks.size == 1 && blocks.first() is RemRichBlock.Prose) {
            val proseText = (blocks.first() as RemRichBlock.Prose).text
            val annotated = remember(proseText, fontSize, codeBgColor, linkColor) {
                buildRemRichAnnotatedString(
                    text = proseText,
                    baseFontSize = fontSize,
                    codeBgColor = codeBgColor,
                    linkColor = linkColor
                )
            }
            Text(
                text = annotated,
                fontFamily = fontFamily,
                fontSize = fontSize,
                lineHeight = lineHeight,
                color = color,
                modifier = modifier
            )
        } else {
            Column(
                modifier = modifier,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                blocks.forEach { block ->
                    when (block) {
                        is RemRichBlock.Prose -> {
                            val annotated = remember(block.text, fontSize, codeBgColor, linkColor) {
                                buildRemRichAnnotatedString(
                                    text = block.text,
                                    baseFontSize = fontSize,
                                    codeBgColor = codeBgColor,
                                    linkColor = linkColor
                                )
                            }
                            Text(
                                text = annotated,
                                fontFamily = fontFamily,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                color = color
                            )
                        }
                        is RemRichBlock.Table -> {
                            DisableSelection {
                                RemMarkdownTableCard(
                                    table = block,
                                    baseFontSize = fontSize,
                                    codeBgColor = codeBgColor,
                                    linkColor = linkColor
                                )
                            }
                        }
                        is RemRichBlock.Code -> {
                            val artifact = remember(block.language, block.code) {
                                RemArtifactHelper.resolveArtifact(block.language, block.code)
                            }
                            if (artifact != null) {
                                DisableSelection {
                                    RemArtifactCard(
                                        spec = artifact,
                                        isReady = RemArtifactHelper.isPreviewReady(artifact),
                                        onOpen = { openedArtifact = artifact }
                                    )
                                }
                            } else {
                                val flowDiagram = remember(block.language, block.code) {
                                    if (RemFlowParser.isFlowLanguage(block.language)) {
                                        RemFlowParser.parse(block.code)
                                    } else null
                                }
                                if (flowDiagram != null) {
                                    DisableSelection {
                                        RemFlowDiagramCard(diagram = flowDiagram)
                                    }
                                } else {
                                    RemCodeBlockCard(
                                        language = block.language,
                                        code = block.code,
                                        codeBgColor = codeBgColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectable) {
        SelectionContainer(content = content)
    } else {
        content()
    }

    openedArtifact?.let { artifact ->
        RemArtifactViewerDialog(
            spec = artifact,
            initialTabPreview = RemArtifactHelper.isPreviewReady(artifact),
            onDismiss = { openedArtifact = null }
        )
    }
}

@Composable
private fun RemCodeBlockCard(
    language: String,
    code: String,
    codeBgColor: Color
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(code) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val headerLabel = language.trim().ifBlank { "draf" }.uppercase()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(codeBgColor)
            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
    ) {
        DisableSelection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SecondarySurface.copy(alpha = 0.95f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = headerLabel,
                    fontFamily = UiSans,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextMuted
                )
                Text(
                    text = if (copied) "Tersalin" else "Salin",
                    fontFamily = UiSans,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (copied) SemanticSuccess else AccentBlue,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(code))
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = code,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = TextPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}
