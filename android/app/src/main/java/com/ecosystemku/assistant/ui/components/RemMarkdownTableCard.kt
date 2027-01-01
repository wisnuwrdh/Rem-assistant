package com.ecosystemku.assistant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.DominantBg
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.UiSans

internal enum class RemTableAlign {
    START,
    CENTER,
    END
}

internal object RemMarkdownTableHelper {
    private val SEPARATOR_CELL_REGEX = Regex("""^:?-{2,}:?$""")
    private val TOKEN_SPLIT_REGEX = Regex("""\s+""")

    fun parseTableAt(lines: List<String>, startIndex: Int): Pair<RemRichBlock.Table, Int>? {
        if (startIndex + 1 >= lines.size) return null
        val headerLine = lines[startIndex].trim()
        val sepLine = lines[startIndex + 1].trim()
        if (!headerLine.contains('|') || !sepLine.contains('|')) return null

        val headers = splitTableCells(headerLine)
        val sepCells = splitTableCells(sepLine)
        if (headers.size < 2 || sepCells.size != headers.size) return null
        if (!sepCells.all { SEPARATOR_CELL_REGEX.matches(it) }) return null

        val alignments = sepCells.map { cell ->
            val left = cell.startsWith(':')
            val right = cell.endsWith(':')
            when {
                left && right -> RemTableAlign.CENTER
                right -> RemTableAlign.END
                else -> RemTableAlign.START
            }
        }

        val rows = mutableListOf<List<String>>()
        var idx = startIndex + 2
        while (idx < lines.size) {
            val rowLine = lines[idx].trim()
            if (rowLine.isEmpty() || !rowLine.contains('|')) break
            val rawCells = splitTableCells(rowLine)
            if (rawCells.size == 1 && rawCells.first().isEmpty()) break
            val normalized = List(headers.size) { col -> rawCells.getOrElse(col) { "" } }
            rows.add(normalized)
            idx++
        }

        return RemRichBlock.Table(headers = headers, alignments = alignments, rows = rows) to idx
    }

    fun splitTableCells(rawLine: String): List<String> {
        var line = rawLine.trim()
        if (line.startsWith('|')) line = line.substring(1)
        if (line.endsWith('|') && !line.endsWith("""\|""")) {
            line = line.substring(0, line.lastIndex)
        }
        val cells = mutableListOf<String>()
        val buf = StringBuilder()
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '\\' && i + 1 < line.length && line[i + 1] == '|') {
                buf.append('|')
                i += 2
            } else if (ch == '|') {
                cells.add(buf.toString().trim())
                buf.setLength(0)
                i++
            } else {
                buf.append(ch)
                i++
            }
        }
        cells.add(buf.toString().trim())
        return cells
    }

    fun shouldScrollHorizontally(headers: List<String>, rows: List<List<String>>): Boolean {
        if (headers.size >= 4) return true
        val allCells = sequence {
            yieldAll(headers)
            rows.forEach { yieldAll(it) }
        }
        return allCells.any { cell ->
            cell.split(TOKEN_SPLIT_REGEX).any { token -> token.length >= 18 }
        }
    }

    fun computeColumnWidthDp(
        colIndex: Int,
        headers: List<String>,
        rows: List<List<String>>
    ): Int {
        var maxLen = headers.getOrElse(colIndex) { "" }.length
        for (row in rows) {
            val len = row.getOrElse(colIndex) { "" }.length
            if (len > maxLen) maxLen = len
        }
        return (maxLen * 7 + 20).coerceIn(88, 156)
    }
}

@Composable
internal fun RemMarkdownTableCard(
    table: RemRichBlock.Table,
    baseFontSize: TextUnit,
    codeBgColor: Color,
    linkColor: Color,
    modifier: Modifier = Modifier
) {
    val scrollable = remember(table) {
        RemMarkdownTableHelper.shouldScrollHorizontally(table.headers, table.rows)
    }
    val colWidths = remember(table, scrollable) {
        if (scrollable) {
            table.headers.indices.map { col ->
                RemMarkdownTableHelper.computeColumnWidthDp(col, table.headers, table.rows).dp
            }
        } else {
            emptyList()
        }
    }
    val cellFontSize = (baseFontSize.value - 2f).coerceAtLeast(11f).sp
    val cellLineHeight = (cellFontSize.value + 4.5f).sp

    val tableContent: @Composable () -> Unit = {
        Column {
            // Header row
            Row(
                modifier = (if (scrollable) Modifier else Modifier.fillMaxWidth())
                    .background(ElevatedSurface),
                verticalAlignment = Alignment.CenterVertically
            ) {
                table.headers.forEachIndexed { col, header ->
                    val align = toTextAlign(table.alignments.getOrElse(col) { RemTableAlign.START })
                    val cellMod = if (scrollable) {
                        Modifier.width(colWidths[col])
                    } else {
                        Modifier.weight(1f)
                    }
                    Text(
                        text = header,
                        fontFamily = UiSans,
                        fontSize = cellFontSize,
                        lineHeight = cellLineHeight,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        textAlign = align,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = cellMod.padding(horizontal = 7.dp, vertical = 7.dp)
                    )
                }
            }
            table.rows.forEachIndexed { rowIdx, row ->
                HorizontalDivider(thickness = 0.75.dp, color = BorderSubtle)
                val rowBg = if (rowIdx % 2 == 1) DominantBg.copy(alpha = 0.25f) else Color.Transparent
                Row(
                    modifier = (if (scrollable) Modifier else Modifier.fillMaxWidth())
                        .background(rowBg),
                    verticalAlignment = Alignment.Top
                ) {
                    row.forEachIndexed { col, cell ->
                        val align = toTextAlign(table.alignments.getOrElse(col) { RemTableAlign.START })
                        val cellMod = if (scrollable) {
                            Modifier.width(colWidths[col])
                        } else {
                            Modifier.weight(1f)
                        }
                        val annotated = remember(cell, cellFontSize, codeBgColor, linkColor) {
                            buildRemRichAnnotatedString(
                                text = cell,
                                baseFontSize = cellFontSize,
                                codeBgColor = codeBgColor,
                                linkColor = linkColor
                            )
                        }
                        Text(
                            text = annotated,
                            fontFamily = UiSans,
                            fontSize = cellFontSize,
                            lineHeight = cellLineHeight,
                            color = TextPrimary,
                            textAlign = align,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = cellMod.padding(horizontal = 7.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SecondarySurface.copy(alpha = 0.85f))
            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
            .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
    ) {
        tableContent()
    }
}

private fun toTextAlign(align: RemTableAlign): TextAlign = when (align) {
    RemTableAlign.START -> TextAlign.Start
    RemTableAlign.CENTER -> TextAlign.Center
    RemTableAlign.END -> TextAlign.End
}
