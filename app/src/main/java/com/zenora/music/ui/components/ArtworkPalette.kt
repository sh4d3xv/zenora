package com.zenora.music.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Derives a stable accent colour from the current artwork so the Liquid Glass
 * backdrop follows the album instead of staying on one fixed accent.
 *
 * The palette is generated off the main thread from a 64 px thumbnail and
 * blended with the theme accent, which keeps text contrast predictable while
 * still letting each cover tint the room. Falls back to [fallback] for missing
 * or unreadable artwork.
 */
@Composable
fun rememberArtworkAccent(artwork: String?, fallback: Color): Color {
    val context = LocalContext.current
    val derived by produceState<Color?>(initialValue = null, artwork) {
        value = if (artwork.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val request = ImageRequest.Builder(context)
                        .data(artwork)
                        .size(64)
                        .allowHardware(false)
                        .build()
                    val drawable = (context.imageLoader.execute(request) as? SuccessResult)
                        ?.drawable
                        ?: return@runCatching null
                    val bitmap = drawable.toBitmap(width = 64, height = 64)
                    val palette = Palette.from(bitmap)
                        .clearFilters()
                        .maximumColorCount(12)
                        .generate()
                    val swatch = palette.vibrantSwatch
                        ?: palette.lightVibrantSwatch
                        ?: palette.dominantSwatch
                        ?: palette.mutedSwatch
                        ?: return@runCatching null
                    Color(swatch.rgb)
                }.getOrNull()
            }
        }
    }
    return derived?.let { lerp(fallback, it, 0.72f) } ?: fallback
}
