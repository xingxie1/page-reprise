package app.pagereprise

import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pagereprise.core.*

@Composable
internal fun ConceptWorkspace(model: StudyModel, libraryOnly: Boolean = false) {
    val subject = model.conceptSubject
    val rows = remember(model.concepts, subject) { model.concepts.filter { subject == null || it.subject == subject } }
    val eligible = rows.any { !it.conflict }
    val draw = model.conceptDraw
    val current = rows.firstOrNull { it.id == draw?.concept }
    var rules by rememberSaveable { mutableStateOf(false) }
    // A draw is local navigation state. Returning from the library or syncing a grade keeps the same card.
    LaunchedEffect(libraryOnly, subject, eligible, model.ready, model.busy, draw?.id, current?.id) {
        if (!libraryOnly && eligible && model.ready && !model.busy && current == null) model.drawConcept()
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val split = !libraryOnly && maxWidth >= 700.dp
        val margin = if (maxWidth < 500.dp) 12.dp else 20.dp
        Column(Modifier.fillMaxSize().padding(horizontal = margin, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Heading(if (libraryOnly) "知识点库" else "知识点复习")
                SubjectPicker(model.selectable, subject, "concept-scope", { model.selectConceptSubject(it.ifEmpty { null }) }, allSubjects = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!libraryOnly && !split) OutlinedButton(model::openConceptLibrary, Modifier.testTag("open-library"), shape = shelfShape) { Text("知识点库") }
                TextButton({ model.newConcept() }, Modifier.testTag("new-concept")) { Text("＋ 添加知识点") }
                TextButton({ rules = true }) { Text("抽取规则") }
            }
            if (libraryOnly) ConceptList(model, rows, Modifier.weight(1f), standalone = true)
            else Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val colors = MaterialTheme.colorScheme
                Surface(Modifier.weight(if (split) 1.65f else 1f).fillMaxHeight().testTag("concept-study-card"),
                    shape = RoundedCornerShape(16.dp), color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant)) {
                    Column {
                        HorizontalDivider(thickness = 4.dp, color = colors.primary)
                        if (current != null && draw != null) key(draw.id) { ConceptReview(model, draw, current) }
                        else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(subject?.let(Subjects::name) ?: "全部科目", color = colors.primary)
                            Heading(when { !model.ready -> "正在读取知识点"; rows.isEmpty() -> "这里还没有知识点"; !eligible -> "知识点待核对"; else -> "准备抽背" })
                            Text(if (rows.isEmpty()) "添加笔记图片，或写下想记住的内容。" else if (!eligible) "打开知识点库，核对不同设备保存的版本。" else "从当前科目中随机抽取。")
                            Button(model::drawConcept, Modifier.testTag("concept-draw"), enabled = eligible && !model.busy, shape = shelfShape) { Text("随机抽取") }
                        }
                    }
                }
                if (split) ConceptList(model, rows, Modifier.weight(1f))
            }
        }
    }
    if (rules) AlertDialog(onDismissRequest = { rules = false }, title = { Text("抽取规则") },
        text = { Text("新知识点的基础权重为 4。连续 5 次点「记住」才降到最低 0.5，之后仍可抽到。「忘记」会重置连记次数，并使权重翻倍，最低 8、最高 16。「跳过」保留连记次数。\\n\\n距上次记录越久越容易抽到，满 14 天权重加倍。有多条可抽时，上一条在下一抽的权重乘 ¼。") },
        confirmButton = { TextButton(onClick = { rules = false }) { Text("知道了") } })
}

