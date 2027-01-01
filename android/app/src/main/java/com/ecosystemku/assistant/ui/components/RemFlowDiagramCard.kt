package com.ecosystemku.assistant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ecosystemku.assistant.ui.theme.AccentBlue
import com.ecosystemku.assistant.ui.theme.AppDailyOs
import com.ecosystemku.assistant.ui.theme.BorderLight
import com.ecosystemku.assistant.ui.theme.BorderSubtle
import com.ecosystemku.assistant.ui.theme.ElevatedSurface
import com.ecosystemku.assistant.ui.theme.SecondarySurface
import com.ecosystemku.assistant.ui.theme.TextMuted
import com.ecosystemku.assistant.ui.theme.TextPrimary
import com.ecosystemku.assistant.ui.theme.UiSans
import com.ecosystemku.assistant.ui.theme.isEcosystemLightTheme

internal enum class RemFlowArrow {
    DOWN,
    BOTH
}

internal data class RemFlowNode(
    val title: String,
    val subtitle: String? = null
)

internal data class RemFlowStep(
    val nodes: List<RemFlowNode>,
    val arrowFromPrev: RemFlowArrow? = null
)

internal data class RemFlowDiagram(
    val steps: List<RemFlowStep>
)

internal object RemFlowParser {
    private val INLINE_CHAIN_SPLIT_REGEX = Regex("""\s*(<-->|<->|↔|-->|->|→)\s*""")
    private val STANDALONE_ARROW_REGEX = Regex("""^(<-->|<->|↔|-->|->|→)$""")
    private val LEADING_ARROW_REGEX = Regex("""^(<-->|<->|↔|-->|->|→)\s*(.+)$""")

    fun isFlowLanguage(language: String): Boolean {
        val clean = language.trim().lowercase()
        return clean == "flow" || clean == "diagram"
    }

    fun parse(raw: String): RemFlowDiagram? {
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').lines()
        val steps = mutableListOf<RemFlowStep>()
        var pendingArrow: RemFlowArrow? = null

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue

            val standalone = STANDALONE_ARROW_REGEX.matchEntire(line)
            if (standalone != null) {
                pendingArrow = toArrow(standalone.groupValues[1])
                continue
            }

            var currentLine = line
            var lineArrow = pendingArrow
            pendingArrow = null

            val leading = LEADING_ARROW_REGEX.matchEntire(currentLine)
            if (leading != null) {
                lineArrow = toArrow(leading.groupValues[1])
                currentLine = leading.groupValues[2].trim()
            }
            if (currentLine.isEmpty()) {
                pendingArrow = lineArrow
                continue
            }

            // Support compact single-line chains such as "A -> B <-> C".
            if (!currentLine.startsWith("[") && INLINE_CHAIN_SPLIT_REGEX.containsMatchIn(currentLine)) {
                val matches = INLINE_CHAIN_SPLIT_REGEX.findAll(currentLine).toList()
                var cursor = 0
                var first = true
                var nextArrow: RemFlowArrow? = lineArrow
                for (m in matches) {
                    val segment = currentLine.substring(cursor, m.range.first).trim()
                    val nodes = parseRowNodes(segment)
                    if (nodes.isNotEmpty()) {
                        val arrow = if (steps.isEmpty()) null else (nextArrow ?: RemFlowArrow.DOWN)
                        steps.add(RemFlowStep(nodes = nodes, arrowFromPrev = arrow))
                        first = false
                    }
                    nextArrow = toArrow(m.groupValues[1])
                    cursor = m.range.last + 1
                }
                val tail = currentLine.substring(cursor).trim()
                val tailNodes = parseRowNodes(tail)
                if (tailNodes.isNotEmpty()) {
                    val arrow = if (steps.isEmpty() && first) null else (nextArrow ?: RemFlowArrow.DOWN)
                    steps.add(RemFlowStep(nodes = tailNodes, arrowFromPrev = arrow))
                }
                continue
            }

            val nodes = parseRowNodes(currentLine)
            if (nodes.isNotEmpty()) {
                val arrow = if (steps.isEmpty()) null else (lineArrow ?: RemFlowArrow.DOWN)
                steps.add(RemFlowStep(nodes = nodes, arrowFromPrev = arrow))
            }
        }

