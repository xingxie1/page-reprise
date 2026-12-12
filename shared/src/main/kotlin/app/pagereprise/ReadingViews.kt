package app.pagereprise

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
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

internal enum class ReadingMode(val label: String) { TEXT("题目"), IMAGE("原图"), BOTH("对照") }

@Composable
internal fun ReadingTools(model: StudyModel, card: Card, mode: ReadingMode, change: (ReadingMode) -> Unit,
                          focusMode: Boolean = false, toggleFocus: (() -> Unit)? = null, more: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val hasText = card.body.readings?.let { it.questions.isNotEmpty() || it.answers.isNotEmpty() } == true
    if (!hasText && more == null && toggleFocus == null) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hasText) ReadingMode.entries.forEach { choice ->
            val active = mode == choice
            Box(Modifier.widthIn(min = 48.dp).height(48.dp).testTag("read-mode-" + choice.name)
                .selectable(active, role = Role.Tab) { change(choice) }, contentAlignment = Alignment.Center) {
                Text(choice.label, Modifier.background(if (active) colors.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                    RoundedCornerShape(7.dp)).padding(horizontal = 9.dp, vertical = 7.dp),
                    color = if (active) colors.primary else colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.weight(1f))
        if (mode != ReadingMode.IMAGE) Box {
            var sizes by remember { mutableStateOf(false) }
            IconButton({ sizes = true }, Modifier.semantics { contentDescription = "调整字号" }) { Text("Aa") }
            DropdownMenu(sizes, { sizes = false }, shape = shelfShape, containerColor = colors.surface) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ model.resizeReading(-2) }, enabled = model.readingSize > 15) { Text("小字") }
                    Text(model.readingSize.toString())
                    TextButton({ model.resizeReading(2) }, enabled = model.readingSize < 25) { Text("大字") }
                }
            }
        }
        if (toggleFocus != null) IconButton(toggleFocus, Modifier.testTag("focus-mode").semantics {
            contentDescription = if (focusMode) "退出专注阅读" else "专注阅读"
        }) { ShelfIcon(if (focusMode) ShelfGlyph.SHRINK else ShelfGlyph.EXPAND) }
        if (more != null) IconButton(more, Modifier.testTag("card-actions").semantics { contentDescription = "题目操作" }) {
            ShelfIcon(ShelfGlyph.MORE)
        }
    }
}

@Composable
internal fun FolioHeading(card: Card, today: java.time.LocalDate, wide: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("第 " + card.numberLabel.drop(1) + " 题", style = MaterialTheme.typography.labelLarge, color = colors.primary)
        Text("　|　" + Subjects.name(card.subject) + if (card.plan.focus) " · 重点本" else "",
            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        val day = card.plan.due
        val late = day != null && day < today
        val status = when {
            card.conflict -> "待核对"
            day == null -> "已掌握"
            late -> "逾期 " + (today.toEpochDay() - day.toEpochDay()) + " 天"
            today == day -> "今天到期"
            else -> "${day.monthValue} 月 ${day.dayOfMonth} 日复习"
        }
        Text(status, Modifier.background(if (late) colors.tertiaryContainer else colors.secondaryContainer,
            RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
            color = if (late) colors.tertiary else colors.primary, style = MaterialTheme.typography.labelMedium)
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(2) { HorizontalDivider(color = colors.outlineVariant) }
    }
    val title = card.body.knowledgePoint.ifBlank { card.body.title }
    if (title.isNotBlank()) Text(title, fontSize = if (wide) 28.sp else 23.sp, lineHeight = if (wide) 42.sp else 35.sp,
        fontWeight = FontWeight.SemiBold, fontFamily = conceptHeadingFont)
}

@Composable
internal fun ReadingQuestion(model: StudyModel, card: Card, reveal: Boolean, widePreview: Boolean,
                             folioMode: ReadingMode? = null, reviewing: Boolean = false, toggle: () -> Unit) {
    val folio = folioMode != null
    var mode by rememberSaveable(card.id) { mutableStateOf(ReadingMode.TEXT) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = widePreview || maxWidth >= 700.dp
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!folio) ReadingTools(model, card, mode, { mode = it })
            val selected = folioMode ?: mode
            ReadingSide(model, card, false, selected, wide, folio)
            if (reviewing && !reveal) return@Column
            val answerLabel = if (reveal) "收起答案与错因" else "核对答案与错因"
            if (folio) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(toggle, Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                    Text(answerLabel, Modifier.weight(1f))
                    ShelfIcon(if (reveal) ShelfGlyph.UP else ShelfGlyph.DOWN)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            } else OutlinedButton(onClick = toggle, modifier = Modifier.fillMaxWidth()) { Text(answerLabel) }
            if (reveal) {
                if (reviewing) AnswerAnchor(model.manual)
                ReadingSide(model, card, true, selected, wide, folio)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AnswerAnchor(manual: Boolean) {
    val anchor = remember { BringIntoViewRequester() }
    val preview = with(androidx.compose.ui.platform.LocalDensity.current) { 156.dp.toPx() }
    Text(if (manual) "答案与错因" else "猜对也算没做对", Modifier.bringIntoViewRequester(anchor), style = MaterialTheme.typography.bodySmall)
    LaunchedEffect(anchor) { anchor.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, 1f, preview)) }
}

@Composable
private fun ReadingSide(model: StudyModel, card: Card, answer: Boolean, mode: ReadingMode, wide: Boolean, folio: Boolean) {
    val body = card.body
    val size = model.readingSize + if (folio && wide) 2 else 0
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
                        else ReadingMarkdown(text, size)
                    }
                }
            } else {
                if (mode != ReadingMode.TEXT || text == null) Photo(model, hash, label)
                if (mode != ReadingMode.IMAGE && text != null) ReadingMarkdown(text, size)
            }
        }
        if (!answer && body.source.isNotBlank()) Text(body.source, style = MaterialTheme.typography.bodySmall)
        if (answer && images.isEmpty() && body.solution.isBlank()) Text("尚未补充答案，可对照原稿自行判断。")
    }
    if (folio) {
        val panel = if (answer) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = .055f)).padding(16.dp) else Modifier
        ProvideTextStyle(LocalTextStyle.current.copy(fontFamily = conceptHeadingFont, fontSize = size.sp, lineHeight = (size + 13).sp)) {
            Column(Modifier.fillMaxWidth().then(panel), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
    else Sheet(Modifier.fillMaxWidth(), content)
}
