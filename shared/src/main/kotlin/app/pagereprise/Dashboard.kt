package app.pagereprise

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pagereprise.core.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun DashboardTitle(model: StudyModel, wide: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.then(if (wide) Modifier else Modifier.fillMaxWidth().heightIn(min = 38.dp)), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (wide) Arrangement.spacedBy(16.dp) else Arrangement.SpaceBetween) {
        Text("今日复习", fontWeight = FontWeight.Bold, fontSize = if (wide) 26.sp else 21.sp)
        val format = remember { DateTimeFormatter.ofPattern("M月d日　EEE", Locale.CHINA) }
        Text(model.today.format(format), fontSize = 13.sp, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun Home(model: StudyModel, rail: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 738.dp
        val gap = if (maxWidth >= 900.dp) 34.dp else 22.dp
        val overviewWidth = (maxWidth * .29f).coerceIn(210.dp, 350.dp)
        val counts = remember(model.cards) { model.cards.groupingBy { it.subject }.eachCount() }
        val due = remember(model.dueCards) { model.dueCards.groupingBy { it.subject to it.plan.focus }.eachCount() }
        val keys = model.subjects.sortedBy { it == "politics" }
        val table: @Composable () -> Unit = {
            val colors = MaterialTheme.colorScheme
            val cell = if (wide) 84.dp else (maxWidth * .148f).coerceIn(48.dp, 64.dp)
            val style = MaterialTheme.typography.labelMedium.copy(color = colors.onSurfaceVariant)
            Column(Modifier.fillMaxWidth()) {
                Text("我的错题本", Modifier.padding(vertical = 8.dp), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text("科目", Modifier.weight(1f), style = style)
                    for (label in listOf("总题数", "普通本", "重点本")) {
                        Box(Modifier.width(cell).padding(end = 5.dp), contentAlignment = Alignment.CenterEnd) {
                            BookLabel(label, style, cell - 5.dp)
                        }
                    }
                }
                keys.forEach { key ->
                    HorizontalDivider(color = colors.outlineVariant)
                    val name = Subjects.name(key)
                    Row(Modifier.fillMaxWidth().heightIn(min = 51.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).heightIn(min = 48.dp).testTag("subject:" + key)
                            .clip(shelfShape).clickable(role = Role.Button, onClickLabel = "打开" + name + "普通本") { model.openBook(key, false) },
                            verticalAlignment = Alignment.CenterVertically) {
                            SubjectMark(key)
                            if (wide) Text(name, Modifier.weight(1f).padding(start = 11.dp),
                                fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp)
                            else BoxWithConstraints(Modifier.weight(1f).padding(start = 5.dp, end = 2.dp)) {
                                BookLabel(name, MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxWidth)
                            }
                            Box(Modifier.width(cell).padding(end = 5.dp), contentAlignment = Alignment.CenterEnd) {
                                Text(if (model.waitingForLibrary) "—" else (counts[key] ?: 0).toString(),
                                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                            }
                        }
                        for (focus in listOf(false, true)) {
                            val n = due[key to focus] ?: 0
                            val book = name + if (focus) "重点本" else "普通本"
                            Box(Modifier.width(cell).heightIn(min = 48.dp).testTag("book:" + key + ":" + focus)
                                .clip(shelfShape).clickable(role = Role.Button, onClickLabel = "打开" + book) { model.openBook(key, focus) }
                                .semantics { contentDescription = book + "待复习" }.padding(end = 5.dp),
                                contentAlignment = Alignment.CenterEnd) {
                                Text(if (model.waitingForLibrary) "—" else n.toString(),
                                    fontWeight = if (n > 0) FontWeight.Bold else FontWeight.Normal,
                                    color = if (n == 0) colors.onSurfaceVariant else colors.primary)
                            }
                        }
                    }
                }
            }
        }
        val showRecall = model.dueCards.isNotEmpty()
        LazyColumn(Modifier.fillMaxSize().testTag("home-list"), contentPadding = PaddingValues(
            start = if (wide) gap else 19.dp, end = if (wide) gap else 19.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(if (wide) 20.dp else 13.dp)) {
            if (!rail) item { DashboardTitle(model, false) }
            item { TodayPanel(model, wide) }
            if (model.syncFailed) item {
                TextButton(model::settings, Modifier.fillMaxWidth().testTag("sync-error"),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Text("同步失败，当前显示本机记录", Modifier.weight(1f))
                    Text("查看详情")
                    ShelfIcon(ShelfGlyph.NEXT, Modifier.size(16.dp))
                }
            }
            if (wide) item {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap - 8.dp)) {
                    Box(Modifier.weight(1f)) { table() }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.width(overviewWidth), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        if (showRecall) {
                            RecallPanel(model, true)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        WeeklyReview(model)
                    }
                }
            } else {
                if (showRecall) item { RecallPanel(model, false) }
                item { table() }
                item { WeeklyReview(model) }
            }
            if (model.cards.any { it.conflict }) item { OutlinedButton(onClick = model::issues) { Text("核对双端记录 · " + model.cards.count { it.conflict } + " 题") } }
            val drafts = model.drafts.filterNot { it.concept }
            if (drafts.isNotEmpty()) item { Heading("本机草稿", "未入本，不排期，不上传。") }
            items(drafts, key = { it.draftId }) { draft ->
                val body = remember(draft.bodyJson) { Codec.json.fromJson(draft.bodyJson, Body::class.java) }
                TextButton(onClick = { model.draft(draft) }) { Text("继续录入  ·  " + body.knowledgePoint.ifBlank { body.title }.ifBlank { "图片草稿" }.take(40)) }
            }
            if (!model.syncFailed && (!rail || model.syncText.isNotBlank())) item {
                Text(if (model.session == null) "本机试用 · 登录后可选择迁入自己的云端题库。" else model.syncText.ifBlank { "上次同步 " + (model.lastSync.takeIf { it > 0 }?.let(StudyDays::date) ?: "尚未完成") },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TodayPanel(model: StudyModel, wide: Boolean) {
    val colors = MaterialTheme.colorScheme
    val due = model.dueCards
    val unknown = model.waitingForLibrary
    val next = remember(model.cards, model.today) { model.cards.mapNotNull { it.plan.due }.filter { it.isAfter(model.today) }.minOrNull() }
    Surface(onClick = model::openToday, modifier = Modifier.fillMaxWidth().testTag("open-today"),
        shape = RoundedCornerShape(if (wide) 15.dp else 13.dp), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Box(Modifier.heightIn(min = if (wide) 222.dp else 184.dp)) {
            Landscape(colors.night, !wide, Modifier.matchParentSize(), floatBoat = true)
            Column(Modifier.align(Alignment.CenterStart).padding(horizontal = if (wide) 38.dp else 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (wide) 20.dp else 14.dp)) {
                if (!unknown && due.isEmpty()) {
                    Text("今日复习已完成", fontSize = if (wide) 30.sp else 22.sp, fontWeight = FontWeight.SemiBold)
                    if (next != null) Text("下次复习　${next.monthValue}月${next.dayOfMonth}日", color = colors.onPrimaryContainer,
                        style = MaterialTheme.typography.bodyMedium)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(if (wide) 13.dp else 8.dp)) {
                        Text(if (unknown) "—" else due.size.toString(), Modifier.alignByBaseline(),
                            fontSize = if (wide) 66.sp else 46.sp, lineHeight = if (wide) 68.sp else 48.sp, fontWeight = FontWeight.SemiBold)
                        Text("道题待复习", Modifier.alignByBaseline(), fontSize = if (wide) 21.sp else 16.sp, fontWeight = FontWeight.Medium)
                    }
                    if (unknown) Text(if (model.syncFailed) "尚未取得云端题库" else "正在等候题库数据", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button({ if (due.isEmpty()) model.openConcepts() else model.startToday() }, enabled = !unknown && !model.busy,
                        shape = actionShape, contentPadding = PaddingValues(horizontal = if (wide) 21.dp else 13.dp),
                        modifier = Modifier.padding(top = 4.dp).heightIn(min = 44.dp).testTag(if (due.isEmpty()) "open-concepts" else "start-today")) {
                        Text(if (due.isEmpty()) "复习知识点" else "开始复习")
                        Spacer(Modifier.width(10.dp))
                        ShelfIcon(ShelfGlyph.ARROW, Modifier.size(16.dp))
                    }
                    if (due.isNotEmpty()) TextButton(model::openToday, Modifier.padding(top = 4.dp).heightIn(min = 44.dp),
                        shape = actionShape, colors = ButtonDefaults.textButtonColors(contentColor = colors.onPrimaryContainer)) {
                        Text("查看清单")
                    }
                }
            }
        }
    }
}

@Composable
private fun RecallPanel(model: StudyModel, wide: Boolean) {
    val colors = MaterialTheme.colorScheme
    val modifier = Modifier.fillMaxWidth().testTag("open-concepts")
        .clickable(role = Role.Button, onClick = model::openConcepts)
    if (wide) {
        Column(modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("知识点复习", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            val canDraw = !model.busy && model.concepts.any { !it.conflict && (model.conceptSubject == null || it.subject == model.conceptSubject) }
            TextButton(model::drawConcept, enabled = canDraw, contentPadding = PaddingValues(0.dp)) {
                Text("抽一条")
                Spacer(Modifier.width(8.dp))
                ShelfIcon(ShelfGlyph.ARROW, Modifier.size(16.dp))
            }
        }
    } else {
        Row(modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            ShelfIcon(ShelfGlyph.LAYERS, Modifier.size(21.dp), colors.primary)
            Text("知识点复习", Modifier.weight(1f).padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
            ShelfIcon(ShelfGlyph.NEXT, Modifier.size(16.dp), colors.onSurfaceVariant)
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

internal fun reviewWeek(cards: List<Card>, today: LocalDate): List<Int> {
    val counts = IntArray(7)
    cards.forEach { card -> card.history.forEach { step ->
        val index = StudyDays.date(step.votes.first().at).toEpochDay() - today.toEpochDay() + 7
        if (index in 0L..6L) counts[index.toInt()]++
    } }
    return counts.toList()
}

@Composable
private fun WeeklyReview(model: StudyModel) {
    val counts = remember(model.cards, model.today) { reviewWeek(model.cards, model.today) }
    val peak = counts.max().coerceAtLeast(1)
    val colors = MaterialTheme.colorScheme
    var picked by remember(model.today) { mutableStateOf<Int?>(null) }
    var hovered by remember { mutableStateOf<Int?>(null) }
    val active = hovered ?: picked ?: counts.lastIndex
    val display = hovered ?: picked
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("过去 7 天", fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text((display?.let { counts[it] } ?: counts.sum()).toString(), Modifier.alignByBaseline(),
                fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
            Text("题", Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            counts.forEachIndexed { index, count ->
                val day = model.today.minusDays(7L - index)
                val input = remember { MutableInteractionSource() }
                val over by input.collectIsHoveredAsState()
                LaunchedEffect(over) {
                    if (over) hovered = index else if (hovered == index) hovered = null
                }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).hoverable(input)
                    .clickable(role = Role.Button) { picked = if (picked == index) null else index }
                    .semantics { contentDescription = "${day.monthValue}月${day.dayOfMonth}日复习 $count 题" },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.height(134.dp), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                        Box(Modifier.width(16.dp).height((105f * count / peak).coerceAtLeast(2f).dp)
                            .background(if (index == active) colors.primary else lerp(colors.surface, colors.primary, .28f),
                                RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)))
                    }
                    Box(Modifier.height(25.dp), contentAlignment = Alignment.Center) {
                        Text("${day.dayOfMonth}日", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
        fun date(days: Long) = model.today.minusDays(days).let { "${it.monthValue}月${it.dayOfMonth}日" }
        Text(display?.let { date(7L - it) } ?: (date(7) + " 至 " + date(1)),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}
