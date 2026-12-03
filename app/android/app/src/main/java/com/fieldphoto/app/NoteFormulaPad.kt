package com.fieldphoto.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal data class NoteFraction(
    val numerator: String = "",
    val denominator: String = "",
    val editingDenominator: Boolean = false,
) {
    fun appendTo(note: String): String {
        if (numerator.isBlank() || denominator.isBlank()) return note
        val prefix = note.withoutLastFormulaResult()
        return "${prefix}[${numerator.trim()}]/[${denominator.trim()}]"
    }
}

@Composable
internal fun NoteFormulaPad(
    note: String,
    fraction: NoteFraction?,
    enabled: Boolean,
    onNoteChange: (String) -> Unit,
    onFractionChange: (NoteFraction?) -> Unit,
) {
    val input = note.withoutLastFormulaResult()
    val expression = fraction?.appendTo(input) ?: input
    val currentLine = expression.substringAfterLast('\n')
    val result = remember(currentLine, fraction) {
        if (fraction != null && (fraction.numerator.isBlank() || fraction.denominator.isBlank())) null
        else formulaLineResult(currentLine)
    }
    var lastResult by remember(expression.substringBeforeLast('\n', "")) { mutableStateOf<String?>(null) }
    SideEffect {
        if (currentLine.isBlank()) lastResult = null
        else if (result != null) lastResult = result
    }
    val displayResult = result ?: lastResult.takeIf { currentLine.isNotBlank() }
    val previewScroll = rememberScrollState()
    LaunchedEffect(previewScroll.maxValue) {
        if (previewScroll.maxValue != Int.MAX_VALUE) previewScroll.scrollTo(previewScroll.maxValue)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.small,
    ) {
        Column(Modifier.height(112.dp).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Box(Modifier.fillMaxWidth().weight(1f).verticalScroll(previewScroll)) {
                NoteText(expression.ifBlank { "กดตัวเลขเพื่อพิมพ์สูตร" })
            }
            Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.CenterEnd) {
                val label = when {
                    result != null -> "= $result"
                    displayResult != null -> "ผลล่าสุด = $displayResult"
                    else -> "= —"
                }
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (result == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (fraction == null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onFractionChange(NoteFraction()) }, enabled = enabled) {
                Text("เพิ่มเศษส่วน")
            }
            TextButton(
                onClick = { onNoteChange(saveLatestFormulaResult(note.trimEnd(' ')) + "\n") },
                enabled = enabled && note.isNotBlank(),
            ) {
                Text("ขึ้นบรรทัด")
            }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !fraction.editingDenominator,
                onClick = { onFractionChange(fraction.copy(editingDenominator = false)) },
                label = { Text("เศษ") },
                enabled = enabled,
            )
            FilterChip(
                selected = fraction.editingDenominator,
                onClick = { onFractionChange(fraction.copy(editingDenominator = true)) },
                label = { Text("ส่วน") },
                enabled = enabled,
            )
            TextButton(onClick = { onFractionChange(null) }, enabled = enabled) { Text("ยกเลิก") }
        }
        Text("เศษ  ${fraction.numerator.ifBlank { "—" }}", maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("ส่วน  ${fraction.denominator.ifBlank { "—" }}", maxLines = 1, overflow = TextOverflow.Ellipsis)
        TextButton(
            onClick = {
                onNoteChange(fraction.appendTo(note))
                onFractionChange(null)
            },
            enabled = enabled && fraction.numerator.isNotBlank() && fraction.denominator.isNotBlank(),
        ) { Text("ใส่เศษส่วน") }
    }

    val keys = remember {
        listOf("7", "8", "9", "/", "4", "5", "6", "×", "1", "2", "3", "−", ".", "0", "(", ")", "⌫", "+")
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        keys.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { key ->
                    FilledTonalButton(
                        onClick = {
                            when {
                                fraction == null -> onNoteChange(editFormula(input, key))
                                fraction.editingDenominator ->
                                    onFractionChange(fraction.copy(denominator = editFormula(fraction.denominator, key)))
                                else -> onFractionChange(fraction.copy(numerator = editFormula(fraction.numerator, key)))
                            }
                        },
                        modifier = Modifier.weight(1f).semantics {
                            if (key == "⌫") contentDescription = "ลบตัวท้าย"
                        },
                        contentPadding = PaddingValues(0.dp),
                        enabled = enabled,
                    ) { Text(key, style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
    }
}

internal fun String.withoutLastFormulaResult(): String {
    val lastLine = substringAfterLast('\n')
    if ('=' !in lastLine || formulaLineResult(lastLine) == null) return this
    return dropLast(lastLine.length) + lastLine.substringBefore('=').trimEnd()
}

@Composable
internal fun NoteFormulaSummary(content: String, modifier: Modifier = Modifier) {
    val result = remember(content) {
        content.lineSequence().toList().asReversed().firstNotNullOfOrNull { line ->
            if ('=' in line || line.any { it in "×−" } || line.contains(" + ") ||
                line.contains(" / ") || fractionPattern.containsMatchIn(line)
            ) formulaLineResult(line) else null
        }
    }
    result?.let { FormulaResult(it, modifier) }
}

@Composable
private fun FormulaResult(value: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text("= $value", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

private fun editFormula(value: String, key: String): String {
    return when (key) {
        "⌫" -> {
            val trimmed = value.trimEnd(' ')
            val lastFraction = fractionPattern.findAll(trimmed).lastOrNull()
            val previous = if (lastFraction != null && lastFraction.range.last == trimmed.lastIndex) {
                trimmed.substring(0, lastFraction.range.first)
            } else {
                trimmed.dropLast(1)
            }
            val previousEnd = previous.trimEnd(' ')
            if (previousEnd.isNotEmpty() && previousEnd.last() in "+−×/") "$previousEnd " else previous
        }
        "+", "−", "×", "/" -> value.trimEnd(' ') + " $key "
        else -> value + key
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NoteText(content: String, maxLines: Int = Int.MAX_VALUE) {
    if (!fractionPattern.containsMatchIn(content)) {
        Text(content, maxLines = maxLines)
        return
    }

    val lines = content.lines()
    Column {
        lines.take(maxLines).forEach { line ->
            FlowRow(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                var end = 0
                fractionPattern.findAll(line).forEach { match ->
                    if (match.range.first > end) Text(line.substring(end, match.range.first))
                    Column(
                        modifier = Modifier.padding(horizontal = 2.dp).width(IntrinsicSize.Max),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(match.groups[1]?.value ?: match.groupValues[3], Modifier.padding(horizontal = 4.dp))
                        HorizontalDivider()
                        Text(match.groups[2]?.value ?: match.groupValues[4], Modifier.padding(horizontal = 4.dp))
                    }
                    end = match.range.last + 1
                }
                if (end < line.length || line.isEmpty()) Text(line.substring(end))
            }
        }
        if (lines.size > maxLines) Text("…")
    }
}

