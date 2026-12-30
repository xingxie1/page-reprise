package app.pagereprise

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import app.pagereprise.core.Subjects

internal val shelfShape = RoundedCornerShape(8.dp)
internal val actionShape = RoundedCornerShape(7.dp)

internal enum class ShelfGlyph(val path: String) {
    HOME("M3 10l9 -7 9 7v10H4V10 M9 20v-6h6v6"),
    BOOK("M3 4.5c3.2 -.8 6.1 -.2 9 1.7 3 -1.9 5.8 -2.5 9 -1.7v14c-3.1 -.8 -6.2 -.2 -9 1.7 -2.9 -1.9 -5.8 -2.5 -9 -1.7z M12 6.2v14"),
    CARDS("M8 6h11q2 0 2 2v11q0 2 -2 2H9q-2 0 -2 -2V8q0 -2 1 -2z M4 17q-2 0 -2 -2V5q0 -2 2 -2h11 M11 11h6 M11 15h4"),
    LAYERS("M12 3 22 8l-10 5L2 8z M2 12l10 5 10-5 M2 16l10 5 10-5"),
    LIBRARY("M4 4v16h3V4H4z M10 4v16h3V4z M16 5l3-1 4 14-3 1z"),
    MARKED("M5 4h14v17H6q-2 0 -2-2V6q0-2 1-2z M9 4v8l2-2 2 2V4 M4 18h14"),
    SETTINGS("M3 6h6m5 0h7 M3 12h12m5 0h1 M3 18h3m5 0h10 M9 6a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0 -5 0 M15 12a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0 -5 0 M6 18a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0 -5 0"),
    CHECK("M4.5 12.5l4.5 4.5 10.5 -11"), DOWN("M6 9l6 6 6 -6"), UP("M6 15l6 -6 6 6"),
    BACK("M19 12H5m6-6-6 6 6 6"), PREV("m14 6-6 6 6 6"), NEXT("m9 6 6 6-6 6"), MORE("M4 12h1 M11.5 12h1 M19 12h1"),
    CLOSE("m6 6 12 12M18 6 6 18"), MINUS("M5 12h14"),
    LIST("M8 6h13M8 12h13M8 18h13M3 6h.5M3 12h.5M3 18h.5"),
    HISTORY("M3 12a9 9 0 1 1 1.5 5 M3 5v7h7 M12 7v5l3 2"),
    DONE("M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18z m-4 9 3 3 5-6"),
    SYNC("M20 4v5h-5 M4 20v-5h5 M5 9a8 8 0 0 1 14-2l1 2 M19 15a8 8 0 0 1-14 2l-1-2"),
    CLOUD("M6 17a4 4 0 0 1 0-8 6 6 0 0 1 11.5-1 4.5 4.5 0 0 1 4 4.5m-12 3 3 3 7-7"),
    MOON("M20 15a8.5 8.5 0 0 1-11-11 9 9 0 1 0 11 11z"),
    SUN("M12 1v3m0 16v3M1 12h3m16 0h3M4 4l2 2m12 12 2 2m0-16-2 2M6 18l-2 2M12 7a5 5 0 1 0 0 10 5 5 0 1 0 0-10z"),
    SHUFFLE("M3 6h3c4 0 7 12 11 12h4m-4-4 4 4-4 4M3 18h3c1.5 0 2.7-1.7 4-4m4-5c1-1.7 2-3 3-3h4m-4-4 4 4-4 4"),
    TRASH("M3 6h18M9 6V3h6v3M5 6l1 14h12l1-14M10 10v6m4-6v6"),
    EDIT("M13 4H4v16h16v-9m-3-7 3 3M10 16l1-4 8-8 3 3-8 8z"),
    FILE("M5 3h9l5 5v13H5z M14 3v5h5m-10 5h6m-6 4h6"),
    MOVE("M3 8h17m-4-4 4 4-4 4M21 16H4m4-4-4 4 4 4"),
    BULB("M9 18h6m-5 3h4m1-6c.5-1.7 3-3 3-6a6 6 0 0 0-12 0c0 3 2.5 4.3 3 6z"),
    SCAN("M8 3H3v5m13-5h5v5m0 8v5h-5m-8 0H3v-5m4-8h10M7 12h10m-10 4h7"),
    SIGMA("M18 4H6l7 8-7 8h12"),
    LANGUAGE("M3 5h12M9 2v3m4 0c0 6-5 10-9 11m1-8c1 3 3 5 6 7m2 6 4-10 4 10m-6-3h4"),
    TREE("M9 2h6v6H9zM3 16h6v6H3zM15 16h6v6h-6zM12 8v4m-6 4v-4h12v4"),
    CPU("M5 5h14v14H5z M9 9h6v6H9z M9 2v3m6-3v3M9 19v3m6-3v3M2 9h3m-3 6h3m14-6h3m-3 6h3"),
    PANELS("M3 4h18v16H3z M3 9h18M9 9v11"),
    GLOBE("M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18zM3 12h18 M12 3c-5 5-5 13 0 18 5-5 5-13 0-18z"),
    FLAG("M5 21V4q4-3 8 0t6 0v10q-2 3-6 0t-8 0"),
    OPEN_RAIL("M5 3h14q2 0 2 2v14q0 2 -2 2H5q-2 0 -2 -2V5q0 -2 2 -2z M9 3v18 M13 9l3 3 -3 3"),
    CLOSE_RAIL("M5 3h14q2 0 2 2v14q0 2 -2 2H5q-2 0 -2 -2V5q0 -2 2 -2z M9 3v18 M16 9l-3 3 3 3"),
    EXPAND("M3 9V3h6 M15 3h6v6 M3 15v6h6 M15 21h6v-6"),
    SHRINK("M3 9h6V3 M15 3v6h6 M3 15h6v6 M15 21v-6h6"),
    SEARCH("M17 10a7 7 0 1 1 -14 0 7 7 0 1 1 14 0 M15 15l6 6"),
    IMAGE_ADD("M13 3H5a2 2 0 0 0 -2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2 -2v-8 M3 18l6 -6 4 4 3 -3 5 5 M16 5h6 M19 2v6 M10 8a1.5 1.5 0 1 1 -3 0 1.5 1.5 0 1 1 3 0"),
    ADD("M12 5v14 M5 12h14"), ARROW("M4 12h15m-6 -6l6 6 -6 6")
}

