package app.pagereprise

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pagereprise.core.*

internal data class ConceptPageState(
    val query: MutableState<String>, val library: LazyListState, val directory: LazyListState,
    val paper: ScrollState, val originals: MutableState<Boolean>
)

@Composable
internal fun rememberConceptPageState(model: StudyModel): ConceptPageState = key(model.owner, model.conceptSubject) {
    val query = rememberSaveable { mutableStateOf("") }
    val library = rememberLazyListState()
    val directory = rememberLazyListState()
    key(model.conceptDraw?.id) {
        ConceptPageState(query, library, directory, rememberScrollState(), rememberSaveable { mutableStateOf(false) })
    }
}

@Composable
internal fun ConceptWorkspace(model: StudyModel, libraryOnly: Boolean, state: ConceptPageState) {
    val subject = model.conceptSubject
    val rows = remember(model.concepts, subject) { model.concepts.filter { subject == null || it.subject == subject } }
    val eligible = rows.any { !it.conflict }
    val draw = model.conceptDraw
    val item = rows.firstOrNull { it.id == draw?.concept }
    var rules by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(libraryOnly, subject, eligible, model.ready, model.busy, draw?.id, item?.id) {
        if (!libraryOnly && model.ready && eligible && !model.busy && item == null) model.drawConcept()
    }
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        Column(Modifier.fillMaxSize()) {
            ConceptToolbar(model, wide, libraryOnly, item, onRules = { rules = true })
            HorizontalDivider(color = colors.outlineVariant)
            if (libraryOnly) ConceptLibrary(model, rows, state)
            else Row(Modifier.fillMaxSize()) {
                if (wide) {
                    ConceptIndex(model, rows, Modifier.width(204.dp).fillMaxHeight().background(colors.surfaceContainerLow), state.directory)
                    VerticalDivider(color = colors.outlineVariant)
                }
                Box(Modifier.weight(1f).fillMaxHeight().background(if (wide) colors.surfaceContainerHigh else folioPaper)
                    .padding(if (wide) 16.dp else 0.dp), contentAlignment = Alignment.TopCenter) {
                    Surface(Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("concept-study-card"),
                        color = folioPaper, contentColor = colors.onSurface,
                        shape = RoundedCornerShape(if (wide) 4.dp else 0.dp),
                        border = if (wide) BorderStroke(1.dp, colors.outlineVariant) else null) {
                        if (item != null && draw != null) key(draw.id) { ConceptReview(model, draw, item, wide, eligible, state) }
                        else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            when {
                                !model.ready || eligible -> Text("正在准备知识点…")
                                rows.isEmpty() -> {
                                    Text("这里还没有知识点", style = MaterialTheme.typography.titleMedium)
                                    Button({ model.newConcept() }, Modifier.testTag("empty-add-concept"), enabled = !model.busy) { Text("添加第一条") }
                                }
                                else -> {
                                    Text("这个范围的知识点需要核对")
                                    Button(model::openConceptLibrary) { Text("去知识点库核对") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (rules) AlertDialog(onDismissRequest = { rules = false }, title = { Text("抽取规则") },
        text = { Text("新知识点的基础权重为 4。连续记住 5 次后降到最低 0.5，以后仍会抽到。忘记会清零连记次数，权重翻倍，最低 8、最高 16。跳过只换一条。\n\n间隔越久，抽到的概率越高，满 14 天权重加倍。有多条可选时，刚抽过的那条在下一抽的权重乘以 ¼。") },
        confirmButton = { TextButton({ rules = false }) { Text("知道了") } })
}

private enum class RecallMenu { CLOSED, ACTIONS, SUBJECTS }

@Composable
private fun ConceptToolbar(model: StudyModel, wide: Boolean, libraryOnly: Boolean, current: Concept?, onRules: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = model.conceptSubject
    val scopeLabel = scope?.let(Subjects::name) ?: "全部科目"
    val choose: (String) -> Unit = { model.selectConceptSubject(it.ifEmpty { null }) }
    var menu by remember { mutableStateOf(RecallMenu.CLOSED) }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (wide || libraryOnly) TextButton(model::back, enabled = !model.busy) { Text("‹ 返回") }
        else IconButton(model::back, Modifier.size(48.dp).semantics { contentDescription = "返回" }, enabled = !model.busy) {
            ShelfIcon(ShelfGlyph.BACK)
        }
        val title = when {
            libraryOnly -> "知识点库"
            wide -> "知识点抽背"
            else -> (current?.subject ?: scope)?.let(Subjects::name) ?: "知识点抽背"
        }
        Text(title, style = if (wide || libraryOnly) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (wide || libraryOnly) colors.onSurface else colors.onSurfaceVariant)
        if (wide && !libraryOnly) SubjectPicker(model.selectable, scope, "concept-scope", choose, allSubjects = true)
        Spacer(Modifier.weight(1f))
        if (wide && !libraryOnly) TextButton(model::openConceptLibrary, Modifier.testTag("open-library")) { Text("知识点库") }
        if (wide || libraryOnly) TextButton({ model.newConcept() }, Modifier.testTag("new-concept"), enabled = !model.busy) {
            ShelfIcon(ShelfGlyph.ADD, Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("添加知识点")
        }
        if (!libraryOnly) {
            if (wide) TextButton(onRules) { Text("抽取规则") }
            else Box {
                IconButton({ menu = RecallMenu.ACTIONS }, Modifier.size(48.dp).testTag("concept-more")
                    .semantics { contentDescription = "更多抽背操作" }) { ShelfIcon(ShelfGlyph.MORE) }
                DropdownMenu(menu == RecallMenu.ACTIONS, { menu = RecallMenu.CLOSED }, shape = shelfShape, containerColor = colors.surface) {
                    DropdownMenuItem(text = { Text("抽背范围 · " + scopeLabel) }, modifier = Modifier.testTag("concept-scope"),
                        onClick = { menu = RecallMenu.SUBJECTS })
                    if (current != null && model.conceptDraw?.remembered == null && !current.conflict)
                        DropdownMenuItem(text = { Text("跳过这条") }, enabled = !model.busy,
                            onClick = { menu = RecallMenu.CLOSED; model.drawConcept() })
                    HorizontalDivider(color = colors.outlineVariant)
                    DropdownMenuItem(text = { Text("知识点库") }, modifier = Modifier.testTag("open-library"),
                        onClick = { menu = RecallMenu.CLOSED; model.openConceptLibrary() })
                    DropdownMenuItem(text = { Text("添加知识点") }, modifier = Modifier.testTag("new-concept"), enabled = !model.busy,
                        onClick = { menu = RecallMenu.CLOSED; model.newConcept() })
                    DropdownMenuItem(text = { Text("抽取规则") }, onClick = { menu = RecallMenu.CLOSED; onRules() })
                }
                SubjectMenu(model.selectable, scope, "concept-scope", true, menu == RecallMenu.SUBJECTS,
                    { menu = RecallMenu.CLOSED }, choose)
            }
        }
    }
}

@Composable
private fun ConceptReview(model: StudyModel, draw: ConceptDraw, item: Concept, wide: Boolean, eligible: Boolean, state: ConceptPageState) {
    val colors = MaterialTheme.colorScheme
    val stale = item.conflict || item.version.id != draw.version
    val hasContent = item.body.solution.isNotBlank() || item.body.pictures.isNotEmpty()
    val shown = model.conceptRevealed || item.cue.isBlank() || !hasContent || draw.remembered != null
    val side = if (wide) 24.dp else 20.dp
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(state.paper).padding(horizontal = side, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (wide) {
                val subject = Subjects.name(item.subject)
                val source = item.body.source.takeIf { it.isNotBlank() && it != subject }
                Text(if (source == null) subject else subject + "  /  " + source,
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                HorizontalDivider(color = colors.outlineVariant)
            }
            if (item.cue.isNotBlank()) Text(item.cue, style = if (wide) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall,
                fontFamily = conceptHeadingFont)
            if (stale) Text("知识点内容已更新，请重新抽取。", color = colors.onSurfaceVariant)
            else if (shown) ConceptContent(model, item.body, showSource = !wide, mode = state.originals)
            else if (wide) OutlinedButton(model::revealConcept, shape = shelfShape) { Text("显示内容") }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = side)) {
            HorizontalDivider(color = colors.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                when {
                    stale || draw.remembered != null -> {
                        if (draw.remembered != null) Text(if (draw.remembered) "已记住" else "已忘记",
                            Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        if (eligible) Button(model::drawConcept, Modifier.heightIn(min = 48.dp).testTag("concept-draw"),
                            enabled = !model.busy, shape = shelfShape) { Text("再抽一条") }
                        else TextButton(model::openConceptLibrary) { Text("去知识点库核对") }
                    }
                    !wide && !shown -> Button(model::revealConcept, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = shelfShape) {
                        Text("显示内容")
                    }
                    else -> {
                        val feedback = (if (wide) Modifier.widthIn(min = 84.dp) else Modifier.weight(1f)).heightIn(min = 48.dp)
                        OutlinedButton({ model.rateConcept(draw, false, advance = !wide) }, feedback, enabled = !model.busy, shape = shelfShape) { Text("忘记") }
                        Button({ model.rateConcept(draw, true, advance = !wide) }, feedback, enabled = !model.busy, shape = shelfShape) { Text("记住") }
                        if (wide) {
                            Spacer(Modifier.weight(1f))
                            TextButton(model::drawConcept, enabled = !model.busy) { Text("跳过") }
                        }
                    }
                }
            }
        }
    }
}
