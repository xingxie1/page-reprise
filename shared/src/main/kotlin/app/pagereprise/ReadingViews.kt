package app.pagereprise

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    else if (saved != null) {
        var preview by rememberSaveable(model.editor.draft, target.answer, target.hash) { mutableStateOf(false) }
        TextButton({ preview = !preview }, contentPadding = PaddingValues(horizontal = 5.dp), shape = actionShape) {
            ShelfIcon(ShelfGlyph.SCAN, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (preview) "收起识别文字" else "识别文字")
            Spacer(Modifier.width(6.dp))
            ShelfIcon(if (preview) ShelfGlyph.UP else ShelfGlyph.DOWN, Modifier.size(16.dp))
        }
        if (preview) ReadingMarkdown(saved, model.readingSize)
    }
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
                          focusMode: Boolean = false, toggleFocus: (() -> Unit)? = null, showSettings: Boolean = true,
                          actions: (@Composable () -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val hasText = card.body.readings?.let { it.questions.isNotEmpty() || it.answers.isNotEmpty() } == true
    if (!hasText && actions == null && toggleFocus == null && card.body.title.isBlank()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 540.dp
        Row(Modifier.fillMaxWidth().heightIn(min = if (wide) 63.dp else 52.dp).padding(horizontal = if (wide) 24.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (hasText) Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                ReadingMode.entries.forEach { choice -> ReadingTab(choice.label, "read-mode-" + choice.name, mode == choice) { change(choice) } }
            }
            Spacer(Modifier.weight(1f))
            if (showSettings) ReadingSettingsButton(model)
            if (toggleFocus != null) IconButton(toggleFocus, Modifier.testTag("focus-mode").semantics {
                contentDescription = if (focusMode) "退出专注阅读" else "专注阅读"
            }) { ShelfIcon(if (focusMode) ShelfGlyph.SHRINK else ShelfGlyph.EXPAND, Modifier.size(18.dp), colors.onSurfaceVariant) }
            actions?.invoke()
        }
    }
}

@Composable
internal fun FolioScroll(modifier: Modifier, scroll: ScrollState, wide: Boolean, comparison: Boolean,
                         content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth().testTag("folio-paper"), contentAlignment = Alignment.TopCenter) {
        val width = if (comparison) 1050.dp else 866.dp
        val side = if (wide) (maxWidth * .065f).coerceIn(26.dp, 60.dp) else 22.dp
        Box(Modifier.fillMaxSize().verticalScroll(scroll), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = width).fillMaxWidth().padding(start = side, end = side, top = 16.dp, bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
        }
    }
}

@Composable
internal fun ReadingTab(title: String, tag: String, active: Boolean, select: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag(tag).clip(actionShape)
        .selectable(active, role = Role.Tab, onClick = select), contentAlignment = Alignment.Center) {
        Text(title, Modifier.background(if (active) colors.secondaryContainer else Color.Transparent, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp), style = MaterialTheme.typography.labelLarge,
            color = if (active) colors.primary else colors.onSurfaceVariant, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
    }
}