@Composable
private fun ConceptList(model: StudyModel, rows: List<Concept>, modifier: Modifier, standalone: Boolean = false) {
    val drafts = model.drafts.filter { it.concept && (model.conceptSubject == null || it.subject == model.conceptSubject) }
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxHeight(), shape = shelfShape, color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant)) {
        LazyColumn(Modifier.fillMaxSize().testTag("concept-library"), contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item { Text((if (standalone) "共 " else "知识点库 · ") + rows.size + " 条", Modifier.padding(6.dp), style = MaterialTheme.typography.titleMedium) }
            if (rows.isEmpty()) item { Text("这个科目范围还没有知识点。", Modifier.padding(6.dp), color = colors.onSurfaceVariant) }
            items(rows, key = { it.id }) { item ->
                val active = item.id == model.conceptDraw?.concept
                Surface(onClick = { model.showConcept(item) }, modifier = Modifier.fillMaxWidth().testTag("concept-" + item.id),
                    color = if (active) colors.secondaryContainer else colors.surface, shape = shelfShape) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(item.label, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(Subjects.name(item.subject) + " · " + recallSummary(item) + if (item.conflict) " · 待核对" else "",
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            if (drafts.isNotEmpty()) item { Heading("本机草稿") }
            items(drafts, key = { "draft-" + it.draftId }) { draft ->
                val body = remember(draft.bodyJson) { Codec.json.fromJson(draft.bodyJson, Body::class.java) }
                TextButton(onClick = { model.draft(draft) }) { Text("继续录入 · " + body.conceptCue.ifBlank { "图片知识点" }) }
            }
        }
    }
}

private fun recallSummary(item: Concept) = if (item.lastReview == null) "尚未复习"
    else "记住 " + item.remembered + " 次 · 忘记 " + item.forgotten + " 次"

@Composable
private fun ConceptContent(model: StudyModel, body: Body) {
    if (body.solution.isNotBlank()) ReadingMarkdown(body.solution, model.readingSize)
    body.pictures.forEachIndexed { index, hash ->
        val label = "第 " + (index + 1) + " 张知识点原图"
        val text = body.reading(false, hash)
        if (text == null) Photo(model, hash, label)
        else {
            ReadingMarkdown(text, model.readingSize)
            TextButton(onClick = { model.viewPhoto(hash, label) }) { Text(if (body.pictures.size == 1) "查看原图" else "查看" + label) }
        }
    }
    if (body.source.isNotBlank()) Text(body.source, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun ConceptDetail(model: StudyModel) {
    val item = model.concepts.firstOrNull { it.id == model.selectedConcept }
    if (item == null) {
        if (model.ready) LaunchedEffect(model.selectedConcept) { model.back() }
        return
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 840.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Heading(item.label, Subjects.name(item.subject) + " · " + recallSummary(item))
            if (item.conflict) {
                Text("多台设备修改了这条笔记，请选择要保留的版本。")
                item.versions.distinctBy { it.value to it.body }.forEach { version ->
                    val body = requireNotNull(version.body)
                    Sheet(Modifier.fillMaxWidth()) {
                        Text(Subjects.name(version.value) + " · " + body.conceptCue.ifBlank { "图片知识点" })
                        ConceptContent(model, body)
                        Button(onClick = { model.resolveConcept(item, version) }, enabled = !model.busy) { Text("保留此版本") }
                    }
                }
            } else {
                TextButton(onClick = { model.editConcept(item) }) { Text("编辑知识点") }
                ConceptContent(model, item.body)
            }
        }
    }
}

@Composable
private fun ConceptReview(model: StudyModel, draw: ConceptDraw, item: Concept) {
    val colors = MaterialTheme.colorScheme
    val stale = item.conflict || item.version.id != draw.version
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(Subjects.name(item.subject), style = MaterialTheme.typography.labelLarge, color = colors.primary)
            Text(item.label, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
            if (stale) Text("知识点内容已更新，请重新抽取。")
            else if (model.conceptRevealed || item.cue.isBlank() || draw.remembered != null) ConceptContent(model, item.body)
            else if (item.body.solution.isNotBlank() || item.body.pictures.isNotEmpty() || item.body.source.isNotBlank())
                OutlinedButton(model::revealConcept, shape = shelfShape) { Text("显示内容") }
        }
        HorizontalDivider(color = colors.outlineVariant)
        if (draw.remembered == null && !stale) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton({ model.rateConcept(draw, false) }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = !model.busy, shape = shelfShape,
                    contentPadding = PaddingValues(4.dp)) { Text("忘记") }
                Button({ model.rateConcept(draw, true) }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = !model.busy, shape = shelfShape,
                    contentPadding = PaddingValues(4.dp)) { Text("记住") }
                TextButton(model::drawConcept, enabled = !model.busy) { Text("跳过，换一条") }
            }
        } else {
            if (draw.remembered != null) Text(if (draw.remembered) "已记录 · 记住" else "已记录 · 忘记", color = colors.primary)
            Button(model::drawConcept, Modifier.fillMaxWidth().testTag("concept-draw"), enabled = !model.busy && model.concepts.any {
                !it.conflict && (model.conceptSubject == null || it.subject == model.conceptSubject)
            }, shape = shelfShape) { Text("再抽一条") }
        }
    }
}
