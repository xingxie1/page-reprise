package app.pagereprise

import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pagereprise.core.*
import java.time.Instant
import java.time.format.DateTimeFormatter

@Composable
internal fun Confirm(title: String, description: String, action: String, cancel: () -> Unit, ok: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, title = { Text(title) }, text = { Text(description) },
        confirmButton = { TextButton(onClick = ok) { Text(action) } }, dismissButton = { TextButton(onClick = cancel) { Text("取消") } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Details(model: StudyModel, card: Card, widePreview: Boolean = false, folio: Boolean = false,
                     focusMode: Boolean = false, toggleFocus: (() -> Unit)? = null) {
    var reveal by rememberSaveable(card.id) { mutableStateOf(false) }
    var moving by remember(card.id) { mutableStateOf(false) }
    var target by remember(card.id) { mutableStateOf("") }
    var undo by remember(card.id) { mutableStateOf(false) }
    var deleting by remember(card.id) { mutableStateOf(false) }
    var confirmChoice by remember(card.id) { mutableStateOf<Event?>(null) }
    val export = rememberDocumentExporter(markdown = true) { model.exportReading(card, it) }
    var history by rememberSaveable(card.id) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    var mode by rememberSaveable(card.id) { mutableStateOf(ReadingMode.TEXT) }
    val details: @Composable ColumnScope.() -> Unit = {
        if (folio) FolioHeading(card, model.today, widePreview)
        else Heading("题目详情", status(card))
        if (card.conflict) Sheet(Modifier.fillMaxWidth()) {
            Heading("请核对双端记录", "请选择保留的结果；核对前该题不计入待办。")
            val options = when { card.moveConflict -> card.moves; card.editConflict -> card.edits; else -> card.votes }
            options.forEach { option ->
                val label = when(option.kind) {
                    Kind.MOVE -> "归入 " + Subjects.name(option.value)
                    Kind.EDIT -> option.body?.let { it.knowledgePoint.ifBlank { it.title }.ifBlank { "图片题面" } + " · " + it.source }.orEmpty()
                    Kind.UNDO -> "撤销这一轮"
                    else -> if (option.value == "right") "独立做对" else "没做对（含猜对）"
                }
                if (option.kind == Kind.EDIT) {
                    option.body?.takeIf { it.knowledgePoint.isNotBlank() && it.title.isNotBlank() }?.let { Text(it.title) }
                    Text(option.body?.solution.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    (option.body?.pictures.orEmpty() + option.body?.answers.orEmpty()).forEach { Photo(model, it, "待核对版本") }
                    option.body?.let { body -> listOf(false, true).forEach { answer -> body.pages(answer).forEach { hash ->
                        body.reading(answer, hash)?.let { Text((if (answer) "答案稿　" else "题干稿　") + it) }
                    } } }
                }
                OutlinedButton(onClick = {
                    if (option.kind == Kind.REVIEW && option.value == "wrong" && card.plan.resets == 1) confirmChoice = option
                    else model.resolve(card, option)
                }, enabled = !model.busy) { Text(StudyDays.date(option.at).toString() + " · " + label.take(80)) }
            }
        }
        if (!folio && widePreview && card.body.readings != null) TextButton(onClick = { model.detail(card) }) { Text("展开阅读") }
        if (!folio) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { model.detail(card); model.editCard(card) }, enabled = !card.conflict) { Text("编辑题目") }
            if (!card.conflict) TextButton(onClick = { export(Subjects.name(card.subject) + "-" + card.number + ".md") }) { Text("导出 Markdown") }
            TextButton(onClick = { moving = !moving }, enabled = !card.conflict) { Text("更正科目") }
            if (card.canUndo) TextButton(onClick = { undo = true }) { Text("撤销最近一轮") }
            if (!card.plan.focus) TextButton(onClick = { deleting = true }, enabled = !model.busy && !card.conflict) {
                Text("删除错题", color = MaterialTheme.colorScheme.error)
            }
        }
        if (moving) FlowRow { model.selectable.filterNot { it == card.subject }.forEach { key ->
            TextButton(onClick = { target = key }) { Text(Subjects.name(key)) }
        } }
        ReadingQuestion(model, card, reveal, widePreview, if (folio) mode else null) { reveal = !reveal }
        if (!folio) {
            Text("复习记录", style = MaterialTheme.typography.titleMedium)
            HistoryRows(card)
        }
    }
    val scroll = rememberScrollState()
    if (folio) Column(Modifier.fillMaxSize().background(model.readingTone.paper)) {
        ReadingTools(model, card, mode, { mode = it }, focusMode, if (widePreview) toggleFocus else null, actions = {
            QuestionMenu(model, card, edit = { model.detail(card); model.editCard(card) },
                export = { export(Subjects.name(card.subject) + "-" + card.number + ".md") },
                move = { moving = true }, undo = { undo = true }, history = { history = true }, delete = { deleting = true })
        })
        LaunchedEffect(moving) { if (moving) scroll.scrollTo(0) }
        val entry = remember(card.id) { Animatable(0f) }
        LaunchedEffect(entry) { entry.animateTo(1f, tween(180)) }
        FolioScroll(Modifier.weight(1f).graphicsLayer {
            alpha = .84f + .16f * entry.value
            translationX = 8.dp.toPx() * (1f - entry.value)
        }, scroll, widePreview, mode == ReadingMode.BOTH, details)
    } else Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = details)
    if (history) CardHistoryDialog(model, card) { history = false }
    if (target.isNotBlank()) Confirm("更正科目", Subjects.name(card.subject) + " → " + Subjects.name(target) + "。本别、日期和历史不变。", "移动原题", { target = "" }) {
        model.move(card, target); target = ""; moving = false
    }
    if (undo) Confirm("撤销最近作答？", "恢复该轮开始前的进度和日期。已确认的永久升级不可快捷撤销。", "撤销", { undo = false }) {
        undo = false; model.undo(card)
    }
    if (deleting) Confirm("将这道题移入回收站？", "题目会从本书和今日待办中移除。7 天内可恢复原题、图片和复习记录。", "移入回收站", { deleting = false }) {
        deleting = false; model.deleteCard(card)
    }
    confirmChoice?.let { chosen ->
        Confirm("确认第二次清零？", "保留这次结果将把原题移入同科永久重点本。", "确认移入重点本", { confirmChoice = null }) {
            confirmChoice = null; model.resolve(card, chosen)
        }
    }
}

