package app.pagereprise

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pagereprise.core.*

@Composable
fun RepriseApp(model: StudyModel, platformDialogs: @Composable () -> Unit = {}) {
    MaterialTheme(colorScheme = if (model.darkMode) nightColors else mintColors) {
        val colors = MaterialTheme.colorScheme
        val todayList = key(model.owner) { rememberLazyListState() }
        val study = model.page == Page.CONCEPTS || model.page == Page.CONCEPT_REVIEW
        val conceptLibrary = model.page == Page.CONCEPT_LIBRARY
        val conceptState = rememberConceptPageState(model)
        val snacks = remember { SnackbarHostState() }
        var search by rememberSaveable(model.owner) { mutableStateOf(false) }
        val canSearch = model.page == Page.HOME && model.ready && !model.busy && model.viewedPhoto == null
        PlatformSearchShortcut(canSearch && !search) { search = true }
        val bookTurn = rememberPageTurn { if (model.page == Page.BOOK) model.openBook(model.subject, it == 1) }
        DisposableEffect(model.page, model.subject) { onDispose { bookTurn.reset() } }
        val book = model.page == Page.BOOK
        var expanded by rememberSaveable(book, model.owner) { mutableStateOf(false) }
        var focusMode by rememberSaveable(book, model.owner) { mutableStateOf(false) }
        val editing = model.page == Page.EDITOR
        var leave by remember(editing, model.editor.draft) { mutableStateOf<(() -> Unit)?>(null) }
        val guardEditor: (() -> Unit) -> Unit = { destination ->
            if (!model.busy) {
                if (editing && (model.editor.card != null || model.editor.body != Body())) leave = destination
                else {
                    if (editing) model.back()
                    destination()
                }
            }
        }
        val navigateBack: () -> Unit = {
            if (book && focusMode) focusMode = false
            else if (book && expanded) expanded = false
            else if (editing) guardEditor {} else model.back()
        }
        PlatformBackHandler(model.page != Page.HOME && model.viewedPhoto == null) { navigateBack() }
        LaunchedEffect(model.message) {
            model.message?.let { text -> snacks.currentSnackbarData?.dismiss(); snacks.showSnackbar(text); if (model.message == text) model.message = null }
        }
        Box(Modifier.fillMaxSize()) {
            val background = if (model.viewedPhoto == null) Modifier else Modifier.clearAndSetSemantics { }
            Scaffold(modifier = background, containerColor = colors.background, contentColor = colors.onBackground, snackbarHost = {
                val clearance = when { study || editing || model.page == Page.REVIEW -> 88.dp; model.page == Page.BOOK -> 60.dp; else -> 0.dp }
                SnackbarHost(snacks, Modifier.padding(bottom = clearance))
            }) { padding ->
                BoxWithConstraints(Modifier.fillMaxSize().padding(padding).imePadding()) {
                    val root = model.page in listOf(Page.HOME, Page.BOOK, Page.CONCEPTS, Page.CONCEPT_REVIEW)
                    val standalone = model.page == Page.TODAY || model.page == Page.SETTINGS
                    val rail = (root || editing || standalone) && maxWidth >= 840.dp
                    val wideBook = book && maxWidth >= 700.dp
                    val bookIndexWidth = (maxWidth * .26f).coerceIn(246.dp, 300.dp)
                    val compact = maxWidth < 1060.dp
                    val railWidth = if (compact) 78.dp else 176.dp
                    val bottom = model.page == Page.HOME && !rail && maxHeight >= 540.dp
                    Row(Modifier.fillMaxSize()) {
                        if (wideBook) {
                            val width by animateDpAsState(if (expanded && !focusMode) railWidth else 0.dp, tween(205))
                            if (width > 0.dp) Box(Modifier.width(width).clipToBounds()) {
                                ShelfRail(model, compact, Modifier.requiredWidth(railWidth))
                            }
                        } else if (rail) ShelfRail(model, compact, Modifier.width(railWidth), guardEditor)
                        Column(Modifier.weight(1f)) {
                            if (editing) EditorToolbar(model, navigateBack)
                            else if (!standalone && !study && !conceptLibrary && !book && model.page != Page.REVIEW) {
                                Row(Modifier.fillMaxWidth().heightIn(min = if (rail) 78.dp else 58.dp)
                                    .padding(horizontal = if (rail) 34.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (model.page != Page.HOME) TextButton(onClick = navigateBack, enabled = !model.busy) { Text("‹ 返回") }
                                    else if (!rail) Brand()
                                    else DashboardTitle(model, true)
                                    Spacer(Modifier.weight(1f))
                                    if (model.page == Page.HOME) IconButton({ search = true }, Modifier.testTag("open-search")
                                        .semantics { contentDescription = "搜索错题与知识点" }, enabled = canSearch) {
                                        ShelfIcon(ShelfGlyph.SEARCH, Modifier.size(21.dp), colors.onSurfaceVariant)
                                    }
                                    if (model.page == Page.HOME && !rail) IconButton(onClick = model::settings, modifier = Modifier.semantics { contentDescription = "设置" }) {
                                        ShelfIcon(ShelfGlyph.SETTINGS)
                                    }
                                    if (root) RecordButton(model) else Text(when (model.page) {
                                        Page.ISSUES -> "待核对"
                                        Page.CONCEPT_DETAIL -> "知识点详情"
                                        Page.CONCEPT_TRASH -> "知识点回收站"
                                        Page.TRASH -> Subjects.name(model.subject) + " · 回收站"
                                        else -> Subjects.name(model.subject) + if (model.focus) " · 重点错题本" else " · 普通错题本"
                                    }, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                }
                                if (!root) HorizontalDivider(color = colors.outlineVariant)
                            }
                            if (model.updates?.downloading == true) Text(model.updates.status, Modifier.padding(horizontal = 16.dp),
                                style = MaterialTheme.typography.labelSmall)
                            if (model.busy || model.syncing) LinearProgressIndicator(Modifier.fillMaxWidth())
                            Box(Modifier.fillMaxWidth().weight(1f)) {
                                when (model.page) {
                                    Page.HOME -> Home(model, rail)
                                    Page.TODAY -> TodayScreen(model, todayList, rail)
                                    Page.BOOK -> Book(model, bookTurn, wideBook, bookIndexWidth, expanded, { expanded = !expanded },
                                        wideBook && focusMode, { focusMode = !focusMode })
                                    Page.REVIEW -> Review(model)
                                    Page.CONCEPTS, Page.CONCEPT_REVIEW, Page.CONCEPT_LIBRARY ->
                                        ConceptWorkspace(model, conceptLibrary, conceptState, rail)
                                    Page.CONCEPT_DETAIL -> ConceptDetail(model)
                                    Page.CONCEPT_TRASH -> ConceptTrash(model)
                                    Page.DETAIL -> {
                                        val card = model.cards.firstOrNull { it.id == model.selected }
                                        if (card != null) Details(model, card)
                                        else if (model.ready) LaunchedEffect(model.selected) { model.back() }
                                    }
                                    Page.EDITOR -> EditorScreen(model)
                                    Page.SETTINGS -> Settings(model, rail)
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
        if (search && model.page == Page.HOME && model.viewedPhoto == null) LibrarySearch(model) { search = false }
        LaunchedEffect(model.page) { if (model.page != Page.HOME) search = false }
        if (model.updates?.installing == true) AlertDialog(onDismissRequest = {}, title = { Text("正在安装更新") },
            text = { Text("请等待系统完成安装。") }, confirmButton = {})
        leave?.let { destination ->
            val draft = model.editor.card == null
            AlertDialog(onDismissRequest = { leave = null }, title = { Text("离开当前编辑？") },
                text = { Text(if (draft) "可以暂存为本机草稿，之后再选科、补图。" else "可以保存改动后离开。") },
                confirmButton = { TextButton(enabled = !model.busy, onClick = {
                    leave = null
                    if (draft) model.saveDraft(destination) else model.saveCard(destination)
                }) { Text(if (draft) "暂存离开" else "保存离开") } },
                dismissButton = { TextButton(enabled = !model.busy, onClick = {
                    leave = null
                    model.back()
                    destination()
                }) { Text("放弃改动") } })
        }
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
internal fun PageTitle(model: StudyModel, label: String, rail: Boolean, action: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = if (rail) 74.dp else 60.dp)
        .padding(start = if (rail) 0.dp else 8.dp, end = if (rail) 0.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!rail) IconButton(model::back, Modifier.semantics { contentDescription = "返回" }, enabled = !model.busy) {
            ShelfIcon(ShelfGlyph.BACK, Modifier.size(20.dp))
        }
        Text(label, Modifier.weight(1f), fontSize = if (rail) 23.sp else 18.sp, fontWeight = FontWeight.Bold)
        action()
    }
}

@Composable
private fun TodayScreen(model: StudyModel, list: LazyListState, rail: Boolean) {
    val due = model.dueCards
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 700.dp
        val inset = if (rail) 0.dp else if (maxWidth < 360.dp) 14.dp else 17.dp
        Column(Modifier.widthIn(max = 920.dp).fillMaxSize().padding(horizontal = if (rail) 36.dp else 0.dp)) {
            PageTitle(model, "今日清单", rail) {
                if (due.isNotEmpty()) Button(model::startToday, enabled = !model.busy, shape = actionShape,
                    contentPadding = PaddingValues(horizontal = 14.dp)) {
                    Text("开始复习")
                    Spacer(Modifier.width(8.dp))
                    ShelfIcon(ShelfGlyph.ARROW, Modifier.size(16.dp))
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            when {
                due.isEmpty() && model.waitingForLibrary -> EmptyShelf(ShelfGlyph.CLOUD, "正在等候题库数据")
                due.isEmpty() -> {
                    val next = model.cards.mapNotNull { it.plan.due }.filter { it > model.today }.minOrNull()
                    EmptyShelf(ShelfGlyph.DONE, "今天的复习已完成", next?.let { "下次复习　${it.monthValue}月${it.dayOfMonth}日" }.orEmpty()) {
                        TextButton(model::openConcepts) { Text("复习知识点") }
                    }
                }
                else -> {
                    if (wide) TodayColumns(model.today, Modifier.padding(horizontal = inset, vertical = 10.dp))
                    LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = inset).testTag("today-list"), state = list) {
                        items(due, key = { it.id }) { card ->
                            TodayRow(card, model.today, wide, !model.busy) { model.reviewToday(card) }
                        }
                    }
                }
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
