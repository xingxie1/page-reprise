package app.pagereprise

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pagereprise.core.*

@Composable
internal fun ReadingEditor(model: StudyModel, target: ReadingPage) {
    val saved = model.editor.body.reading(target.answer, target.hash)
    var editing by remember(model.editor.draft, target) { mutableStateOf(false) }
    var needsKey by remember(model.editor.draft, target) { mutableStateOf(false) }
    val error = model.readingError(target)
    val topicOnly = saved != null
    val canRequest = !topicOnly || (model.editor.body.knowledge?.manual == null && model.editor.body.suggestedTopic == null)
    val action = when { topicOnly && model.editor.concept -> "补识别回忆提示"; topicOnly -> "补识别知识点"; error == null -> "识别这张图"; else -> "重试识别" }
    if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    if (model.recognizing(target)) Text("正在识别…", color = MaterialTheme.colorScheme.primary)
    else if (saved != null) ReadingMarkdown(saved, model.readingSize)
    Row {
        if (canRequest && !model.recognizing(target))
            TextButton(onClick = { if (model.hasReadingKey) model.recognize(target, topicOnly) else needsKey = true },
                enabled = !model.busy) { Text(action) }
        TextButton(onClick = { editing = true }, enabled = !model.busy) { Text(if (saved != null) "校对文字" else "手动誊写") }
    }
    if (needsKey) ReadingKeyDialog(model, action = "保存并识别此图", saved = {
        model.setAutomaticReading(false)
        model.recognize(target, topicOnly)
    }) { needsKey = false }
    if (editing) {
        var text by remember { mutableStateOf(saved.orEmpty()) }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text(when { model.editor.concept -> "校对知识点文字"; target.answer -> "校对答案文字"; else -> "校对题目文字" }) },
            text = { OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(max = 320.dp), minLines = 5, label = { Text("Markdown 原文") }) },
            confirmButton = { TextButton(onClick = { if (model.correctReading(target, text)) editing = false }) { Text("应用校对") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("取消") } })
    }
}

private enum class ReadingMode(val label: String) { TEXT("题目"), IMAGE("原图"), BOTH("对照") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadingQuestion(model: StudyModel, card: Card, reveal: Boolean, widePreview: Boolean, folio: Boolean = false, toggle: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = widePreview || maxWidth >= 700.dp
        val hasText = card.body.readings?.let { it.questions.isNotEmpty() || it.answers.isNotEmpty() } == true
        var mode by rememberSaveable(card.id) { mutableStateOf(ReadingMode.TEXT) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hasText) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ReadingMode.entries.forEach { choice ->
                        val tab = Modifier.testTag("read-mode-" + choice.name)
                        if (folio) {
                            Box(tab.widthIn(min = 48.dp).height(48.dp)
                                .selectable(mode == choice, role = Role.Tab) { mode = choice }, contentAlignment = Alignment.Center) {
                                Text(choice.label, color = if (mode == choice) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                if (mode == choice) HorizontalDivider(Modifier.align(Alignment.BottomCenter).width(32.dp),
                                    thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
                            }
                        } else FilterChip(mode == choice, { mode = choice }, { Text(choice.label) }, modifier = tab)
                    }
                    if (mode != ReadingMode.IMAGE) {
                        TextButton(onClick = { model.resizeReading(-2) }, enabled = model.readingSize > 15) { Text("小字") }
                        TextButton(onClick = { model.resizeReading(2) }, enabled = model.readingSize < 25) { Text("大字") }
                    }
                }
            }
            val selected = if (hasText) mode else ReadingMode.IMAGE
            ReadingSide(model, card, false, selected, wide, folio)
            val answerLabel = if (reveal) "收起答案与错因" else "核对答案与错因"
            if (folio) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(onClick = toggle) { Text(answerLabel) }
            } else OutlinedButton(onClick = toggle, modifier = Modifier.fillMaxWidth()) { Text(answerLabel) }
            if (reveal) ReadingSide(model, card, true, selected, wide, folio)
        }
    }
}

@Composable
private fun ReadingSide(model: StudyModel, card: Card, answer: Boolean, mode: ReadingMode, wide: Boolean, folio: Boolean) {
    val body = card.body
    val images = body.pages(answer)
    val label = if (answer) "参考答案" else "题干图，点按放大"
    val sideBySide = wide && mode == ReadingMode.BOTH
    val content: @Composable ColumnScope.() -> Unit = {
        if (!folio) Text(if (answer) "答案与错因" else "题干", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        if (!answer) {
            if (!folio) Text(card.label, style = MaterialTheme.typography.titleMedium)
            if (body.knowledgePoint.isNotEmpty() && body.title.isNotBlank()) Text(body.title)
        }
        else if (body.solution.isNotBlank()) Text(body.solution)
        if (sideBySide && images.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("原图", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text(if (answer) "答案" else "题目", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
        }
        images.forEach { hash ->
            val text = body.reading(answer, hash)
            if (sideBySide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) { Photo(model, hash, label) }
                    Box(Modifier.weight(1f)) {
                        if (text == null) Text("此图尚无识别文字", style = MaterialTheme.typography.bodySmall)
                        else ReadingMarkdown(text, model.readingSize)
                    }
                }
            } else {
                if (mode != ReadingMode.TEXT || text == null) Photo(model, hash, label)
                if (mode != ReadingMode.IMAGE && text != null) ReadingMarkdown(text, model.readingSize)
            }
        }
        if (!answer && body.source.isNotBlank()) Text(body.source, style = MaterialTheme.typography.bodySmall)
        if (answer && images.isEmpty() && body.solution.isBlank()) Text("尚未补充答案，可对照原稿自行判断。")
    }
    if (folio) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    else Sheet(Modifier.fillMaxWidth(), content)
}
