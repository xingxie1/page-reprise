package app.pagereprise

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import java.time.temporal.ChronoUnit
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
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
        (query.isBlank() || (card.label + " " + card.body.source + " " + card.body.tags.joinToString(" ")).contains(query, true) ||
            card.numberLabel.contains(query, true) || card.body.title.contains(query, true)) &&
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
    var picked by rememberSaveable { mutableStateOf("") }
    var directory by rememberSaveable { mutableStateOf(false) }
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
            onSelect = { if (nextBook == null) filterTurn.select(filter.ordinal, it) }, underline = true)
    }
    Box(Modifier.fillMaxSize().testTag("book-pages")) {
        Column(Modifier.fillMaxSize()) {
            if (!focusMode) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val full = maxWidth >= 825.dp
                    val actions = wide && maxWidth >= 715.dp
                    Row(Modifier.fillMaxWidth().height(if (wide) 66.dp else 58.dp).onNotebookSwipe(bookTurn, bookIndex, 1)
                        .padding(horizontal = if (wide) 12.dp else 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide) 8.dp else 2.dp)) {
                        if (wide) IconButton(toggleRail, Modifier.testTag("toggle-rail").semantics {
                            contentDescription = if (expanded) "收起主导航" else "展开主导航"
                        }) {
                            Box(Modifier.size(40.dp).background(colors.surfaceContainer, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                                ShelfIcon(if (expanded) ShelfGlyph.CLOSE_RAIL else ShelfGlyph.OPEN_RAIL, color = colors.primary)
                            }
                        } else IconButton(model::back, Modifier.semantics { contentDescription = "返回" }) { ShelfIcon(ShelfGlyph.BACK) }
                        SubjectPicker(model.subjects, model.subject, "book-subject", { model.openBook(it, page.focus) },
                            heading = true, small = !full, modifier = if (wide) Modifier else Modifier.weight(1f, fill = false))
                        SlidingTabs(listOf("普通本", "重点本"), bookIndex, bookTurn, bookTurn.target, Modifier.testTag("book-switcher"),
                            tag = { "choose-book:" + (it == 1) }, onSelect = { bookTurn.select(bookIndex, it) })
                        if (wide) Spacer(Modifier.weight(1f))
                        if (actions) {
                            if (page.book.any { it.due(page.today) }) TextButton({ model.start(false) }) { Text("开始到期复习") }
                            else TextButton({ model.start(true, rows) }, enabled = rows.any { !it.conflict }) { Text("手动抽练") }
                        }
                        if (wide) RecordButton(model)
                        BookMenu(model, page, !actions)
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
            }
            Row(Modifier.fillMaxWidth().weight(1f)) {
                if (wide && !focusMode) {
                    Column(Modifier.width(indexWidth).fillMaxHeight()
                        .background(colors.surfaceContainerLow)) {
                        BookSearch(query, { query = it }, Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp))
                        Box(Modifier.padding(horizontal = 9.dp)) { filters() }
                        HorizontalDivider(color = colors.outlineVariant)
                        SlidingPage(turn, Modifier.fillMaxWidth().weight(1f).then(filterSwipe).testTag("filter-pages"), next = { to ->
                            val target = remember(page, nextBook, to) { nextBook ?: page.copy(filter = BookFilter.entries[to]) }
                            BookIndex(model.today, target.rows, target.rows.firstOrNull()?.id, {})
                        }) { BookIndex(model.today, rows, current?.id, { picked = it }) }
                    }
                    VerticalDivider(color = colors.outlineVariant)
                }
                Column(Modifier.weight(1f).fillMaxHeight().background(folioPaper)) {
                    val paper: @Composable () -> Unit = {
                        if (current == null) EmptyBook(page) { filter = BookFilter.ALL; query = "" }
                        else key(current.id) { Details(model, current, widePreview = wide, folio = true, focusMode = focusMode, toggleFocus = toggleFocus) }
                    }
                    if (focusMode && current == null) TextButton(toggleFocus) { Text("退出专注阅读") }
                    if (wide) Box(Modifier.fillMaxWidth().weight(1f)) { paper() }
                    else SlidingPage(turn, Modifier.fillMaxWidth().weight(1f).then(filterSwipe).testTag("filter-pages"), next = { to ->
                        val target = remember(page, nextBook, to) { nextBook ?: page.copy(filter = BookFilter.entries[to]) }
                        val first = target.rows.firstOrNull { it.id == picked } ?: target.rows.firstOrNull()
                        if (first == null) EmptyBook(target) {} else key(first.id) { Details(model, first, folio = true) }
                    }) { Box(Modifier.fillMaxSize().testTag("book-list")) { paper() } }
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().background(colors.background).padding(horizontal = if (wide) 18.dp else 5.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            if (!wide) TextButton({ directory = true }, Modifier.testTag("book-directory")) {
                                Text(if (filter == BookFilter.ALL) "目录" else filter.label)
                            }
                            else if (current != null) TextButton({ model.detail(current) }) { Text("复习记录") }
                        }
                        IconButton({ picked = rows[index - 1].id }, Modifier.testTag("book-prev"), enabled = index > 0) {
                            Text("‹", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = "上一题" })
                        }
                        Text("${index + 1} / ${rows.size}", Modifier.testTag("book-position"), style = MaterialTheme.typography.labelMedium)
                        IconButton({ picked = rows[index + 1].id }, Modifier.testTag("book-next"), enabled = index >= 0 && index < rows.lastIndex) {
                            Text("›", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = "下一题" })
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                            if (current?.due(page.today) == true) Button({ model.start(false, listOf(current)) },
                                shape = shelfShape, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("复习此题") }
                            else if (wide && !focusMode) Text("${rows.size} 题", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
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
    OutlinedTextField(query, change, modifier.fillMaxWidth().testTag("book-search"), singleLine = true,
        label = { Text("搜索本册") }, leadingIcon = { ShelfIcon(ShelfGlyph.SEARCH, Modifier.size(17.dp)) }, shape = RoundedCornerShape(8.dp),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search))
}

@Composable
private fun BookMenu(model: StudyModel, page: NotebookPage, compact: Boolean) {
    var show by remember { mutableStateOf(false) }
    Box {
        IconButton({ show = true }, Modifier.testTag("book-more").semantics { contentDescription = "更多题本操作" }) { Text("•••") }
        DropdownMenu(show, { show = false }, shape = shelfShape, containerColor = MaterialTheme.colorScheme.surface) {
            if (compact) DropdownMenuItem(text = { Text("录入错题") }, onClick = { show = false; model.newEditor(model.subject) })
            if (compact && page.book.any { it.due(page.today) }) DropdownMenuItem(text = { Text("开始到期复习") },
                onClick = { show = false; model.start(false) })
            if (compact || page.book.any { it.due(page.today) }) DropdownMenuItem(text = { Text("手动抽练") }, enabled = page.rows.any { !it.conflict },
                onClick = { show = false; model.start(true, page.rows) })
            if (!page.focus) DropdownMenuItem(text = { Text("回收站") }, onClick = { show = false; model.openTrash() })
        }
    }
}

@Composable
private fun EmptyBook(page: NotebookPage, reset: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(page.emptyMessage, style = MaterialTheme.typography.titleMedium)
        if (page.query.isNotEmpty() || page.filter != BookFilter.ALL) TextButton(reset) { Text("查看全部题目") }
    }
}

