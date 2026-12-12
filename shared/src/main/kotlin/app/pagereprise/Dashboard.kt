package app.pagereprise

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pagereprise.core.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun DashboardTitle(model: StudyModel, wide: Boolean) {
    Row(Modifier.then(if (wide) Modifier else Modifier.fillMaxWidth()), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (wide) Arrangement.spacedBy(16.dp) else Arrangement.SpaceBetween) {
        Text("今日复习", fontWeight = FontWeight.Bold, fontSize = if (wide) 27.sp else 20.sp)
        Text(model.today.format(DateTimeFormatter.ofPattern("M 月 d 日　EEEE", Locale.CHINA)),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun Home(model: StudyModel, rail: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 738.dp
        val gap = if (maxWidth >= 900.dp) 30.dp else 18.dp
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
                    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable(role = Role.Button,
                        onClickLabel = "打开" + Subjects.name(key) + "普通本") { model.openBook(key, false) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).heightIn(min = 48.dp).testTag("subject:" + key)
                            .clickable(role = Role.Button) { model.openBook(key, false) },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide) 10.dp else 6.dp)) {
                            SubjectMark(key)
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
                        ShelfIcon(ShelfGlyph.ARROW, Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize().testTag("home-list"), contentPadding = PaddingValues(horizontal = if (wide) gap else 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (wide) 20.dp else 12.dp)) {
            if (!rail) item { DashboardTitle(model, false) }
            item { TodayPanel(model, wide) }
            if (wide) item {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Box(Modifier.weight(1f)) { table() }
                    Column(Modifier.fillMaxWidth(.34f).widthIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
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
internal fun SubjectMark(key: String) {
    val (label, tint) = when (key) {
        "math" -> "Σ" to 0xFF226D5C
        "english" -> "Aa" to 0xFF9A5329
        "cs-ds" -> "DS" to 0xFF4C5EAB
        "cs-co" -> "CO" to 0xFF8A5384
        "cs-os" -> "OS" to 0xFF477B8B
        "cs-net" -> "CN" to 0xFF527347
        "politics" -> "政" to 0xFFA04B43
        else -> "408" to 0xFF45665F
    }
    val ink = if (MaterialTheme.colorScheme.night) androidx.compose.ui.graphics.lerp(Color(tint), Color.White, .56f) else Color(tint)
    Box(Modifier.size(30.dp).background(ink.copy(alpha = .12f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        Text(label, color = ink, fontWeight = FontWeight.Medium, fontSize = if (label.length == 1) 16.sp else 12.sp)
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
        shape = RoundedCornerShape(16.dp), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Box(Modifier.heightIn(min = if (wide) 193.dp else 166.dp)) {
            Image(shelfArt(colors.night), null, Modifier.matchParentSize().offset(x = when {
                wide -> 0.dp
                colors.night -> 122.dp
                else -> 47.dp
            }), contentScale = ContentScale.FillHeight, alignment = Alignment.CenterEnd)
            val bg = colors.primaryContainer
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                0f to bg, (if (wide) .22f else .47f) to bg, (if (wide) .43f else .74f) to bg.copy(alpha = 0f))))
            Column(Modifier.align(Alignment.CenterStart).padding(horizontal = if (wide) 31.dp else 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (unknown) "—" else due.size.toString(), fontSize = if (wide) 54.sp else 42.sp,
                        lineHeight = if (wide) 58.sp else 46.sp, fontWeight = FontWeight.SemiBold)
                    Text("道错题待复习", Modifier.padding(bottom = 5.dp), fontSize = if (wide) 19.sp else 16.sp, fontWeight = FontWeight.Medium)
                }
                Text(when {
                    unknown -> "正在等候题库数据"
                    due.isNotEmpty() -> "今天到期 " + (due.size - late) + " 题　|　逾期 " + late + " 题"
                    next != null -> "下次复习 " + next
                    else -> "今天没有待复习的错题"
                }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button({ if (due.isEmpty()) model.openConcepts() else model.startToday() }, enabled = !unknown && !model.busy,
                        shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 16.dp), modifier = Modifier.testTag("start-today")) {
                        Text(if (due.isEmpty()) "抽背知识点" else "开始复习")
                        Spacer(Modifier.width(6.dp)); ShelfIcon(ShelfGlyph.ARROW, Modifier.size(16.dp))
                    }
                    TextButton(model::openToday) { Text("查看清单", color = colors.onPrimaryContainer) }
                }
            }
        }
    }
}

@Composable
private fun RecallPanel(model: StudyModel, wide: Boolean) {
    val colors = MaterialTheme.colorScheme
    val ink = if (colors.night) colors.primary else colors.tertiary
    Surface(onClick = model::openConcepts, modifier = Modifier.fillMaxWidth().testTag("open-concepts"),
        color = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer, shape = RoundedCornerShape(16.dp)) {
        Box(Modifier.padding(if (wide) 19.dp else 14.dp)) {
            Image(recallArt(), null, Modifier.align(if (wide) Alignment.TopEnd else Alignment.CenterEnd)
                .padding(end = if (wide) 0.dp else 26.dp).fillMaxWidth(if (wide) .4f else .28f).height(if (wide) 80.dp else 52.dp))
            Column {
                Text("知识点抽背", fontSize = if (wide) 19.sp else 16.sp, fontWeight = FontWeight.Bold)
                Text((model.conceptSubject?.let(Subjects::name) ?: "全部科目") + " · " +
                    model.concepts.count { model.conceptSubject == null || it.subject == model.conceptSubject } + " 条",
                    Modifier.padding(top = 5.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                if (wide) {
                    Spacer(Modifier.height(32.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(model::drawConcept, enabled = !model.busy && model.concepts.any { !it.conflict && (model.conceptSubject == null || it.subject == model.conceptSubject) },
                            shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = colors.onPrimary),
                            contentPadding = PaddingValues(horizontal = 15.dp)) { Text("抽一条") }
                        TextButton(model::openConceptLibrary) { Text("知识点库", color = ink) }
                    }
                }
            }
            if (!wide) ShelfIcon(ShelfGlyph.ARROW, Modifier.align(Alignment.CenterEnd).size(20.dp), ink)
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
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("过去 7 天", fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("每日已复习题数", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.Bottom) {
                counts.forEachIndexed { i, n ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(n.toString(), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        Box(Modifier.width(19.dp).height((76f * n / peak).coerceAtLeast(2f).dp)
                            .background(colors.primary.copy(alpha = if (n == peak) .8f else .22f), RoundedCornerShape(4.dp)))
                        Text(model.today.minusDays(7L - i).dayOfMonth.toString() + "日",
                            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
