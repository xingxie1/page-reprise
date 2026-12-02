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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pagereprise.core.Card
import app.pagereprise.core.knowledgePoint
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
internal fun Book(model: StudyModel, bookTurn: PageTurn) {
    if (!model.ready) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("正在读取题本…") }
        return
    }
    key(model.owner, model.subject, model.focus) {
        BoxWithConstraints(Modifier.fillMaxSize()) { NotebookPages(model, bookTurn, maxWidth >= 700.dp) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotebookPages(model: StudyModel, bookTurn: PageTurn, wide: Boolean) {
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
    Column(Modifier.fillMaxSize().testTag("book-pages")) {
        FlowRow(Modifier.fillMaxWidth().onNotebookSwipe(bookTurn, bookIndex, 1).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
            SubjectPicker(model.subjects, model.subject, "book-subject", { model.openBook(it, page.focus) }, heading = true)
            SlidingTabs(listOf("普通本", "重点本"), bookIndex, bookTurn, bookTurn.target, Modifier.testTag("book-switcher"),
                tag = { "choose-book:" + (it == 1) }, onSelect = { bookTurn.select(bookIndex, it) })
            if (wide) {
                Spacer(Modifier.weight(1f))
                if (page.book.any { it.due(page.today) }) Button({ model.start(false) }) { Text("开始到期复习") }
                else TextButton({ model.start(true, rows) }, enabled = rows.any { !it.conflict }) { Text("手动抽练") }
            }
            if (!wide || !page.focus || page.book.any { it.due(page.today) }) BookMenu(model, page, !wide)
        }
        Row(Modifier.fillMaxWidth().then(filterSwipe).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SlidingTabs(BookFilter.entries.map { it.label }, filter.ordinal, turn, if (nextBook == null) filterTurn.target else 0,
                Modifier.weight(1f).testTag("book-filters"), tag = { "filter:" + BookFilter.entries[it].label },
                onSelect = { if (nextBook == null) filterTurn.select(filter.ordinal, it) }, underline = true)
            Text("${rows.size} 题", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        HorizontalDivider(color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth().weight(1f)) {
            if (wide) {
                Column(Modifier.width(172.dp).fillMaxHeight().background(colors.surfaceContainerLow)) {
                    BookSearch(query, { query = it }, Modifier.padding(8.dp))
                    SlidingPage(turn, Modifier.fillMaxWidth().weight(1f).then(filterSwipe).testTag("filter-pages"), next = { to ->
                        val target = remember(page, nextBook, to) { nextBook ?: page.copy(filter = BookFilter.entries[to]) }
                        BookIndex(model, target.rows, target.rows.firstOrNull()?.id, {})
                    }) { BookIndex(model, rows, current?.id, { picked = it }) }
                }
                VerticalDivider(color = colors.outlineVariant)
            }
            Column(Modifier.weight(1f).fillMaxHeight().background(colors.surfaceContainerHigh)) {
                val paper: @Composable () -> Unit = {
                    if (current == null) EmptyBook(page) { filter = BookFilter.ALL; query = "" }
                    else key(current.id) { Details(model, current, widePreview = wide, folio = true) }
                }
                if (wide) Box(Modifier.fillMaxWidth().weight(1f)) { paper() }
                else SlidingPage(turn, Modifier.fillMaxWidth().weight(1f).then(filterSwipe).testTag("filter-pages"), next = { to ->
                    val target = remember(page, nextBook, to) { nextBook ?: page.copy(filter = BookFilter.entries[to]) }
                    val first = target.rows.firstOrNull { it.id == picked } ?: target.rows.firstOrNull()
                    if (first == null) EmptyBook(target) {} else key(first.id) { Details(model, first, folio = true) }
                }) { Box(Modifier.fillMaxSize().testTag("book-list")) { paper() } }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    if (!wide) TextButton({ directory = true }, Modifier.testTag("book-directory")) { Text("目录") }
                    IconButton({ picked = rows[index - 1].id }, Modifier.testTag("book-prev"), enabled = index > 0) {
                        Text("‹", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = "上一题" })
                    }
                    Text("${index + 1} / ${rows.size}", Modifier.testTag("book-position"), style = MaterialTheme.typography.labelMedium)
                    IconButton({ picked = rows[index + 1].id }, Modifier.testTag("book-next"), enabled = index >= 0 && index < rows.lastIndex) {
                        Text("›", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { contentDescription = "下一题" })
                    }
                }
            }
        }
    }
    if (!wide && directory) AlertDialog(onDismissRequest = { directory = false }, title = { Text("题目目录") }, text = {
        Column(Modifier.fillMaxWidth()) {
            BookSearch(query, { query = it })
            if (rows.isEmpty()) Text(page.emptyMessage, Modifier.padding(vertical = 16.dp))
            else Box(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                BookIndex(model, rows, current?.id, { picked = it; directory = false }, thumbnails = false)
            }
        }
    }, confirmButton = { TextButton({ directory = false }) { Text("返回题页") } })
}

@Composable
private fun BookSearch(query: String, change: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(query, change, modifier.fillMaxWidth().testTag("book-search"), singleLine = true,
        label = { Text("搜索本册") }, shape = RoundedCornerShape(8.dp),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search))
}

@Composable
private fun BookMenu(model: StudyModel, page: NotebookPage, compact: Boolean) {
    var show by remember { mutableStateOf(false) }
    Box {
        IconButton({ show = true }, Modifier.testTag("book-more").semantics { contentDescription = "更多题本操作" }) { Text("•••") }
        DropdownMenu(show, { show = false }, shape = shelfShape, containerColor = MaterialTheme.colorScheme.surface) {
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
private fun BookIndex(model: StudyModel, rows: List<Card>, selectedId: String?, pick: (String) -> Unit, thumbnails: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    LaunchedEffect(selectedId, rows) {
        val i = rows.indexOfFirst { it.id == selectedId }
        if (i >= 0 && list.layoutInfo.visibleItemsInfo.none { it.index == i }) list.scrollToItem(i)
    }
    LazyColumn(Modifier.fillMaxWidth().then(if (thumbnails) Modifier.fillMaxHeight() else Modifier).testTag(if (thumbnails) "book-list" else "book-index"),
        state = list, contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(rows, key = { it.id }) { card ->
            val active = card.id == selectedId
            Surface(onClick = { pick(card.id) }, modifier = Modifier.fillMaxWidth().testTag("book-item:" + card.id).semantics { selected = active },
                shape = RoundedCornerShape(7.dp), color = if (active) colors.secondaryContainer else colors.surface,
                border = BorderStroke(1.dp, if (active) colors.primary else colors.outlineVariant)) {
                Column(Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (thumbnails) {
                        val bitmap = card.body.pictures.firstOrNull()?.let { loadedPhoto(model, it, 256) }
                        Box(Modifier.fillMaxWidth().height(56.dp).background(colors.surface), contentAlignment = Alignment.Center) {
                            if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            else Text(card.body.title.ifBlank { card.body.knowledgePoint.ifBlank { card.numberLabel } },
                                Modifier.fillMaxWidth().padding(6.dp).clearAndSetSemantics {}, style = MaterialTheme.typography.bodySmall,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
                        }
                    }
                    Text(card.label, modifier = Modifier.heightIn(min = if (thumbnails) 0.dp else 34.dp),
                        style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
