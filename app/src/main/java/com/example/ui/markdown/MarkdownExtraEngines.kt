package com.example.ui.markdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOnyxColors
import kotlinx.coroutines.delay
import java.util.Locale

@Immutable
data class ParsedCsvTable(
    val headers: List<String>,
    val rows: List<List<String>>,
    val delimiter: Char
)

@Immutable
data class PaletteSwatchItem(
    val name: String,
    val hex: String,
    val argb: Int
)

private val STATE_TRANSITION_REGEX = Regex("""^([^\s:]+)\s*-->\s*([^\s:]+)(?:\s*:\s*(.+))?$""")
private val HEX_SWATCH_REGEX = Regex("""#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})\b""")

/**
 * Parses Mermaid `stateDiagram` / `stateDiagram-v2` into our native [ParsedDiagram] engine
 * so state machines render with crisp circles (`[*]`), rounded states, and labeled arrows.
 */
internal fun parseMermaidStateDiagram(source: String): ParsedDiagram? {
    val lines = source.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("%%") }
    if (lines.isEmpty()) return null
    val header = lines.first().lowercase(Locale.US)
    if (!header.startsWith("statediagram")) return null

    val nodesMap = LinkedHashMap<String, DiagramNode>()
    val edges = ArrayList<DiagramEdge>()
    var startCounter = 0

    fun ensureNode(rawId: String, isSource: Boolean): String {
        if (rawId == "[*]") {
            val id = if (isSource) "__start_${startCounter++}" else "__end"
            val label = if (isSource) "Start" else "End"
            nodesMap.putIfAbsent(id, DiagramNode(id = id, label = label, shape = DiagramNodeShape.CIRCLE))
            return id
        }
        nodesMap.putIfAbsent(rawId, DiagramNode(id = rawId, label = rawId, shape = DiagramNodeShape.ROUNDED))
        return rawId
    }

    for (idx in 1 until lines.size) {
        val line = lines[idx]
        if (line.startsWith("direction ", ignoreCase = true) || line == "{" || line == "}") continue
        val m = STATE_TRANSITION_REGEX.find(line)
        if (m != null) {
            val from = ensureNode(m.groupValues[1].trim(), isSource = true)
            val to = ensureNode(m.groupValues[2].trim(), isSource = false)
            val label = m.groupValues[3].trim()
            edges.add(DiagramEdge(fromId = from, toId = to, label = label, dashed = false))
        }
    }

    if (nodesMap.size < 2 || edges.isEmpty()) return null
    return ParsedDiagram(
        kind = DiagramKind.FLOWCHART,
        title = "State Diagram",
        nodes = nodesMap.values.toList(),
        edges = edges,
        rawSource = source
    )
}

/**
 * RFC-4180 compliant CSV / TSV parser supporting quoted fields and escaped quotes (`""`).
 */
internal fun parseCsvTable(source: String, forceTsv: Boolean = false): ParsedCsvTable? {
    val rawLines = source.lines().filter { it.isNotBlank() }
    if (rawLines.size < 2) return null
    val delimiter = if (forceTsv || (!rawLines.first().contains(',') && rawLines.first().contains('\t'))) '\t' else ','

    fun parseLine(line: String): List<String> {
        val cells = ArrayList<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cur.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        cells.add(cur.toString().trim())
                        cur.setLength(0)
                    }
                    else -> cur.append(c)
                }
            }
            i++
        }
        cells.add(cur.toString().trim())
        return cells
    }

    val headers = parseLine(rawLines.first())
    if (headers.size < 2) return null
    val rows = rawLines.drop(1).take(200).map { parseLine(it) }
    if (rows.isEmpty()) return null
    return ParsedCsvTable(headers = headers, rows = rows, delimiter = delimiter)
}

/**
 * Parses ` ```palette ` / ` ```colors ` code blocks into rich swatch items.
 * Accepts lines like `Primary: #3B82F6`, `#10B981 Emerald`, or plain `#A78BFA`.
 */
internal fun parseColorPalette(source: String): List<PaletteSwatchItem>? {
    val swatches = ArrayList<PaletteSwatchItem>()
    for (line in source.lines()) {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("//") || trimmed.startsWith("/*")) continue
        val matches = HEX_SWATCH_REGEX.findAll(trimmed).toList()
        for (m in matches) {
            val hexDigits = m.groupValues[1].uppercase(Locale.US)
            val argb = if (hexDigits.length == 6) {
                (0xFF000000L or hexDigits.toLong(16)).toInt()
            } else {
                hexDigits.toLong(16).toInt()
            }
            val labelCandidate = if (matches.size == 1) {
                trimmed.replace(m.value, "")
                    .replace(":", "")
                    .replace("-", " ")
                    .replace("\"", "")
                    .replace(",", "")
                    .trim()
            } else {
                ""
            }
            val hexLabel = "#$hexDigits"
            swatches.add(
                PaletteSwatchItem(
                    name = labelCandidate.ifBlank { hexLabel },
                    hex = hexLabel,
                    argb = argb
                )
            )
        }
    }
    return swatches.take(24).takeIf { it.size >= 2 }
}

