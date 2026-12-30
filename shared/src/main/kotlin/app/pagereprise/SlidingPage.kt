package app.pagereprise

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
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

@Composable
internal fun SlidingTabs(labels: List<String>, selected: Int, turn: PageTurn, destination: Int?, modifier: Modifier,
                         tag: (Int) -> String, onSelect: (Int) -> Unit) {
    val bounds = remember { mutableStateMapOf<Int, Rect>() }
    val colors = MaterialTheme.colorScheme
    val active = if (turn.showTarget) destination ?: selected else selected
    Row(modifier.drawBehind {
        val start = bounds[selected] ?: return@drawBehind
        val end = destination?.let(bounds::get) ?: start
        val fraction = if (destination == null) 0f else turn.fraction
        val tab = lerp(start, end, fraction)
        val y = size.height - 1.dp.toPx()
        drawLine(colors.primary, Offset(tab.left + 6.dp.toPx(), y), Offset(tab.right - 6.dp.toPx(), y), 2.dp.toPx())
    }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { index, label ->
            BoxWithConstraints(Modifier.weight(1f).heightIn(min = 48.dp).selectable(index == active, role = Role.Tab) { onSelect(index) }
                .testTag(tag(index)).onPlaced { item ->
                    val pos = item.positionInParent()
                    bounds[index] = Rect(pos.x, pos.y, pos.x + item.size.width, pos.y + item.size.height)
                }, contentAlignment = Alignment.Center) {
                BookLabel(label, width = maxWidth,
                    color = if (active == index) colors.primary else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
