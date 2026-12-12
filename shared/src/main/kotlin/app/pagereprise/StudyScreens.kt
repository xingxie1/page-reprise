package app.pagereprise

import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pagereprise.core.*
import java.time.Instant
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun EditorScreen(model: StudyModel) {
    val editor = model.editor
    val concept = editor.concept
    var answerPick by rememberSaveable(editor.draft) { mutableStateOf(false) }
    var crop by remember(editor.draft) { mutableStateOf<Pair<Boolean,Int>?>(null) }
    val picker = rememberImagePicker { files -> model.importImages(files, answerPick) }
    val answerHeading = remember(editor.draft) { BringIntoViewRequester() }
    LaunchedEffect(model.answerShare, editor.draft) {
        if (model.answerShare?.editorId == editor.draft) answerHeading.bringIntoView()
    }
    val pictures: @Composable (Boolean) -> Unit = { answers ->
        val images = if (answers) editor.body.answers else editor.body.pictures
        Sheet(Modifier.fillMaxWidth()) {
            val imageLabel = when { concept -> "知识点图片"; answers -> "答案图"; else -> "题干图" }
            Text(imageLabel,
                modifier = if (answers) Modifier.bringIntoViewRequester(answerHeading) else Modifier, fontWeight = FontWeight.Bold)
            images.forEachIndexed { index, hash ->
                Photo(model, hash, "第 " + (index + 1) + " 张")
                ReadingEditor(model, ReadingPage(answers, hash))
                FlowRow {
                    TextButton(onClick = { crop = answers to index }) { Text("裁切") }
                    TextButton(enabled = index > 0, onClick = {
                        val updated = images.toMutableList().apply { add(index - 1, removeAt(index)) }
                        model.change(if (answers) editor.body.copy(answers = updated) else editor.body.copy(pictures = updated))
                    }) { Text("上移") }
                    if (!concept) TextButton(enabled = !model.busy && (if (answers) editor.body.pictures else editor.body.answers).size < 16,
                        onClick = { model.movePhoto(answers, index) }) { Text(if (answers) "移到题干" else "移到答案") }
                    TextButton(onClick = {
                        val updated = images.toMutableList().apply { removeAt(index) }
                        model.change(if (answers) editor.body.copy(answers = updated) else editor.body.copy(pictures = updated))
                    }) { Text("移除") }
                }
            }
            OutlinedButton(onClick = { answerPick = answers; picker() }, enabled = !model.busy && images.size < 16) { Text("＋ 添加" + imageLabel) }
        }
    }
    val prompt: @Composable () -> Unit = {
        OutlinedTextField(if (concept) editor.body.conceptCue else editor.body.title, { value ->
            val updated = model.editor.body.copy(title = value)
            model.change(if (concept && value.isBlank()) updated.withManualTopic("") else updated)
        },
            Modifier.fillMaxWidth().testTag(if (concept) "concept-cue" else "question-text"),
            label = { Text(if (concept) "回忆提示（有图可留空）" else "题干文字（有题图可留空）") },
            minLines = if (concept) 1 else 2)
        if (!concept) OutlinedTextField(editor.body.knowledge?.manual ?: editor.body.suggestedTopic.orEmpty(), { value ->
            if (validTopicText(value)) model.change(model.editor.body.withManualTopic(value))
        }, Modifier.fillMaxWidth().testTag("knowledge-point"), singleLine = true, label = { Text("知识点（显示在题号后）") })
        if (!concept && editor.body.knowledge?.manual != null && editor.body.suggestedTopic != null)
            TextButton(onClick = { model.change(model.editor.body.withManualTopic(null)) }) { Text("采用识别的知识点") }
    }
    val solution: @Composable () -> Unit = {
        OutlinedTextField(editor.body.solution, { model.change(model.editor.body.copy(solution = it)) }, Modifier.fillMaxWidth(),
            label = { Text(if (concept) "知识点正文或补充笔记（选填）" else "解法或一句错因（选填）") }, minLines = 2)
        if (editor.subject == "cs") {
            Text("408 考点（可多选，不改变所属题本）")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Subjects.parts.values.forEach { tag ->
                    val active = tag in editor.body.tags
                    FilterChip(active, {
                        model.change(editor.body.copy(tags = if (active) editor.body.tags - tag else editor.body.tags + tag))
                    }, { Text(tag) })
                }
            }
        }
        OutlinedTextField(editor.body.source, { model.change(model.editor.body.copy(source = it)) }, Modifier.fillMaxWidth(),
            label = { Text(if (concept) "来源或页码（选填）" else "题号、页码或考点（选填）") })
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val split = maxWidth >= 760.dp && !concept
        val spacing = Arrangement.spacedBy(14.dp)
        Column(Modifier.widthIn(max = 1080.dp).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(if (split) 25.dp else 16.dp), verticalArrangement = spacing) {
            if (concept) Heading(if (editor.card == null) "添加知识点" else "编辑知识点")
            else Heading(if (editor.card == null) "录入一道题" else "编辑原题", "先保存干净的题面，答案和来源可以以后补。")
            if (!split) {
                CaptureTools(model)
                AutomaticReadingSwitch(model, concept)
            }
            if (split) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    if (editor.card == null) SubjectPicker(model.selectable, editor.subject, "editor-subject", model::selectSubject)
                    CaptureTools(model)
                    Box(Modifier.weight(1f)) { AutomaticReadingSwitch(model) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = spacing) {
                        pictures(false)
                        prompt()
                    }
                    Column(Modifier.weight(1f), verticalArrangement = spacing) {
                        pictures(true)
                        solution()
                    }
                }
            } else if (editor.card == null || concept) Sheet(Modifier.fillMaxWidth()) {
                Text("放进哪一科？", fontWeight = FontWeight.Bold)
                SubjectPicker(model.selectable, editor.subject, "editor-subject", model::selectSubject)
                if (editor.subject.isBlank()) Text("未选科目 · 只能暂存草稿", style = MaterialTheme.typography.bodySmall)
                else if (!concept) Text(Subjects.name(editor.subject) + " · 普通错题本", style = MaterialTheme.typography.bodySmall)
            }
            if (!split) {
                prompt()
                pictures(false)
                if (!concept) pictures(true)
                solution()
            }
            if (model.readingCount > 0) {
                Text("还有 " + model.readingCount + " 张图正在转写，完成后即可一起保存。")
                TextButton(onClick = model::stopReading) { Text("跳过剩余识别，保留原图") }
            }
            Button(onClick = model::saveCard, enabled = !model.busy && editor.subject.isNotBlank() && (editor.body.title.isNotBlank() || editor.body.pictures.isNotEmpty()), modifier = Modifier.fillMaxWidth().testTag("save-card")) {
                Text(when {
                    editor.subject.isBlank() -> "选好科目后保存"
                    concept -> "保存知识点"
                    editor.card == null -> "保存到" + Subjects.name(editor.subject) + "普通本"
                    else -> "保存改动，不改变排期"
                })
            }
            if (editor.card == null) OutlinedButton(onClick = model::saveDraft, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) { Text("仅存为本机草稿") }
        }
    }
    crop?.let { (answer,index) ->
        val hash = (if (answer) editor.body.answers else editor.body.pictures).getOrNull(index)
        if (hash != null) CropDialog(model,hash,{ crop = null }) { bounds -> crop = null; model.cropPhoto(answer,index,bounds) }
    }
}

