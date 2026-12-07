package com.zenora.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

/**
 * A level meter, not an equaliser visualiser. Every bar is the same accent at
 * different heights, which keeps the player monochrome and lets the cover own
 * the colour. The bar count is deliberately low so it reads as a measuring
 * instrument rather than a graphic.
 */
@Composable
fun AudioWaveform(
    levels: FloatArray,
    active: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp
) {
    val accent = MaterialTheme.colorScheme.primary
    // The meter only animates while something is playing; a paused player is a
    // still photograph, so there is no reason to keep a frame loop alive.
    val phase = if (active) {
        val transition = rememberInfiniteTransition(label = "wave")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
        value
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val bars = 34
        val gap = size.width / bars
        val barWidth = gap * 0.40f
        val brush = Brush.verticalGradient(
            0f to accent.copy(alpha = 0.55f),
            1f to accent
        )
        for (i in 0 until bars) {
            val measured = levels.getOrNull(i)
            val animated = if (active) {
                val wave = abs(sin(phase + i * 0.55f)) * 0.42f + 0.14f
                (measured?.let { abs(it) } ?: 0f) * 0.5f + wave
            } else {
                0.10f
            }
            val barHeight = size.height * animated.coerceIn(0.06f, 1f)
            val x = i * gap + (gap - barWidth) / 2f
            val y = (size.height - barHeight) / 2f
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                alpha = if (active) 0.86f else 0.30f
            )
        }
    }
}
