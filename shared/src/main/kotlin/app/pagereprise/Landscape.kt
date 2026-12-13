package app.pagereprise

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
    BoxWithConstraints(modifier) {
        Image(backdrop, null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
        val left = maxWidth * if (compact) .659f else .674f
        val top = maxHeight * if (compact) .640f else .627f
        val boatWidth = maxWidth * if (compact) .185f else .104f
        val boatHeight = maxHeight * if (compact) .191f else .206f
        Image(boat, null, Modifier.offset(left, top).size(boatWidth, boatHeight).graphicsLayer {
            translationY = (2.2.dp.toPx() * sin(phase.value * 2 * PI)).toFloat()
        }, contentScale = ContentScale.FillBounds)
    }
}