@Composable
internal fun Review(model: StudyModel) {
    val turn = model.queue.firstOrNull() ?: return
    val cards = remember(model.cards) { model.cards.associateBy { it.id } }
    val card = cards[turn.card]
    var reveal by rememberSaveable(turn.card, turn.round) { mutableStateOf(false) }
    var mode by rememberSaveable(turn.card) { mutableStateOf(ReadingMode.TEXT) }
    var promote by remember(turn) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    var list by remember { mutableStateOf(false) }
    val queue: @Composable (Modifier) -> Unit = { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(model.queue, key = { it.card }) { entry ->
                Surface(onClick = { model.selectTurn(entry); list = false }, modifier = Modifier.testTag("turn-" + entry.card),
                    enabled = !model.busy, shape = shelfShape,
                    color = if (entry == turn) colors.secondaryContainer else colors.surfaceContainerLow) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SubjectMark(entry.subject)
                        Column {
                            Text(cards[entry.card]?.label ?: "题目已更新", style = MaterialTheme.typography.labelLarge,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(Subjects.name(entry.subject) + if (entry.focus) " · 重点本" else " · 普通本",
                                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 780.dp
        if (!wide && list) AlertDialog(onDismissRequest = { list = false }, title = { Text("复习清单") },
            text = { queue(Modifier.fillMaxWidth().heightIn(max = 420.dp)) },
            confirmButton = { TextButton({ list = false }) { Text("回到题目") } })
        Row(Modifier.fillMaxSize()) {
            if (wide) {
                Column(Modifier.fillMaxHeight().width(272.dp).background(colors.surfaceContainerLow)) {
                    Text("复习清单　·　剩余 " + model.queue.size + " 题", Modifier.padding(20.dp), fontWeight = FontWeight.Bold)
                    queue(Modifier.fillMaxSize())
                }
                VerticalDivider(color = colors.outlineVariant)
            }
            if (card == null || Turn(card) != turn || card.conflict || (!model.manual && !card.due(model.today))) {
                Column(Modifier.padding(24.dp)) {
                    Text("这一轮已在其他设备处理或需要核对，不再重复计分。")
                    Button(onClick = model::next) { Text("继续") }
                }
            } else key(turn) {
                val cached = remember(card.body.pictures, model.owner, model.mediaRevision) {
                    card.body.pictures.all { model.media.file(it).isFile }
                }
                Column(Modifier.weight(1f).fillMaxHeight().background(folioPaper)) {
                    if (!wide) TextButton({ list = true }, Modifier.align(Alignment.End)) { Text("清单 · 剩余 " + model.queue.size + " 题") }
                    ReadingTools(model, card, mode, { mode = it })
                    val scroll = rememberScrollState()
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(if (wide) 32.dp else 18.dp),
                        verticalArrangement = Arrangement.spacedBy(15.dp)) {
                        FolioHeading(card, model.today, wide)
                        ReadingQuestion(model, card, reveal, wide, mode, reviewing = true) { reveal = !reveal }
                        if (!cached && !model.manual) Text("题干尚未完整下载，联网同步后再判分。")
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().background(colors.background).padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        val action = (if (wide) Modifier.widthIn(min = 150.dp) else Modifier.weight(1f)).heightIn(min = 48.dp)
                        if (!model.manual) TextButton(model::next, enabled = !model.busy) { Text("稍后") }
                        if (!reveal) Button({ reveal = true }, action.testTag("check-answer"), shape = shelfShape) { Text("核对答案") }
                        else if (model.manual) Button(model::next, action, shape = shelfShape) { Text("下一题 · 不计分") }
                        else {
                            OutlinedButton({ if (card.plan.resets == 1) promote = true else model.grade(card, false, false) },
                                action.testTag("grade-wrong"), enabled = !model.busy && cached, shape = shelfShape,
                                contentPadding = PaddingValues(4.dp)) { Text(if (wide) "没做对（含猜对）" else "没做对") }
                            Button({ model.grade(card, true, false) }, action.testTag("grade-right"), enabled = !model.busy && cached,
                                shape = shelfShape, contentPadding = PaddingValues(4.dp)) { Text("独立做对了") }
                        }
                    }
                }
            }
        }
    }
    if (promote && card != null) Confirm("第二次清零", "原题将移到「" + Subjects.name(card.subject) + " · 永久重点本」，明天重开。取消不会记分。",
        "确认移入重点本", { promote = false }) { promote = false; model.grade(card, false, true) }
}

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
    var more by rememberSaveable(card.id) { mutableStateOf(false) }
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
        if (!folio || more) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { model.detail(card); model.editCard(card) }, enabled = !card.conflict) { Text("编辑题目") }
            if (!card.conflict) TextButton(onClick = { export(Subjects.name(card.subject) + "-" + card.number + ".md") }) { Text("导出 Markdown") }
            TextButton(onClick = { moving = !moving }, enabled = !card.conflict) { Text("更正科目") }
            if (card.canUndo) TextButton(onClick = { undo = true }) { Text("撤销最近一轮") }
            if (folio) TextButton({ history = !history }) { Text("复习记录 · " + card.history.size) }
            if (!card.plan.focus) TextButton(onClick = { deleting = true }, enabled = !model.busy && !card.conflict) {
                Text("删除错题", color = MaterialTheme.colorScheme.error)
            }
        }
        if (moving) FlowRow { model.selectable.filterNot { it == card.subject }.forEach { key ->
            TextButton(onClick = { target = key }) { Text(Subjects.name(key)) }
        } }
        ReadingQuestion(model, card, reveal, widePreview, if (folio) mode else null) { reveal = !reveal }
        if (!folio || history) Heading("复习记录", "实际提交日 · 共 " + card.history.size + " 轮")
        if (!folio || history) card.history.asReversed().forEach { step ->
            val vote = step.votes.first()
            Text(StudyDays.date(vote.at).toString() + "    " + (if (vote.value == "right") "做对" else "没做对") +
                "    " + (step.after.due?.let { "下次 " + it } ?: "已掌握"))
        }
    }
    val scroll = rememberScrollState()
    if (folio) Column(Modifier.fillMaxSize().background(folioPaper)) {
        ReadingTools(model, card, mode, { mode = it }, focusMode, if (widePreview) toggleFocus else null, { more = !more })
        LaunchedEffect(more) { if (more) scroll.scrollTo(0) }
        Box(Modifier.fillMaxSize().testTag("folio-paper").verticalScroll(scroll), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 1050.dp).fillMaxWidth().padding(horizontal = if (widePreview) 32.dp else 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp), content = details)
        }
    } else Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = details)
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
