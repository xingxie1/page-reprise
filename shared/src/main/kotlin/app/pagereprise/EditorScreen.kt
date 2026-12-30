package app.pagereprise

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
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
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun EditorReadingSwitch(enabled: Boolean, tag: String, change: (Boolean) -> Unit) {
    Row(Modifier.clip(shelfShape).testTag(tag).toggleable(enabled, role = Role.Switch, onValueChange = change)
        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("图片转文字", style = MaterialTheme.typography.bodyMedium)
        SwitchTrack(enabled)
    }
}

@Composable
private fun SaveBar(model: StudyModel, wide: Boolean) {
    val editor = model.editor
    val hasPrompt = editor.body.title.isNotBlank() || editor.body.pictures.isNotEmpty()
    val canSave = !model.busy && editor.subject.isNotBlank() && hasPrompt
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().heightIn(min = if (wide) 74.dp else 66.dp)
        .padding(horizontal = if (wide) 36.dp else 18.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hasPrompt && editor.subject.isNotBlank()) Text(Subjects.name(editor.subject),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Button({ model.saveCard() }, Modifier.widthIn(min = 106.dp).heightIn(min = 44.dp).testTag("save-card"),
            enabled = canSave, shape = actionShape, contentPadding = PaddingValues(horizontal = 12.dp)) {
            Text(when {
                editor.card != null -> "保存修改"
                !hasPrompt -> "保存"
                editor.concept -> "保存知识点"
                else -> "保存错题"
            })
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
        val side = if (split) 34.dp else if (small) 16.dp else 20.dp
        val focus = remember(editor.draft) { FocusRequester() }
        val paired = !split && !concept && editor.body.pictures.isNotEmpty()
        val pictures: @Composable (Boolean) -> Unit = { answers ->
            EditorImages(model, answers, split, paired, if (answers) Modifier.bringIntoViewRequester(answerHeading) else Modifier,
                pick = { answerPick = answers; picker() }, type = { focus.requestFocus() }, crop = { crop = answers to it })
        }
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).widthIn(max = 1060.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = side).padding(bottom = 18.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = if (split) 68.dp else 56.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (editor.card == null || concept) {
                        SubjectPicker(model.selectable, editor.subject, "editor-subject", model::selectSubject,
                            modifier = Modifier.weight(1f), small = !split, wrap = true)
                    } else Text(Subjects.name(editor.subject), Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    AutomaticReadingSwitch(model, concept)
                }
                if (model.automaticReadingFor(concept)) Text("新图会发给 DeepSeek，按你的 Key 计费。",
                    Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (split) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        Column(Modifier.weight(1.16f), verticalArrangement = gap) {
                            pictures(false)
                            EditorPrompt(model, focus, true)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = gap) {
                            if (concept) Text("知识点正文", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            else pictures(true)
                            EditorSolution(model, true)
                        }
                    }
                } else {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = gap) {
                        pictures(false)
                        if (paired) pictures(true)
                        EditorPrompt(model, focus, false)
                        if (!paired && !concept) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            pictures(true)
                        }
                        EditorSolution(model, false)
                    }
                }
                if (model.readingCount > 0) {
                    Text("正在识别 ${model.readingCount} 张图", Modifier.padding(top = 12.dp))
                    TextButton(onClick = model::stopReading) { Text("跳过剩余识别，保留原图") }
                }
            }
            SaveBar(model, split)
        }
    }
    crop?.let { (answer, index) ->
        val hash = (if (answer) editor.body.answers else editor.body.pictures).getOrNull(index)
        if (hash != null) CropDialog(model, hash, { crop = null }) { bounds -> crop = null; model.cropPhoto(answer, index, bounds) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorImages(model: StudyModel, answers: Boolean, split: Boolean, paired: Boolean, heading: Modifier,
                         pick: () -> Unit, type: () -> Unit, crop: (Int) -> Unit) {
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
    val tag = if (answers) "import-answer" else "import-prompt"
    val compactAnswer = paired && answers && images.isEmpty()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!compactAnswer) Row(heading.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(when { editor.concept -> label; answers -> "答案与解析"; else -> "题干" },
                fontWeight = FontWeight.Bold, fontSize = if (split) 18.sp else 16.sp)
            if (answers && images.isEmpty()) Text("选填", Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            if (images.size < 16) CaptureTools(model, answers)
            if (!answers && images.isEmpty()) TextButton(type, contentPadding = PaddingValues(horizontal = 4.dp)) {
                ShelfIcon(ShelfGlyph.EDIT, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("手动输入")
            }
            if (images.size > 1) TextButton(pick, Modifier.testTag(tag).semantics { contentDescription = "导入" + label },
                enabled = canAdd, shape = actionShape, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text("添加")
            }
        }
        if (images.isEmpty()) {
            Row(Modifier.fillMaxWidth().heightIn(min = if (split) 60.dp else 51.dp).testTag(tag)
                .clip(actionShape).background(colors.surfaceContainerLow).border(1.dp, colors.outlineVariant, actionShape)
                .clickable(enabled = canAdd, role = Role.Button, onClick = pick),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
                ShelfIcon(ShelfGlyph.IMAGE_ADD, Modifier.size(18.dp), colors.primary)
                Text("添加" + label, color = colors.primary, style = MaterialTheme.typography.bodyMedium)
            }
        }
        images.forEachIndexed { index, hash ->
            Photo(model, hash, "第 " + (index + 1) + " 张" + label)
            FlowRow {
                TextButton({ crop(index) }, enabled = !model.busy) { Text("裁切") }
                if (images.size > 1) TextButton(enabled = !model.busy && index > 0, onClick = {
                    update(images.toMutableList().apply { add(index - 1, removeAt(index)) })
                }) { Text("上移") }
                if (!editor.concept) TextButton(enabled = !model.busy && (if (answers) editor.body.pictures else editor.body.answers).size < 16,
                    onClick = { model.movePhoto(answers, index) }) { Text(if (answers) "移到题干" else "移到答案") }
                if (images.size == 1) TextButton(pick, enabled = canAdd, modifier = Modifier.testTag(tag)) {
                    Text("继续添加")
                }
                TextButton({ remove(index) }, enabled = !model.busy) { Text("移除") }
            }
            ReadingEditor(model, ReadingPage(answers, hash))
        }
    }
}

@Composable
private fun EditorPrompt(model: StudyModel, focus: FocusRequester, wide: Boolean) {
    val editor = model.editor
    val body = editor.body
    EditorField(if (editor.concept) "回忆提示" else "题干文字", "有图可留空",
        if (editor.concept) body.conceptCue else body.title, if (editor.concept) "concept-cue" else "question-text",
        lines = if (wide) 2 else 1, modifier = Modifier.focusRequester(focus)) { value ->
        val updated = model.editor.body.copy(title = value)
        model.change(if (editor.concept && value.isBlank()) updated.withManualTopic("") else updated)
    }
    if (!editor.concept) {
        EditorField("知识点", "选填", body.knowledge?.manual ?: body.suggestedTopic.orEmpty(), "knowledge-point",
            singleLine = true) { value ->
            if (validTopicText(value)) model.change(model.editor.body.withManualTopic(value))
        }
        if (body.knowledge?.manual != null && body.suggestedTopic != null)
            TextButton({ model.change(model.editor.body.withManualTopic(null)) }) { Text("采用识别的知识点") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorSolution(model: StudyModel, wide: Boolean) {
    val editor = model.editor
    EditorField(if (editor.concept) "补充笔记" else "解法或错因", "", editor.body.solution, "editor-solution", lines = if (wide) 4 else 2) {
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
    EditorField("来源", "", editor.body.source, "editor-source") {
        model.change(model.editor.body.copy(source = it))
    }
}

@Composable
private fun EditorField(label: String, hint: String, value: String, tag: String, lines: Int = 1,
                        singleLine: Boolean = false, modifier: Modifier = Modifier, change: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = actionShape
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, color = colors.onSurface)
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (hint.isNotBlank()) Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        BasicTextField(value, change, modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag).semantics { contentDescription = label }
            .onFocusChanged { focused = it.isFocused }.background(colors.background, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) colors.primary else colors.outlineVariant, shape),
            textStyle = style, cursorBrush = SolidColor(colors.primary), singleLine = singleLine, minLines = lines,
            decorationBox = { input ->
                Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) { input() }
            })
    }
}
