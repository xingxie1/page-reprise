package app.pagereprise

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pagereprise.core.Card
import app.pagereprise.core.Subjects

@Composable
internal fun Review(model: StudyModel) {
    val turn = model.queue.firstOrNull()
    val colors = MaterialTheme.colorScheme
    var showQueue by rememberSaveable { mutableStateOf(false) }
    val cards = remember(model.cards) { model.cards.associateBy { it.id } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 780.dp
        val side = if (wide) 30.dp else 10.dp
        val indexWidth = (maxWidth * .27f).coerceIn(246.dp, 300.dp)
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().heightIn(min = if (wide) 74.dp else 60.dp).padding(horizontal = side),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(model::back, Modifier.semantics { contentDescription = "返回" }, enabled = !model.busy) {
                    ShelfIcon(ShelfGlyph.BACK, Modifier.size(20.dp))
                }
                Text(if (model.manual) "手动抽练" else "到期复习", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (model.manual && wide) Text("不改变排期", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                if (turn != null) {
                    Text("${model.reviewTotal - model.queue.size + 1} / ${model.reviewTotal}", Modifier.testTag("review-position"),
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    ReadingSettingsButton(model)
                    IconButton({ showQueue = true }, Modifier.testTag("review-queue").semantics { contentDescription = "本轮清单" }) {
                        ShelfIcon(ShelfGlyph.LIST, Modifier.size(19.dp), colors.onSurfaceVariant)
                    }
                }
            }
            if (turn == null) {
                HorizontalDivider(color = colors.outlineVariant)
                ReviewSummary(model, wide)
            } else {
                val progress by animateFloatAsState((model.reviewTotal - model.queue.size + 1).toFloat() / model.reviewTotal.coerceAtLeast(1))
                LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth().height(3.dp),
                    color = colors.primary, trackColor = colors.outlineVariant, gapSize = 0.dp, drawStopIndicator = {})
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    if (wide) {
                        Column(Modifier.fillMaxHeight().width(indexWidth).background(colors.surfaceContainerLow)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 19.dp, vertical = 17.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("复习清单", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("剩余 ${model.queue.size} 题", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                            }
                            ReviewQueue(model, cards, Modifier.weight(1f))
                        }
                        VerticalDivider(color = colors.outlineVariant)
                    }
                    val card = cards[turn.card]
                    Box(Modifier.weight(1f).fillMaxHeight().background(model.readingTone.paper)) {
                        if (card == null || Turn(card) != turn || card.conflict || (!model.manual && !card.due(model.today))) {
                            EmptyShelf(ShelfGlyph.HISTORY, "这题的复习状态已更新", "可继续本轮的其他题目。") {
                                Button(model::skipUnavailable, enabled = !model.busy, shape = actionShape) { Text("继续") }
                            }
                        } else key(turn) {
                            ReviewPaper(model, card, wide)
                        }
                    }
                }
            }
        }
        if (showQueue && turn != null) AlertDialog(onDismissRequest = { showQueue = false }, title = { Text("本轮清单 · ${model.queue.size} 题") },
            text = { ReviewQueue(model, cards, Modifier.heightIn(max = 400.dp)) { showQueue = false } },
            confirmButton = { TextButton({ showQueue = false }) { Text("回到题目") } })
    }
}

@Composable
private fun ReviewQueue(model: StudyModel, cards: Map<String, Card>, modifier: Modifier = Modifier, close: () -> Unit = {}) {
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(model.queue, key = { it.card }) { entry ->
            val choose = { model.selectTurn(entry); close() }
            val card = cards[entry.card]
            if (card == null) TextButton(choose, Modifier.testTag("turn-" + entry.card), enabled = !model.busy) { Text("题目已更新") }
            else QuestionRow(card, model.today, Modifier.testTag("turn-" + entry.card),
                active = entry == model.queue.firstOrNull(), mixed = true, enabled = !model.busy, onClick = choose)
        }
    }
}

