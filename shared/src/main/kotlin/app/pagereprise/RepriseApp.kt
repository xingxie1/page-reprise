package app.pagereprise

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pagereprise.core.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun RepriseApp(model: StudyModel, platformDialogs: @Composable () -> Unit = {}) {
    MaterialTheme(colorScheme = mintColors) {
        val colors = MaterialTheme.colorScheme
        val todayList = key(model.owner) { rememberLazyListState() }
        val study = model.page == Page.CONCEPTS || model.page == Page.CONCEPT_REVIEW
        val conceptLibrary = model.page == Page.CONCEPT_LIBRARY
        val conceptState = rememberConceptPageState(model)
        val snacks = remember { SnackbarHostState() }
        val bookTurn = rememberPageTurn { if (model.page == Page.BOOK) model.openBook(model.subject, it == 1) }
        DisposableEffect(model.page, model.subject) { onDispose { bookTurn.reset() } }
        var leave by remember { mutableStateOf(false) }
        val navigateBack: () -> Unit = {
            if (!model.busy && model.page == Page.EDITOR && model.editor.body != Body()) leave = true else model.back()
        }
        PlatformBackHandler(model.page != Page.HOME && model.viewedPhoto == null) { navigateBack() }
        LaunchedEffect(model.message) {
            model.message?.let { text -> snacks.currentSnackbarData?.dismiss(); snacks.showSnackbar(text); if (model.message == text) model.message = null }
        }
        Box(Modifier.fillMaxSize()) {
            val background = if (model.viewedPhoto == null) Modifier else Modifier.clearAndSetSemantics { }
            Scaffold(modifier = background, containerColor = colors.background, contentColor = colors.onBackground, snackbarHost = {
                val clearance = when { study -> 88.dp; model.page == Page.BOOK -> 52.dp; else -> 0.dp }
                SnackbarHost(snacks, Modifier.padding(bottom = clearance))
            }) { padding ->
                BoxWithConstraints(Modifier.fillMaxSize().padding(padding).imePadding()) {
                    val root = model.page in listOf(Page.HOME, Page.BOOK, Page.CONCEPTS, Page.CONCEPT_REVIEW)
                    val rail = root && maxWidth >= 840.dp
                    val bottom = model.page == Page.HOME && !rail && maxHeight >= 540.dp
                    Row(Modifier.fillMaxSize()) {
                        if (rail) ShelfRail(model)
                        Column(Modifier.weight(1f)) {
                            if (!study && !conceptLibrary) {
                                val headerSwipe = if (model.page == Page.BOOK) Modifier.onNotebookSwipe(bookTurn, if (model.focus) 1 else 0, 1) else Modifier
                                Row(Modifier.fillMaxWidth().height(52.dp).then(headerSwipe).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (model.page != Page.HOME) TextButton(onClick = navigateBack, enabled = !model.busy) { Text("‹ 返回") }
                                    else if (!rail) Brand()
                                    Spacer(Modifier.weight(1f))
                                    if (model.page == Page.HOME && !rail) IconButton(onClick = model::settings, modifier = Modifier.semantics { contentDescription = "设置" }) {
                                        ShelfIcon(ShelfGlyph.SETTINGS)
                                    }
                                    if (root) RecordButton(model) else Text(when (model.page) {
                                        Page.EDITOR -> if (model.editor.concept) "录入知识点" else "录题工作台"
                                        Page.SETTINGS -> "账号与数据"
                                        Page.ISSUES -> "待核对"
                                        Page.CONCEPT_DETAIL -> "知识点详情"
                                        Page.CONCEPT_TRASH -> "知识点回收站"
                                        Page.TODAY -> "今日复习"
                                        Page.TRASH -> Subjects.name(model.subject) + " · 回收站"
                                        else -> Subjects.name(model.subject) + if (model.focus) " · 重点错题本" else " · 普通错题本"
                                    }, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                }
                                HorizontalDivider(color = colors.outlineVariant)
                            }
                            if (model.updates?.downloading == true) Text(model.updates.status, Modifier.padding(horizontal = 16.dp),
                                style = MaterialTheme.typography.labelSmall)
                            if (model.busy || model.syncing) LinearProgressIndicator(Modifier.fillMaxWidth())
                            Box(Modifier.fillMaxWidth().weight(1f)) {
                                when (model.page) {
                                    Page.HOME -> Home(model)
                                    Page.TODAY -> TodayScreen(model, todayList)
                                    Page.BOOK -> Book(model, bookTurn)
                                    Page.REVIEW -> Review(model)
                                    Page.CONCEPTS, Page.CONCEPT_REVIEW, Page.CONCEPT_LIBRARY ->
                                        ConceptWorkspace(model, conceptLibrary, conceptState)
                                    Page.CONCEPT_DETAIL -> ConceptDetail(model)
                                    Page.CONCEPT_TRASH -> ConceptTrash(model)
                                    Page.DETAIL -> {
                                        val card = model.cards.firstOrNull { it.id == model.selected }
                                        if (card != null) Details(model, card)
                                        else if (model.ready) LaunchedEffect(model.selected) { model.back() }
                                    }
                                    Page.EDITOR -> EditorScreen(model)
                                    Page.SETTINGS -> Settings(model)
                                    Page.ISSUES -> IssueBooks(model)
                                    Page.TRASH -> TrashScreen(model)
                                }
                            }
                            if (bottom) ShelfBottomNav(model)
                        }
                    }
                }
            }
            model.viewedPhoto?.let { photo -> FullScreenPhoto(model, photo) }
        }
        UpdateHost(model)
        if (model.updates?.installing == true) AlertDialog(onDismissRequest = {}, title = { Text("正在安装更新") },
            text = { Text("请等待系统完成安装。") }, confirmButton = {})
        if (leave) AlertDialog(onDismissRequest = { leave = false }, title = { Text("离开当前编辑？") },
            text = { Text(if (model.editor.card == null) "可以暂存为本机草稿，之后再选科、补图。" else "可以保存改动后离开。") },
            confirmButton = { TextButton(onClick = { leave = false; if (model.editor.card == null) model.saveDraft() else model.saveCard() }) { Text(if (model.editor.card == null) "暂存离开" else "保存离开") } },
            dismissButton = { TextButton(onClick = { leave = false; model.back() }) { Text("放弃改动") } })
        platformDialogs()
    }
}

@Composable
internal fun Heading(title: String, detail: String = "") {
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Sheet(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = colors.surface, contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun Home(model: StudyModel) {
    val colors = MaterialTheme.colorScheme
    val due = model.dueCards
    val unknown = model.waitingForLibrary
    val next = model.cards.mapNotNull { it.plan.due }.filter { it.isAfter(model.today) }.minOrNull()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = when { maxWidth >= 680.dp -> 3; maxWidth >= 320.dp -> 2; else -> 1 }
        val wide = maxWidth >= 640.dp
        LazyColumn(Modifier.fillMaxSize().testTag("home-list"), contentPadding = PaddingValues(if (wide) 20.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Heading("复习工作台")
                    Text(model.today.format(DateTimeFormatter.ofPattern("M月d日 / EEEE", Locale.CHINA)),
                        style = MaterialTheme.typography.labelMedium, color = colors.secondary)
                }
            }
            item {
                if (wide) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TodayTile(model, due, unknown, next, Modifier.weight(2.2f))
                    ConceptTile(model, Modifier.weight(1f).heightIn(min = 168.dp), true)
                } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TodayTile(model, due, unknown, next, Modifier.fillMaxWidth())
                    ConceptTile(model, Modifier.fillMaxWidth(), false)
                }
            }
            item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("我的题本", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(model.subjects.size.toString() + " 门科目", color = colors.secondary, style = MaterialTheme.typography.labelMedium)
            } }
            val keys = model.subjects.sortedBy { it == "politics" }
            items(keys.chunked(columns)) { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { key -> SubjectTile(model, key, unknown, Modifier.weight(1f)) }
                    repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (model.cards.any { it.conflict }) item { OutlinedButton(onClick = model::issues) { Text("核对双端记录 · " + model.cards.count { it.conflict } + " 题") } }
            val questionDrafts = model.drafts.filterNot { it.concept }
            if (questionDrafts.isNotEmpty()) item { Heading("本机草稿", "未入本，不排期，不上传。") }
            items(questionDrafts, key = { it.draftId }) { draft ->
                val body = remember(draft.bodyJson) { Codec.json.fromJson(draft.bodyJson, Body::class.java) }
                TextButton(onClick = { model.draft(draft) }) { Text("继续录入  ·  " + body.knowledgePoint.ifBlank { body.title }.ifBlank { "图片草稿" }.take(40)) }
            }
            item { Text(if (model.session == null) "本机试用 · 登录后可选择迁入自己的云端题库。" else model.syncText.ifBlank { "上次同步：" + model.lastSync.takeIf { it > 0 }?.let(StudyDays::date) },
                style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun TodayTile(model: StudyModel, due: List<Card>, unknown: Boolean, next: java.time.LocalDate?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = model::openToday, modifier = modifier.testTag("open-today"), shape = shelfShape,
        color = colors.primaryContainer, contentColor = colors.onPrimaryContainer, border = BorderStroke(1.dp, colors.outlineVariant)) {
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 168.dp)) {
            Canvas(Modifier.matchParentSize()) {
                val step = 14.dp.toPx()
                var x = step / 2
                while (x < size.width) {
                    var y = step / 2
                    while (y < size.height) { drawCircle(colors.primary.copy(alpha = 0.18f), 0.8.dp.toPx(), Offset(x, y)); y += step }
                    x += step
                }
            }
            val artWidth = (maxWidth * 0.42f).coerceAtMost(230.dp)
            Image(shelfArt(), null, Modifier.align(Alignment.CenterEnd).width(artWidth).aspectRatio(280f / 184))
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = artWidth, top = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("今日待复习", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(if (unknown) "—" else due.size.toString(), fontSize = 44.sp, lineHeight = 50.sp)
                    Text(" 道错题", style = MaterialTheme.typography.labelLarge)
                }
                if (!unknown && due.isNotEmpty()) Text("其中逾期 " + due.count { it.plan.due!!.isBefore(model.today) } + " 题", style = MaterialTheme.typography.labelSmall)
                else if (unknown || next != null) Text(if (unknown) "正在等候题库数据" else "下次 " + next, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(4.dp))
                Surface(shape = RoundedCornerShape(9.dp), color = colors.primary, contentColor = colors.onPrimary) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("查看待复习", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(6.dp)); ShelfIcon(ShelfGlyph.ARROW, Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ConceptTile(model: StudyModel, modifier: Modifier, wide: Boolean) {
    Surface(onClick = model::openConcepts, modifier = modifier.testTag("open-concepts"), shape = shelfShape, color = apricot,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer, border = BorderStroke(1.dp, apricotLine)) {
        val glyph = @Composable { Box(Modifier.size(34.dp).background(Color(0xFFF2D6BE), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) { ShelfIcon(ShelfGlyph.CARDS) } }
        val title = @Composable { Column {
            Text("知识点复习", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("按科或全科抽背", style = MaterialTheme.typography.bodySmall)
        } }
        if (wide) Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            glyph(); title(); ShelfIcon(ShelfGlyph.ARROW, Modifier.align(Alignment.End).size(17.dp))
        } else Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            glyph(); title(); Spacer(Modifier.weight(1f)); ShelfIcon(ShelfGlyph.ARROW, Modifier.size(17.dp))
        }
    }
}

private val spines = listOf(Color(0xFF419080), Color(0xFFC48C60), Color(0xFF8191B5), Color(0xFF91A76F))
private val subjectMarks = mapOf("math" to "Σ", "english" to "Aa", "cs-ds" to "DS", "cs-co" to "CO",
    "cs-os" to "OS", "cs-net" to "CN", "politics" to "政", "cs" to "408")

@Composable
private fun SubjectTile(model: StudyModel, key: String, unknown: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Surface(modifier.testTag("subject:" + key).clip(shape).clickable(role = Role.Button,
        onClickLabel = "打开" + Subjects.name(key) + "题本") { model.openBook(key, false) },
        shape = shape, color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.matchParentSize()) { Spacer(Modifier.width(4.dp).fillMaxHeight().background(spines[subjectMarks.keys.indexOf(key).coerceAtLeast(0) % spines.size])) }
            Column(Modifier.fillMaxWidth().padding(start = 9.dp, end = 4.dp, top = 5.dp)) {
                Row(Modifier.heightIn(min = 38.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(28.dp).background(colors.surfaceVariant, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                        Text(subjectMarks[key].orEmpty(), style = MaterialTheme.typography.labelSmall, color = colors.primary)
                    }
                    Text(Subjects.name(key), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = colors.outlineVariant)
                Row {
                    for (focus in listOf(false, true)) {
                        val count = model.cards.count { it.subject == key && it.plan.focus == focus && it.due(model.today) }
                        TextButton({ model.openBook(key, focus) }, Modifier.weight(1f).testTag("book:" + key + ":" + focus),
                            contentPadding = PaddingValues(0.dp)) { Text((if (focus) "重点 " else "普通 ") + if (unknown) "—" else count.toString(),
                            style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayScreen(model: StudyModel, list: LazyListState) {
    val due = model.dueCards
    LazyColumn(Modifier.fillMaxSize().testTag("today-list"), state = list,
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Heading("今天要复习的题", if (model.waitingForLibrary) "正在等候题库数据" else "共 " + due.size + " 题 · 按录入时间从早到晚")
        }
        if (due.isEmpty() && !model.waitingForLibrary) item { Text("今天的复习已完成") }
        items(due, key = { it.id }) { card ->
            Sheet(Modifier.fillMaxWidth().testTag("today-" + card.id).clickable { model.reviewToday(card) }) {
                Text(card.label, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                Text(Subjects.name(card.subject) + (if (card.plan.focus) " · 永久重点" else " · 普通") +
                    " · " + card.plan.due + (if (card.plan.due!!.isBefore(model.today)) " 到期（逾期）" else " 到期"),
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun IssueBooks(model: StudyModel) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("选择要核对的本", "两台设备的判分不同时，不会自动算作两轮。")
        model.cards.filter { it.conflict }.groupBy { it.subject to it.plan.focus }.forEach { (scope, rows) ->
            OutlinedButton(onClick = { model.openBook(scope.first, scope.second) }) {
                Text(Subjects.name(scope.first) + (if (scope.second) " · 重点" else " · 普通") + " · " + rows.size + " 题")
            }
        }
    }
}

internal fun status(card: Card): String = if (card.conflict) "需要核对 · 仍只保留一道题"
    else (card.plan.due?.let { "下次 " + it } ?: "已掌握 · 不再排期") + "  /  连对 " + card.plan.streak + "  /  清零 " + card.plan.resets
