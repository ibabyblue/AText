package com.ibabyblue.atext.canvas

import android.graphics.PointF
import android.graphics.RectF
import kotlin.math.*

/** Center-based pose in content pixels. Each pose computes its exclusion polygon once. */
internal data class Pose(
    val cx: Float,
    val cy: Float,
    val w: Float,
    val h: Float,
    val degrees: Float,
) {
    private val radians = Math.toRadians(degrees.toDouble())
    val cos = cos(radians).toFloat()
    val sin = sin(radians).toFloat()
    val rx = (abs(cos) * w + abs(sin) * h) / 2
    val ry = (abs(sin) * w + abs(cos) * h) / 2
    val rect = RectF(cx - rx, cy - ry, cx + rx, cy + ry)

    private fun corner(x: Float, y: Float) = PointF(cx + x * cos - y * sin, cy + x * sin + y * cos)

    val corners =
        arrayOf(
            corner(-w / 2, -h / 2),
            corner(w / 2, -h / 2),
            corner(w / 2, h / 2),
            corner(-w / 2, h / 2),
        )

    fun clamped(width: Int): Pose {
        val scale = min(1f, width / max(2 * rx, .001f))
        val extent = min(width / 2f, rx * scale)
        return copy(
            cx = cx.coerceIn(extent, width - extent),
            cy = max(cy, ry * scale),
            w = w * scale,
            h = h * scale,
        )
    }

    fun overlaps(other: Pose, gap: Float): Boolean {
        fun separated(x: Float, y: Float): Boolean {
            fun radius(p: Pose) =
                (p.w * abs(p.cos * x + p.sin * y) + p.h * abs(-p.sin * x + p.cos * y)) / 2
            return abs((cx - other.cx) * x + (cy - other.cy) * y) >=
                radius(this) + radius(other) + gap
        }
        return !separated(cos, sin) &&
            !separated(-sin, cos) &&
            !separated(other.cos, other.sin) &&
            !separated(-other.sin, other.cos)
    }

    /**
     * Project the portion of the tilted rectangle inside this text row onto the horizontal axis.
     */
    fun exclusion(
        top: Float,
        bottom: Float,
        gap: Float,
        mode: CanvasWrapping,
    ): Pair<Float, Float>? {
        val low = top - gap
        val high = bottom + gap
        if (high <= rect.top || low >= rect.bottom) return null
        if (mode == CanvasWrapping.BoundingBox) return rect.left - gap to rect.right + gap
        var left = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        fun visit(x: Float) {
            left = min(left, x)
            right = max(right, x)
        }
        for (i in corners.indices) {
            val a = corners[i]
            val b = corners[(i + 1) % 4]
            if (a.y in low..high) visit(a.x)
            if (a.y == b.y) continue
            fun intersect(y: Float) {
                if (y in min(a.y, b.y)..max(a.y, b.y))
                    visit(a.x + (b.x - a.x) * (y - a.y) / (b.y - a.y))
            }
            intersect(low)
            intersect(high)
        }
        return if (left <= right) left - gap to right + gap else null
    }
}
