package com.example.ui.markdown

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Difference
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import kotlinx.coroutines.delay
import java.util.Locale

private val CHART_PALETTE = listOf(
    Color(0xFF60A5FA), // Electric Blue
    Color(0xFF34D399), // Mint
    Color(0xFFF59E0B), // Amber
    Color(0xFFF97316), // Coral Orange
    Color(0xFFA78BFA), // Violet
    Color(0xFF2DD4BF), // Teal
    Color(0xFFF472B6), // Rose
    Color(0xFF38BDF8)  // Sky
)

/**
 * Native Unified Diff Viewer Engine (` ```diff `):
 * Renders green addition rows, crimson deletion rows, blue hunk markers, and `+N / -M` change pills.
 */
@Composable
internal fun OnyxDiffCard(
    block: MarkdownBlock.DiffBlock,
    onViewCode: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    var copied by remember(block.code.hashCode()) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }

    val lines = remember(block.code) { block.code.split('\n').take(36) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = onyxColors.codeBackground,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("diff_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DisableSelection {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(onyxColors.codeHeader)
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Difference,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Diff",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (block.additions > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = onyxColors.successContainer
                        ) {
                            Text(
                                text = "+${block.additions}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = onyxColors.successAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (block.deletions > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = "-${block.deletions}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            clipboard.setText(AnnotatedString(block.code))
                            copied = true
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = "Copy diff",
                            tint = if (copied) onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onViewCode,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInFull,
                            contentDescription = "Expand diff",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 8.dp)
            ) {
                lines.forEach { line ->
                    val bg = when {
                        line.startsWith("+") && !line.startsWith("+++") -> onyxColors.successAccent.copy(alpha = 0.12f)
                        line.startsWith("-") && !line.startsWith("---") -> Color(0xFFEF4444).copy(alpha = 0.14f)
                        line.startsWith("@@") -> onyxColors.geminiAccent.copy(alpha = 0.11f)
                        else -> Color.Transparent
                    }
                    val fg = when {
                        line.startsWith("+") && !line.startsWith("+++") -> onyxColors.successAccent
                        line.startsWith("-") && !line.startsWith("---") -> Color(0xFFFCA5A5)
                        line.startsWith("@@") -> onyxColors.geminiAccent
                        line.startsWith("+++") || line.startsWith("---") -> onyxColors.syntaxType
                        else -> onyxColors.syntaxPlain
                    }
                    Text(
                        text = line.ifEmpty { " " },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            lineHeight = 19.sp
                        ),
                        color = fg,
                        softWrap = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg)
                            .padding(horizontal = 12.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

/**
 * Native Mermaid Flowchart & Sequence Diagram Engine (` ```mermaid `):
 * Renders directed flows, decision diamonds, sequence interactions, and a 1-tap Diagram/Source toggle.
 */
@Composable
internal fun OnyxDiagramCard(
    block: MarkdownBlock.DiagramBlock,
    onViewCode: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    var showSource by remember(block.diagram.rawSource) { mutableStateOf(false) }
    val diagram = block.diagram
    val nodeLookup = remember(diagram.nodes) { diagram.nodes.associateBy { it.id } }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = onyxColors.codeBackground,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("diagram_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DisableSelection {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(onyxColors.codeHeader)
                        .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountTree,
                        contentDescription = null,
                        tint = onyxColors.geminiAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = diagram.title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = { showSource = !showSource },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (showSource) Icons.Outlined.AccountTree else Icons.Outlined.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (showSource) "Visual" else "Source",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onViewCode, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInFull,
                            contentDescription = "Expand source",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            if (showSource) {
                Text(
                    text = diagram.rawSource,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    ),
                    color = onyxColors.syntaxPlain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(14.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (diagram.edges.isEmpty()) {
                        diagram.nodes.forEach { node ->
                            DiagramNodePill(node = node)
                        }
                    } else {
                        diagram.edges.forEachIndexed { idx, edge ->
                            val fromNode = nodeLookup[edge.fromId] ?: DiagramNode(edge.fromId, edge.fromId)
                            val toNode = nodeLookup[edge.toId] ?: DiagramNode(edge.toId, edge.toId)

                            if (diagram.kind == DiagramKind.SEQUENCE) {
                                SequenceStepRow(
                                    stepNumber = idx + 1,
                                    from = fromNode.label,
                                    to = toNode.label,
                                    message = edge.label,
                                    dashed = edge.dashed
                                )
                            } else {
                                FlowchartEdgeRow(
                                    fromNode = fromNode,
                                    toNode = toNode,
                                    edgeLabel = edge.label,
                                    dashed = edge.dashed
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagramNodePill(node: DiagramNode) {
    val onyxColors = LocalOnyxColors.current
    val (bg, border, accent) = when (node.shape) {
        DiagramNodeShape.DIAMOND -> Triple(onyxColors.thinkingContainer, onyxColors.thinkingAccent.copy(alpha = 0.6f), onyxColors.thinkingAccent)
        DiagramNodeShape.CIRCLE -> Triple(onyxColors.successContainer, onyxColors.successAccent.copy(alpha = 0.6f), onyxColors.successAccent)
        DiagramNodeShape.ROUNDED -> Triple(onyxColors.geminiContainer, onyxColors.geminiAccent.copy(alpha = 0.55f), onyxColors.geminiAccent)
        DiagramNodeShape.RECTANGLE -> Triple(MaterialTheme.colorScheme.surfaceContainerHigh, onyxColors.hairlineStrong, MaterialTheme.colorScheme.onBackground)
    }
    val shape = when (node.shape) {
        DiagramNodeShape.CIRCLE -> CircleShape
        DiagramNodeShape.ROUNDED -> RoundedCornerShape(999.dp)
        DiagramNodeShape.DIAMOND -> RoundedCornerShape(6.dp)
        DiagramNodeShape.RECTANGLE -> RoundedCornerShape(10.dp)
    }

    Surface(
        shape = shape,
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = if (node.shape == DiagramNodeShape.DIAMOND) "◇ ${node.label}" else node.label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = accent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 160.dp)
                .padding(horizontal = 11.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun FlowchartEdgeRow(
    fromNode: DiagramNode,
    toNode: DiagramNode,
    edgeLabel: String,
    dashed: Boolean
) {
    val arrowColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DiagramNodePill(fromNode)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (edgeLabel.isNotBlank()) {
                Text(
                    text = edgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Canvas(modifier = Modifier.width(34.dp).height(12.dp)) {
                val y = size.height / 2f
                if (dashed) {
                    var x = 0f
                    while (x < size.width - 8f) {
                        drawLine(arrowColor, Offset(x, y), Offset((x + 5f).coerceAtMost(size.width - 6f), y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                        x += 9f
                    }
                } else {
                    drawLine(arrowColor, Offset(0f, y), Offset(size.width - 5f, y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
                val head = Path().apply {
                    moveTo(size.width, y)
                    lineTo(size.width - 7.dp.toPx(), y - 4.dp.toPx())
                    lineTo(size.width - 7.dp.toPx(), y + 4.dp.toPx())
                    close()
                }
                drawPath(head, color = arrowColor)
            }
        }
        DiagramNodePill(toNode)
    }
}

@Composable
private fun SequenceStepRow(
    stepNumber: Int,
    from: String,
    to: String,
    message: String,
    dashed: Boolean
) {
    val onyxColors = LocalOnyxColors.current
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "$stepNumber.",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = from,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = onyxColors.geminiAccent
                )
                Text(
                    text = if (dashed) "⇢" else "→",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = to,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = onyxColors.successAccent
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f)
            )
        }
    }
}

/**
 * Native Canvas Data-Visualization Engine (`mermaid pie`, `xychart-beta`, and ` ```chart ` JSON):
 * Renders crisp Donut Pie charts or Horizontal Bar charts with legends, values, and percentages.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnyxChartCard(
    block: MarkdownBlock.ChartBlock,
    onViewCode: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val chart = block.chart
    var showSource by remember(chart.rawSource) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = onyxColors.codeBackground,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chart_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DisableSelection {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(onyxColors.codeHeader)
                        .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PieChart,
                        contentDescription = null,
                        tint = onyxColors.successAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = chart.title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = { showSource = !showSource },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
                    ) {
                        Text(
                            text = if (showSource) "Chart" else "Data",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(onClick = onViewCode, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInFull,
                            contentDescription = "Expand data",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            if (showSource) {
                Text(
                    text = chart.rawSource,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = onyxColors.syntaxPlain,
                    modifier = Modifier.padding(14.dp)
                )
            } else if (chart.kind == ChartKind.PIE) {
                val total = remember(chart.items) { chart.items.sumOf { it.value.coerceAtLeast(0.0) }.coerceAtLeast(0.001) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.size(144.dp)) {
                            val strokeW = 24.dp.toPx()
                            val diameter = size.minDimension - strokeW
                            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                            var startAngle = -90f
                            chart.items.forEachIndexed { idx, item ->
                                val sweep = ((item.value.coerceAtLeast(0.0) / total) * 360.0).toFloat()
                                drawArc(
                                    color = CHART_PALETTE[idx % CHART_PALETTE.size],
                                    startAngle = startAngle,
                                    sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = Size(diameter, diameter),
                                    style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                                )
                                startAngle += sweep
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatCompactNumber(total),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Total",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        chart.items.forEachIndexed { idx, item ->
                            val pct = ((item.value / total) * 100.0).toInt()
                            val dotColor = CHART_PALETTE[idx % CHART_PALETTE.size]
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Text(
                                        text = "${item.label} · $pct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val maxVal = remember(chart.items) {
                    chart.items.maxOfOrNull { it.value.coerceAtLeast(0.0) }?.coerceAtLeast(0.001) ?: 1.0
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    chart.items.forEachIndexed { idx, item ->
                        val frac = (item.value.coerceAtLeast(0.0) / maxVal).toFloat().coerceIn(0.02f, 1f)
                        val barColor = CHART_PALETTE[idx % CHART_PALETTE.size]
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatCompactNumber(item.value),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = barColor
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(9.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac)
                                        .height(9.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(barColor)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Collapsible `<details><summary>` Accordion Engine.
 */
@Composable
internal fun OnyxDetailsCard(
    block: MarkdownBlock.DetailsBlock,
    summaryRendered: AnnotatedString,
    bodyContent: @Composable () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    var expanded by remember(block.summary) { mutableStateOf(block.initiallyOpen) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("details_accordion")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = { expanded = !expanded },
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DisableSelection {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
                            contentDescription = if (expanded) "Collapse section" else "Expand section",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = summaryRendered,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)
                    Box(modifier = Modifier.padding(13.dp)) {
                        bodyContent()
                    }
                }
            }
        }
    }
}

/**
 * Safe Remote Markdown Image Card (`![alt](https://...)`).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OnyxMarkdownImageCard(
    block: MarkdownBlock.ImageBlock,
    onLongPressLink: (MarkdownLink) -> Unit
) {
    val context = LocalContext.current
    val onyxColors = LocalOnyxColors.current
    val haptics = LocalHapticFeedback.current
    val link = remember(block.url, block.alt) {
        MarkdownLink(
            label = block.alt.ifBlank { extractHost(block.url) },
            url = block.url,
            host = extractHost(block.url)
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = { openSafeExternalUrl(context, block.url) },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPressLink(link)
                }
            )
            .testTag("markdown_image_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = block.url,
                contentDescription = block.alt.ifBlank { "Embedded web image" },
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 240.dp)
            )
            if (block.alt.isNotBlank()) {
                Text(
                    text = block.alt,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

private fun formatCompactNumber(v: Double): String {
    return if (v == v.toLong().toDouble()) {
        v.toLong().toString()
    } else {
        String.format(Locale.US, "%.1f", v)
    }
}
