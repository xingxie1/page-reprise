package app.pagereprise

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChoiceGrid(choices: QuestionChoices, size: Int, selected: Char?, answer: Char?, revealed: Boolean, choose: (Char) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val columns = if (maxWidth >= 268.dp && choices.options.all { it.length <= 58 }) 2 else 1
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = columns,
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    else -> colors.surface.copy(alpha = .2f)
                }
                Surface(Modifier.weight(1f).fillMaxRowHeight().heightIn(min = 52.dp).clip(actionShape).testTag("choice-$letter")
                    .semantics {
                        if (right) stateDescription = "正确答案"
                        else if (wrong) stateDescription = "已选，答案不符"
                    }.selectable(selected == letter, enabled = !revealed, role = Role.RadioButton) { choose(letter) },
                    shape = actionShape, border = BorderStroke(1.dp, if (marked) color else colors.outlineVariant), color = fill,
                    contentColor = if (marked) color else colors.onSurface) {
                    Row(Modifier.padding(horizontal = 11.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(letter.toString(), color = color, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Box(Modifier.weight(1f)) { ReadingMarkdown(content, size) }
                        Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
                            if (marked && (answer != null || !revealed))
                                ShelfIcon(if (wrong) ShelfGlyph.CLOSE else ShelfGlyph.CHECK, Modifier.size(14.dp), color)
                        }
                    }
                }
            }
        }
    }
}
