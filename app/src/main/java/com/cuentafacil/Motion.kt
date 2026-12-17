package com.cuentafacil

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.roundToLong

@Composable
private fun Modifier.pressMotion(source: MutableInteractionSource, enabled: Boolean): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (enabled && pressed) 0.97f else 1f,
        animationSpec = tween(if (pressed) 90 else 150),
        label = "buttonPress"
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
internal fun MotionButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    Button(onClick = onClick, modifier = modifier.pressMotion(source,enabled), enabled = enabled, interactionSource = source, content = content)
}

@Composable
internal fun MotionOutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    OutlinedButton(onClick = onClick, modifier = modifier.pressMotion(source,enabled), enabled = enabled, interactionSource = source, content = content)
}

@Composable
internal fun MotionTextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    TextButton(onClick = onClick, modifier = modifier.pressMotion(source,enabled), enabled = enabled, interactionSource = source, content = content)
}

// Only the display interpolates. The database and all calculations retain exact Long cents.
@Composable
internal fun animatedMoney(cents: Long): String {
    var displayed by remember { mutableLongStateOf(cents) }
    LaunchedEffect(cents) {
        val from = displayed
        if(from != cents) {
            // Quantize the display to at most ~10 updates rather than remeasure currency every frame.
            repeat(9) { index ->
                kotlinx.coroutines.delay(25)
                displayed = (from.toDouble() + (cents.toDouble()-from.toDouble())*((index+1)/10.0)).roundToLong()
            }
            displayed = cents
        }
    }
    return remember(displayed) { Money.format(displayed) }
}