@Composable
private fun BookIndex(today: LocalDate, rows: List<Card>, selectedId: String?, pick: (String) -> Unit, embedded: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    LaunchedEffect(selectedId, rows) {
        val i = rows.indexOfFirst { it.id == selectedId }
        if (i >= 0 && list.layoutInfo.visibleItemsInfo.none { it.index == i }) list.scrollToItem(i)
    }
    LazyColumn(Modifier.fillMaxWidth().then(if (embedded) Modifier.fillMaxHeight() else Modifier).testTag(if (embedded) "book-list" else "book-index"),
        state = list, contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(rows, key = { it.id }) { card ->
            val active = card.id == selectedId
            val ink = if (active) colors.primary else colors.onSurface
            val late = card.plan.due?.let { ChronoUnit.DAYS.between(it, today) } ?: 0
            val caption = when {
                card.conflict -> "待核对"
                card.plan.due == null -> "已掌握"
                late > 0 -> "逾期 ${late} 天"
                late == 0L -> "今天到期"
                else -> "${card.plan.due} 复习"
            }
            Row(Modifier.fillMaxWidth().testTag("book-item:" + card.id).semantics { selected = active }
                .clip(RoundedCornerShape(9.dp)).background(if (active) colors.secondaryContainer else Color.Transparent)
                .clickable { pick(card.id) }.heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(3.dp).height(58.dp).background(if (active) colors.primary else Color.Transparent))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(card.label, color = ink, fontFamily = conceptHeadingFont, fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(caption + if (card.conflict || card.plan.due == null) "" else "　·　连对 ${card.plan.streak} 次",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                if (late > 0) Box(Modifier.padding(end = 10.dp).size(6.dp).background(colors.tertiary, RoundedCornerShape(3.dp)))
            }
        }
    }
}