private data class SubjectAppearance(val glyph: ShelfGlyph, val tone: Color)

private val subjectAppearances = mapOf(
    "math" to SubjectAppearance(ShelfGlyph.SIGMA, Color(0xFF308973)),
    "english" to SubjectAppearance(ShelfGlyph.LANGUAGE, Color(0xFFAD631E)),
    "cs-ds" to SubjectAppearance(ShelfGlyph.TREE, Color(0xFF546CB7)),
    "cs-co" to SubjectAppearance(ShelfGlyph.CPU, Color(0xFF825CA5)),
    "cs-os" to SubjectAppearance(ShelfGlyph.PANELS, Color(0xFF3D7D9B)),
    "cs-net" to SubjectAppearance(ShelfGlyph.GLOBE, Color(0xFF5D7F43)),
    "politics" to SubjectAppearance(ShelfGlyph.FLAG, Color(0xFFB95343)),
    "cs" to SubjectAppearance(ShelfGlyph.MARKED, Color(0xFF45665F))
)

@Composable
internal fun SubjectMark(key: String, small: Boolean = false) {
    val appearance = subjectAppearances[key] ?: subjectAppearances.getValue("cs")
    val colors = MaterialTheme.colorScheme
    val tone = appearance.tone
    val icon = if (colors.night) androidx.compose.ui.graphics.lerp(tone, Color.White, .47f) else tone
    if (small) ShelfIcon(appearance.glyph, Modifier.size(17.dp), icon)
    else Box(Modifier.size(31.dp).background(tone.copy(alpha = if (colors.night) .2f else .115f), RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center) {
        ShelfIcon(appearance.glyph, Modifier.size(17.dp), icon)
    }
}

@Composable
internal fun ShelfMenu(expanded: Boolean, dismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    DropdownMenu(expanded, dismiss, modifier, shape = shelfShape, containerColor = colors.surface, tonalElevation = 0.dp,
        shadowElevation = 6.dp, border = BorderStroke(1.dp, colors.outlineVariant), content = content)
}

@Composable
internal fun BookLabel(label: String, style: TextStyle, width: Dp, color: Color = style.color) {
    val measurer = rememberTextMeasurer()
    val available = with(LocalDensity.current) { width.roundToPx() }
    val fitted = remember(measurer, label, style, available) {
        // Android's font scaling is nonlinear. Measure each candidate using the active typeface.
        val bounds = Constraints(maxWidth = (available - 1).coerceAtLeast(1))
        var candidate = style
        while (candidate.fontSize.value > 5f && measurer.measure(label, candidate,
                softWrap = false, maxLines = 1, constraints = bounds).didOverflowWidth) {
            candidate = candidate.copy(fontSize = (candidate.fontSize.value - .5f).sp, letterSpacing = 0.sp)
        }
        candidate
    }
    Text(label, style = fitted, color = color, maxLines = 1, softWrap = false)
}

@Composable
internal fun BookActionLabel(label: String) {
    BoxWithConstraints { BookLabel(label, LocalTextStyle.current, maxWidth) }
}

@Composable
internal fun SearchField(value: String, change: (String) -> Unit, description: String, tag: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyMedium
    var focused by remember { mutableStateOf(false) }
    BasicTextField(value, change, modifier.fillMaxWidth().testTag(tag).onFocusChanged { focused = it.isFocused }
        .semantics { contentDescription = description }, singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        textStyle = style.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
        decorationBox = { input ->
            Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(actionShape).background(colors.surface)
                .border(if (focused) 2.dp else 1.dp, if (focused) colors.primary else colors.outlineVariant, actionShape)
                .padding(start = 12.dp, end = if (value.isEmpty()) 12.dp else 1.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                ShelfIcon(ShelfGlyph.SEARCH, Modifier.size(17.dp), colors.onSurfaceVariant)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    input()
                }
                if (value.isNotEmpty()) IconButton({ change("") }, Modifier.size(44.dp).semantics { contentDescription = "清空搜索" }) {
                    ShelfIcon(ShelfGlyph.CLOSE, Modifier.size(16.dp), colors.onSurfaceVariant)
                }
            }
        })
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
                          allSubjects: Boolean = false, modifier: Modifier = Modifier, small: Boolean = false, wrap: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val label = current?.takeIf { it.isNotEmpty() }?.let(Subjects::name) ?: if (allSubjects) "全部科目" else "选择科目"
    Box(modifier) {
        Surface(onClick = { expanded = true }, modifier = Modifier.testTag(tag).heightIn(min = 48.dp)
            .semantics { stateDescription = if (expanded) "已展开" else "已收起" }, shape = shelfShape,
            color = Color.Transparent, contentColor = if (expanded) colors.primary else colors.onSurface) {
            Row(Modifier.padding(horizontal = if (small) 3.dp else 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (small) 2.dp else 8.dp)) {
                Text(label, Modifier.weight(1f, fill = false), maxLines = if (wrap) 2 else 1, overflow = TextOverflow.Ellipsis,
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
    ShelfMenu(expanded, dismiss, Modifier.widthIn(min = 212.dp).heightIn(max = 435.dp).testTag(tag + "-menu")) {
        Text(if (allSubjects) "复习范围" else "选择科目", Modifier.padding(start = 16.dp, top = 3.dp, bottom = 6.dp),
            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        val ordered = keys.sortedBy { it == "politics" }
        val choices = if (allSubjects) listOf("") + ordered else ordered
        choices.forEach { key ->
            val active = key == current.orEmpty()
            val title = if (key.isEmpty()) "全部科目" else Subjects.name(key)
            val shape = RoundedCornerShape(8.dp)
            DropdownMenuItem(text = { Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal) },
                onClick = { dismiss(); onSelect(key) },
                modifier = Modifier.padding(horizontal = 6.dp).clip(shape)
                    .background(if (active) colors.secondaryContainer else Color.Transparent)
                    .testTag(tag + ":" + key.ifEmpty { "all" }).semantics { selected = active },
                leadingIcon = { if (key.isEmpty()) ShelfIcon(ShelfGlyph.LAYERS, Modifier.size(17.dp), colors.primary)
                    else SubjectMark(key, small = true) },
                trailingIcon = { if (active) ShelfIcon(ShelfGlyph.CHECK, Modifier.size(18.dp), colors.primary) },
                contentPadding = PaddingValues(horizontal = 12.dp))
        }
    }
}

@Composable
internal fun ShelfSwitch(label: String, checked: Boolean, tag: String, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(shelfShape).testTag(tag)
        .toggleable(checked, role = Role.Switch, onValueChange = change).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f))
        SwitchTrack(checked)
    }
}

@Composable
internal fun SwitchTrack(checked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val track by androidx.compose.animation.animateColorAsState(if (checked) colors.primary else colors.outline)
    val offset by androidx.compose.animation.core.animateDpAsState(if (checked) 17.dp else 0.dp)
    val shape = RoundedCornerShape(50)
    Box(Modifier.size(40.dp, 23.dp).background(track, shape).padding(3.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.offset(x = offset).size(17.dp).background(if (checked) colors.onPrimary else colors.surface, shape))
    }
}
