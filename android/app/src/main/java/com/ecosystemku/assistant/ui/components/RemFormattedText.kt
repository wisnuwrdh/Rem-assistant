package com.ecosystemku.assistant.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.UiSans

internal data class RemFormattedSegment(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val code: Boolean = false,
    val heading: Boolean = false
)

internal object RemRichTextParser {
    private val HEADING_LINE_REGEX = Regex("""^\s{0,3}#{1,4}\s+(.+?)\s*$""")
    private val BULLET_LINE_REGEX = Regex("""^(\s*)[-*]\s+(.+)$""")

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
            prev.heading == seg.heading
        ) {
            out[out.lastIndex] = prev.copy(text = prev.text + seg.text)
        } else {
            out.add(seg)
        }
    }
}

fun buildRemRichAnnotatedString(
    text: String,
    baseFontSize: TextUnit,
    codeBgColor: Color
): AnnotatedString {
    val segments = RemRichTextParser.parseSegments(text)
    if (segments.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        segments.forEach { seg ->
            val hasStyle = seg.bold || seg.italic || seg.code || seg.heading
            if (hasStyle) {
                pushStyle(
                    SpanStyle(
                        fontWeight = if (seg.bold || seg.heading) FontWeight.SemiBold else null,
                        fontStyle = if (seg.italic) FontStyle.Italic else null,
                        fontFamily = if (seg.code) FontFamily.Monospace else null,
                        background = if (seg.code) codeBgColor else Color.Unspecified,
                        fontSize = if (seg.heading) (baseFontSize.value + 1f).sp else TextUnit.Unspecified
                    )
                )
            }
            append(seg.text)
            if (hasStyle) {
                pop()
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
    codeBgColor: Color = SecondarySurface.copy(alpha = 0.85f)
) {
    val annotated = remember(text, fontSize, codeBgColor) {
        buildRemRichAnnotatedString(
            text = text,
            baseFontSize = fontSize,
            codeBgColor = codeBgColor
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
}
