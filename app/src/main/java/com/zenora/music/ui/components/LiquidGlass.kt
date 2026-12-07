package com.zenora.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary

/**
 * Full-screen liquid backdrop.
 *
 * The glass panels need something alive underneath, otherwise translucency just
 * looks like flat grey. This draws a slow aurora from the active accent colours
 * and optionally tints it with the current artwork. When [accent] is supplied
 * (derived from the cover with [rememberArtworkAccent]) the aurora follows the
 * album palette instead of the fixed theme accent. It is deliberately cheap:
 * three radial gradients and one vertical scrim, no blur pass on the main
 * surface and no bitmap sampling here.
 */
@Composable
fun LiquidBackdrop(
    modifier: Modifier = Modifier,
    artwork: String? = null,
    intensity: Float = 0.9f,
    accent: Color? = null,
    animate: Boolean = true
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val accentColor = accent ?: scheme.primary
    val secondaryColor = accent?.let { lerp(it, scheme.secondary, 0.35f) } ?: scheme.secondary
    val tertiaryColor = accent?.let { lerp(it, scheme.tertiary, 0.45f) } ?: scheme.tertiary
    val drift = if (animate) {
        val transition = rememberInfiniteTransition(label = "liquid-aurora")
        val value by transition.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(22_000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "drift"
        )
        value
    } else {
        0f
    }
    val glow = if (dark) 1f else 0.55f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        scheme.background,
                        if (dark) scheme.surface else scheme.background,
                        scheme.background
                    )
                )
            )
    ) {
        if (artwork != null) {
            AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Slow Ken Burns drift so the canvas feels alive without
                        // a blur pass or bitmap sampling on the main thread.
                        val zoom = 1.06f + (drift + 1f) * 0.035f
                        scaleX = zoom
                        scaleY = zoom
                        translationX = drift * 26f
                        translationY = -drift * 18f
                    }
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                scheme.background.copy(alpha = if (dark) 0.40f else 0.72f),
                                scheme.background.copy(alpha = if (dark) 0.76f else 0.88f),
                                scheme.background.copy(alpha = 0.96f)
                            )
                        )
                    )
            )
        }

        Box(
            modifier = Modifier
                .size(460.dp)
                .offset(x = (-170 + drift * 46).dp, y = (-130 + drift * 36).dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.30f * intensity * glow), Color.Transparent),
                        radius = 760f
                    )
                )
        )
        Box(
            modifier = Modifier
                .size(520.dp)
                .align(Alignment.CenterEnd)
                .offset(x = (190 - drift * 58).dp, y = (40 + drift * 44).dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(secondaryColor.copy(alpha = 0.24f * intensity * glow), Color.Transparent),
                        radius = 860f
                    )
                )
        )
        Box(
            modifier = Modifier
                .size(420.dp)
                .align(Alignment.BottomStart)
                .offset(x = (-120 + drift * 30).dp, y = (150 - drift * 50).dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(tertiaryColor.copy(alpha = 0.16f * intensity * glow), Color.Transparent),
                        radius = 700f
                    )
                )
        )

        // A hairline of light at the top edge makes the surface read as glass.
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (dark) 0.18f else 0.70f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    tint: Color = TextPrimary,
    iconSize: Dp = 21.dp
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val topFill = if (dark) Color.White.copy(alpha = 0.20f) else scheme.surface.copy(alpha = 0.82f)
    val bottomFill = if (dark) Color.White.copy(alpha = 0.06f) else scheme.surfaceVariant.copy(alpha = 0.62f)
    val border = if (dark) {
        Color.White.copy(alpha = 0.24f)
    } else {
        Color.White.copy(alpha = 0.90f)
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = tween(120),
        label = "glass-press"
    )
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = 8.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (dark) 0f else 0.12f),
                spotColor = Color.Black.copy(alpha = if (dark) 0.35f else 0.18f)
            )
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(topFill, bottomFill)))
            .border(1.dp, border, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

data class DockDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Floating glass navigation. Replaces the stock NavigationBar so the dock can
 * sit above the aurora with real translucency instead of an opaque slab.
 */
@Composable
fun LiquidDock(
    destinations: List<DockDestination>,
    currentRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(30.dp)
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val fillTop = if (dark) Color.White.copy(alpha = 0.17f) else scheme.surface.copy(alpha = 0.86f)
    val fillBottom = if (dark) Color.White.copy(alpha = 0.05f) else scheme.surfaceVariant.copy(alpha = 0.70f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 18.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (dark) 0f else 0.14f),
                spotColor = Color.Black.copy(alpha = if (dark) 0.45f else 0.20f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(fillTop, fillBottom)))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        if (dark) Color.White.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.95f),
                        if (dark) Color.White.copy(alpha = 0.08f) else scheme.outline.copy(alpha = 0.22f)
                    )
                ),
                shape = shape
            )
            .padding(horizontal = 7.dp, vertical = 7.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        destinations.forEach { destination ->
            val selected = currentRoute == destination.route
            val scale by animateFloatAsState(
                targetValue = if (selected) 1f else 0.95f,
                animationSpec = tween(180),
                label = "dock-scale"
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(23.dp))
                    .then(
                        if (selected) {
                            Modifier
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.26f),
                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
                                        )
                                    )
                                )
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                    RoundedCornerShape(23.dp)
                                )
                        } else {
                            Modifier
                        }
                    )
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { onSelect(destination.route) }
                    )
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = destination.icon,
                    contentDescription = destination.label,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        TextSecondary
                    },
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = destination.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        letterSpacing = 0.3.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (selected) TextPrimary else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}

/**
 * Header used inside a scrolling list. Unlike [LiquidTopBar] it adds no
 * horizontal padding, so the screen keeps one consistent 20dp gutter.
 */
@Composable
fun LiquidHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    eyebrow: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            eyebrow?.let {
                Text(
                    text = it.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 3.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(3.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun LiquidTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    eyebrow: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            GlassIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
                size = 44.dp,
                iconSize = 20.dp
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            eyebrow?.let {
                Text(
                    text = it.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.2.sp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing?.invoke()
    }
}
