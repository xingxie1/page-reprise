package app.pagereprise

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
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
internal fun ConceptWorkspace(model: StudyModel, libraryOnly: Boolean, state: ConceptPageState, rail: Boolean) {
    val subject = model.conceptSubject
    val rows = remember(model.concepts, subject) { model.concepts.filter { subject == null || it.subject == subject } }
    val eligible = rows.any { !it.conflict }
    val draw = model.conceptDraw
    val item = rows.firstOrNull { it.id == draw?.concept }
    var directory by rememberSaveable(model.owner) { mutableStateOf(false) }
    var rules by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(libraryOnly, subject, eligible, model.ready, model.busy, draw?.id, item?.id) {
        if (!libraryOnly && model.ready && eligible && !model.busy && item == null) model.drawConcept()
    }
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        val indexWidth = (maxWidth * .31f).coerceIn(225.dp, 320.dp)
        Column(Modifier.fillMaxSize()) {
            ConceptToolbar(model, wide, libraryOnly, rail, item, directory, { directory = !directory }, onRules = { rules = true })
            if (libraryOnly) HorizontalDivider(color = colors.outlineVariant)
            if (libraryOnly) ConceptLibrary(model, rows, state)
            else Row(Modifier.fillMaxSize()) {
                if (wide && directory) {
                    ConceptIndex(model, rows, Modifier.width(indexWidth)
                        .fillMaxHeight().background(colors.surfaceContainerLow), state.directory)
                    VerticalDivider(color = colors.outlineVariant)
                }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Surface(Modifier.fillMaxSize().testTag("concept-study-card"),
                        color = colors.background, contentColor = colors.onSurface) {
                        if (item != null && draw != null) key(draw.id) { ConceptReview(model, draw, item, wide, eligible, state) }
                        else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            when {
                                !model.ready || eligible -> Text("正在准备知识点…")
                                rows.isEmpty() -> EmptyShelf(ShelfGlyph.LAYERS, "这里还没有知识点", "可以换个科目，或添加第一条。") {
                                    Button({ model.newConcept() }, Modifier.testTag("empty-add-concept"), enabled = !model.busy, shape = actionShape) { Text("添加第一条") }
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
private fun ConceptToolbar(model: StudyModel, wide: Boolean, libraryOnly: Boolean, rail: Boolean, current: Concept?,
                           directory: Boolean, toggleDirectory: () -> Unit, onRules: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scope = model.conceptSubject
    val scopeLabel = scope?.let(Subjects::name) ?: "全部科目"
    val choose: (String) -> Unit = { model.selectConceptSubject(it.ifEmpty { null }) }
    var menu by remember { mutableStateOf(RecallMenu.CLOSED) }
    Row(Modifier.fillMaxWidth().heightIn(min = if (wide) 74.dp else 58.dp)
        .padding(horizontal = if (rail) 34.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide) 12.dp else 4.dp)) {
        if (libraryOnly) TextButton(model::back, enabled = !model.busy) { Text("‹ 返回") }
        else if (!rail) IconButton(model::back, Modifier.size(48.dp).semantics { contentDescription = "返回" }, enabled = !model.busy) {
            ShelfIcon(ShelfGlyph.BACK)
        }
        if (libraryOnly) Text("知识点库", fontWeight = FontWeight.Bold, fontSize = if (wide) 20.sp else 17.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        if (wide && !libraryOnly) {
            TextButton(toggleDirectory, Modifier.testTag("concept-directory")) {
                ShelfIcon(if (directory) ShelfGlyph.CLOSE_RAIL else ShelfGlyph.OPEN_RAIL, Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (directory) "收起目录" else "目录")
            }
            TextButton(model::openConceptLibrary, Modifier.testTag("open-library")) {
                ShelfIcon(ShelfGlyph.LIBRARY, Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("知识点库")
            }
        }
        if (libraryOnly) Button({ model.newConcept() }, Modifier.testTag("new-concept"), enabled = !model.busy,
            shape = actionShape, contentPadding = PaddingValues(horizontal = 14.dp)) {
            ShelfIcon(ShelfGlyph.ADD, Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("添加知识点")
        }
        if (!libraryOnly) {
            Box {
                IconButton({ menu = RecallMenu.ACTIONS }, Modifier.size(48.dp).testTag("concept-more")
                    .semantics { contentDescription = "更多复习操作" }) { ShelfIcon(ShelfGlyph.MORE) }
                ShelfMenu(menu == RecallMenu.ACTIONS, { menu = RecallMenu.CLOSED }) {
                    DropdownMenuItem(text = { Text("选择科目") }, modifier = Modifier.testTag("concept-scope"),
                        trailingIcon = { Text(scopeLabel, style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = { ShelfIcon(ShelfGlyph.LAYERS) },
                        onClick = { menu = RecallMenu.SUBJECTS })
                    if (!wide && current != null && model.conceptDraw?.remembered == null && !current.conflict)
                        DropdownMenuItem(text = { Text("跳过这条") }, enabled = !model.busy,
                            leadingIcon = { ShelfIcon(ShelfGlyph.NEXT) },
                            onClick = { menu = RecallMenu.CLOSED; model.drawConcept() })
                    HorizontalDivider(color = colors.outlineVariant)
                    if (!wide) DropdownMenuItem(text = { Text("知识点库") }, modifier = Modifier.testTag("open-library"),
                        leadingIcon = { ShelfIcon(ShelfGlyph.LIBRARY) },
                        onClick = { menu = RecallMenu.CLOSED; model.openConceptLibrary() })
                    DropdownMenuItem(text = { Text("添加知识点") }, modifier = Modifier.testTag("new-concept"), enabled = !model.busy,
                        leadingIcon = { ShelfIcon(ShelfGlyph.ADD) },
                        onClick = { menu = RecallMenu.CLOSED; model.newConcept() })
                    if (current != null) DropdownMenuItem(text = { Text("查看知识点详情") }, enabled = !model.busy,
                        leadingIcon = { ShelfIcon(ShelfGlyph.FILE) }, onClick = { menu = RecallMenu.CLOSED; model.showConcept(current) })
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
    val side = if (wide) 36.dp else 22.dp
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(state.paper)
            .padding(horizontal = side, vertical = if (wide) 26.dp else 16.dp)) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(if (wide) 24.dp else 18.dp)) {
                if (item.cue.isNotBlank()) Text(item.cue, Modifier.testTag("recall-prompt"),
                    fontSize = if (wide) 31.sp else 25.sp, lineHeight = if (wide) 46.sp else 37.sp,
                    fontFamily = conceptHeadingFont, fontWeight = FontWeight.SemiBold)
                if (stale) Text("知识点内容已更新，请重新抽取。", color = colors.onSurfaceVariant)
                else if (shown) {
                    if (item.cue.isNotBlank()) HorizontalDivider(color = colors.outlineVariant)
                    ProvideTextStyle(LocalTextStyle.current.copy(fontFamily = conceptHeadingFont)) {
                        ConceptContent(model, item.body, showSource = false, mode = state.originals)
                    }
                }
            }
        }
        if (wide) HorizontalDivider(color = colors.outlineVariant)
        Box(Modifier.fillMaxWidth().padding(horizontal = if (wide) 22.dp else side, vertical = if (wide) 18.dp else 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(end = if (wide) 42.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                val action = (if (wide) Modifier.widthIn(min = 132.dp) else Modifier.weight(1f)).heightIn(min = 48.dp)
                when {
                    stale || draw.remembered != null -> {
                        if (draw.remembered != null) Text(if (draw.remembered) "已记住" else "已忘记",
                            style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        if (eligible) Button(model::drawConcept, action.testTag("concept-draw"),
                            enabled = !model.busy, shape = actionShape) { Text("再抽一条") }
                        else TextButton(model::openConceptLibrary) { Text("去知识点库核对") }
                    }
                    !shown -> Button(model::revealConcept, if (wide) action.widthIn(min = 236.dp) else action, shape = actionShape) {
                        Text("显示内容", fontSize = 16.sp)
                        Spacer(Modifier.width(8.dp))
                        ShelfIcon(ShelfGlyph.DOWN)
                    }
                    else -> {
                        OutlinedButton({ model.rateConcept(draw, false, advance = !wide) }, action,
                            enabled = !model.busy, shape = actionShape) {
                            Text("忘记", fontSize = 16.sp)
                        }
                        Button({ model.rateConcept(draw, true, advance = !wide) }, action, enabled = !model.busy, shape = actionShape) {
                            ShelfIcon(ShelfGlyph.CHECK); Spacer(Modifier.width(7.dp)); Text("记住", fontSize = 16.sp)
                        }
                    }
                }
            }
            if (wide && !stale && draw.remembered == null) TextButton(model::drawConcept, Modifier.align(Alignment.CenterEnd),
                enabled = !model.busy) { Text("跳过") }
        }
    }
}
