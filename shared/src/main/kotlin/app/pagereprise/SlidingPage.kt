package app.pagereprise

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/** Both faces and their tab indicator use the same fraction, read during drawing. */
@Composable
internal fun SlidingPage(turn: PageTurn, modifier: Modifier, next: @Composable (Int) -> Unit, current: @Composable () -> Unit) {
    Box(modifier.clipToBounds(), propagateMinConstraints = true) {
        Box(Modifier.fillMaxWidth().graphicsLayer {
            translationX = -turn.direction * turn.fraction * size.width
        }, propagateMinConstraints = true) { current() }
        turn.target?.let { index ->
            Box(Modifier.matchParentSize().graphicsLayer {
                translationX = turn.direction * (1f - turn.fraction) * size.width
            }.clearAndSetSemantics { }.pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
            }) { next(index) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SlidingTabs(labels: List<String>, selected: Int, turn: PageTurn, destination: Int?, modifier: Modifier,
                         tag: (Int) -> String, onSelect: (Int) -> Unit, underline: Boolean = false) {
    val bounds = remember { mutableStateMapOf<Int, Rect>() }
    val colors = MaterialTheme.colorScheme
    val nominalHeight = with(LocalDensity.current) { 32.dp.toPx() }
    val active = if (turn.showTarget) destination ?: selected else selected
    FlowRow(modifier.drawBehind {
        val start = bounds[selected] ?: return@drawBehind
        val end = destination?.let(bounds::get) ?: start
        val fraction = if (destination == null) 0f else turn.fraction
        val pill = lerp(start, end, fraction)
        if (underline) {
            val y = pill.bottom + 2.dp.toPx()
            drawLine(colors.primary, Offset(pill.left + 6.dp.toPx(), y), Offset(pill.right - 6.dp.toPx(), y), 2.dp.toPx())
        } else {
            drawRoundRect(colors.surfaceVariant, Offset(0f, start.top), Size(size.width, start.height), CornerRadius(8.dp.toPx()))
            drawRoundRect(colors.secondaryContainer, pill.topLeft, pill.size, CornerRadius(7.dp.toPx()))
        }
    }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { index, label ->
            FilterChip(selected = index == active, onClick = { onSelect(index) }, label = { Text(label) },
                colors = FilterChipDefaults.filterChipColors(containerColor = Color.Transparent, selectedContainerColor = Color.Transparent),
                border = null, modifier = Modifier.testTag(tag(index)).onPlaced { item ->
                    val pos = item.positionInParent()
                    val inset = ((item.size.height - nominalHeight) / 2f).coerceIn(0f, nominalHeight / 4f)
                    bounds[index] = Rect(pos.x, pos.y + inset, pos.x + item.size.width, pos.y + item.size.height - inset)
                })
        }
    }
}
