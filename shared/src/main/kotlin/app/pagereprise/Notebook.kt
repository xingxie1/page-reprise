package app.pagereprise

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import app.pagereprise.core.Card
import app.pagereprise.core.Subjects
import app.pagereprise.core.Library
import java.time.LocalDate

private enum class BookFilter(val label: String) {
    ALL("全部"), DUE("已到期"), MASTERED("已掌握"), CONFLICT("待核对")
}

private data class NotebookPage(val focus: Boolean, val filter: BookFilter, val query: String,
                                val book: List<Card>, val today: LocalDate) {
    val rows = book.filter { card ->
        card.matchesQuestion(query.trim()) &&
            when (filter) {
                BookFilter.ALL -> true
                BookFilter.DUE -> card.due(today)
                BookFilter.MASTERED -> card.plan.due == null
                BookFilter.CONFLICT -> card.conflict
            }
    }
    val emptyMessage get() = when {
        query.isNotBlank() -> "没有找到匹配的题"
        book.isEmpty() -> if (focus) "这本重点本还没有题" else "这本普通本还没有题"
        filter == BookFilter.DUE -> "今天没有到期题目"
        else -> "没有" + filter.label + "的题"
    }
}

@Composable
internal fun Book(model: StudyModel, bookTurn: PageTurn, wide: Boolean, indexWidth: Dp, expanded: Boolean, toggleRail: () -> Unit,
                  focusMode: Boolean, toggleFocus: () -> Unit) {
    if (!model.ready) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("正在读取题本…") }
        return
    }
    key(model.owner, model.subject, model.focus) {
        NotebookPages(model, bookTurn, wide, indexWidth, expanded, toggleRail, focusMode, toggleFocus)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotebookPages(model: StudyModel, bookTurn: PageTurn, wide: Boolean, indexWidth: Dp, expanded: Boolean,
                          toggleRail: () -> Unit, focusMode: Boolean, toggleFocus: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf(BookFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf(model.bookEntry.orEmpty()) }
    var directory by rememberSaveable { mutableStateOf(false) }
    var history by rememberSaveable { mutableStateOf<String?>(null) }
    val page = remember(model.cards, model.today, filter, query) {
        NotebookPage(model.focus, filter, query, model.book, model.today)
    }
    val rows = page.rows
    val index = rows.indexOfFirst { it.id == picked }.let { if (it < 0 && rows.isNotEmpty()) 0 else it }
    val current = rows.getOrNull(index)
    LaunchedEffect(current?.id) { picked = current?.id.orEmpty() }
    val bookIndex = if (page.focus) 1 else 0
    val filterTurn = rememberPageTurn { filter = BookFilter.entries[it] }
    val nextBook = bookTurn.target?.let { to -> remember(to, model.cards, model.today) {
        NotebookPage(to == 1, BookFilter.ALL, "", Library.book(model.cards, model.subject, to == 1), model.today)
    } }
    LaunchedEffect(nextBook?.focus) { if (nextBook != null) filterTurn.reset() }
    val turn = if (nextBook == null) filterTurn else bookTurn
    val filterSwipe = if (nextBook == null) Modifier.onNotebookSwipe(filterTurn, filter.ordinal, BookFilter.entries.lastIndex) else Modifier
    val colors = MaterialTheme.colorScheme
    val filters: @Composable () -> Unit = {
        SlidingTabs(BookFilter.entries.map { it.label }, filter.ordinal, turn, if (nextBook == null) filterTurn.target else 0,
            Modifier.fillMaxWidth().then(filterSwipe).testTag("book-filters"), tag = { "filter:" + BookFilter.entries[it].label },
            onSelect = { if (nextBook == null) filterTurn.select(filter.ordinal, it) })
    }
    Box(Modifier.fillMaxSize().testTag("book-pages")) {
        Column(Modifier.fillMaxSize()) {
            if (!focusMode) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val full = maxWidth >= 825.dp
                    val actions = wide && maxWidth >= 715.dp
                    val subjectWidth = if (wide) 210.dp else (maxWidth - 228.dp).coerceAtLeast(74.dp)
                    Row(Modifier.fillMaxWidth().heightIn(min = if (wide) 64.dp else 59.dp).onNotebookSwipe(bookTurn, bookIndex, 1)
                        .padding(horizontal = if (wide) 20.dp else 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide) 8.dp else 2.dp)) {
                        if (wide) IconButton(toggleRail, Modifier.testTag("toggle-rail").semantics {
                            contentDescription = if (expanded) "收起主导航" else "展开主导航"
                        }) {
                            ShelfIcon(if (expanded) ShelfGlyph.CLOSE_RAIL else ShelfGlyph.OPEN_RAIL, color = colors.onSurfaceVariant)
                        } else IconButton(model::back, Modifier.semantics { contentDescription = "返回" }) { ShelfIcon(ShelfGlyph.BACK) }
                        SubjectPicker(model.subjects, model.subject, "book-subject", { model.openBook(it, page.focus) },
                            small = !full, wrap = !wide, modifier = Modifier.widthIn(max = subjectWidth))
                        if (wide) VerticalDivider(Modifier.height(21.dp), color = colors.outlineVariant)
                        SlidingTabs(listOf("普通本", "重点本"), bookIndex, bookTurn, bookTurn.target, Modifier.width(122.dp).testTag("book-switcher"),
                            tag = { "choose-book:" + (it == 1) }, onSelect = { bookTurn.select(bookIndex, it) })
                        Spacer(Modifier.weight(1f))
                        if (actions) {
                            TextButton({ model.start(true, rows) }, enabled = !model.busy && rows.any { !it.conflict }) {
                                ShelfIcon(ShelfGlyph.SHUFFLE, Modifier.size(17.dp))
                                Spacer(Modifier.width(7.dp))
                                Text("手动抽练")
                            }
                        }
                        if (actions) RecordButton(model)
                        BookMenu(model, page, !actions)
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
            }
            Row(Modifier.fillMaxWidth().weight(1f)) {
                if (wide && !focusMode) {
                    Column(Modifier.width(indexWidth).fillMaxHeight()
                        .background(colors.surfaceContainerLow)) {
                        BookSearch(query, { query = it }, Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 3.dp))
                        Box(Modifier.padding(horizontal = 9.dp)) { filters() }
                        HorizontalDivider(color = colors.outlineVariant)
                        SlidingPage(turn, Modifier.fillMaxWidth().weight(1f).then(filterSwipe).testTag("filter-pages"), next = { to ->
                            val target = remember(page, nextBook, to) { nextBook ?: page.copy(filter = BookFilter.entries[to]) }
                            BookIndex(model.today, target.rows, target.rows.firstOrNull()?.id, {})
                        }) { BookIndex(model.today, rows, current?.id, { picked = it }) }
                    }
                    VerticalDivider(color = colors.outlineVariant)
                }
                Column(Modifier.weight(1f).fillMaxHeight().background(model.readingTone.paper)) {
                    val paper: @Composable () -> Unit = {
                        if (current == null) EmptyBook(page, reset = { filter = BookFilter.ALL; query = "" },
                            add = { model.newEditor(model.subject) })
                        else key(current.id) { Details(model, current, widePreview = wide, folio = true, focusMode = focusMode, toggleFocus = toggleFocus) }
                    }
                    if (focusMode && current == null) TextButton(toggleFocus) { Text("退出专注阅读") }
                    if (wide) Box(Modifier.fillMaxWidth().weight(1f)) { paper() }
                    else SlidingPage(turn, Modifier.fillMaxWidth().weight(1f).then(filterSwipe).testTag("filter-pages"), next = { to ->
                        val target = remember(page, nextBook, to) { nextBook ?: page.copy(filter = BookFilter.entries[to]) }
                        val first = target.rows.firstOrNull { it.id == picked } ?: target.rows.firstOrNull()
                        if (first == null) EmptyBook(target, reset = {}) else key(first.id) { Details(model, first, folio = true) }
                    }) { Box(Modifier.fillMaxSize().testTag("book-list")) { paper() } }
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().heightIn(min = if (wide) 70.dp else 64.dp).background(colors.background)
                        .padding(horizontal = if (wide) 22.dp else 5.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            if (!wide) TextButton({ directory = true }, Modifier.testTag("book-directory")) {
                                ShelfIcon(ShelfGlyph.LIST, Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (filter == BookFilter.ALL) "目录" else filter.label)
                            }
                            else if (current != null) TextButton({ history = current.id }) {
                                ShelfIcon(ShelfGlyph.HISTORY, Modifier.size(17.dp))
                                Spacer(Modifier.width(7.dp))
                                Text("复习记录")
                            }
                        }
                        IconButton({ picked = rows[index - 1].id }, Modifier.testTag("book-prev").semantics { contentDescription = "上一题" }, enabled = index > 0) {
                            ShelfIcon(ShelfGlyph.PREV, Modifier.size(17.dp))
                        }
                        Text("${index + 1} / ${rows.size}", Modifier.testTag("book-position"), style = MaterialTheme.typography.labelMedium)
                        IconButton({ picked = rows[index + 1].id }, Modifier.testTag("book-next").semantics { contentDescription = "下一题" },
                            enabled = index >= 0 && index < rows.lastIndex) {
                            ShelfIcon(ShelfGlyph.NEXT, Modifier.size(17.dp))
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                            if (current != null) {
                                val due = current.due(page.today)
                                Button({ if (current.conflict) model.detail(current) else model.start(!due, listOf(current)) },
                                    shape = actionShape, contentPadding = PaddingValues(horizontal = 9.dp), enabled = !model.busy) {
                                    Text(if (current.conflict) "核对记录" else if (due) "复习此题" else "抽练此题", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    history?.let { id ->
        page.book.firstOrNull { it.id == id }?.let { CardHistoryDialog(model, it) { history = null } }
    }
    if (!wide && directory) AlertDialog(onDismissRequest = { directory = false }, title = { Text("题目目录") }, text = {
        Column(Modifier.fillMaxWidth()) {
            BookSearch(query, { query = it })
            filters()
            if (rows.isEmpty()) Text(page.emptyMessage, Modifier.padding(vertical = 16.dp))
            else Box(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                BookIndex(model.today, rows, current?.id, { picked = it; directory = false }, embedded = false)
            }
        }
    }, confirmButton = { TextButton({ directory = false }) { Text("返回题页") } })
}

@Composable
private fun BookSearch(query: String, change: (String) -> Unit, modifier: Modifier = Modifier) {
    SearchField(query, change, "搜索题号、知识点或题干", "book-search", modifier, showHint = false)
}

@Composable
private fun BookMenu(model: StudyModel, page: NotebookPage, compact: Boolean) {
    var show by remember { mutableStateOf(false) }
    Box {
        IconButton({ show = true }, Modifier.testTag("book-more").semantics { contentDescription = "更多题本操作" }) {
            ShelfIcon(ShelfGlyph.MORE, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ShelfMenu(show, { show = false }) {
            if (compact) DropdownMenuItem(text = { Text("录入错题") }, leadingIcon = { ShelfIcon(ShelfGlyph.ADD) },
                onClick = { show = false; model.newEditor(model.subject) })
            if (page.book.any { it.due(page.today) }) DropdownMenuItem(text = { Text("开始到期复习") }, leadingIcon = { ShelfIcon(ShelfGlyph.LIST) },
                onClick = { show = false; model.start(false) })
            if (compact) DropdownMenuItem(text = { Text("手动抽练") }, enabled = page.rows.any { !it.conflict },
                leadingIcon = { ShelfIcon(ShelfGlyph.SHUFFLE) }, onClick = { show = false; model.start(true, page.rows) })
            if (!page.focus) DropdownMenuItem(text = { Text("回收站") }, leadingIcon = { ShelfIcon(ShelfGlyph.TRASH) },
                onClick = { show = false; model.openTrash() })
            DropdownMenuItem(text = { Text("返回首页") }, leadingIcon = { ShelfIcon(ShelfGlyph.HOME) },
                onClick = { show = false; model.home() })
        }
    }
}

@Composable
private fun EmptyBook(page: NotebookPage, reset: () -> Unit, add: (() -> Unit)? = null) {
    EmptyShelf(ShelfGlyph.BOOK, page.emptyMessage) {
        if (page.query.isNotEmpty() || page.filter != BookFilter.ALL) TextButton(reset) { Text("查看全部题目") }
        else if (!page.focus && add != null) Button(add, shape = actionShape) { Text("添加第一道题") }
    }
}

@Composable
private fun BookIndex(today: LocalDate, rows: List<Card>, selectedId: String?, pick: (String) -> Unit, embedded: Boolean = true) {
    val list = rememberLazyListState()
    LaunchedEffect(selectedId, rows) {
        val i = rows.indexOfFirst { it.id == selectedId }
        if (i >= 0 && list.layoutInfo.visibleItemsInfo.none { it.index == i }) list.scrollToItem(i)
    }
    LazyColumn(Modifier.fillMaxWidth().then(if (embedded) Modifier.fillMaxHeight() else Modifier).testTag(if (embedded) "book-list" else "book-index"),
        state = list, contentPadding = PaddingValues(vertical = 6.dp)) {
        items(rows, key = { it.id }) { card ->
            QuestionRow(card, today, Modifier.testTag("book-item:" + card.id), active = card.id == selectedId) { pick(card.id) }
        }
    }
}