/**
 * Interactive CSV/TSV Data Table Engine with live search filter, tap-to-sort columns,
 * Copy CSV, and Download `.csv`.
 */
@Composable
internal fun OnyxCsvDataTableCard(
    block: MarkdownBlock.CsvTableBlock,
    onViewCode: () -> Unit,
    onDownloadCode: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    var searchQuery by remember { mutableStateOf("") }
    var sortCol by remember { mutableIntStateOf(-1) }
    var sortAsc by remember { mutableStateOf(true) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
    }

    val displayedRows = remember(block.table.rows, searchQuery, sortCol, sortAsc) {
        val q = searchQuery.trim().lowercase(Locale.US)
        val filtered = if (q.isEmpty()) {
            block.table.rows
        } else {
            block.table.rows.filter { row -> row.any { it.lowercase(Locale.US).contains(q) } }
        }
        if (sortCol < 0) {
            filtered
        } else {
            val cmp = Comparator<List<String>> { a, b ->
                val av = a.getOrNull(sortCol).orEmpty()
                val bv = b.getOrNull(sortCol).orEmpty()
                val an = av.replace(",", "").toDoubleOrNull()
                val bn = bv.replace(",", "").toDoubleOrNull()
                if (an != null && bn != null) an.compareTo(bn) else av.compareTo(bv, ignoreCase = true)
            }
            if (sortAsc) filtered.sortedWith(cmp) else filtered.sortedWith(cmp.reversed())
        }
    }

    DisableSelection {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("csv_data_table_card")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TableChart,
                        contentDescription = null,
                        tint = onyxColors.successAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (block.table.delimiter == '\t') "TSV Data" else "CSV Table",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = "${displayedRows.size}/${block.table.rows.size} rows",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            clipboard.setText(AnnotatedString(block.fallbackCodeBlock.code))
                            copied = true
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = "Copy CSV",
                            tint = if (copied) onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onDownloadCode,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = "Download CSV",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onViewCode,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInFull,
                            contentDescription = "View raw CSV",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Compact live filter bar
                if (block.table.rows.size > 3) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(15.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Filter rows or tap any column header to sort…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.labelMedium.copy(
                                    color = MaterialTheme.colorScheme.onBackground
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear filter",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { searchQuery = "" }
                            )
                        }
                    }
                }

                HorizontalDivider(color = onyxColors.hairlineSubtle)

                // Horizontally scrollable sortable table
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    // Sortable column header row
                    Row(
                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                    ) {
                        block.table.headers.forEachIndexed { colIdx, header ->
                            val isSorted = sortCol == colIdx
                            Row(
                                modifier = Modifier
                                    .widthIn(min = 104.dp, max = 210.dp)
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (sortCol == colIdx) {
                                            if (sortAsc) sortAsc = false else sortCol = -1
                                        } else {
                                            sortCol = colIdx
                                            sortAsc = true
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = header,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isSorted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isSorted) {
                                    Icon(
                                        imageVector = if (sortAsc) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = onyxColors.hairlineSubtle)

                    displayedRows.take(50).forEachIndexed { rowIdx, row ->
                        Row(
                            modifier = Modifier.background(
                                if (rowIdx % 2 == 1) MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
                                else Color.Transparent
                            )
                        ) {
                            block.table.headers.indices.forEach { colIdx ->
                                Text(
                                    text = row.getOrNull(colIdx).orEmpty(),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 12.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .widthIn(min = 104.dp, max = 210.dp)
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                        if (rowIdx < displayedRows.take(50).lastIndex) {
                            HorizontalDivider(color = onyxColors.hairlineSubtle.copy(alpha = 0.45f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Color Palette Swatch Engine (` ```palette ` / ` ```colors `) with 1-tap Hex copy.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnyxColorPaletteCard(
    block: MarkdownBlock.ColorPaletteBlock,
    onViewCode: () -> Unit
) {
    val onyxColors = LocalOnyxColors.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    var copiedHex by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedHex) {
        if (copiedHex != null) {
            delay(1400L)
            copiedHex = null
        }
    }

    DisableSelection {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, onyxColors.hairlineSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("color_palette_card")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Color Palette (${block.swatches.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (copiedHex != null) "Copied $copiedHex" else "Tap swatch to copy",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (copiedHex != null) onyxColors.successAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = onViewCode,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInFull,
                            contentDescription = "View palette source",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    block.swatches.forEach { swatch ->
                        val color = Color(swatch.argb)
                        val onSwatch = if (color.luminance() > 0.48f) Color.Black else Color.White
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                clipboard.setText(AnnotatedString(swatch.hex))
                                copiedHex = swatch.hex
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, onyxColors.hairlineSubtle)
                        ) {
                            Column(
                                modifier = Modifier.widthIn(min = 96.dp, max = 132.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .background(color),
                                    contentAlignment = Alignment.BottomEnd
                                ) {
                                    Text(
                                        text = swatch.hex,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = onSwatch.copy(alpha = 0.92f),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                    Text(
                                        text = swatch.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
