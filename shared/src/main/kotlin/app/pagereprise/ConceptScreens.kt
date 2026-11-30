package app.pagereprise

import androidx.compose.foundation.clickable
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
import app.pagereprise.core.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConceptLibraryScreen(model: StudyModel) {
    val subject = model.conceptSubject
    val rows = remember(model.concepts, subject) { model.concepts.filter { subject == null || it.subject == subject } }
    val drafts = model.drafts.filter { it.concept && (subject == null || it.subject == subject) }
    var rules by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 840.dp).fillMaxSize().testTag("concept-library"),
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Heading("知识点库")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    FilterChip(subject == null, { model.selectConceptSubject(null) }, { Text("全部科目") },
                        modifier = Modifier.testTag("concept-scope:all"))
                    model.selectable.forEach { key ->
                        FilterChip(subject == key, { model.selectConceptSubject(key) }, { Text(Subjects.name(key)) },
                            modifier = Modifier.testTag("concept-scope:" + key))
                    }
                }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = model::drawConcept, enabled = !model.busy && rows.any { !it.conflict },
                        modifier = Modifier.testTag("concept-draw")) { Text("随机抽取") }
                    OutlinedButton(onClick = { model.newConcept() }, modifier = Modifier.testTag("new-concept")) { Text("＋ 添加知识点") }
                    TextButton(onClick = { rules = true }) { Text("抽取规则") }
                }
            }
            item {
                Text(if (rows.isEmpty()) "这个范围还没有知识点。可以导入笔记图片，或手动填写回忆提示。"
                    else (subject?.let(Subjects::name) ?: "全部科目") + " · " + rows.size + " 条",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(rows, key = { it.id }) { item ->
                Sheet(Modifier.fillMaxWidth().testTag("concept-" + item.id).clickable { model.showConcept(item) }) {
                    Text(item.label, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(Subjects.name(item.subject) + " · " + recallSummary(item) + if (item.conflict) " · 待核对" else "",
                        style = MaterialTheme.typography.bodySmall)
                    if (item.cue.isBlank()) item.body.pictures.firstOrNull()?.let { Photo(model, it, "知识点原图") }
                }
            }
            if (drafts.isNotEmpty()) item { Heading("本机草稿") }
            items(drafts, key = { "draft-" + it.draftId }) { draft ->
                val body = remember(draft.bodyJson) { Codec.json.fromJson(draft.bodyJson, Body::class.java) }
                TextButton(onClick = { model.draft(draft) }) { Text("继续录入 · " + body.conceptCue.ifBlank { "图片知识点" }) }
            }
        }
    }
    if (rules) AlertDialog(onDismissRequest = { rules = false }, title = { Text("抽取规则") },
        text = { Text("新知识点的基础权重为 4。连续 5 次点「记住」才降到最低 0.5，之后仍可抽到。「忘记」会重置连记次数，并使权重翻倍，最低 8、最高 16。「跳过」保留连记次数。\n\n距上次记录越久越容易抽到，满 14 天权重加倍。有多条可抽时，上一条在下一抽的权重乘 ¼。") },
        confirmButton = { TextButton(onClick = { rules = false }) { Text("知道了") } })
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
        if (model.ready) LaunchedEffect(model.selectedConcept) { model.openConcepts() }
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
internal fun ConceptReview(model: StudyModel) {
    val draw = model.conceptDraw ?: return
    val item = model.concepts.firstOrNull { it.id == draw.concept } ?: return
    var reveal by rememberSaveable { mutableStateOf(false) }
    val stale = item.conflict || item.version.id != draw.version
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 840.dp).fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(Subjects.name(item.subject), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Heading(item.label)
                if (stale) Text("知识点内容已更新，请重新抽取。")
                else if (reveal || item.cue.isBlank() || draw.remembered != null) ConceptContent(model, item.body)
                else if (item.body.solution.isNotBlank() || item.body.pictures.isNotEmpty() || item.body.source.isNotBlank())
                    OutlinedButton(onClick = { reveal = true }) { Text("显示内容") }
            }
            if (draw.remembered == null && !stale) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { model.rateConcept(draw, false) }, enabled = !model.busy,
                        modifier = Modifier.weight(1f)) { Text("忘记") }
                    Button(onClick = { model.rateConcept(draw, true) }, enabled = !model.busy,
                        modifier = Modifier.weight(1f)) { Text("记住") }
                }
                TextButton(onClick = model::drawConcept, enabled = !model.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("跳过，换一条") }
            } else {
                if (draw.remembered != null) Text(if (draw.remembered) "已记录 · 记住" else "已记录 · 忘记",
                    color = MaterialTheme.colorScheme.primary)
                Button(onClick = model::drawConcept, enabled = !model.busy && model.concepts.any {
                    !it.conflict && (model.conceptSubject == null || it.subject == model.conceptSubject)
                }, modifier = Modifier.fillMaxWidth()) { Text("再抽一条") }
            }
        }
    }
}
