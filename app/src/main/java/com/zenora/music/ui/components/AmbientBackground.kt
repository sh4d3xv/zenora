package com.zenora.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zenora.music.ui.theme.Cyan
import com.zenora.music.ui.theme.Ink
import com.zenora.music.ui.theme.Violet

@Composable
fun AmbientBackground(
    artwork: String? = null,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ambient")
    val drift by transition.animateFloat(
        initialValue = -0.08f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(14000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift"
    )

    Box(modifier = modifier.fillMaxSize().background(Ink)) {
        if (artwork != null) {
            AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(90.dp)
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Ink.copy(alpha = 0.35f),
                                Ink.copy(alpha = 0.72f),
                                Ink
                            )
                        )
                    )
            )
        }

        Box(
            modifier = Modifier
                .size(320.dp)
                .offset(x = (-120).dp, y = (-80 + drift * 220).dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Cyan.copy(alpha = 0.16f), Color.Transparent),
                        radius = 600f
                    )
                )
        )
        Box(
            modifier = Modifier
                .size(360.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 140.dp, y = (120 - drift * 180).dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Violet.copy(alpha = 0.18f), Color.Transparent),
                        radius = 640f
                    )
                )
        )
    }
}
