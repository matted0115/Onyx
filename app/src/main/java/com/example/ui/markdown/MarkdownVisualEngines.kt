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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Difference
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Timeline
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
                        imageVector = if (chart.kind == ChartKind.LINE || chart.kind == ChartKind.AREA) {
                            Icons.Outlined.ShowChart
                        } else {
                            Icons.Outlined.PieChart
                        },
                        contentDescription = null,
                        tint = if (chart.kind == ChartKind.LINE || chart.kind == ChartKind.AREA) {
                            onyxColors.geminiAccent
                        } else {
                            onyxColors.successAccent
                        },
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
            } else if (chart.kind == ChartKind.LINE || chart.kind == ChartKind.AREA) {
                val values = remember(chart.items) { chart.items.map { it.value } }
                val minVal = remember(values) { values.minOrNull() ?: 0.0 }
                val maxVal = remember(values) { values.maxOrNull() ?: 1.0 }
                val avgVal = remember(values) { if (values.isNotEmpty()) values.average() else 0.0 }
                val span = (maxVal - minVal).takeIf { it > 0.0001 } ?: 1.0
                val lineAccent = onyxColors.geminiAccent
                val gridColor = onyxColors.hairlineSubtle.copy(alpha = 0.7f)
                val dotBg = onyxColors.codeBackground

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                    ) {
                        val padH = 10.dp.toPx()
                        val padV = 12.dp.toPx()
                        val plotW = (size.width - padH * 2f).coerceAtLeast(1f)
                        val plotH = (size.height - padV * 2f).coerceAtLeast(1f)

                        // Subtle horizontal reference gridlines
                        for (g in 0..3) {
                            val gy = padV + plotH * (g / 3f)
                            drawLine(
                                color = gridColor,
                                start = Offset(padH, gy),
                                end = Offset(size.width - padH, gy),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        val pts = chart.items.mapIndexed { idx, item ->
                            val xFrac = if (chart.items.size == 1) 0.5f else idx.toFloat() / (chart.items.size - 1).toFloat()
                            val yFrac = ((item.value - minVal) / span).toFloat().coerceIn(0f, 1f)
                            Offset(
                                x = padH + xFrac * plotW,
                                y = padV + (1f - yFrac) * plotH
                            )
                        }

                        if (pts.size >= 2) {
                            val linePath = Path().apply {
                                moveTo(pts.first().x, pts.first().y)
                                for (k in 1 until pts.size) {
                                    val prev = pts[k - 1]
                                    val cur = pts[k]
                                    val midX = (prev.x + cur.x) / 2f
                                    cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                                }
                            }

                            val fillPath = Path().apply {
                                addPath(linePath)
                                lineTo(pts.last().x, padV + plotH)
                                lineTo(pts.first().x, padV + plotH)
                                close()
                            }

                            val areaAlpha = if (chart.kind == ChartKind.AREA) 0.34f else 0.16f
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(lineAccent.copy(alpha = areaAlpha), Color.Transparent),
                                    startY = padV,
                                    endY = padV + plotH
                                )
                            )

                            drawPath(
                                path = linePath,
                                color = lineAccent,
                                style = Stroke(
                                    width = 2.4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        pts.forEach { pt ->
                            drawCircle(color = dotBg, radius = 4.6.dp.toPx(), center = pt)
                            drawCircle(color = lineAccent, radius = 3.2.dp.toPx(), center = pt)
                        }
                    }

                    // X-axis labels row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val maxLabels = 6
                        val step = ((chart.items.size - 1) / (maxLabels - 1).coerceAtLeast(1)).coerceAtLeast(1)
                        val shown = if (chart.items.size <= maxLabels) {
                            chart.items
                        } else {
                            chart.items.filterIndexed { i, _ -> i % step == 0 || i == chart.items.lastIndex }
                        }
                        shown.forEach { datum ->
                            Text(
                                text = datum.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Min / Avg / Max quick stat strip
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Min" to formatCompactNumber(minVal),
                            "Avg" to formatCompactNumber(avgVal),
                            "Max" to formatCompactNumber(maxVal)
                        ).forEach { (lbl, valueStr) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = lbl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = valueStr,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = lineAccent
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

/**
 * Native Mermaid Timeline & Gantt Roadmap Engine (`mermaid timeline` & `mermaid gantt`):
 * Renders a sleek vertical milestone rail with period chips, phase details, and Visual/Source toggle.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnyxTimelineCard(
    block: MarkdownBlock.TimelineBlock,
    onViewCode: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    var showSource by remember(block.rawSource) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = onyxColors.codeBackground,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("timeline_card")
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
                        imageVector = Icons.Outlined.Timeline,
                        contentDescription = null,
                        tint = onyxColors.thinkingAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = block.title,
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
                            text = if (showSource) "Roadmap" else "Source",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(onClick = onViewCode, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInFull,
                            contentDescription = "Expand timeline source",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            if (showSource) {
                Text(
                    text = block.rawSource,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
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
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    block.milestones.forEachIndexed { idx, milestone ->
                        val isLast = idx == block.milestones.lastIndex
                        val dotColor = CHART_PALETTE[idx % CHART_PALETTE.size]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(16.dp).fillMaxHeight()
                            ) {
                                Spacer(modifier = Modifier.height(5.dp))
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                if (!isLast) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .weight(1f)
                                            .padding(vertical = 3.dp)
                                            .background(onyxColors.hairlineStrong.copy(alpha = 0.65f))
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(bottom = if (isLast) 2.dp else 14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = milestone.period,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = dotColor
                                )
                                Text(
                                    text = milestone.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                if (milestone.details.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        milestone.details.forEach { detail ->
                                            Surface(
                                                shape = RoundedCornerShape(7.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
                                            ) {
                                                Text(
                                                    text = detail,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Collapsible JSON Tree Inspector Engine (` ```json ` / ` ```jsonc `):
 * Lets users inspect structured JSON payloads with collapsible objects/arrays, syntax-typed values,
 * item counts, 1-tap value copy, Tree/Raw toggle, Expand, and Save `.json`.
 */
@Composable
internal fun OnyxJsonTreeCard(
    block: MarkdownBlock.JsonTreeBlock,
    onViewCode: () -> Unit,
    onDownloadCode: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    var showRaw by remember(block.rawJson.hashCode()) { mutableStateOf(false) }
    var copiedFeedback by remember(block.rawJson.hashCode()) { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback != null) {
            delay(1500L)
            copiedFeedback = null
        }
    }

    val summaryCount = remember(block.root) {
        when (val r = block.root) {
            is JsonTreeNode.ObjectNode -> "${r.entries.size} keys"
            is JsonTreeNode.ArrayNode -> "${r.items.size} items"
            is JsonTreeNode.PrimitiveNode -> "value"
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = onyxColors.codeBackground,
        border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("json_tree_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DisableSelection {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(onyxColors.codeHeader)
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DataObject,
                        contentDescription = null,
                        tint = onyxColors.syntaxKeyword,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = copiedFeedback ?: "JSON · $summaryCount",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (copiedFeedback != null) onyxColors.successAccent else MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = { showRaw = !showRaw },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
                    ) {
                        Text(
                            text = if (showRaw) "Tree" else "Raw",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            clipboard.setText(AnnotatedString(block.rawJson))
                            copiedFeedback = "Copied JSON"
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (copiedFeedback == "Copied JSON") Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = "Copy JSON",
                            tint = if (copiedFeedback == "Copied JSON") onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    IconButton(onClick = onDownloadCode, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = "Download JSON",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    IconButton(onClick = onViewCode, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInFull,
                            contentDescription = "Expand JSON",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = onyxColors.hairlineSubtle, thickness = 1.dp)

            if (showRaw) {
                Text(
                    text = block.rawJson,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    ),
                    color = onyxColors.syntaxPlain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    JsonTreeNodeRow(
                        label = null,
                        node = block.root,
                        depth = 0,
                        onCopyValue = { label, rawVal ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            clipboard.setText(AnnotatedString(rawVal))
                            copiedFeedback = "Copied $label"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun JsonTreeNodeRow(
    label: String?,
    node: JsonTreeNode,
    depth: Int,
    onCopyValue: (label: String, value: String) -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val indent = (depth * 14).dp

    when (node) {
        is JsonTreeNode.PrimitiveNode -> {
            val valColor = when (node.kind) {
                JsonPrimitiveKind.STRING -> onyxColors.syntaxString
                JsonPrimitiveKind.NUMBER -> onyxColors.syntaxNumber
                JsonPrimitiveKind.BOOLEAN -> onyxColors.syntaxKeyword
                JsonPrimitiveKind.NULL -> onyxColors.syntaxComment
            }
            val cleanCopy = if (node.kind == JsonPrimitiveKind.STRING) {
                node.displayValue.removeSurrounding("\"")
            } else {
                node.displayValue
            }
            Row(
                modifier = Modifier
                    .padding(start = indent)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onCopyValue(label ?: "value", cleanCopy) }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (label != null) {
                    Text(
                        text = "$label:",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = onyxColors.geminiAccent
                    )
                }
                Text(
                    text = node.displayValue,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp
                    ),
                    color = valColor
                )
            }
        }

        is JsonTreeNode.ObjectNode -> {
            var expanded by remember(label, depth, node.entries.size) { mutableStateOf(depth < 2) }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier
                        .padding(start = indent)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 3.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DisableSelection {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
                            contentDescription = if (expanded) "Collapse object" else "Expand object",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    if (label != null) {
                        Text(
                            text = "$label:",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = onyxColors.geminiAccent
                        )
                    }
                    Text(
                        text = if (expanded) "{${node.entries.size}}" else "{ ${node.entries.size} keys }",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (expanded) {
                    node.entries.take(40).forEach { (k, child) ->
                        JsonTreeNodeRow(
                            label = k,
                            node = child,
                            depth = depth + 1,
                            onCopyValue = onCopyValue
                        )
                    }
                    if (node.entries.size > 40) {
                        Text(
                            text = "… +${node.entries.size - 40} more keys (tap Expand)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = ((depth + 1) * 14).dp, top = 2.dp)
                        )
                    }
                }
            }
        }

        is JsonTreeNode.ArrayNode -> {
            var expanded by remember(label, depth, node.items.size) { mutableStateOf(depth < 2 && node.items.size <= 10) }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier
                        .padding(start = indent)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 3.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DisableSelection {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
                            contentDescription = if (expanded) "Collapse array" else "Expand array",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    if (label != null) {
                        Text(
                            text = "$label:",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = onyxColors.geminiAccent
                        )
                    }
                    Text(
                        text = "[${node.items.size}]",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = onyxColors.syntaxType
                    )
                }
                if (expanded) {
                    node.items.take(30).forEachIndexed { idx, child ->
                        JsonTreeNodeRow(
                            label = "[$idx]",
                            node = child,
                            depth = depth + 1,
                            onCopyValue = onCopyValue
                        )
                    }
                    if (node.items.size > 30) {
                        Text(
                            text = "… +${node.items.size - 30} more items (tap Expand)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = ((depth + 1) * 14).dp, top = 2.dp)
                        )
                    }
                }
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