@Composable
private fun ReviewPaper(model: StudyModel, card: Card, wide: Boolean) {
    val colors = MaterialTheme.colorScheme
    var reveal by rememberSaveable { mutableStateOf(false) }
    var mode by rememberSaveable { mutableStateOf(ReadingMode.TEXT) }
    var promote by remember { mutableStateOf(false) }
    val cached = remember(card.body.pictures, model.owner, model.mediaRevision) {
        card.body.pictures.all { model.media.file(it).isFile }
    }
    Column(Modifier.fillMaxSize()) {
        if (card.body.readings != null) ReadingTools(model, card, mode, { mode = it }, showSettings = false)
        FolioScroll(Modifier.weight(1f), rememberScrollState(), wide, mode == ReadingMode.BOTH) {
            FolioHeading(card, model.today, wide)
            ReadingQuestion(model, card, reveal, wide, mode, reviewing = true) { reveal = !reveal }
            if (!cached && !model.manual) Text("题干尚未完整下载，联网同步后再判分。", color = colors.onSurfaceVariant)
        }
        HorizontalDivider(color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).background(colors.background).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            val action = (if (wide) Modifier.widthIn(min = 154.dp) else Modifier.weight(1f)).heightIn(min = 48.dp)
            when {
                !reveal -> {
                    Button({ reveal = true }, (if (wide) action.widthIn(min = 242.dp) else action).testTag("check-answer"), shape = actionShape) {
                        Text("核对答案")
                        Spacer(Modifier.width(11.dp))
                        ShelfIcon(ShelfGlyph.DOWN, Modifier.size(18.dp))
                    }
                    if (!model.manual) TextButton(model::postpone, enabled = !model.busy) { Text("稍后") }
                }
                model.manual -> Button(model::next, action, shape = actionShape, enabled = !model.busy) {
                    Text("下一题")
                    Spacer(Modifier.width(8.dp))
                    ShelfIcon(ShelfGlyph.ARROW, Modifier.size(17.dp))
                }
                else -> {
                    Button({ if (card.plan.resets == 1) promote = true else model.grade(card, false, false) },
                        action.testTag("grade-wrong"), enabled = !model.busy && cached, shape = actionShape,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.errorContainer, contentColor = colors.error),
                        contentPadding = PaddingValues(horizontal = 8.dp)) { Text("没做对 / 猜对") }
                    Button({ model.grade(card, true, false) }, action.testTag("grade-right"), enabled = !model.busy && cached, shape = actionShape,
                        contentPadding = PaddingValues(horizontal = 8.dp)) {
                        ShelfIcon(ShelfGlyph.CHECK, Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("独立做对了")
                    }
                }
            }
        }
    }
    if (promote) Confirm("第二次清零", "原题将移到「" + Subjects.name(card.subject) + " · 永久重点本」，明天重开。",
        "确认移入重点本", { promote = false }) { promote = false; model.grade(card, false, true) }
}

@Composable
private fun ReviewSummary(model: StudyModel, wide: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().testTag("review-complete").verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = 580.dp).fillMaxWidth().height(if (wide) 141.dp else 112.dp)
            .clip(RoundedCornerShape(18.dp))) {
            Landscape(colors.night, !wide, Modifier.matchParentSize())
        }
        Text("这一轮完成了", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        val count = if (model.reviewFromBook) model.book.count { it.due(model.today) } else model.dueCards.size
        val caption = when {
            model.manual -> "已抽练 ${model.reviewed} 道题 · 不改变排期"
            count > 0 -> "已复习 ${model.reviewed} 道题 · ${if (model.reviewFromBook) "本册" else "今天"}还剩 $count 题"
            else -> "已复习 ${model.reviewed} 道题 · ${if (model.reviewFromBook) "本册" else "今日"}待办已清空"
        }
        Text(caption, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            OutlinedButton({ if (model.reviewFromBook) model.back() else model.home() }, shape = actionShape) {
                Text(if (model.reviewFromBook) "返回题本" else "返回首页")
            }
            if (!model.manual && model.canContinueReview) Button(model::continueReview, enabled = !model.busy, shape = actionShape) { Text("继续复习") }
            else Button(model::openConcepts, enabled = !model.busy, shape = actionShape) { Text("复习知识点") }
        }
    }
}
