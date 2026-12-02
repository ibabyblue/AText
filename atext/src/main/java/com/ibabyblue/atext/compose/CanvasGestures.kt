package com.ibabyblue.atext.compose

import androidx.compose.foundation.gestures.*
import androidx.compose.ui.input.pointer.*
import com.ibabyblue.atext.canvas.*
import kotlin.math.abs

internal suspend fun PointerInputScope.imageGestures(
    images: () -> Map<String, Pose>,
    config: CanvasConfig,
    editable: Boolean,
    gap: Float,
    preview: (Pair<String, Pose>?) -> Unit,
    commit: (String, Pose) -> Unit,
    tap: (String) -> Unit,
    interacting: (Boolean) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(false, PointerEventPass.Initial)
    val (id, start) =
        images().entries.lastOrNull { (_, p) ->
            val dx = down.position.x - p.cx
            val dy = down.position.y - p.cy
            abs(dx * p.cos + dy * p.sin) <= p.w / 2 && abs(-dx * p.sin + dy * p.cos) <= p.h / 2
        } ?: return@awaitEachGesture
    var pose = start
    var active = false
    val deadline = down.uptimeMillis + config.longPressMillis.coerceAtLeast(0)
    var lastTime = down.uptimeMillis
    try {
        while (true) {
            val e =
                if (active || !editable) awaitPointerEvent(PointerEventPass.Initial)
                else
                    withTimeoutOrNull((deadline - lastTime).coerceAtLeast(1)) {
                        awaitPointerEvent(PointerEventPass.Initial)
                    }
            if (e == null) {
                active = true
                interacting(true)
                continue
            }
            val points = e.changes
            if (points.any { it.isConsumed }) break
            lastTime = points.first().uptimeMillis
            if (points.none { it.pressed }) {
                if (active && start != pose) commit(id, pose) else if (!active) tap(id)
                points.forEach { it.consume() }
                break
            }
            if (!active && editable && (points.count { it.pressed } >= 2 || lastTime >= deadline)) {
                active = true
                interacting(true)
            }
            if (
                !active &&
                    (points.first().position - down.position).getDistance() >
                        viewConfiguration.touchSlop
            )
                break
            if (active) {
                val pan = e.calculatePan()
                val next =
                    pose
                        .copy(
                            cx = pose.cx + pan.x,
                            cy = pose.cy + pan.y,
                            degrees = (pose.degrees + e.calculateRotation()) % 360,
                        )
                        .clamped(size.width)
                if (
                    config.allowsImageOverlap ||
                        images().none { (key, p) -> key != id && next.overlaps(p, gap) }
                ) {
                    pose = next
                    preview(id to pose)
                }
                points.forEach { it.consume() }
            }
        }
    } finally {
        if (active) {
            preview(null)
            interacting(false)
        }
    }
}
