package app.pagereprise

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pagereprise.core.Card
import app.pagereprise.core.Concept
import app.pagereprise.core.Subjects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class LibraryMatches(val questions: List<Card>, val concepts: List<Concept>)

@Composable
internal fun LibrarySearch(model: StudyModel, close: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val term = query.trim()
    val cards = model.cards
    val notes = model.concepts
    var matches by remember(term, cards, notes) { mutableStateOf<LibraryMatches?>(null) }
    LaunchedEffect(term, cards, notes) {
        if (term.isEmpty()) return@LaunchedEffect
        delay(110)
        matches = withContext(Dispatchers.Default) {
            LibraryMatches(cards.filter { it.matchesQuestion(term) },
                notes.filter { it.body.matchesConcept(it.subject, term) })
        }
    }
    val focus = remember { FocusRequester() }
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(16.dp).widthIn(max = 530.dp).fillMaxWidth(), shape = shelfShape, color = colors.surface) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("搜索错题与知识点", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(close, Modifier.semantics { contentDescription = "关闭搜索" }) { ShelfIcon(ShelfGlyph.CLOSE) }
                }
                SearchField(query, { query = it }, "输入关键词、题号或科目", "library-query", Modifier.focusRequester(focus))
                LaunchedEffect(focus) { focus.requestFocus() }
                val found = matches
                when {
                    term.isEmpty() -> Text("可以搜索题干、知识点或来源", Modifier.padding(8.dp), color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                    found == null -> Text("正在搜索…", Modifier.padding(8.dp), color = colors.onSurfaceVariant)
                    found.questions.isEmpty() && found.concepts.isEmpty() ->
                        Text("没有匹配的错题或知识点", Modifier.padding(8.dp), color = colors.onSurfaceVariant)
                    else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (found.questions.isNotEmpty()) item {
                            Text("错题 · ${found.questions.size}", Modifier.padding(8.dp), style = MaterialTheme.typography.labelLarge)
                        }
                        items(found.questions, key = { "card:" + it.id }) { card ->
                            QuestionRow(card, model.today, Modifier.testTag("search-card:" + card.id), mixed = true, enabled = !model.busy) {
                                close()
                                model.openBook(card.subject, card.plan.focus, entry = card.id)
                            }
                        }
                        if (found.concepts.isNotEmpty()) item {
                            Text("知识点 · ${found.concepts.size}", Modifier.padding(8.dp), style = MaterialTheme.typography.labelLarge)
                        }
                        items(found.concepts, key = { "concept:" + it.id }) { item ->
                            Surface(onClick = { close(); model.showConcept(item) }, Modifier.fillMaxWidth().testTag("search-concept:" + item.id),
                                enabled = !model.busy, shape = actionShape, color = colors.surfaceContainerLow) {
                                Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SubjectMark(item.subject)
                                    Column(Modifier.weight(1f)) {
                                        Text(item.label, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(Subjects.name(item.subject), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    }
                                    ShelfIcon(ShelfGlyph.NEXT, Modifier.size(16.dp), colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