@Composable
internal fun ReadingSettingsButton(model: StudyModel) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box {
        IconButton({ open = true }, Modifier.testTag("reading-settings").semantics { contentDescription = "阅读设置" }) {
            Text("Aa", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
        }
        ShelfMenu(open, { open = false }, Modifier.width(244.dp)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("阅读设置", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("阅读字号", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    IconButton({ model.resizeReading(-2) }, Modifier.size(44.dp).semantics { contentDescription = "缩小字号" },
                        enabled = model.readingSize > 15) { ShelfIcon(ShelfGlyph.MINUS, Modifier.size(16.dp)) }
                    Text(model.readingSize.toString(), style = MaterialTheme.typography.labelLarge)
                    IconButton({ model.resizeReading(2) }, Modifier.size(44.dp).semantics { contentDescription = "放大字号" },
                        enabled = model.readingSize < 25) { ShelfIcon(ShelfGlyph.ADD, Modifier.size(16.dp)) }
                }
                HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.fillMaxWidth().selectableGroup().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReadingTone.entries.forEach { tone ->
                        val active = tone == model.readingTone
                        Surface(Modifier.weight(1f).testTag("reading-tone-" + tone.name).clip(actionShape)
                            .selectable(active, role = Role.RadioButton) { model.selectReadingTone(tone) }, shape = actionShape,
                            border = BorderStroke(1.dp, if (active) colors.primary else colors.outlineVariant),
                            color = if (active) colors.secondaryContainer else colors.surface) {
                            Column(Modifier.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val shape = RoundedCornerShape(50)
                                Box(Modifier.size(22.dp).background(tone.paper, shape).border(1.dp, colors.outline, shape))
                                Text(tone.label, color = if (active) colors.primary else colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FolioHeading(card: Card, today: java.time.LocalDate, wide: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("第 " + card.numberLabel.drop(1) + " 题", style = MaterialTheme.typography.labelLarge, color = colors.primary, maxLines = 1)
        VerticalDivider(Modifier.height(14.dp), color = colors.outlineVariant)
        Text(Subjects.name(card.subject) + if (wide && card.plan.focus) " · 重点本" else "",
            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val late = card.due(today) && card.plan.due != today
        val urgent = late || card.conflict
        Text(card.timingLabel(today), Modifier.background(when {
            urgent -> colors.errorContainer
            card.due(today) -> colors.secondaryContainer
            else -> colors.surfaceContainer
        }, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
            color = if (urgent) colors.error else if (card.due(today)) colors.primary else colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium)
    }
    HorizontalDivider(color = colors.outlineVariant)
    val title = card.readingTitle()
    if (title.isNotBlank()) Text(title, fontSize = if (wide) 29.sp else 24.sp, lineHeight = if (wide) 42.sp else 35.sp,
        fontWeight = FontWeight.SemiBold, fontFamily = conceptHeadingFont)
}

private fun Card.readingTitle() = body.knowledgePoint.ifBlank { body.title.takeIf { it.length <= 52 && '\n' !in it && '$' !in it }.orEmpty() }

@Composable
internal fun ReadingQuestion(model: StudyModel, card: Card, reveal: Boolean, widePreview: Boolean,
                             folioMode: ReadingMode? = null, reviewing: Boolean = false, toggle: () -> Unit) {
    val folio = folioMode != null
    var mode by rememberSaveable(card.id) { mutableStateOf(ReadingMode.TEXT) }
    val body = card.body
    val choices = remember(body.title, body.pictures, body.readings) {
        buildList {
            questionChoices(body.title)?.let { add(null to it) }
            body.pictures.forEach { hash ->
                body.reading(false, hash)?.let(::questionChoices)?.let { add(hash to it) }
            }
        }.singleOrNull()
    }
    var picked by rememberSaveable(card.id, choices) { mutableStateOf<Char?>(null) }
    val answer = remember(body, reveal, choices) {
        if (reveal && choices != null) explicitChoiceAnswer(listOf(body.solution) + body.answers.mapNotNull { body.reading(true, it) })
        else null
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 510.dp
        val size = model.readingSize + if (folio && widePreview) 2 else 0
        val choiceCopy: @Composable (String, String?) -> Unit = { text, hash ->
            if (choices != null && choices.first == hash) {
                if (choices.second.stem.isNotBlank()) ReadingMarkdown(choices.second.stem, size)
                ChoiceGrid(choices.second, size, picked, answer, reveal) { picked = it }
            } else ReadingMarkdown(text, size)
        }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (!folio) ReadingTools(model, card, mode, { mode = it })
            val selected = folioMode ?: mode
            ReadingSide(model, card, false, selected, wide, folio, size, choiceCopy)
            if (reviewing && !reveal) return@Column
            val answerLabel = if (reveal) "收起答案与错因" else "核对答案与错因"
            if (folio && !reviewing) Column(Modifier.padding(top = 10.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(toggle, Modifier.fillMaxWidth().heightIn(min = 58.dp), shape = actionShape,
                    contentPadding = PaddingValues(horizontal = 4.dp)) {
                    ShelfIcon(ShelfGlyph.BOOK, Modifier.size(18.dp))
                    Spacer(Modifier.width(9.dp))
                    Text(answerLabel, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    ShelfIcon(if (reveal) ShelfGlyph.UP else ShelfGlyph.DOWN, Modifier.size(18.dp))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            } else if (!folio) OutlinedButton(onClick = toggle, modifier = Modifier.fillMaxWidth(), shape = actionShape) { Text(answerLabel) }
            if (reveal) {
                val caption = when {
                    picked != null && answer == null -> "已选 ${picked} · 请核对解析"
                    picked != null && picked == answer -> "已选 ${picked} · 正确"
                    picked != null -> "已选 ${picked} · 正确答案 ${answer}"
                    else -> ""
                }
                if (folio) AnswerHeading(caption, picked != null && answer != null && picked != answer)
                ReadingSide(model, card, true, selected, wide, folio, size)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun AnswerHeading(caption: String, wrong: Boolean) {
    val anchor = remember { BringIntoViewRequester() }
    val preview = with(androidx.compose.ui.platform.LocalDensity.current) { 156.dp.toPx() }
    val colors = MaterialTheme.colorScheme
    FlowRow(Modifier.fillMaxWidth().bringIntoViewRequester(anchor), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("答案与解析", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.primary)
        if (caption.isNotEmpty()) Text(caption, style = MaterialTheme.typography.bodySmall,
            color = if (wrong) colors.error else colors.onSurfaceVariant)
    }
    LaunchedEffect(anchor) { anchor.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, 1f, preview)) }
}

@Composable
private fun ReadingSide(model: StudyModel, card: Card, answer: Boolean, mode: ReadingMode, wide: Boolean, folio: Boolean, size: Int,
                        question: @Composable (String, String?) -> Unit = { _, _ -> }) {
    val body = card.body
    val colors = MaterialTheme.colorScheme
    val images = body.pages(answer)
    val label = if (answer) "参考答案" else "题干图，点按放大"
    val sideBySide = wide && mode == ReadingMode.BOTH
    val content: @Composable ColumnScope.() -> Unit = {
        if (!folio) Text(if (answer) "答案与错因" else "题干", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        if (!answer) {
            if (!folio) Text(card.label, style = MaterialTheme.typography.titleMedium)
            if (body.title.isNotBlank() && (!folio || body.title != card.readingTitle())) question(body.title, null)
        }
        images.forEach { hash ->
            val text = body.reading(answer, hash)
            val read: @Composable () -> Unit = {
                if (text == null) Text("此图尚无识别文字", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                else if (answer) ReadingMarkdown(text, size)
                else question(text, hash)
            }
            if (sideBySide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Box(Modifier.weight(1f)) { Photo(model, hash, label) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { read() }
                }
            } else {
                if (mode != ReadingMode.TEXT || text == null) Photo(model, hash, label)
                if (mode != ReadingMode.IMAGE && text != null) read()
            }
        }
        if (answer && body.solution.isNotBlank()) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)).background(colors.tertiaryContainer)
                .drawBehind { drawRect(colors.tertiary.copy(alpha = .6f), size = androidx.compose.ui.geometry.Size(3.dp.toPx(), this.size.height)) }) {
                Column(Modifier.padding(horizontal = 15.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ShelfIcon(ShelfGlyph.BULB, Modifier.size(16.dp), colors.tertiary)
                        Text("解法或错因", style = MaterialTheme.typography.labelLarge, color = colors.tertiary)
                    }
                    ReadingMarkdown(body.solution, size)
                }
            }
        }
        if (!answer && body.source.isNotBlank()) Text("来源 · " + body.source, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        if (answer && images.isEmpty() && body.solution.isBlank()) Text("尚未补充答案，可对照原稿自行判断。",
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
    if (folio) {
        ProvideTextStyle(LocalTextStyle.current.copy(fontFamily = conceptHeadingFont, fontSize = size.sp, lineHeight = (size + 12).sp)) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        }
    }
    else Sheet(Modifier.fillMaxWidth(), content)
}
