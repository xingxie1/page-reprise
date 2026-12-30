package app.pagereprise

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pagereprise.core.Card
import app.pagereprise.core.Subjects
import app.pagereprise.core.knowledgePoint
import app.pagereprise.core.reading
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal fun Card.timingLabel(today: LocalDate): String {
    val due = plan.due
    return when {
        conflict -> "待核对"
        due == null -> "已掌握"
        due < today -> "逾期 ${ChronoUnit.DAYS.between(due, today)} 天"
        due == today -> "今天到期"
        else -> "${due.monthValue}月${due.dayOfMonth}日复习"
    }
}

internal fun Card.matchesQuestion(query: String): Boolean =
    query.isBlank() || listOf(label, numberLabel, body.title, body.source, Subjects.name(subject))
        .any { it.contains(query, ignoreCase = true) } || body.tags.any { it.contains(query, ignoreCase = true) } ||
        body.pictures.any { body.reading(false, it)?.contains(query, ignoreCase = true) == true }

@Composable
internal fun TodayColumns(today: LocalDate, modifier: Modifier, card: Card? = null) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall
    val subject = card?.subject
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (card == null) Text("题号与题目", Modifier.weight(1f), style = style, color = colors.onSurfaceVariant)
        else QuestionTitle(card, Modifier.weight(1f))
        Row(Modifier.width(176.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (subject != null) SubjectMark(subject)
            Text(subject?.let(Subjects::name) ?: "科目", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Box(Modifier.width(86.dp)) { BookLabel(card?.bookName ?: "题本", style, 86.dp, colors.onSurfaceVariant) }
        if (card == null) Text("复习时间", Modifier.width(112.dp), textAlign = TextAlign.End, style = style, color = colors.onSurfaceVariant)
        else DueTime(card, today, Modifier.width(112.dp))
    }
}

private val Card.bookName get() = if (plan.focus) "重点本" else "普通本"

@Composable
private fun DueTime(card: Card, today: LocalDate, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Text(card.timingLabel(today), modifier, textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall,
        color = if (card.plan.due != today) colors.error else colors.onSurfaceVariant)
}

@Composable
internal fun TodayRow(card: Card, today: LocalDate, wide: Boolean, enabled: Boolean, open: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().testTag("today-" + card.id)
        .clickable(enabled = enabled, role = Role.Button, onClick = open)
    if (wide) TodayColumns(today, modifier.heightIn(min = 60.dp).padding(vertical = 8.dp), card)
    else Row(modifier.heightIn(min = 72.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        QuestionTitle(card, Modifier.weight(1f), Subjects.name(card.subject) + " · " + card.bookName)
        DueTime(card, today, Modifier.widthIn(max = 102.dp))
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun QuestionTitle(card: Card, modifier: Modifier, caption: String = "", active: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val ink = if (active) colors.primary else colors.onSurface
    val topic = card.body.knowledgePoint.ifBlank { card.body.title }
    Row(modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (topic.isNotBlank()) Text(card.numberLabel.drop(1), Modifier.padding(top = 2.dp).clearAndSetSemantics { },
            style = MaterialTheme.typography.labelMedium, color = if (active) ink else colors.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(topic.ifBlank { card.numberLabel }, Modifier.clearAndSetSemantics { text = AnnotatedString(card.label) },
                color = ink, style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (caption.isNotBlank()) Text(caption, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun QuestionRow(card: Card, today: LocalDate, modifier: Modifier = Modifier, active: Boolean = false,
                         mixed: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val caption = buildList {
        if (mixed) add(Subjects.name(card.subject))
        if (!card.due(today) || card.plan.due == today) add(card.timingLabel(today))
        if (mixed && card.plan.focus) add(card.bookName)
    }.joinToString(" · ")
    QuestionTitle(card, modifier.fillMaxWidth().semantics { if (active || !mixed) selected = active }
        .background(if (active) colors.secondaryContainer else Color.Transparent)
        .drawBehind { if (active) drawRect(colors.primary, size = Size(3.dp.toPx(), size.height)) }
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = 66.dp).wrapContentHeight().padding(horizontal = 16.dp, vertical = 10.dp), caption, active)
}

@Composable
internal fun EmptyShelf(icon: ShelfGlyph, title: String, detail: String = "", action: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        ShelfIcon(icon, Modifier.size(34.dp), colors.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        action()
    }
}
