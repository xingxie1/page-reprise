package app.pagereprise

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pagereprise.core.*

@Composable
internal fun EditorToolbar(model: StudyModel, back: () -> Unit) {
    val editor = model.editor
    val title = when {
        editor.concept -> if (editor.card == null) "添加知识点" else "编辑知识点"
        else -> if (editor.card == null) "录入错题" else "编辑题目"
    }
    val canSave = !model.busy && editor.subject.isNotBlank() &&
        (editor.body.title.isNotBlank() || editor.body.pictures.isNotEmpty())
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 700.dp
        Row(Modifier.fillMaxWidth().heightIn(min = if (wide) 74.dp else 60.dp)
            .padding(start = if (wide) 16.dp else 4.dp, end = if (wide) 34.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide) 16.dp else 4.dp)) {
            IconButton(back, Modifier.semantics { contentDescription = "返回" }, enabled = !model.busy) {
                ShelfIcon(ShelfGlyph.BACK)
            }
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = if (wide) 20.sp else 17.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (editor.card == null) TextButton({ model.saveDraft() }, enabled = !model.busy,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
                Text("暂存草稿")
            }
            Button({ model.saveCard() }, Modifier.heightIn(min = 42.dp).testTag("save-card"), enabled = canSave,
                shape = actionShape, contentPadding = PaddingValues(horizontal = 15.dp)) {
                Text("保存")
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun EditorReadingSwitch(enabled: Boolean, tag: String, change: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val track by animateColorAsState(if (enabled) colors.primary else colors.outline)
    val offset by animateDpAsState(if (enabled) 16.dp else 0.dp)
    Row(Modifier.clip(shelfShape).testTag(tag).toggleable(enabled, role = Role.Switch, onValueChange = change)
        .heightIn(min = 48.dp).padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("图片转文字", style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.size(38.dp, 22.dp).background(track, CircleShape).padding(3.dp), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.offset(x = offset).size(16.dp).background(if (enabled) colors.onPrimary else colors.surface, CircleShape))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EditorScreen(model: StudyModel) {
    val editor = model.editor
    val concept = editor.concept
    var answerPick by rememberSaveable(editor.draft) { mutableStateOf(false) }
    var crop by remember(editor.draft) { mutableStateOf<Pair<Boolean, Int>?>(null) }
    val picker = rememberImagePicker { files -> model.importImages(files, answerPick) }
    val answerHeading = remember(editor.draft) { BringIntoViewRequester() }
    LaunchedEffect(model.answerShare, editor.draft) {
        if (model.answerShare?.editorId == editor.draft) answerHeading.bringIntoView()
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val split = maxWidth >= 760.dp
        val small = maxWidth < 350.dp
        val gap = Arrangement.spacedBy(if (split) 18.dp else 12.dp)
        val side = if (split) 36.dp else 20.dp
        val pictures: @Composable (Boolean) -> Unit = { answers ->
            EditorImages(model, answers, split, if (answers) Modifier.bringIntoViewRequester(answerHeading) else Modifier,
                pick = { answerPick = answers; picker() }, crop = { crop = answers to it })
        }
        val prompt: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (editor.card == null || concept) {
                    SubjectPicker(model.selectable, editor.subject, "editor-subject", model::selectSubject,
                        modifier = Modifier.weight(1f), small = small)
                } else Text(Subjects.name(editor.subject), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AutomaticReadingSwitch(model, concept)
            }
            pictures(false)
            EditorPrompt(model)
        }
        val solution: @Composable () -> Unit = {
            if (split) Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                Text(if (concept) "知识点正文" else "答案与解析", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!concept) pictures(true)
            EditorSolution(model)
        }
        Column(Modifier.widthIn(max = 1180.dp).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = side, vertical = if (split) 24.dp else 12.dp), verticalArrangement = gap) {
            if (split) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = gap) { prompt() }
                    Column(Modifier.weight(1f), verticalArrangement = gap) { solution() }
                }
            } else {
                prompt()
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                solution()
            }
            if (model.readingCount > 0) {
                Text("还有 " + model.readingCount + " 张图正在转写，完成后即可一起保存。")
                TextButton(onClick = model::stopReading) { Text("跳过剩余识别，保留原图") }
            }
        }
    }
    crop?.let { (answer, index) ->
        val hash = (if (answer) editor.body.answers else editor.body.pictures).getOrNull(index)
        if (hash != null) CropDialog(model, hash, { crop = null }) { bounds -> crop = null; model.cropPhoto(answer, index, bounds) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorImages(model: StudyModel, answers: Boolean, split: Boolean, heading: Modifier,
                         pick: () -> Unit, crop: (Int) -> Unit) {
    val editor = model.editor
    val images = if (answers) editor.body.answers else editor.body.pictures
    val label = when { editor.concept -> "知识点图片"; answers -> "答案图"; else -> "题干图" }
    val colors = MaterialTheme.colorScheme
    val canAdd = !model.busy && images.size < 16
    fun update(updated: List<String>) {
        val body = model.editor.body
        model.change(if (answers) body.copy(answers = updated) else body.copy(pictures = updated))
    }
    fun remove(index: Int) = update(images.toMutableList().apply { removeAt(index) })
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (split) 14.dp else 8.dp)) {
        Row(heading.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (images.size < 16) CaptureTools(model, answers)
            if (images.size == 1) TextButton({ remove(0) }, enabled = !model.busy, shape = actionShape) {
                ShelfIcon(ShelfGlyph.CLOSE, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("移除")
            }
            else TextButton(pick, Modifier.testTag(if (answers) "import-answer" else "import-prompt")
                .semantics { contentDescription = "导入" + label }, enabled = canAdd, shape = actionShape,
                contentPadding = PaddingValues(horizontal = 9.dp)) {
                ShelfIcon(ShelfGlyph.IMAGE_ADD, Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("导入")
            }
        }
        if (images.isEmpty()) {
            Column(Modifier.fillMaxWidth().heightIn(min = if (split) 181.dp else 124.dp)
                .clip(RoundedCornerShape(14.dp)).background(colors.surfaceContainerLow)
                .drawBehind {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                    drawRoundRect(lerp(colors.outlineVariant, colors.primary, .37f), cornerRadius = CornerRadius(14.dp.toPx()),
                        style = Stroke(2.dp.toPx(), pathEffect = dash))
                }.clickable(enabled = canAdd, role = Role.Button, onClick = pick),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(44.dp, 42.dp).background(colors.surface, actionShape)
                    .border(1.dp, colors.outlineVariant, actionShape), contentAlignment = Alignment.Center) {
                    ShelfIcon(ShelfGlyph.IMAGE_ADD, Modifier.size(22.dp), colors.primary)
                }
                Text("添加" + label, color = colors.primary, style = MaterialTheme.typography.bodyMedium)
                Text("可选择多张图片", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        images.forEachIndexed { index, hash ->
            Photo(model, hash, "第 " + (index + 1) + " 张" + label)
            ReadingEditor(model, ReadingPage(answers, hash))
            FlowRow {
                TextButton({ crop(index) }, enabled = !model.busy) { Text("裁切") }
                if (images.size > 1) TextButton(enabled = !model.busy && index > 0, onClick = {
                    update(images.toMutableList().apply { add(index - 1, removeAt(index)) })
                }) { Text("上移") }
                if (!editor.concept) TextButton(enabled = !model.busy && (if (answers) editor.body.pictures else editor.body.answers).size < 16,
                    onClick = { model.movePhoto(answers, index) }) { Text(if (answers) "移到题干" else "移到答案") }
                if (images.size > 1) TextButton({ remove(index) }, enabled = !model.busy) { Text("移除") }
                else TextButton(pick, enabled = canAdd, modifier = Modifier.testTag(if (answers) "import-answer" else "import-prompt")) {
                    Text("继续添加")
                }
            }
        }
    }
}

@Composable
private fun EditorPrompt(model: StudyModel) {
    val editor = model.editor
    val body = editor.body
    EditorField(if (editor.concept) "回忆提示" else "题干文字", "有图片时可留空",
        if (editor.concept) body.conceptCue else body.title, if (editor.concept) "concept-cue" else "question-text") { value ->
        val updated = model.editor.body.copy(title = value)
        model.change(if (editor.concept && value.isBlank()) updated.withManualTopic("") else updated)
    }
    if (!editor.concept) {
        EditorField("知识点", "显示在题号后", body.knowledge?.manual ?: body.suggestedTopic.orEmpty(), "knowledge-point",
            singleLine = true) { value ->
            if (validTopicText(value)) model.change(model.editor.body.withManualTopic(value))
        }
        if (body.knowledge?.manual != null && body.suggestedTopic != null)
            TextButton({ model.change(model.editor.body.withManualTopic(null)) }) { Text("采用识别的知识点") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorSolution(model: StudyModel) {
    val editor = model.editor
    EditorField(if (editor.concept) "补充笔记" else "解法或错因", "选填", editor.body.solution, "editor-solution", lines = 4) {
        model.change(model.editor.body.copy(solution = it))
    }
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
    EditorField("来源", if (editor.concept) "来源或页码（选填）" else "题号、页码或考点（选填）", editor.body.source, "editor-source") {
        model.change(model.editor.body.copy(source = it))
    }
}

@Composable
private fun EditorField(label: String, hint: String, value: String, tag: String, lines: Int = 1,
                        singleLine: Boolean = false, change: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = actionShape
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, color = colors.onSurface)
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        BasicTextField(value, change, Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = label }
            .onFocusChanged { focused = it.isFocused }.background(colors.surfaceContainerLow, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) colors.primary else colors.outlineVariant, shape),
            textStyle = style, cursorBrush = SolidColor(colors.primary), singleLine = singleLine, minLines = lines,
            decorationBox = { input ->
                Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    if (value.isEmpty()) Text(hint, style = style, color = colors.onSurfaceVariant)
                    input()
                }
            })
    }
}
