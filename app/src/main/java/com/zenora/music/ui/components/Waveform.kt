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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zenora.music.ui.theme.Cyan
import com.zenora.music.ui.theme.Violet
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun AudioWaveform(
    levels: FloatArray,
    active: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val bars = 44
        val gap = size.width / bars
        val barWidth = gap * 0.52f
        val brush = Brush.verticalGradient(listOf(Cyan, Violet))
        for (i in 0 until bars) {
            val measured = levels.getOrNull(i)
            val animated = if (active) {
                val wave = abs(sin(phase + i * 0.55f)) * 0.55f + 0.18f
                (measured?.let { abs(it) } ?: 0f) * 0.6f + wave
            } else {
                0.08f
            }
            val barHeight = (size.height * animated.coerceIn(0.06f, 1f))
            val x = i * gap + (gap - barWidth) / 2f
            val y = (size.height - barHeight) / 2f
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                alpha = if (active) 0.9f else 0.35f
            )
        }
        if (!active) {
            drawRect(color = Color.Transparent)
        }
    }
}
