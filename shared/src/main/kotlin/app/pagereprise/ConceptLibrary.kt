package app.pagereprise

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pagereprise.core.*

@Composable
internal fun ConceptLibrary(model: StudyModel, rows: List<Concept>, state: ConceptPageState) {
    var query by state.query
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 880.dp).fillMaxSize().padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                SubjectPicker(model.selectable, model.conceptSubject, "concept-scope",
                    { model.selectConceptSubject(it.ifEmpty { null }) }, allSubjects = true)
                Spacer(Modifier.weight(1f))
                TextButton(model::openConceptTrash, Modifier.testTag("open-concept-trash"), enabled = !model.busy) { Text("回收站") }
            }
            OutlinedTextField(query, { query = it; state.library.requestScrollToItem(0) }, Modifier.fillMaxWidth().testTag("concept-search"), singleLine = true,
                label = { Text("搜索知识点或正文") }, shape = shelfShape)
            ConceptIndex(model, rows, Modifier.fillMaxWidth().weight(1f), state.library, search = query)
        }
    }
}

private fun Body.matchesConcept(subject: String, query: String): Boolean =
    query.isBlank() || listOf(conceptCue, solution, source, Subjects.name(subject)).any { it.contains(query, ignoreCase = true) } ||
        pictures.any { reading(false, it)?.contains(query, ignoreCase = true) == true }