        return if (steps.isEmpty()) null else RemFlowDiagram(steps)
    }

    private fun toArrow(token: String): RemFlowArrow =
        if (token.startsWith("<") || token == "↔") RemFlowArrow.BOTH else RemFlowArrow.DOWN

    private fun parseRowNodes(segment: String): List<RemFlowNode> {
        val trimmed = segment.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.length >= 2) {
            val inner = trimmed.substring(1, trimmed.lastIndex).trim()
            if (inner.isEmpty()) return emptyList()
            return inner.split(';')
                .mapNotNull { parseSingleNode(it) }
        }
        return listOfNotNull(parseSingleNode(trimmed))
    }

    private fun parseSingleNode(raw: String): RemFlowNode? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        val pipeIdx = clean.indexOf('|')
        return if (pipeIdx >= 0) {
            val title = clean.substring(0, pipeIdx).trim()
            val subtitle = clean.substring(pipeIdx + 1).trim().takeIf { it.isNotEmpty() }
            if (title.isEmpty()) null else RemFlowNode(title = title, subtitle = subtitle)
        } else {
            RemFlowNode(title = clean, subtitle = null)
        }
    }
}

@Composable
internal fun RemFlowDiagramCard(
    diagram: RemFlowDiagram,
    modifier: Modifier = Modifier
) {
    val light = isEcosystemLightTheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SecondarySurface.copy(alpha = 0.65f))
            .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        diagram.steps.forEachIndexed { index, step ->
            if (index > 0) {
                Icon(
                    imageVector = if (step.arrowFromPrev == RemFlowArrow.BOTH) {
                        Icons.Outlined.SwapVert
                    } else {
                        Icons.Outlined.ArrowDownward
                    },
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier
                        .padding(vertical = 4.dp)
                        .size(14.dp)
                )
            }

            if (step.nodes.size == 1) {
                val isTerminal = index == 0 || index == diagram.steps.lastIndex
                val (bg, border) = flowNodeColors(index = index, isTerminal = isTerminal, light = light)
                FlowNodeBox(
                    node = step.nodes.first(),
                    background = bg,
                    borderColor = border,
                    compact = false,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    step.nodes.chunked(3).forEach { rowNodes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowNodes.forEach { node ->
                                FlowNodeBox(
                                    node = node,
                                    background = ElevatedSurface,
                                    borderColor = BorderLight,
                                    compact = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun flowNodeColors(index: Int, isTerminal: Boolean, light: Boolean): Pair<Color, Color> {
    if (isTerminal) return ElevatedSurface to BorderLight
    return if (index % 2 == 1) {
        AccentBlue.copy(alpha = if (light) 0.10f else 0.14f) to AccentBlue.copy(alpha = 0.28f)
    } else {
        AppDailyOs.copy(alpha = if (light) 0.10f else 0.15f) to AppDailyOs.copy(alpha = 0.30f)
    }
}

@Composable
private fun FlowNodeBox(
    node: RemFlowNode,
    background: Color,
    borderColor: Color,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(if (compact) 10.dp else 12.dp))
            .background(background)
            .border(1.dp, borderColor, RoundedCornerShape(if (compact) 10.dp else 12.dp))
            .padding(
                horizontal = if (compact) 6.dp else 12.dp,
                vertical = if (compact) 8.dp else 9.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = node.title,
            fontFamily = UiSans,
            fontSize = if (compact) 11.sp else 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = if (compact) 14.sp else 16.sp,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = if (compact) 2 else 3,
            overflow = TextOverflow.Ellipsis
        )
        node.subtitle?.let { sub ->
            Text(
                text = sub,
                fontFamily = UiSans,
                fontSize = if (compact) 9.5.sp else 10.5.sp,
                lineHeight = if (compact) 12.sp else 14.sp,
                color = TextMuted,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
