package com.ibabyblue.atext

import android.graphics.Paint
import android.text.TextPaint
import com.ibabyblue.atext.canvas.*
import org.junit.Assert.*
import org.junit.Test

class CanvasDeviceTest {
    @Test
    fun incrementalReflowMatchesFreshLayout() {
        val body = "First 👨‍👩‍👧‍👦 中文 paragraph with a picture.\nثم فقرة عربية.\n".repeat(12)
        fun fresh() =
            TextFlow(body, 520, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 28f }, false)
        val incremental = fresh()
        fun signature(flow: TextFlow) =
            flow.fragments.map { listOf(it.start, it.end, it.x, it.y, it.width) }
        for (step in 0 until 16) {
            val poses =
                listOf(
                    Pose(240f, 120f + step * 30, 130f, 120f, step * 7f),
                    Pose(165f, 660f, 160f, 130f, -20f),
                )
            val mode =
                if (step < 10) CanvasWrapping.RotatedRectangle else CanvasWrapping.BoundingBox
            incremental.reflow(poses, 7f, mode)
            val full = fresh().apply { reflow(poses, 7f, mode) }
            assertEquals("step " + step, signature(full), signature(incremental))
            assertEquals(full.height, incremental.height)
        }
    }

    @Test
    fun twoSidedWrapAndHitTestingUseSameUtf16Offsets() {
        val sample =
            "Editing 中文 with emoji 👨‍👩‍👧‍👦 and a second paragraph. ".repeat(30) +
                "\nمرحبا بالعالم"
        val flow =
            TextFlow(sample, 700, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 32f }, false)
        val obstacle = Pose(350f, 130f, 240f, 150f, -18f)
        flow.reflow(listOf(obstacle), 8f, CanvasWrapping.RotatedRectangle)
        assertTrue(flow.fragments.groupBy { it.y }.values.any { it.size == 2 })
        val recovered = flow.fragments.joinToString("") { sample.substring(it.start, it.end) }
        assertEquals(sample.replace("\n", ""), recovered)
        for (f in
            flow.fragments.filter {
                it.end - it.start > 2 && it.line.getParagraphDirection(0) > 0
            }) {
            val x = f.x + f.line.getPrimaryHorizontal(f.start)
            assertEquals(f.start, flow.offsetAt(x, f.y + 2f))
            val exclusion =
                obstacle.exclusion(
                    f.y.toFloat(),
                    (f.y + flow.lineHeight).toFloat(),
                    8f,
                    CanvasWrapping.RotatedRectangle,
                )
            if (exclusion != null)
                assertTrue(f.x + f.width <= exclusion.first + 1 || f.x >= exclusion.second - 1)
        }
    }
}
