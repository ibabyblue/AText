package com.ibabyblue.atext.compose

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.LayoutDirection
import com.ibabyblue.atext.*

/**
 * Apply after text styling and before decorating the background. Only rendered alpha receives the
 * sweep.
 */
fun Modifier.shimmerText(
    active: Boolean = true,
    config: ShimmerConfig = ShimmerConfig(),
): Modifier =
    if (!active || config.intensity <= 0f) this
    else
        composed {
            val enabled = motionEnabled()
            val elapsed = elapsedTime(config, PlaybackState.Playing, enabled)
            graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val vertical =
                        config.direction == SweepDirection.TopToBottom ||
                            config.direction == SweepDirection.BottomToTop
                    val reverse =
                        if (vertical) config.direction == SweepDirection.BottomToTop
                        else
                            (layoutDirection == LayoutDirection.Rtl) xor
                                (config.direction == SweepDirection.TrailingToLeading)
                    val length = if (vertical) size.height else size.width
                    val band =
                        (length * config.bandWidth.finiteOr(.28f).coerceIn(.05f, 1f)).coerceAtLeast(
                            1f
                        )
                    val color = Color(config.color)
                    val colors =
                        listOf(
                            color.copy(alpha = 0f),
                            color.copy(
                                alpha =
                                    color.alpha * config.intensity.finiteOr(.85f).coerceIn(0f, 1f)
                            ),
                            color.copy(alpha = 0f),
                        )
                    val brush =
                        Brush.linearGradient(
                            colors,
                            Offset.Zero,
                            if (vertical) Offset(0f, band) else Offset(band, 0f),
                        )
                    onDrawWithContent {
                        drawContent()
                        val duration = config.durationMillis.coerceIn(200, 10000)
                        val progress =
                            if (enabled) (elapsed.value / 1000000 % duration).toFloat() / duration
                            else -1f
                        if (progress >= 0f) {
                            val start =
                                (if (reverse) 1 - progress else progress) * (length + band) - band
                            translate(if (vertical) 0f else start, if (vertical) start else 0f) {
                                drawRect(
                                    brush,
                                    size =
                                        if (vertical)
                                            androidx.compose.ui.geometry.Size(size.width, band)
                                        else androidx.compose.ui.geometry.Size(band, size.height),
                                    blendMode = BlendMode.SrcAtop,
                                )
                            }
                        }
                    }
                }
        }
