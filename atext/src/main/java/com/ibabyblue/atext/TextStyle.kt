package com.ibabyblue.atext

import android.graphics.Color

/** Coordinates in fractions of the full text bounds. Semantic x coordinates mirror in RTL. */
data class GradientPoint(val x: Float, val y: Float, val semantic: Boolean = true)

data class ColorStop(val color: Int, val position: Float)

sealed interface TextBrush {
    data class Solid(val color: Int) : TextBrush

    data class Gradient(
        val stops: List<ColorStop>,
        val start: GradientPoint = GradientPoint(0f, .5f),
        val end: GradientPoint = GradientPoint(1f, .5f),
    ) : TextBrush {
        constructor(
            startColor: Int,
            endColor: Int,
        ) : this(listOf(ColorStop(startColor, 0f), ColorStop(endColor, 1f)))
    }
}

/** Outline width is the visible thickness outside the filled glyph, measured in dp. */
data class TextOutline(val brush: TextBrush, val widthDp: Float)

data class TextStyle(val fill: TextBrush? = null, val outline: TextOutline? = null)

enum class SweepDirection {
    LeadingToTrailing,
    TrailingToLeading,
    TopToBottom,
    BottomToTop,
}

data class ShimmerConfig(
    val durationMillis: Long = 1500,
    val bandWidth: Float = .28f,
    val intensity: Float = .85f,
    val color: Int = Color.WHITE,
    val direction: SweepDirection = SweepDirection.LeadingToTrailing,
)

internal fun Float.finiteOr(fallback: Float) = if (isFinite()) this else fallback