@Composable
private fun QuestionMenu(model: StudyModel, card: Card, edit: () -> Unit, export: () -> Unit, move: () -> Unit, undo: () -> Unit,
                         history: () -> Unit, delete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    val invoke: (() -> Unit) -> Unit = { action -> open = false; action() }
    Box {
        IconButton({ open = true }, Modifier.testTag("card-actions").semantics { contentDescription = "题目操作" }) {
            ShelfIcon(ShelfGlyph.MORE, color = colors.onSurfaceVariant)
        }
        ShelfMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("编辑题目") }, leadingIcon = { ShelfIcon(ShelfGlyph.EDIT) },
                enabled = !card.conflict && !model.busy, onClick = { invoke(edit) })
            if (!card.conflict) DropdownMenuItem(text = { Text("导出 Markdown") }, leadingIcon = { ShelfIcon(ShelfGlyph.FILE) },
                enabled = !model.busy, onClick = { invoke(export) })
            DropdownMenuItem(text = { Text("更正科目") }, leadingIcon = { ShelfIcon(ShelfGlyph.MOVE) },
                enabled = !card.conflict && !model.busy, onClick = { invoke(move) })
            DropdownMenuItem(text = { Text("复习记录") }, leadingIcon = { ShelfIcon(ShelfGlyph.HISTORY) }, onClick = { invoke(history) })
            if (card.canUndo) DropdownMenuItem(text = { Text("撤销最近一轮") }, leadingIcon = { ShelfIcon(ShelfGlyph.HISTORY) },
                enabled = !model.busy, onClick = { invoke(undo) })
            if (!card.plan.focus) DropdownMenuItem(text = { Text("删除错题", color = colors.error) },
                leadingIcon = { ShelfIcon(ShelfGlyph.TRASH, color = colors.error) },
                enabled = !card.conflict && !model.busy, onClick = { invoke(delete) })
        }
    }
}

@Composable
internal fun CardHistoryDialog(model: StudyModel, card: Card, close: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Text("复习记录 · 第 ${card.numberLabel.drop(1)} 题") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(card.timingLabel(model.today) + " · 连对 ${card.plan.streak} 次", color = MaterialTheme.colorScheme.onSurfaceVariant)
                HistoryRows(card)
            }
        }, confirmButton = { TextButton(close) { Text("返回题页") } })
}

@Composable
private fun HistoryRows(card: Card) {
    val colors = MaterialTheme.colorScheme
    val rows = card.history.asReversed()
    rows.forEach { step ->
        val vote = step.votes.first()
        val right = vote.value == "right"
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ShelfIcon(if (right) ShelfGlyph.DONE else ShelfGlyph.HISTORY, Modifier.size(18.dp), if (right) colors.primary else colors.error)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (right) "独立做对" else "没做对", style = MaterialTheme.typography.bodyMedium)
                Text(step.after.due?.let { "下次 $it" } ?: "已掌握", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Text(StudyDays.date(vote.at).toString(), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
    Text("录入于 ${StudyDays.date(card.createdAt)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
}

@Composable
internal fun TrashScreen(model: StudyModel) {
    val cards = model.discarded.filter { it.subject == model.subject }.sortedBy { it.expiresAt }
    val format = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(StudyDays.zone) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Heading("回收站", Subjects.name(model.subject) + " · 删除满 7 天后彻底清除") }
        if (cards.isEmpty()) item { Text("回收站是空的") }
        items(cards, key = { it.id }) { card ->
            Sheet(Modifier.fillMaxWidth()) {
                Text(card.label, fontWeight = FontWeight.Medium)
                card.body.pictures.firstOrNull()?.let { Photo(model, it, "待恢复的题干图") }
                Text(format.format(Instant.ofEpochMilli(requireNotNull(card.expiresAt))) + " 到期", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { model.restoreCard(card) }, enabled = !model.busy) { Text("恢复到普通本") }
            }
        }
    }
}
