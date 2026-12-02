package com.ibabyblue.atext.canvas

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.text.*
import android.util.LruCache
import androidx.core.graphics.withTranslation
import com.ibabyblue.atext.graphemeEnds
import kotlin.math.*

/** The baseline owns anchors. Visible line fragments own drawing, selection and hit testing. */
internal class TextFlow(
    val text: String,
    val width: Int,
    val paint: TextPaint,
    val defaultRtl: Boolean,
    private val alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
) {
    private val direction =
        if (defaultRtl) TextDirectionHeuristics.FIRSTSTRONG_RTL
        else TextDirectionHeuristics.FIRSTSTRONG_LTR

    private fun layout(
        start: Int,
        end: Int,
        space: Int,
        single: Boolean,
        rtl: Boolean? = null,
    ): StaticLayout {
        val heuristic =
            when (rtl) {
                true -> TextDirectionHeuristics.RTL
                false -> TextDirectionHeuristics.LTR
                null -> direction
            }
        return StaticLayout.Builder.obtain(text, start, end, paint, space.coerceAtLeast(1))
            .setAlignment(alignment)
            .setTextDirection(heuristic)
            .setIncludePad(false)
            .setMaxLines(if (single) 1 else Int.MAX_VALUE)
            .build()
    }

    val baseline = layout(0, text.length, width, false)
    private val ends = graphemeEnds(text)
    val lineHeight =
        ceil(paint.fontMetrics.run { descent - ascent }.toDouble()).toInt().coerceAtLeast(1)

    internal data class Fragment(
        val start: Int,
        val end: Int,
        val x: Int,
        val y: Int,
        val width: Int,
        val line: StaticLayout,
    )

    private data class LineKey(val start: Int, val width: Int, val rtl: Boolean)

    private data class Line(val end: Int, val layout: StaticLayout)

    private val cache = LruCache<LineKey, Line>(512)

    private data class Row(val start: Int, val parts: List<Fragment>)

    private val rows = ArrayList<Row>()
    private var previousPoses: List<Pose> = emptyList()
    private var previousGap = -1f
    private var previousMode: CanvasWrapping? = null
    val fragments: List<Fragment>
        get() = rows.flatMap { it.parts }

    private val selectionPath = Path()
    var height = lineHeight
        private set

    fun boundary(offset: Int): Int {
        val value = offset.coerceIn(0, text.length)
        if (value == 0) return 0
        val i = ends.binarySearch(value)
        return if (i >= 0) value else ends.getOrNull(-i - 2) ?: 0
    }

    fun anchorY(offset: Int) = baseline.getLineTop(baseline.getLineForOffset(boundary(offset)))

    fun anchorAt(x: Float, y: Float) =
        boundary(baseline.getOffsetForHorizontal(baseline.getLineForVertical(y.toInt()), x))

    fun pose(image: CanvasImage): Pose {
        fun finite(value: Double, fallback: Double) = if (value.isFinite()) value else fallback
        val w = width * finite(image.widthRatio, .4).coerceIn(.05, 1.0).toFloat()
        val h = w / finite(image.aspectRatio, 1.0).coerceIn(.1, 10.0).toFloat()
        return Pose(
                width * finite(image.xRatio, .25).coerceIn(-1.0, 1.0).toFloat() + w / 2,
                anchorY(image.anchorOffset) +
                    width * finite(image.yOffset, 0.0).coerceIn(-1000.0, 1000.0).toFloat() +
                    h / 2,
                w,
                h,
                (finite(image.rotationDegrees, 0.0) % 360).toFloat(),
            )
            .clamped(width)
    }

    private fun line(start: Int, end: Int, space: Int, rtl: Boolean): Line {
        val key = LineKey(start, space, rtl)
        cache.get(key)?.let {
            return it
        }
        // Limit the shaping window for a long paragraph, then let Android choose the actual word
        // break.
        var window = min(end, start + 128)
        while (
            window < end && paint.measureText(text, start, window) < space + paint.textSize * 2
        ) {
            window = min(end, start + (window - start) * 2)
        }
        val candidate = layout(start, window, space, true, rtl)
        var next = boundary(candidate.getLineEnd(0)).coerceAtMost(end)
        if (next <= start) {
            val index = ends.binarySearch(start)
            next = min(end, ends.getOrNull(if (index < 0) -index - 1 else index + 1) ?: end)
        }
        val exact = layout(start, next, space, true, rtl)
        return Line(next, exact).also { cache.put(key, it) }
    }

    fun reflow(poses: Collection<Pose>, gap: Float, mode: CanvasWrapping) {
        var firstRow = 0
        var lastDirty = Int.MAX_VALUE
        val nextPoses = poses.toList()
        if (
            rows.isNotEmpty() &&
                previousMode == mode &&
                previousGap == gap &&
                previousPoses.size == nextPoses.size
        ) {
            var top = Float.POSITIVE_INFINITY
            var bottom = Float.NEGATIVE_INFINITY
            for (i in nextPoses.indices) {
                val old = previousPoses[i]
                val new = nextPoses[i]
                if (old == new) continue
                top = min(top, min(old.rect.top, new.rect.top) - gap)
                bottom = max(bottom, max(old.rect.bottom, new.rect.bottom) + gap)
            }
            if (!top.isFinite()) return
            firstRow = (floor(top / lineHeight).toInt()).coerceIn(0, rows.lastIndex)
            lastDirty = ceil(bottom / lineHeight).toInt()
        }
        previousMode = mode
        previousGap = gap
        previousPoses = nextPoses
        var rowIndex = firstRow
        var cursor = rows.getOrNull(firstRow)?.start ?: 0
        var y = rowIndex * lineHeight
        var paragraphEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
        val paragraphStart = if (cursor == 0) 0 else text.lastIndexOf('\n', cursor - 1) + 1
        var rtl = direction.isRtl(text, paragraphStart, paragraphEnd - paragraphStart)
        while (cursor <= text.length) {
            // Once the same offset reaches the same undisturbed row, the remaining layout is
            // identical.
            if (rowIndex > lastDirty && rows.getOrNull(rowIndex)?.start == cursor) break
            val rowStart = cursor
            val parts = ArrayList<Fragment>(2)
            val exclusions =
                poses
                    .mapNotNull { it.exclusion(y.toFloat(), (y + lineHeight).toFloat(), gap, mode) }
                    .sortedBy { it.first }
            val spaces = ArrayList<IntRange>(exclusions.size + 1)
            var x = 0
            for ((left, right) in exclusions) {
                val edge = floor(left).toInt().coerceIn(0, width)
                if (edge > x) spaces.add(x until edge)
                x = max(x, ceil(right).toInt().coerceIn(0, width))
            }
            if (x < width) spaces.add(x until width)
            val usable = if (rtl && spaces.size > 1) listOf(spaces.last()) else spaces
            for (segment in usable) {
                val space = segment.last - segment.first + 1
                if (
                    space < min(width, ceil(paint.textSize * 1.5f).toInt()) &&
                        exclusions.isNotEmpty()
                )
                    continue
                val result = line(cursor, paragraphEnd, space, rtl)
                parts.add(Fragment(cursor, result.end, segment.first, y, space, result.layout))
                cursor = result.end
                if (cursor == paragraphEnd) {
                    cursor++
                    if (cursor <= text.length) {
                        paragraphEnd =
                            text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
                        rtl = direction.isRtl(text, cursor, paragraphEnd - cursor)
                    }
                    break
                }
            }
            val row = Row(rowStart, parts)
            if (rowIndex < rows.size) rows[rowIndex] = row else rows.add(row)
            rowIndex++
            y += lineHeight
        }
        if (cursor > text.length && rowIndex < rows.size) rows.subList(rowIndex, rows.size).clear()
        height =
            max(rows.size * lineHeight, ceil(poses.maxOfOrNull { it.rect.bottom } ?: 0f).toInt())
    }

    fun offsetAt(x: Float, y: Float): Int {
        val row = (y.toInt().coerceAtLeast(0) / lineHeight) * lineHeight
        val available =
            rows.getOrNull((row / lineHeight).coerceAtMost(rows.lastIndex))?.parts.orEmpty()
        val item =
            available.minByOrNull { max(max(it.x - x, x - (it.x + it.width)), 0f) }
                ?: fragments.minByOrNull { abs(it.y - row) }
                ?: return 0
        return boundary(
            item.line.getOffsetForHorizontal(0, x - item.x).coerceIn(item.start, item.end)
        )
    }

    fun caret(offset: Int): Pair<Float, Int> {
        var low = 0
        var high = rows.lastIndex
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (rows[mid].start <= offset) low = mid else high = mid - 1
        }
        val item =
            rows.getOrNull(low)?.parts?.lastOrNull { offset in it.start..it.end } ?: return 0f to 0
        return item.x + item.line.getPrimaryHorizontal(offset) to item.y
    }

    fun draw(canvas: Canvas, from: Int, to: Int, highlight: Paint) {
        val clip = canvas.clipBounds
        val first = (clip.top / lineHeight).coerceAtLeast(0)
        val last = (clip.bottom / lineHeight).coerceAtMost(rows.lastIndex)
        for (index in first..last) for (part in rows[index].parts) {
            canvas.withTranslation(part.x.toFloat(), part.y.toFloat()) {
                canvas.clipRect(0, 0, part.width, lineHeight)
                val a = max(from, part.start)
                val b = min(to, part.end)
                if (a < b) {
                    selectionPath.reset()
                    part.line.getSelectionPath(a, b, selectionPath)
                    canvas.drawPath(selectionPath, highlight)
                }
                part.line.draw(canvas)
            }
        }
    }
}
