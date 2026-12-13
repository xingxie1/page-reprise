package app.pagereprise

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun Landscape(night: Boolean, compact: Boolean, modifier: Modifier = Modifier, floatBoat: Boolean = false) {
    val backdrop = shelfArt(night, compact)
    val boat = boatArt()
    val phase = remember { Animatable(0f) }
    LaunchedEffect(floatBoat) {
        if (floatBoat) phase.animateTo(1f, tween(5600, easing = LinearEasing))
    }
    Canvas(modifier) {
        with(backdrop) { draw(size) }
        val shift = (2.2.dp.toPx() * sin(phase.value * 2 * PI)).toFloat()
        val left = size.width * if (compact) .659f else .674f
        val top = size.height * if (compact) .640f else .627f
        val boatSize = Size(size.width * if (compact) .185f else .104f, size.height * if (compact) .191f else .206f)
        translate(left, top + shift) { with(boat) { draw(boatSize) } }
    }
}
