package com.ibabyblue.atext.compose

import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.text.TextPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.ibabyblue.atext.canvas.*
import kotlin.math.*

/**
 * Editable, scrollable document. Supply a bounded viewport and feed accepted changes back into
 * [document].
 */
@Composable
fun TextCanvas(
    document: CanvasDocument,
    onDocumentChange: (CanvasDocument) -> Unit,
    modifier: Modifier = Modifier,
    config: CanvasConfig = CanvasConfig(),
    editable: Boolean = true,
    imageProvider: ((String) -> Drawable?)? = null,
    onImageTap: ((String) -> Unit)? = null,
    controls: TextCanvasControls? = null,
    onInteractionChange: ((Boolean) -> Unit)? = null,
    onContentHeightChange: ((Int) -> Unit)? = null,
) {
    val editor = remember { CanvasEditor(document) }
    val focus = LocalFocusManager.current
    SideEffect {
        editor.editable = editable
        editor.publish = onDocumentChange
        editor.finish = {
            focus.clearFocus()
            editor.input(editor.field.copy(composition = null))
        }
    }
    LaunchedEffect(document) { editor.external(document) }
    DisposableEffect(controls, editor) {
        controls?.editor = editor
        onDispose { if (controls?.editor === editor) controls.editor = null }
    }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val color = config.textColor?.let { Color(it) } ?: defaultTextColor()
    val inset = config.insetDp.coerceAtLeast(0f).dp
    val gap = with(density) { config.imageSpacingDp.coerceAtLeast(0f).dp.toPx() }
    val fontSize = config.textSizeSp.coerceAtLeast(1f).sp
    val paint =
        remember(config.typeface, fontSize, color, density) {
            TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                textSize = with(density) { fontSize.toPx() }
                typeface = config.typeface
                this.color = color.toArgb()
            }
        }
    val tap by rememberUpdatedState(onImageTap)
    val interacting by rememberUpdatedState(onInteractionChange)
    val heightChanged by rememberUpdatedState(onContentHeightChange)
    BoxWithConstraints(
        modifier.clipToBounds().verticalScroll(rememberScrollState()).padding(inset)
    ) {
        val viewportWidth = maxWidth
        val width = constraints.maxWidth.coerceAtLeast(1)
        val flow =
            remember(editor.field.text, width, paint, rtl, config.alignment) {
                TextFlow(editor.field.text, width, paint, rtl, config.alignment)
            }
        val images = editor.document.images
        val poses = remember(flow, images) { images.associate { it.id to flow.pose(it) } }
        var drag by remember(flow, images, editable) { mutableStateOf<Pair<String, Pose>?>(null) }
        val positions = remember(poses, drag) { drag?.let { poses + it } ?: poses }
        val transformation =
            remember(flow, positions, gap, config.wrapping) {
                flow.reflow(positions.values, gap, config.wrapping)
                if (drag == null) flow.transformation()
                else androidx.compose.ui.text.input.VisualTransformation.None
            }
        val height = with(density) { flow.height.toDp() }
        LaunchedEffect(height, inset) {
            heightChanged?.invoke(with(density) { (height + inset * 2).roundToPx() })
        }
        fun commit(id: String, pose: Pose, anchorOverride: Int? = null) {
            val left = pose.cx - pose.w / 2
            val top = pose.cy - pose.h / 2
            val anchor = anchorOverride ?: flow.anchorAt(left, top)
            editor.commit(
                editor.document.copy(
                    images =
                        images.map {
                            if (it.id != id) it
                            else
                                it.copy(
                                    anchorOffset = anchor,
                                    xRatio = left.toDouble() / width,
                                    yOffset = (top - flow.anchorY(anchor)).toDouble() / width,
                                    widthRatio = pose.w.toDouble() / width,
                                    rotationDegrees = pose.degrees.toDouble(),
                                )
                        }
                )
            )
        }
        SideEffect {
            editor.rotate = { id, degrees ->
                val pose = poses[id]?.copy(degrees = degrees % 360)?.clamped(width)
                if (
                    pose != null &&
                        degrees.isFinite() &&
                        (config.allowsImageOverlap ||
                            poses.none { (other, p) -> other != id && pose.overlaps(p, gap) })
                )
                    commit(id, pose, images.first { it.id == id }.anchorOffset)
            }
        }
        Box(
            contentAlignment = AbsoluteAlignment.TopLeft,
            modifier =
                Modifier.fillMaxWidth().heightIn(min = height).pointerInput(
                    flow,
                    images,
                    config,
                    editable,
                    gap,
                ) {
                    imageGestures(
                        { poses },
                        config,
                        editable,
                        gap,
                        { drag = it },
                        { id, pose -> commit(id, pose) },
                        { tap?.invoke(it) },
                        { interacting?.invoke(it) },
                    )
                },
        ) {
            BasicTextField(
                value = editor.field,
                onValueChange = editor::input,
                modifier =
                    Modifier.fillMaxWidth()
                        .wrapContentWidth(AbsoluteAlignment.Left, unbounded = true)
                        .widthIn(min = viewportWidth)
                        .then(if (drag != null) Modifier.alpha(0f) else Modifier),
                textStyle =
                    androidx.compose.ui.text.TextStyle(
                        color = color,
                        fontFamily = FontFamily(config.typeface),
                        fontSize = fontSize,
                        textDirection = TextDirection.Ltr,
                        textAlign = TextAlign.Left,
                        lineHeight = with(density) { flow.lineHeight.toSp() },
                        platformStyle =
                            androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                    ),
                readOnly = !editable,
                visualTransformation = transformation,
                cursorBrush = SolidColor(color),
            )
            if (drag != null)
                Canvas(Modifier.matchParentSize()) {
                    flow.draw(drawContext.canvas.nativeCanvas, 0, 0, paint)
                }
            images.forEach { image ->
                key(image.id) {
                    val p = positions.getValue(image.id)
                    val drawable =
                        remember(image.resourceKey, imageProvider, editor.imageGeneration) {
                            imageProvider?.invoke(image.resourceKey)?.mutate()
                        }
                    val w = with(density) { p.w.toDp() }
                    val h = with(density) { p.h.toDp() }
                    Canvas(
                        Modifier.absoluteOffset {
                                IntOffset(
                                    (p.cx - p.w / 2).roundToInt(),
                                    (p.cy - p.h / 2).roundToInt(),
                                )
                            }
                            .requiredSize(w, h)
                            .rotate(p.degrees)
                            .clipToBounds()
                            .semantics {
                                contentDescription = image.accessibilityLabel
                                onClick {
                                    tap?.invoke(image.id)
                                    true
                                }
                            }
                    ) {
                        if (drawable != null) {
                            drawable.setBounds(
                                0,
                                0,
                                size.width.roundToInt(),
                                size.height.roundToInt(),
                            )
                            drawable.draw(drawContext.canvas.nativeCanvas)
                        } else drawRect(Color.LightGray)
                    }
                }
            }
        }
    }
}