@Composable
internal fun ConceptIndex(model: StudyModel, rows: List<Concept>, modifier: Modifier, list: LazyListState, search: String? = null) {
    val colors = MaterialTheme.colorScheme
    var deleting by remember { mutableStateOf<Concept?>(null) }
    val term = search.orEmpty().trim()
    val entries = remember(rows, term) { if (term.isEmpty()) rows else rows.filter { it.body.matchesConcept(it.subject, term) } }
    val drafts = remember(model.drafts, model.conceptSubject) {
        model.drafts.filter { it.concept && (model.conceptSubject == null || it.subject == model.conceptSubject) }
            .map { it to Codec.json.fromJson(it.bodyJson, Body::class.java) }
    }
    val matchingDrafts = remember(drafts, term) { drafts.filter { (draft, body) -> body.matchesConcept(draft.subject, term) } }
    val current = model.conceptDraw?.concept
    LaunchedEffect(current, search == null) {
        if (search == null) {
            val i = entries.indexOfFirst { it.id == current }
            if (i >= 0 && list.layoutInfo.visibleItemsInfo.none { it.index == i }) list.scrollToItem(i)
        }
    }
    Column(modifier.padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (search == null) Text("知识点目录", style = MaterialTheme.typography.labelLarge)
            Text("${entries.size} 条", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
        LazyColumn(Modifier.fillMaxSize().testTag("concept-library"), state = list, contentPadding = PaddingValues(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (entries.isEmpty() && matchingDrafts.isEmpty() && search != null)
                item { Text(if (term.isEmpty()) "这里还没有知识点" else "没有匹配的知识点", Modifier.padding(8.dp), color = colors.onSurfaceVariant) }
            items(entries, key = { it.id }) { item ->
                val active = item.id == current
                Surface(onClick = { model.showConcept(item) }, modifier = Modifier.fillMaxWidth().testTag("concept-" + item.id)
                    .semantics { selected = active }, shape = RoundedCornerShape(7.dp),
                    color = if (active) colors.secondaryContainer else colors.surface,
                    border = if (active) BorderStroke(1.dp, colors.outlineVariant) else null) {
                    Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val subject = Subjects.name(item.subject)
                        val mixedSubjects = model.conceptSubject == null
                        if (search == null && mixedSubjects) Surface(Modifier.size(34.dp, 40.dp).clearAndSetSemantics { },
                            shape = RoundedCornerShape(3.dp), color = folioPaper, border = BorderStroke(1.dp, colors.outlineVariant)) {
                            val label = if (item.subject.startsWith("cs-")) item.subject.substringAfter('-').uppercase() else subject
                            Box(contentAlignment = Alignment.Center) {
                                Text(label, style = MaterialTheme.typography.labelMedium, fontFamily = conceptHeadingFont, color = colors.primary)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(item.label, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                                style = MaterialTheme.typography.bodyMedium)
                            val info = if (search != null) recallSummary(item) else item.body.source
                            val detail = listOf(if (mixedSubjects) subject else "", info, if (item.conflict) "待核对" else "")
                                .filter(String::isNotBlank).distinct().joinToString(" · ")
                            if (detail.isNotEmpty()) Text(detail, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        if (search != null) {
                            var actions by remember { mutableStateOf(false) }
                            Box {
                                IconButton({ actions = true }, Modifier.size(48.dp).testTag("concept-actions:" + item.id)
                                    .semantics { contentDescription = "知识点操作 · " + item.label }, enabled = !model.busy) {
                                    ShelfIcon(ShelfGlyph.MORE)
                                }
                                DropdownMenu(actions, { actions = false }, shape = shelfShape, containerColor = colors.surface) {
                                    DropdownMenuItem(text = { Text("删除知识点", color = colors.error) },
                                        onClick = { actions = false; deleting = item })
                                }
                            }
                        }
                    }
                }
            }
            if (matchingDrafts.isNotEmpty()) item { Text("本机草稿", Modifier.padding(6.dp), style = MaterialTheme.typography.labelLarge) }
            items(matchingDrafts, key = { (draft, _) -> "draft-" + draft.draftId }) { (draft, body) ->
                TextButton({ model.draft(draft) }) { Text("继续录入 · " + body.conceptCue.ifBlank { "图片知识点" }) }
            }
        }
    }
    deleting?.let { item -> ConceptDeleteConfirm(model, item) { deleting = null } }
}

@Composable
private fun ConceptDeleteConfirm(model: StudyModel, item: Concept, close: () -> Unit) {
    Confirm("删除这条知识点？", "「" + item.label.take(80) + "」将移入知识点回收站并退出抽背。7 天内可恢复原图、文字和复习记录。",
        "移入回收站", close) { close(); model.deleteConcept(item) }
}

private fun recallSummary(item: Concept) = if (item.lastReview == null) "尚未复习"
    else "记住 " + item.remembered + " 次 · 忘记 " + item.forgotten + " 次"

@Composable
internal fun ConceptContent(model: StudyModel, body: Body, showSource: Boolean = true,
                            mode: MutableState<Boolean> = rememberSaveable { mutableStateOf(false) }) {
    var originals by mode
    val hasReading = body.pictures.any { body.reading(false, it) != null }
    if (hasReading) {
        val colors = MaterialTheme.colorScheme
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (original in listOf(false, true)) {
                val active = original == originals
                Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag(if (original) "concept-originals" else "concept-text")
                    .selectable(active, role = Role.Tab) { originals = original }, contentAlignment = Alignment.Center) {
                    Text(if (original) "原图" else "文字", color = if (active) colors.primary else colors.onSurfaceVariant)
                    if (active) HorizontalDivider(Modifier.align(Alignment.BottomCenter).width(32.dp), thickness = 2.dp, color = colors.primary)
                }
            }
        }
    }
    if (body.solution.isNotBlank()) ReadingMarkdown(body.solution, model.readingSize)
    body.pictures.forEachIndexed { index, hash ->
        val text = body.reading(false, hash)
        if (text == null || originals) Photo(model, hash, "第 " + (index + 1) + " 张知识点原图")
        else ReadingMarkdown(text, model.readingSize)
    }
    if (showSource && body.source.isNotBlank()) Text(body.source, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun ConceptDetail(model: StudyModel) {
    val item = model.concepts.firstOrNull { it.id == model.selectedConcept }
    if (item == null) {
        if (model.ready) LaunchedEffect(model.selectedConcept) { model.back() }
        return
    }
    val colors = MaterialTheme.colorScheme
    var deleting by remember(item.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(colors.surfaceContainerHigh).verticalScroll(rememberScrollState()).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(Modifier.widthIn(max = 760.dp).fillMaxWidth(), shape = RoundedCornerShape(4.dp),
            color = folioPaper, border = BorderStroke(1.dp, colors.outlineVariant)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(Subjects.name(item.subject) + " · " + recallSummary(item),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                HorizontalDivider(color = colors.outlineVariant)
                Text(item.label, style = MaterialTheme.typography.headlineSmall, fontFamily = conceptHeadingFont)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (!item.conflict) TextButton({ model.editConcept(item) }, enabled = !model.busy) { Text("编辑知识点") }
                    TextButton({ deleting = true }, Modifier.testTag("delete-concept"), enabled = !model.busy) {
                        Text("删除知识点", color = colors.error)
                    }
                }
                if (item.conflict) {
                    Text("多台设备修改了这条笔记，请选择要保留的版本。")
                    item.versions.distinctBy { it.value to it.body }.forEach { version ->
                        key(version.id) {
                            val body = requireNotNull(version.body)
                            Sheet(Modifier.fillMaxWidth()) {
                                Text(Subjects.name(version.value) + " · " + body.conceptCue.ifBlank { "图片知识点" })
                                ConceptContent(model, body)
                                Button({ model.resolveConcept(item, version) }, enabled = !model.busy) { Text("保留此版本") }
                            }
                        }
                    }
                } else {
                    ConceptContent(model, item.body)
                }
            }
        }
    }
    if (deleting) ConceptDeleteConfirm(model, item) { deleting = false }
}

@Composable
internal fun ConceptTrash(model: StudyModel) {
    val scope = model.conceptSubject
    val items = model.discardedConcepts.filter { scope == null || it.subject == scope }.sortedBy { it.expiresAt }
    val time = remember { java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(StudyDays.zone) }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        SubjectPicker(model.selectable, scope, "concept-scope", { model.selectConceptSubject(it.ifEmpty { null }) },
            allSubjects = true, modifier = Modifier.padding(vertical = 6.dp))
        Text("删除满 7 天后彻底清除", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.fillMaxSize().testTag("concept-trash"), contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (items.isEmpty()) item { Text("知识点回收站是空的", Modifier.padding(vertical = 12.dp)) }
            items(items, key = { it.id }) { item ->
                Sheet(Modifier.fillMaxWidth()) {
                    Text(item.label, style = MaterialTheme.typography.titleMedium)
                    Text(Subjects.name(item.subject) + " · " + recallSummary(item), style = MaterialTheme.typography.bodySmall)
                    item.body.pictures.firstOrNull()?.let { Photo(model, it, "待恢复的知识点原图") }
                    Text(time.format(java.time.Instant.ofEpochMilli(requireNotNull(item.expiresAt))) + " 到期",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedButton({ model.restoreConcept(item) }, Modifier.testTag("restore-concept:" + item.id), enabled = !model.busy) {
                        Text("恢复知识点")
                    }
                }
            }
        }
    }
}
