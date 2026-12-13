package app.pagereprise

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
        else -> "${due.monthValue} 月 ${due.dayOfMonth} 日复习"
    }
}

internal fun Card.matchesQuestion(query: String): Boolean =
    query.isBlank() || listOf(label, numberLabel, body.title, body.source, Subjects.name(subject))
        .any { it.contains(query, ignoreCase = true) } || body.tags.any { it.contains(query, ignoreCase = true) } ||
        body.pictures.any { body.reading(false, it)?.contains(query, ignoreCase = true) == true }

@Composable
internal fun QuestionRow(card: Card, today: LocalDate, modifier: Modifier = Modifier, active: Boolean = false,
                         mixed: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = if (active) colors.primary else colors.onSurface
    val topic = card.body.knowledgePoint.ifBlank { card.body.title }
    val status = card.timingLabel(today)
    val caption = if (mixed) listOf(Subjects.name(card.subject), status, if (card.plan.focus) "重点本" else "普通本").joinToString(" · ")
        else if (card.conflict || card.plan.due == null) status else "$status · 连对 ${card.plan.streak} 次"
    Row(modifier.fillMaxWidth().semantics { if (active || !mixed) selected = active }.clip(actionShape)
        .background(if (active) colors.secondaryContainer else Color.Transparent)
        .drawBehind { if (active) drawRect(colors.primary, size = Size(3.dp.toPx(), size.height)) }
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = if (mixed) 64.dp else 68.dp)
        .padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (mixed) SubjectMark(card.subject, spine = true)
        else if (topic.isNotBlank()) Text(card.numberLabel.drop(1), Modifier.align(Alignment.Top).padding(top = 2.dp)
            .clearAndSetSemantics { }, style = MaterialTheme.typography.labelMedium, color = if (active) ink else colors.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(topic.ifBlank { card.numberLabel }, Modifier.clearAndSetSemantics { text = AnnotatedString(card.label) },
                color = ink, style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        when {
            card.plan.due == null && !card.conflict -> ShelfIcon(ShelfGlyph.DONE, Modifier.size(15.dp), colors.onSurfaceVariant)
            card.due(today) && card.plan.due != today -> Box(Modifier.size(6.dp).background(colors.error, CircleShape))
        }
    }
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
