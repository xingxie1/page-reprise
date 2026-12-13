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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
        if (wide) VerticalDivider(Modifier.height(20.dp), color = colors.outlineVariant)
        val format = remember { DateTimeFormatter.ofPattern("M 月 d 日　EEEE", Locale.CHINA) }
        Text(model.today.format(format), fontSize = 13.sp, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun Home(model: StudyModel, rail: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 738.dp
        val gap = if (maxWidth >= 900.dp) 34.dp else 22.dp
        val overviewWidth = (maxWidth * .31f).coerceIn(250.dp, 380.dp)
        val counts = remember(model.cards) { model.cards.groupingBy { it.subject }.eachCount() }
        val due = remember(model.dueCards) { model.dueCards.groupingBy { it.subject to it.plan.focus }.eachCount() }
        val keys = model.subjects.sortedBy { it == "politics" }
        val table: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("我的题本", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("今日待复习", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val cell = if (wide) 82.dp else 58.dp
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    val style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("科目 · 总题数", Modifier.weight(1f), style = style)
                    for (label in listOf("普通本", "重点本")) Box(Modifier.width(cell), contentAlignment = Alignment.Center) {
                        Text(label, style = style)
                    }
                    Spacer(Modifier.width(16.dp))
                }
                keys.forEach { key ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().heightIn(min = 53.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).heightIn(min = 48.dp).testTag("subject:" + key)
                            .clip(shelfShape).clickable(role = Role.Button, onClickLabel = "打开" + Subjects.name(key) + "普通本") { model.openBook(key, false) }
                            .padding(horizontal = 3.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide) 11.dp else 7.dp)) {
                            SubjectMark(key, spine = true)
                            Text(Subjects.name(key), Modifier.weight(1f, fill = false), fontSize = if (wide) 15.sp else 14.sp,
                                fontWeight = FontWeight.Medium, lineHeight = 19.sp)
                            Text(if (model.waitingForLibrary) "—" else (counts[key] ?: 0).toString() + " 题",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        for (focus in listOf(false, true)) {
                            val n = due[key to focus] ?: 0
                            val colors = MaterialTheme.colorScheme
                            Box(Modifier.width(cell).heightIn(min = 48.dp).testTag("book:" + key + ":" + focus)
                                .clip(shelfShape).clickable(role = Role.Button,
                                    onClickLabel = "打开" + Subjects.name(key) + if (focus) "重点本" else "普通本") { model.openBook(key, focus) },
                                contentAlignment = Alignment.Center) {
                                Text(if (model.waitingForLibrary) "—" else n.toString(),
                                    fontWeight = if (n > 0) FontWeight.Bold else FontWeight.Normal,
                                    color = if (n == 0) colors.onSurfaceVariant else if (focus) colors.tertiary else colors.primary)
                            }
                        }
                        ShelfIcon(ShelfGlyph.NEXT, Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize().testTag("home-list"), contentPadding = PaddingValues(
            start = if (wide) gap else 19.dp, end = if (wide) gap else 19.dp, top = if (wide) 8.dp else 0.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(if (wide) 25.dp else 13.dp)) {
            if (!rail) item { DashboardTitle(model, false) }
            item { TodayPanel(model, wide) }
            if (wide) item {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Box(Modifier.weight(1f)) { table() }
                    Column(Modifier.width(overviewWidth), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        RecallPanel(model, true)
                        WeeklyReview(model)
                    }
                }
            } else {
                item { RecallPanel(model, false) }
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
            if (!rail || model.syncText.isNotBlank()) item {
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
    val late = due.count { it.plan.due!!.isBefore(model.today) }
    val unknown = model.waitingForLibrary
    val next = remember(model.cards, model.today) { model.cards.mapNotNull { it.plan.due }.filter { it.isAfter(model.today) }.minOrNull() }
    Surface(onClick = model::openToday, modifier = Modifier.fillMaxWidth().testTag("open-today"),
        shape = RoundedCornerShape(if (wide) 20.dp else 17.dp), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Box(Modifier.heightIn(min = if (wide) 222.dp else 184.dp)) {
            Landscape(colors.night, !wide, Modifier.matchParentSize(), floatBoat = true)
            Column(Modifier.align(Alignment.CenterStart).padding(horizontal = if (wide) 38.dp else 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (!unknown && due.isEmpty()) {
                    Text("今日复习已完成", fontSize = if (wide) 30.sp else 22.sp, fontWeight = FontWeight.SemiBold)
                    if (next != null) Text("下次复习 · ${next.monthValue} 月 ${next.dayOfMonth} 日", color = colors.onPrimaryContainer,
                        style = MaterialTheme.typography.bodyMedium)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(if (wide) 13.dp else 8.dp)) {
                        Text(if (unknown) "—" else due.size.toString(), Modifier.alignByBaseline(),
                            fontSize = if (wide) 66.sp else 46.sp, lineHeight = if (wide) 68.sp else 48.sp, fontWeight = FontWeight.SemiBold)
                        Text("道错题待复习", Modifier.alignByBaseline(), fontSize = if (wide) 21.sp else 16.sp, fontWeight = FontWeight.Medium)
                    }
                    if (unknown) Text("正在等候题库数据", style = MaterialTheme.typography.bodyMedium)
                    else Row(horizontalArrangement = Arrangement.spacedBy(if (wide) 18.dp else 12.dp)) {
                        DueCount("今日到期", due.size - late, colors.primary)
                        DueCount("已逾期", late, Color(0xFFDF9956))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button({ if (due.isEmpty()) model.openConcepts() else model.startToday() }, enabled = !unknown && !model.busy,
                        shape = actionShape, contentPadding = PaddingValues(horizontal = if (wide) 21.dp else 13.dp),
                        modifier = Modifier.padding(top = 4.dp).heightIn(min = 44.dp).testTag("start-today")) {
                        Text(if (due.isEmpty()) "复习知识点" else "开始复习")
                        Spacer(Modifier.width(10.dp))
                        ShelfIcon(ShelfGlyph.ARROW, Modifier.size(16.dp))
                    }
                    TextButton(model::openToday, Modifier.padding(top = 4.dp).heightIn(min = 44.dp), shape = actionShape,
                        colors = ButtonDefaults.textButtonColors(containerColor = if (wide) Color.Transparent else colors.background.copy(alpha = .86f),
                            contentColor = colors.onPrimaryContainer), contentPadding = PaddingValues(horizontal = 11.dp)) {
                        if (wide) {
                            ShelfIcon(ShelfGlyph.LIST, Modifier.size(17.dp))
                            Spacer(Modifier.width(7.dp))
                        }
                        Text("查看清单")
                    }
                }
            }
        }
    }
}

@Composable
private fun DueCount(label: String, count: Int, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(6.dp).background(tint, RoundedCornerShape(50)))
        Text("$label $count", fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun RecallPanel(model: StudyModel, wide: Boolean) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.tertiary
    Surface(onClick = model::openConcepts, modifier = Modifier.fillMaxWidth().testTag("open-concepts"),
        color = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer, shape = RoundedCornerShape(if (wide) 18.dp else 15.dp)) {
        Box(Modifier.heightIn(min = if (wide) 174.dp else 86.dp).padding(horizontal = if (wide) 22.dp else 17.dp, vertical = 12.dp)) {
            Image(recallArt(), null, Modifier.align(if (wide) Alignment.TopEnd else Alignment.CenterEnd)
                .offset(x = if (wide) 12.dp else (-28).dp).width(if (wide) 109.dp else 90.dp).height(if (wide) 90.dp else 63.dp))
            Column(Modifier.align(Alignment.CenterStart)) {
                Text("知识点复习", fontSize = if (wide) 19.sp else 17.sp, fontWeight = FontWeight.Bold)
                val notes = model.concepts
                val scope = model.conceptSubject
                val caption = if (scope != null) Subjects.name(scope) + " · " + notes.count { it.subject == scope } + " 条"
                    else "${notes.map { it.subject }.distinct().size} 科 · ${notes.size} 条知识点"
                Text(caption, Modifier.padding(top = 6.dp), color = ink, style = MaterialTheme.typography.bodySmall)
                if (wide) {
                    Spacer(Modifier.height(19.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val canDraw = !model.busy && notes.any { !it.conflict && (scope == null || it.subject == scope) }
                        OutlinedButton(model::drawConcept, enabled = canDraw, shape = actionShape,
                            border = BorderStroke(1.dp, ink.copy(alpha = .23f)),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = if (colors.night) ink.copy(alpha = .12f) else colors.background,
                                contentColor = ink), contentPadding = PaddingValues(horizontal = 13.dp)) {
                            Text("抽一条")
                            Spacer(Modifier.width(8.dp))
                            ShelfIcon(ShelfGlyph.ARROW, Modifier.size(15.dp))
                        }
                        TextButton(model::openConceptLibrary) { Text("知识点库", color = ink) }
                    }
                }
            }
            if (!wide) ShelfIcon(ShelfGlyph.NEXT, Modifier.align(Alignment.CenterEnd).size(18.dp), ink)
        }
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
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 19.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("过去 7 天", fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(display?.let { "${model.today.minusDays(7L - it).dayOfMonth} 日 · ${counts[it]} 题" } ?: "共复习 ${counts.sum()} 题",
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).drawBehind {
                val baseline = (size.height - 25.dp.toPx()).coerceAtLeast(0f)
                for (guide in 0..3) {
                    val guideY = baseline * guide / 3
                    drawLine(colors.outlineVariant, Offset(4.dp.toPx(), guideY), Offset(size.width - 4.dp.toPx(), guideY), 1.dp.toPx())
                }
            }, verticalAlignment = Alignment.Bottom) {
                counts.forEachIndexed { index, count ->
                    val day = model.today.minusDays(7L - index)
                    val input = remember { MutableInteractionSource() }
                    val over by input.collectIsHoveredAsState()
                    LaunchedEffect(over) {
                        if (over) hovered = index else if (hovered == index) hovered = null
                    }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).hoverable(input)
                        .clickable(role = Role.Button) { picked = if (picked == index) null else index }
                        .semantics { contentDescription = "${day.monthValue} 月 ${day.dayOfMonth} 日复习 $count 题" },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Column(Modifier.height(134.dp), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                            Box(Modifier.width(20.dp).height((105f * count / peak).coerceAtLeast(2f).dp)
                                .background(if (index == active) colors.primary else lerp(colors.surface, colors.primary, .28f),
                                    RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)))
                        }
                        Box(Modifier.height(25.dp), contentAlignment = Alignment.Center) {
                            Text("${day.dayOfMonth} 日", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
