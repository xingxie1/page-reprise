package app.pagereprise

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.Paragraph
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser

private val choiceLine = Regex(""" {0,3}([A-D])[.．、)）:：][ \t]*(\S.*)""")
private val answerLine = Regex("""(?:【(?:参考答案|正确答案|答案)】|(?:参考答案|正确答案|答案)[ \t]*[:：])[ \t]*(.*)""")
private val answerLetter = Regex("""([A-D])(?:[.。])?""")
private val choiceParser = Parser.builder().extensions(listOf(TablesExtension.create())).includeSourceSpans(IncludeSourceSpans.BLOCKS).build()

internal data class QuestionChoices(val stem: String, val options: List<String>)

private fun paragraphs(text: String) = generateSequence(choiceParser.parse(text).firstChild) { it.next }.filterIsInstance<Paragraph>()

internal fun questionChoices(text: String): QuestionChoices? {
    val lines = text.lines()
    val tail = lines.withIndex().filter { it.value.isNotBlank() }.takeLast(4)
    if (tail.size != 4) return null
    val start = tail.first().index
    val options = tail.mapIndexed { index, line ->
        val match = choiceLine.matchEntire(line.value.trimEnd()) ?: return null
        if (match.groupValues[1].single() != 'A' + index) return null
        match.groupValues[2]
    }
    val paragraphLines = paragraphs(text).flatMap { it.sourceSpans.asSequence() }.map { it.lineIndex }.toSet()
    if (tail.any { it.index !in paragraphLines }) return null
    if (lines.take(start).any { choiceLine.matches(it) }) return null
    return QuestionChoices(lines.take(start).joinToString("\n").trimEnd(), options)
}

internal fun explicitChoiceAnswer(texts: List<String>): Char? {
    val answers = mutableSetOf<Char>()
    for (text in texts) {
        val bare = answerLetter.matchEntire(text.trim())
        if (bare != null) {
            answers.add(bare.groupValues[1].single())
            continue
        }
        if (!text.contains("答案")) continue
        val lines = text.lines()
        for (span in paragraphs(text).flatMap { it.sourceSpans.asSequence() }) {
            val labeled = lines.getOrNull(span.lineIndex)?.trim()?.let(answerLine::matchEntire) ?: continue
            val letter = answerLetter.matchEntire(labeled.groupValues[1].trim()) ?: return null
            answers.add(letter.groupValues[1].single())
        }
    }
    return answers.singleOrNull()
}

@Composable
internal fun ChoiceGrid(choices: QuestionChoices, size: Int, selected: Char?, answer: Char?, revealed: Boolean, choose: (Char) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val columns = if (maxWidth >= 268.dp && choices.options.all { it.length <= 58 }) 2 else 1
        Layout(content = {
            choices.options.forEachIndexed { index, content ->
                val letter = 'A' + index
                val right = revealed && answer == letter
                val wrong = revealed && answer != null && selected == letter && !right
                val marked = right || selected == letter
                val color = when {
                    wrong -> colors.error
                    marked -> colors.primary
                    else -> colors.onSurfaceVariant
                }
                val fill = when {
                    wrong -> colors.errorContainer
                    marked -> colors.secondaryContainer
                    else -> Color.Transparent
                }
                Box(Modifier.clip(actionShape).background(fill)
                    .testTag("choice-$letter")
                    .semantics {
                        contentDescription = "$letter  " + content.replace("$", "")
                        if (right) stateDescription = "正确答案"
                        else if (wrong) stateDescription = "已选，答案不符"
                    }.selectable(selected == letter, enabled = !revealed, role = Role.RadioButton) { choose(letter) })
                CompositionLocalProvider(LocalContentColor provides if (marked) color else colors.onSurface) {
                    Row(Modifier.clearAndSetSemantics { }.padding(horizontal = 7.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.sizeIn(minWidth = 23.dp, minHeight = 23.dp).border(1.dp, color, CircleShape)
                            .background(if (selected == letter) color else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                            Text(letter.toString(), color = if (selected == letter) colors.background else color,
                                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Box(Modifier.weight(1f)) { ReadingMarkdown(content, size) }
                        Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
                            if (marked && (answer != null || !revealed))
                                ShelfIcon(if (wrong) ShelfGlyph.CLOSE else ShelfGlyph.CHECK, Modifier.size(14.dp), color)
                        }
                    }
                }
            }
        }) { measurables, constraints ->
            val gap = 10.dp.roundToPx()
            val minimum = 52.dp.roundToPx()
            val width = constraints.maxWidth
            val cellWidth = ((width - gap * (columns - 1)) / columns).coerceAtLeast(0)
            val copies = measurables.filterIndexed { index, _ -> index % 2 == 1 }
                .map { it.measure(Constraints.fixedWidth(cellWidth)) }
            val rowHeights = copies.chunked(columns).map { row -> maxOf(minimum, row.maxOf { it.height }) }
            val buttons = measurables.filterIndexed { index, _ -> index % 2 == 0 }
                .mapIndexed { index, button -> button.measure(Constraints.fixed(cellWidth, rowHeights[index / columns])) }
            layout(width, rowHeights.sum() + gap * (rowHeights.size - 1)) {
                var top = 0
                rowHeights.forEachIndexed { row, height ->
                    repeat(columns) { column ->
                        val index = row * columns + column
                        val start = column * (cellWidth + gap)
                        buttons[index].placeRelative(start, top)
                        copies[index].placeRelative(start, top + (height - copies[index].height) / 2)
                    }
                    top += height + gap
                }
            }
        }
    }
}
