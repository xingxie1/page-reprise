package app.pagereprise

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import app.pagereprise.core.Subjects

internal val shelfShape = RoundedCornerShape(12.dp)

internal enum class ShelfGlyph(val path: String) {
    HOME("M3 10l9 -7 9 7v10H4V10 M9 20v-6h6v6"),
    BOOK("M3 4.5c3.2 -.8 6.1 -.2 9 1.7 3 -1.9 5.8 -2.5 9 -1.7v14c-3.1 -.8 -6.2 -.2 -9 1.7 -2.9 -1.9 -5.8 -2.5 -9 -1.7z M12 6.2v14"),
    CARDS("M8 6h11q2 0 2 2v11q0 2 -2 2H9q-2 0 -2 -2V8q0 -2 1 -2z M4 17q-2 0 -2 -2V5q0 -2 2 -2h11 M11 11h6 M11 15h4"),
    SETTINGS("M3 6h6m5 0h7 M3 12h12m5 0h1 M3 18h3m5 0h10 M9 6a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0 -5 0 M15 12a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0 -5 0 M6 18a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0 -5 0"),
    CHECK("M4.5 12.5l4.5 4.5 10.5 -11"), DOWN("M6 9l6 6 6 -6"), UP("M6 15l6 -6 6 6"),
    BACK("M14 5l-7 7 7 7"), MORE("M4 12h1 M11.5 12h1 M19 12h1"),
    OPEN_RAIL("M5 3h14q2 0 2 2v14q0 2 -2 2H5q-2 0 -2 -2V5q0 -2 2 -2z M9 3v18 M13 9l3 3 -3 3"),
    CLOSE_RAIL("M5 3h14q2 0 2 2v14q0 2 -2 2H5q-2 0 -2 -2V5q0 -2 2 -2z M9 3v18 M16 9l-3 3 3 3"),
    EXPAND("M3 9V3h6 M15 3h6v6 M3 15v6h6 M15 21h6v-6"),
    SHRINK("M3 9h6V3 M15 3v6h6 M3 15h6v6 M15 21v-6h6"),
    SEARCH("M17 10a7 7 0 1 1 -14 0 7 7 0 1 1 14 0 M15 15l6 6"),
    IMAGE_ADD("M13 3H5a2 2 0 0 0 -2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2 -2v-8 M3 18l6 -6 4 4 3 -3 5 5 M16 5h6 M19 2v6 M10 8a1.5 1.5 0 1 1 -3 0 1.5 1.5 0 1 1 3 0"),
    ADD("M12 5v14 M5 12h14"), ARROW("M4 12h15m-6 -6l6 6 -6 6")
}

@Composable
internal fun ShelfIcon(icon: ShelfGlyph, modifier: Modifier = Modifier.size(20.dp), color: Color = LocalContentColor.current) {
    val path = remember(icon) { PathParser().parsePathString(icon.path).toPath() }
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            drawPath(path, color, style = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun SubjectPicker(keys: List<String>, current: String?, tag: String, onSelect: (String) -> Unit,
                          allSubjects: Boolean = false, modifier: Modifier = Modifier, small: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val label = current?.takeIf { it.isNotEmpty() }?.let(Subjects::name) ?: if (allSubjects) "全部科目" else "选择科目"
    Box(modifier) {
        Surface(onClick = { expanded = true }, modifier = Modifier.testTag(tag).heightIn(min = 48.dp)
            .semantics { stateDescription = if (expanded) "已展开" else "已收起" }, shape = shelfShape,
            color = Color.Transparent, contentColor = if (expanded) colors.primary else colors.onSurface) {
            Row(Modifier.padding(horizontal = if (small) 3.dp else 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (small) 2.dp else 8.dp)) {
                Text(label, Modifier.weight(1f, fill = false), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                ShelfIcon(if (expanded) ShelfGlyph.UP else ShelfGlyph.DOWN, Modifier.size(16.dp))
            }
        }
        SubjectMenu(keys, current, tag, allSubjects, expanded, { expanded = false }, onSelect)
    }
}

@Composable
internal fun SubjectMenu(keys: List<String>, current: String?, tag: String, allSubjects: Boolean, expanded: Boolean,
                         dismiss: () -> Unit, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    DropdownMenu(expanded, dismiss, modifier = Modifier.widthIn(min = 178.dp).heightIn(max = 420.dp)
        .testTag(tag + "-menu"), shape = shelfShape, containerColor = colors.surface, tonalElevation = 0.dp,
        shadowElevation = 4.dp, border = BorderStroke(1.dp, colors.outlineVariant)) {
        val ordered = keys.sortedBy { it == "politics" }
        val choices = if (allSubjects) listOf("") + ordered else ordered
        choices.forEach { key ->
            val active = key == current.orEmpty()
            val title = if (key.isEmpty()) "全部科目" else Subjects.name(key)
            val shape = RoundedCornerShape(8.dp)
            DropdownMenuItem(text = { Text(title, style = MaterialTheme.typography.bodyMedium) },
                onClick = { dismiss(); onSelect(key) },
                modifier = Modifier.padding(horizontal = 6.dp).clip(shape)
                    .background(if (active) colors.secondaryContainer else Color.Transparent)
                    .testTag(tag + ":" + key.ifEmpty { "all" }).semantics { selected = active },
                trailingIcon = { if (active) ShelfIcon(ShelfGlyph.CHECK, Modifier.size(18.dp), colors.primary) },
                contentPadding = PaddingValues(horizontal = 12.dp))
        }
    }
}

@Composable
internal fun ShelfSwitch(label: String, detail: String, checked: Boolean, tag: String, change: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(shelfShape).background(if (checked) colors.surfaceVariant else colors.surface)
        .border(1.dp, colors.outlineVariant, shelfShape).testTag(tag)
        .toggleable(checked, role = Role.Switch, onValueChange = change).heightIn(min = 58.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, thumbContent = if (checked) {
            { ShelfIcon(ShelfGlyph.CHECK, Modifier.size(15.dp), colors.primary) }
        } else null, colors = SwitchDefaults.colors(checkedThumbColor = colors.onPrimary, checkedTrackColor = colors.primary,
            uncheckedThumbColor = colors.secondary, uncheckedTrackColor = colors.surfaceVariant, uncheckedBorderColor = colors.outline))
    }
}
